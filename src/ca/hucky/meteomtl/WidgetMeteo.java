package ca.hucky.meteomtl;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.RemoteViews;

/** Le widget : un ViewFlipper que l'écran d'accueil fait tourner lui-même, donc animé sans que l'app travaille. */
public class WidgetMeteo extends AppWidgetProvider {
    static final int ETAPES_JOURNEE = 24, PAS_JOURNEE = 270;
    private static final int[] DECORS = {R.layout.widget_12, R.layout.widget_10, R.layout.widget_8, R.layout.etroit_12, R.layout.etroit_10, R.layout.etroit_8};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { Tache.programme(c); aPart(this, c, 20 * Meteo.MIN, "système"); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { aPart(this, c, Long.MAX_VALUE, "taille"); }
    @Override public void onDisabled(Context c) { Tache.arrete(c); Reveil.programme(c); }

    static int[] poses(Context c) { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, WidgetMeteo.class)); }

    /** Peint tout de suite ce qu'on a, puis télécharge si c'est plus vieux que « age » et repeint. */
    static void aPart(BroadcastReceiver r, Context c, final long age, final String cause) {
        final BroadcastReceiver.PendingResult fin = r.goAsync(); final Context app = c.getApplicationContext();
        new Thread(new Runnable() { @Override public void run() { try { if (!toutFaire(app, age, cause)) Tache.bientot(app); } finally { fin.finish(); } } }).start();
    }
    /** Prend le prochain rendez-vous d'abord, repeint à l'heure qu'il est, puis télécharge et repeint. Faux si le réseau a manqué. */
    static boolean toutFaire(Context c, long age, String cause) {
        try {
            Reveil.programme(c); peint(c, false); if (age == Long.MAX_VALUE || !Magasin.vieux(c, age)) { Magasin.note(c, cause, "ciel à jour"); return true; }
            boolean ok = Magasin.actualise(c); if (ok) peint(c, false); Magasin.note(c, cause, ok ? "météo reçue" : "pas de réseau, ciel à jour"); return ok;
        } catch (Throwable x) { Magasin.note(c, cause, "erreur " + x); return true; }
    }

    static synchronized void peint(Context c, boolean journee) {
        AppWidgetManager m = AppWidgetManager.getInstance(c); DisplayMetrics e = c.getResources().getDisplayMetrics();
        // Android accorde aux images d'un widget 1,5 fois l'écran en 4 octets par pixel ; on garde une marge
        double permis = 1.5 * 4 * e.widthPixels * (double) e.heightPixels * .88;
        for (int id : poses(c)) for (int essai = 0; essai < 3; essai++) {
            try { m.updateAppWidget(id, vues(c, m, id, journee, e, permis / (1 << essai))); break; }
            catch (IllegalArgumentException trop) { /* images trop lourdes pour ce téléphone : on recommence plus petit */ }
        }
    }

    private static RemoteViews vues(Context c, AppWidgetManager m, int id, boolean journee, DisplayMetrics e, double permis) {
        Bundle o = m.getAppWidgetOptions(id); int l = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (l <= 0 || h <= 0) { l = 360; h = 400; }
        final int[] g = Scene.grille(l, h); int rythme = Magasin.rythme(c); boolean fixe = rythme == 0 && !journee; final long t = System.currentTimeMillis(); final Etat etat = Magasin.etat(c, t, false); final Scene s = new Scene(g[0], g[1], etat);
        float px = l * e.density / s.L2, py = h * e.density / s.A2; int L = Math.round(l * e.density), A = Math.round(h * e.density), net = Math.max(2, Math.min(4, Math.round(px))); final float rayon = Peintre.coins() ? 22 / (l / (float) s.L2) : 0;
        // les calques fixes et les passants d'abord ; le reste de la mémoire va au décor animé
        Bitmap bande = Peintre.bande(c, s, net, rayon); Peintre.Calque dessus = journee ? null : Peintre.dessus(c, s, net); double reste = permis - poids(bande) - (dessus == null ? 0 : poids(dessus.image));
        Vie vie = journee || fixe ? null : s.vie(); int kp = Math.max(1, Math.min(2, (int) Math.ceil(px - .05))); Bitmap[][][] qui = null;
        if (vie != null) { qui = new Bitmap[5][][]; for (int n = 0; n < 5; n++) { Vie.Passant[] f = vie.files[n].qui; qui[n] = new Bitmap[f.length][4]; for (int i = 0; i < f.length; i++) for (int m4 = 0; m4 < 4; m4++) { qui[n][i][m4] = Peintre.passant(f[i], m4, kp, Math.round(e.densityDpi * kp / px)); reste -= poids(qui[n][i][m4]); } } }
        int nb = journee ? ETAPES_JOURNEE : fixe ? 1 : 0, k = 1; double une = s.L2 * (double) s.hautAnime() * (rayon > 0 ? 4 : 2); int max = Math.min(3, (int) Math.ceil(px - .05));
        if (nb > 0) { for (k = max; k > 1 && nb * une * k * k > reste; k--) { } } else { int[] choix = {12, 10, 8}; boucle: for (k = max; k >= 1; k--) for (int q : choix) if (q * une * k * k <= reste || k == 1 && q == 8) { nb = q; break boucle; } }
        final Bitmap[] b = new Bitmap[nb]; long debut0 = Meteo.minuit(t); org.json.JSONObject d = Magasin.donnees(c); if (d != null) { org.json.JSONArray a = d.optJSONArray("heures"); if (a != null && a.length() > 0) debut0 = Math.max(debut0, a.optJSONArray(0).optLong(0)); }
        dessine(c, b, journee, g, etat, debut0, k, rayon);
        int decor = journee ? R.layout.journee : DECORS[(g[0] < 150 ? 3 : 0) + (nb == 10 ? 1 : nb == 8 ? 2 : 0)]; RemoteViews v = new RemoteViews(c.getPackageName(), decor); android.content.res.Resources r = c.getResources(); String p = c.getPackageName();
        int places = journee ? ETAPES_JOURNEE : nb == 1 ? 12 : nb; for (int i = 0; i < places; i++) v.setImageViewBitmap(r.getIdentifier("i" + i, "id", p), b[i * nb / places]);
        v.setInt(R.id.boucle, "setFlipInterval", journee ? PAS_JOURNEE : fixe ? 60000 : rythme * 12 / nb); int bas = Math.round((s.A2 - s.hautAnime()) * px);      // la bande est ancrée en bas et le décor s'arrête dessus, quelle que soit la hauteur réelle du widget
        v.setViewPadding(R.id.cBoucle, 0, 0, 0, Math.max(0, bas - 2));
        v.setViewVisibility(R.id.cBande, bande == null ? View.GONE : View.VISIBLE); if (bande != null) { bande.setDensity(Math.round(e.densityDpi * net / px)); v.setImageViewBitmap(R.id.bande, bande); }
        if (!journee) {
            dessus.image.setDensity(Math.round(e.densityDpi * net / px)); v.setViewPadding(R.id.cDessus, Math.round(dessus.x * px), Math.round(dessus.y * py), 0, 0); v.setImageViewBitmap(R.id.dessus, dessus.image);
            for (int n = 0; n < 5; n++) { int file = r.getIdentifier("file" + n, "id", p); v.setViewVisibility(file, vie == null ? View.GONE : View.VISIBLE); if (vie == null) continue; v.setViewPadding(file, 0, 0, 0, Math.max(0, bas + Math.round((s.hautAnime() - 2 * (vie.files[n].sol + 1)) * py))); for (int i = 0; i < qui[n].length; i++) for (int m4 = 0; m4 < 4; m4++) v.setImageViewBitmap(r.getIdentifier("p" + n + i + m4, "id", p), qui[n][i][m4]); }
        }
        px *= 2; py *= 2;      // les zones à toucher sont en cases de la ville
        v.setContentDescription(android.R.id.background, "Météo, Montréal. " + (etat.temp == null ? etat.ciel : etat.temp + etat.unite + ", " + etat.ciel + ". " + etat.ligne));
        // Toucher : le décor ouvre l'app, le soleil ou la lune rejoue la journée, les chiffres changent d'unité, la flèche actualise
        PendingIntent app = PendingIntent.getActivity(c, 9, new Intent(c, Accueil.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); v.setOnClickPendingIntent(android.R.id.background, app);
        zone(v, R.id.zAstre, R.id.tAstre, journee ? null : s.zoneAstre(), px, py, L, A, touche(c, Toucher.JOURNEE)); zone(v, R.id.zTemp, R.id.tTemp, s.zoneTemp(), px, py, L, A, touche(c, Toucher.UNITE)); zone(v, R.id.zMaj, R.id.tMaj, s.zoneActualiser(), px, py, L, A, touche(c, Toucher.MAJ));
        return v;
    }
    private static double poids(Bitmap b) { return b == null ? 0 : b.getAllocationByteCount(); }

    /** Les images de la boucle ou de la journée, réparties sur les cœurs du téléphone. */
    private static void dessine(final Context c, final Bitmap[] b, final boolean journee, final int[] g, final Etat etat, final long debut, final int k, final float rayon) {
        final int T = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)); Thread[] fils = new Thread[T]; final RuntimeException[] souci = new RuntimeException[1];
        for (int f = 0; f < T; f++) { final int f0 = f; fils[f] = new Thread(new Runnable() { @Override public void run() { try {
            Scene s = journee ? null : new Scene(g[0], g[1], etat, Math.max(8, b.length));
            for (int i = f0; i < b.length; i += T) b[i] = journee ? Peintre.etape(c, new Scene(g[0], g[1], Magasin.etat(c, debut + (long) ((i + .5) / b.length * Meteo.JOUR), true)), i, k, rayon) : Peintre.image(s, i, k, rayon);
        } catch (RuntimeException x) { souci[0] = x; } } }); fils[f].start(); }
        for (Thread x : fils) try { x.join(); } catch (InterruptedException x2) { Thread.currentThread().interrupt(); }
        if (souci[0] != null) throw souci[0];
    }
    private static void zone(RemoteViews v, int cadre, int cible, int[] z, float px, float py, int L, int A, PendingIntent p) {
        v.setViewVisibility(cadre, z == null ? View.GONE : View.VISIBLE); if (z == null) return;
        int g = Math.round(z[0] * px), h = Math.round(z[1] * py); v.setViewPadding(cadre, Math.max(0, g), Math.max(0, h), Math.max(0, L - g - Math.round(z[2] * px)), Math.max(0, A - h - Math.round(z[3] * py))); v.setOnClickPendingIntent(cible, p);
    }
    static PendingIntent touche(Context c, int quoi) { return PendingIntent.getBroadcast(c, quoi, new Intent(c, Toucher.class).putExtra("quoi", quoi), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
}
