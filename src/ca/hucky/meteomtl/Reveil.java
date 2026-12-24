package ca.hucky.meteomtl;

import android.app.AlarmManager;
import android.content.Context;

/** Le prochain rendez-vous du ciel : chaque demi-heure, et au lever et au coucher du soleil. Pas besoin de réseau.
 *  L'alarme ne réveille pas le téléphone : s'il dort, elle sonne dès qu'on le rallume, juste quand on regarde le widget. */
final class Reveil {
    static void programme(Context c) {
        AlarmManager a = c.getSystemService(AlarmManager.class); android.app.PendingIntent p = WidgetMeteo.touche(c, Toucher.REVEIL);
        if (WidgetMeteo.poses(c).length == 0) { a.cancel(p); return; }
        a.setWindow(AlarmManager.RTC, Meteo.prochain(System.currentTimeMillis()), 10 * Meteo.MIN, p);
    }
}
