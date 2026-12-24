package ca.hucky.meteomtl;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Calendar;

/** L'app : la scène en grand, tous les temps du Québec à essayer, et les réglages. */
public class Accueil extends Activity {
    private Vue vue; private LinearLayout puces; private SeekBar heure; private TextView quand, unite, allure, suivi, feu; private int choix = -1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); getWindow().setStatusBarColor(0xff10183a); getWindow().setNavigationBarColor(0xff10183a);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(16), dp(16), dp(24)); ScrollView sc = new ScrollView(this); sc.setBackgroundColor(0xff10183a); sc.addView(l); setContentView(sc);
        vue = new Vue(this); l.addView(vue, new LinearLayout.LayoutParams(-1, -2));
        l.addView(texte("Essayer un temps", 14, 0xffa9b8e6), marge(18)); puces = new LinearLayout(this); HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); hs.addView(puces); l.addView(hs, marge(8));
        quand = texte("", 14, 0xffa9b8e6); l.addView(quand, marge(16)); heure = new SeekBar(this); heure.setMax(95); heure.setContentDescription("Heure de la journée"); l.addView(heure, marge(4));
        heure.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { @Override public void onProgressChanged(SeekBar s, int v, boolean moi) { if (moi) montre(v / 4.0); } @Override public void onStartTrackingTouch(SeekBar s) {} @Override public void onStopTrackingTouch(SeekBar s) {} });
        TextView pose = bouton("Ajouter à l'écran d'accueil", true); pose.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pose(); } }); l.addView(pose, marge(20));
        unite = bouton("", false); unite.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { Magasin.prefs(Accueil.this).edit().putBoolean("fahrenheit", !Magasin.fahrenheit(Accueil.this)).commit(); reglages(); montre(-1); widgets(false); } }); l.addView(unite, marge(10));
        allure = bouton("", false); allure.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { int r = Magasin.rythme(Accueil.this); Magasin.prefs(Accueil.this).edit().putInt("rythme", r == 120 ? 220 : r == 220 ? 0 : 120).commit(); reglages(); vue.relance(); widgets(false); } }); l.addView(allure, marge(10));
        l.addView(texte("Mises à jour du widget", 14, 0xffa9b8e6), marge(24)); feu = texte("", 14, Color.WHITE); l.addView(feu, marge(6));
        if (xiaomi()) { TextView d = bouton("1. Démarrage automatique", false); d.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { ouvre(new Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")); } }); l.addView(d, marge(10)); }
        TextView eco = bouton(xiaomi() ? "2. Batterie : aucune restriction" : "Batterie : aucune restriction", false); eco.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { Intent i = new Intent().setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity").putExtra("package_name", getPackageName()).putExtra("package_label", getString(R.string.app)); ouvre(xiaomi() ? i : new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } }); l.addView(eco, marge(10));
        suivi = texte("", 12, 0xff8896c4); l.addView(suivi, marge(12));
        l.addView(texte("Sur le widget : touche le soleil ou la lune pour revoir la journée en accéléré, les chiffres pour °C ou °F, la flèche pour actualiser, le reste pour ouvrir l'app.\n\nMétéo : Open-Meteo.com (CC BY 4.0), et MET Norway en secours.", 13, 0xff8896c4), marge(18));
        reglages(); puces(); montre(-1);
    }
    @Override protected void onResume() { super.onResume(); vue.marche(true); if (choix < 0) montre(-1); Tache.programme(this); suivi(); widgets(Magasin.vieux(this, 10 * Meteo.MIN)); }
    private static boolean xiaomi() { return "xiaomi".equalsIgnoreCase(android.os.Build.MANUFACTURER); }
    /** L'écran de réglage voulu, sinon la fiche de l'app. */
    private void ouvre(Intent i) { try { startActivity(i); } catch (RuntimeException x) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } }
    private void suivi() {
        boolean bride = android.os.Build.VERSION.SDK_INT >= 28 && getSystemService(android.app.ActivityManager.class).isBackgroundRestricted(); String j = Magasin.prefs(this).getString("journal", "");
        feu.setText(bride ? "Le téléphone bloque l'app en arrière-plan : règle la batterie ci-dessous." : xiaomi() ? "Sur Xiaomi et Poco, active ces deux réglages, sinon le widget se fige." : "Si le widget se fige, retire la restriction de batterie."); suivi.setText(j.isEmpty() ? "Aucune mise à jour notée pour l'instant." : "Dernières mises à jour :\n" + j);
    }
    @Override protected void onPause() { super.onPause(); vue.marche(false); }

    private void widgets(final boolean telecharge) {
        final Context c = getApplicationContext();
        new Thread(new Runnable() { @Override public void run() { if (!WidgetMeteo.toutFaire(c, telecharge ? 0 : Long.MAX_VALUE, "app")) Tache.bientot(c); runOnUiThread(new Runnable() { @Override public void run() { if (telecharge && choix < 0) montre(-1); suivi(); } }); } }).start();
    }
    private void pose() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this, WidgetMeteo.class), null, null)) Toast.makeText(this, "Garde le doigt sur l'écran d'accueil, puis Widgets, puis Météo Montréal", Toast.LENGTH_LONG).show();
    }
    private void reglages() { unite.setText("Température : " + (Magasin.fahrenheit(this) ? "°F" : "°C")); int r = Magasin.rythme(this); allure.setText("Animation : " + (r == 0 ? "arrêtée" : r == 120 ? "fluide" : "douce, moins de batterie")); }
    private void puces() {
        puces.removeAllViews();
        for (int i = -1; i < Meteo.ESSAIS.length; i++) { final int k = i; TextView t = bouton(i < 0 ? "Maintenant" : (String) Meteo.ESSAIS[i][0], i == choix); t.setPadding(dp(14), dp(12), dp(14), dp(12)); t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { choix = k; puces(); montre(-1); } }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = dp(8); puces.addView(t, p); }
    }
    /** h : heure choisie, ou -1 pour l'heure du moment. */
    private void montre(double h) {
        long t = System.currentTimeMillis(), m = Meteo.minuit(t); Etat e;
        if (choix < 0) e = Magasin.etat(this, h < 0 ? t : m + (long) (h * Meteo.HEURE), h >= 0); else e = Meteo.essai(choix, Magasin.etat(this, t, false), h);
        double v = h >= 0 ? h : choix < 0 ? (t - m) / (double) Meteo.HEURE : ((Number) Meteo.ESSAIS[choix][5]).doubleValue(); if (h < 0) heure.setProgress((int) (v * 4)); quand.setText("Heure : " + (int) v + " h " + String.format(java.util.Locale.ROOT, "%02d", (int) (v % 1 * 60)));
        vue.scene(new Scene(187, 209, e));
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams marge(int h) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(h); return p; }
    private TextView texte(String s, int t, int c) { TextView v = new TextView(this); v.setText(s); v.setTextSize(t); v.setTextColor(c); return v; }
    private TextView bouton(String s, boolean plein) { TextView v = texte(s, 15, plein ? 0xff141a38 : Color.WHITE); v.setTypeface(Typeface.DEFAULT_BOLD); v.setGravity(Gravity.CENTER); v.setPadding(dp(16), dp(14), dp(16), dp(14)); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(12)); g.setColor(plein ? 0xffffd27a : 0xff24305e); v.setBackground(g); v.setClickable(true); v.setFocusable(true); return v; }

    /** La scène animée, dessinée une image à la fois hors du fil principal. */
    private static final class Vue extends View {
        private volatile Scene s; private volatile boolean marche; private Bitmap b, bas; private Peintre.Calque dessus; private Scene montre; private final Paint lisse = new Paint(Paint.FILTER_BITMAP_FLAG); private final Paint p = new Paint(); private final Rect r = new Rect(); private Thread fil;
        Vue(Context c) { super(c); setContentDescription("Aperçu animé du widget"); }
        void scene(Scene n) { s = n; relance(); }
        synchronized void marche(boolean m) { marche = m; relance(); }
        synchronized void relance() {
            if (!marche || s == null || fil != null && fil.isAlive()) return;
            fil = new Thread(new Runnable() { @Override public void run() {
                Scene vu = null; Vie vie = null; int[][] im = new int[12][]; Bitmap ba = null; Peintre.Calque de = null; long debut = System.currentTimeMillis();
                while (marche) {
                    long t = System.currentTimeMillis(); int y = Magasin.rythme(getContext()); final Scene q = s; if (q != vu) { vu = q; vie = q.vie(); im = new int[q.nb][]; ba = Peintre.bande(getContext(), q, 3, 0); de = Peintre.dessus(getContext(), q, 3); }
                    int e = y == 0 ? 0 : (int) ((t - debut) / y % q.nb); if (im[e] == null) im[e] = q.image(e); int[] o = im[e].clone(); if (vie != null && y > 0) vie.dessine(o, q.L2, q.hautAnime() - 4, t - debut + 5200);
                    final Bitmap n = Bitmap.createBitmap(o, q.L2, q.hautAnime(), Bitmap.Config.ARGB_8888), nb = ba; final Peintre.Calque nd = de; post(new Runnable() { @Override public void run() { b = n; bas = nb; dessus = nd; montre = q; invalidate(); } });
                    try { Thread.sleep(Math.max(10, (y == 0 ? 200 : 50) - (System.currentTimeMillis() - t))); } catch (InterruptedException x) { return; }
                }
            } }); fil.start();
        }
        @Override protected void onMeasure(int w, int h) { int l = MeasureSpec.getSize(w); setMeasuredDimension(l, l * 209 / 187); }
        @Override protected void onDraw(Canvas c) {
            if (b == null) return; float u = getWidth() / (float) montre.L2; int h = Math.round(montre.hautAnime() * u); p.setFilterBitmap(false); r.set(0, 0, getWidth(), h); c.drawBitmap(b, null, r, p);
            if (bas != null) { r.set(0, h, getWidth(), getHeight()); c.drawBitmap(bas, null, r, lisse); } r.set(Math.round(dessus.x * u), Math.round(dessus.y * u), Math.round((dessus.x + dessus.w) * u), Math.round((dessus.y + dessus.h) * u)); c.drawBitmap(dessus.image, null, r, lisse);
        }
    }
}
