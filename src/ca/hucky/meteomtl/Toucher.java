package ca.hucky.meteomtl;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

/** Ce que fait le widget quand on le touche. */
public class Toucher extends BroadcastReceiver {
    static final int JOURNEE = 1, UNITE = 2, MAJ = 3, RETOUR = 4, REVEIL = 5;
    private static volatile int tour = 0;

    @Override public void onReceive(Context c, Intent i) {
        final int quoi = i.getIntExtra("quoi", RETOUR), mien = ++tour; final Context app = c.getApplicationContext();
        if (quoi == REVEIL || i.getAction() != null) { Tache.programme(app); WidgetMeteo.aPart(this, c, 20 * Meteo.MIN, i.getAction() == null ? "réveil" : i.getAction().endsWith("BOOT_COMPLETED") ? "démarrage" : i.getAction().endsWith("REPLACED") ? "nouvelle version" : "heure changée"); return; }
        if (quoi == MAJ) { Tache.programme(app); WidgetMeteo.aPart(this, c, 0, "flèche"); return; }
        if (quoi == UNITE) Magasin.prefs(c).edit().putBoolean("fahrenheit", !Magasin.fahrenheit(c)).commit();
        if (quoi != JOURNEE || Magasin.donnees(c) == null) { WidgetMeteo.aPart(this, c, quoi == JOURNEE ? 0 : Long.MAX_VALUE, "toucher"); return; }
        // La journée entière en 6 secondes : le soleil se lève, passe et se couche, puis on revient à maintenant
        c.getSystemService(AlarmManager.class).set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 25000, WidgetMeteo.touche(c, RETOUR));
        final PendingResult fin = goAsync();
        new Thread(new Runnable() { @Override public void run() { try { WidgetMeteo.peint(app, true); SystemClock.sleep(WidgetMeteo.ETAPES_JOURNEE * WidgetMeteo.PAS_JOURNEE); if (tour == mien) WidgetMeteo.peint(app, false); } finally { fin.finish(); } } }).start();
    }
}
