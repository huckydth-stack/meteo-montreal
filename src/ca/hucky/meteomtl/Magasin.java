package ca.hucky.meteomtl;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;

/** Dernières données reçues et réglages. */
final class Magasin {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("meteo", Context.MODE_PRIVATE); }
    static JSONObject donnees(Context c) { String s = prefs(c).getString("donnees", null); if (s == null) return null; try { return new JSONObject(s); } catch (JSONException e) { return null; } }
    static boolean fahrenheit(Context c) { return prefs(c).getBoolean("fahrenheit", false); }
    /** Durée d'une image en ms ; 0 : animation coupée. */
    static int rythme(Context c) { return prefs(c).getInt("rythme", 120); }
    static boolean vieux(Context c, long age) { JSONObject d = donnees(c); long t = System.currentTimeMillis(), r = d == null ? 0 : d.optLong("recu"); return d == null || t - r > age || r > t + Meteo.MIN; }
    static synchronized boolean actualise(Context c) {
        try { JSONObject d = Meteo.telecharge(System.currentTimeMillis()); prefs(c).edit().putString("donnees", d.toString()).putBoolean("panne", false).commit(); return true; }
        catch (Exception e) { prefs(c).edit().putBoolean("panne", true).commit(); return false; }
    }
    /** Les dernières mises à jour, la plus récente en premier : « jour heure · cause · résultat ». */
    static synchronized void note(Context c, String cause, String suite) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.CANADA_FRENCH); f.setTimeZone(Meteo.ZONE);
        String[] v = prefs(c).getString("journal", "").split("\n"); StringBuilder b = new StringBuilder(f.format(new java.util.Date())).append(" · ").append(cause).append(" · ").append(suite);
        for (int i = 0; i < v.length && i < 24; i++) if (!v[i].isEmpty()) b.append('\n').append(v[i]); prefs(c).edit().putString("journal", b.toString()).commit();
    }
    static Etat etat(Context c, long t, boolean passage) {
        JSONObject d = donnees(c);
        if (d != null && t - d.optLong("recu") < 36 * Meteo.HEURE) try { return Meteo.etat(d, t, fahrenheit(c), passage); } catch (JSONException e) { /* données illisibles : on attend les prochaines */ }
        return Meteo.attente(prefs(c).getBoolean("panne", false) ? "Pas de réseau" : "Un instant", t);
    }
}
