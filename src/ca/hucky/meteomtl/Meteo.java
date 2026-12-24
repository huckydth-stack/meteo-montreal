package ca.hucky.meteomtl;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Télécharge la météo de Montréal, la met dans un format à nous, et en tire l'état de la scène à un moment donné. */
public final class Meteo {
    static final double LAT = 45.50, LON = -73.57;
    static final long MIN = 60000L, HEURE = 60 * MIN, JOUR = 24 * HEURE;
    static final TimeZone ZONE = TimeZone.getTimeZone("America/Toronto");
    static final String OPEN = "https://api.open-meteo.com/v1/forecast?latitude=45.50&longitude=-73.57"
        + "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,wind_gusts_10m"
        + "&hourly=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,wind_gusts_10m,snow_depth"
        + "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,sunrise,sunset"
        + "&forecast_days=7&timezone=America%2FToronto&timeformat=unixtime";
    static final String NORVEGE = "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=45.50&lon=-73.57";

    /** Heures : [ms, temp, ressenti, code, vent, rafales, neige au sol]. Jours : [ms, max, min, code, risque, lever, coucher]. */
    static JSONObject telecharge(long maintenant) throws IOException, JSONException {
        try { return deOpen(new JSONObject(lis(OPEN)), maintenant); }
        catch (IOException e) { return deNorvege(new JSONObject(lis(NORVEGE)), maintenant); }
        catch (JSONException e) { return deNorvege(new JSONObject(lis(NORVEGE)), maintenant); }
    }
    private static String lis(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(4000); c.setReadTimeout(5000); c.setRequestProperty("User-Agent", "MeteoMontrealWidget/2.0 (widget Android personnel)");
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            InputStream i = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
            while ((n = i.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 2000000) throw new IOException("trop long"); }
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }
    static JSONObject deOpen(JSONObject d, long maintenant) throws JSONException {
        JSONObject c = d.getJSONObject("current"), h = d.getJSONObject("hourly"), j = d.getJSONObject("daily"), o = new JSONObject();
        o.put("recu", maintenant);
        o.put("la", new JSONArray().put(maintenant).put(c.getDouble("temperature_2m")).put(c.opt("apparent_temperature")).put(c.getInt("weather_code")).put(c.optDouble("wind_speed_10m", 0)).put(c.optDouble("wind_gusts_10m", 0)).put(-1));
        JSONArray hs = new JSONArray(), js = new JSONArray(), t = h.getJSONArray("time");
        for (int i = 0; i < t.length(); i++) {
            if (h.getJSONArray("temperature_2m").isNull(i) || h.getJSONArray("weather_code").isNull(i)) continue;
            hs.put(new JSONArray().put(t.getLong(i) * 1000).put(h.getJSONArray("temperature_2m").getDouble(i)).put(val(h, "apparent_temperature", i)).put(h.getJSONArray("weather_code").getInt(i)).put(num(h, "wind_speed_10m", i, 0)).put(num(h, "wind_gusts_10m", i, 0)).put(num(h, "snow_depth", i, -1)));
        }
        t = j.getJSONArray("time");
        for (int i = 0; i < t.length(); i++) {
            if (j.getJSONArray("temperature_2m_max").isNull(i) || j.getJSONArray("weather_code").isNull(i)) continue;
            js.put(new JSONArray().put(t.getLong(i) * 1000).put(j.getJSONArray("temperature_2m_max").getDouble(i)).put(j.getJSONArray("temperature_2m_min").getDouble(i)).put(j.getJSONArray("weather_code").getInt(i)).put(num(j, "precipitation_probability_max", i, -1)).put(j.getJSONArray("sunrise").getLong(i) * 1000).put(j.getJSONArray("sunset").getLong(i) * 1000));
        }
        if (hs.length() == 0 || js.length() == 0) throw new JSONException("vide");
        return o.put("heures", hs).put("jours", js);
    }
    private static Object val(JSONObject o, String k, int i) { JSONArray a = o.optJSONArray(k); return a == null || a.isNull(i) ? JSONObject.NULL : a.opt(i); }
    private static double num(JSONObject o, String k, int i, double sinon) { JSONArray a = o.optJSONArray(k); return a == null ? sinon : a.optDouble(i, sinon); }

    static JSONObject deNorvege(JSONObject d, long maintenant) throws JSONException {
        JSONArray t = d.getJSONObject("properties").getJSONArray("timeseries"), hs = new JSONArray(), js = new JSONArray(); TreeMap<Long, double[]> jours = new TreeMap<Long, double[]>();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT); f.setTimeZone(TimeZone.getTimeZone("UTC"));
        for (int i = 0; i < t.length(); i++) {
            JSONObject q = t.getJSONObject(i), data = q.getJSONObject("data"), in = data.getJSONObject("instant").getJSONObject("details"), s = data.optJSONObject("next_1_hours"); if (s == null) s = data.optJSONObject("next_6_hours");
            long at; try { at = f.parse(q.getString("time")).getTime(); } catch (java.text.ParseException e) { continue; }
            double c = in.getDouble("air_temperature"), v = in.optDouble("wind_speed", 0) * 3.6; int code = s == null ? 3 : codeNorvege(s.getJSONObject("summary").getString("symbol_code"));
            hs.put(new JSONArray().put(at).put(c).put(c <= 0 && v >= 5 ? (Object) refroidissement(c, v) : JSONObject.NULL).put(code).put(v).put(0).put(-1));
            long m = minuit(at); double[] a = jours.get(m); if (a == null) jours.put(m, new double[]{c, c, code}); else { a[0] = Math.max(a[0], c); a[1] = Math.min(a[1], c); a[2] = Math.max(a[2], code); }
        }
        if (hs.length() == 0) throw new JSONException("vide");
        for (java.util.Map.Entry<Long, double[]> e : jours.entrySet()) { if (js.length() == 7) break; double[] a = e.getValue(); long[] s = soleil(e.getKey()); js.put(new JSONArray().put((long) e.getKey()).put(a[0]).put(a[1]).put((int) a[2]).put(-1).put(s[0]).put(s[1])); }
        return new JSONObject().put("recu", maintenant).put("heures", hs).put("jours", js).put("la", hs.getJSONArray(0));
    }
    private static int codeNorvege(String s) {
        boolean leger = s.contains("light"), fort = s.contains("heavy");
        return s.contains("thunder") ? 95 : s.contains("sleet") ? 67 : s.contains("snow") ? (leger ? 71 : fort ? 75 : 73) : s.contains("rain") ? (leger ? 61 : fort ? 65 : 63) : s.contains("fog") ? 45 : s.contains("clearsky") ? 0 : s.contains("fair") ? 1 : s.contains("partly") ? 2 : 3;
    }
    /** Indice de refroidissement éolien d'Environnement Canada. */
    static double refroidissement(double c, double v) { double p = Math.pow(v, .16); return 13.12 + .6215 * c - 11.37 * p + .3965 * c * p; }

    // ---------- astres ----------
    static long minuit(long t) { Calendar c = Calendar.getInstance(ZONE); c.setTimeInMillis(t); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); return c.getTimeInMillis(); }
    /** Lever et coucher du soleil calculés (à quelques minutes près) pour le jour qui commence à ce minuit. */
    static long[] soleil(long minuit) {
        long jour = Math.floorDiv(minuit + 12 * HEURE, JOUR) * JOUR; double n = (jour / (double) JOUR) % 365.2422, r = Math.PI / 180, B = 2 * Math.PI * (n - 81) / 365;
        double eq = (9.87 * Math.sin(2 * B) - 7.53 * Math.cos(B) - 1.5 * Math.sin(B)) * MIN, dec = -23.44 * Math.cos(2 * Math.PI * (n + 10) / 365) * r, lat = LAT * r;
        double demi = Math.acos((Math.sin(-.833 * r) - Math.sin(lat) * Math.sin(dec)) / (Math.cos(lat) * Math.cos(dec))) / r / 15 * HEURE, midi = jour + 12 * HEURE - LON / 15 * HEURE - eq;
        return new long[]{(long) (midi - demi), (long) (midi + demi)};
    }
    /** Le prochain moment où la scène doit être repeinte. */
    static long prochain(long t) {
        long r = t - Math.floorMod(t, 30 * MIN) + 30 * MIN; if (r - t < 2 * MIN) r += 30 * MIN;
        for (long x : soleil(minuit(t))) if (x + 4 * MIN > t + MIN) r = Math.min(r, x + 4 * MIN); return r;
    }
    /** Phase de la lune : 0 nouvelle, .25 premier quartier, .5 pleine, .75 dernier quartier (termes principaux de Meeus, chap. 48). */
    static double lune(long t) {
        double T = (t / 86400000.0 + 2440587.5 - 2451545) / 36525, r = Math.PI / 180, D = 297.8501921 + 445267.1114034 * T, M = (357.5291092 + 35999.0502909 * T) * r, L = (134.9633964 + 477198.8675055 * T) * r, d = D * r;
        double a = (D + 6.289 * Math.sin(L) - 2.1 * Math.sin(M) + 1.274 * Math.sin(2 * d - L) + .658 * Math.sin(2 * d) + .214 * Math.sin(2 * L) + .11 * Math.sin(d)) / 360; return a - Math.floor(a);
    }

    // ---------- de la donnée à la scène ----------
    static String genre(int c) { return c == 0 ? "clear" : c <= 2 ? "partly" : c == 3 ? "cloud" : c <= 48 ? "fog" : c == 56 || c == 57 || c == 66 || c == 67 ? "ice" : c <= 57 ? "drizzle" : c <= 65 ? "rain" : c <= 77 ? "snow" : c <= 82 ? "rain" : c <= 86 ? "snow" : "storm"; }
    static int force(int c) { return c == 55 || c == 57 || c == 65 || c == 67 || c == 75 || c == 82 || c == 86 || c >= 95 ? 2 : c == 53 || c == 63 || c == 73 || c == 81 ? 1 : 0; }
    static String mot(int c) {
        switch (c) {
            case 0: return "Dégagé"; case 1: return "Peu nuageux"; case 2: return "Nuages épars"; case 3: return "Couvert"; case 45: case 48: return "Brouillard";
            case 51: case 53: case 55: return "Bruine"; case 56: case 57: case 66: case 67: return "Verglas"; case 61: return "Pluie faible"; case 63: return "Pluie"; case 65: return "Pluie forte";
            case 71: case 77: case 85: return "Neige faible"; case 73: return "Neige"; case 75: case 86: return "Neige forte"; case 80: case 81: return "Averses"; case 82: return "Forte averse"; default: return "Orage";
        }
    }
    static String deg(double c, boolean f) { long v = Math.round(f ? c * 1.8 + 32 : c); return (v < 0 ? "−" + -v : "" + v) + "°"; }
    private static double[] ligne(JSONArray a) { double[] r = new double[a.length()]; for (int i = 0; i < r.length; i++) r[i] = a.optDouble(i, Double.NaN); return r; }
    private static int rang(JSONArray h, long t) { int r = 0; for (int i = 0; i < h.length(); i++) if (h.optJSONArray(i).optLong(0) <= t) r = i; else break; return r; }

    static Etat attente(String mot, long t) {
        Etat e = new Etat(); e.temp = null; e.ciel = mot; e.celsius = 10; e.ressenti = 10; e.vent = 12; astres(e, null, t); return e;
    }
    private static void astres(Etat e, JSONArray jours, long t) {
        long lever = 0, coucher = 0, m = minuit(t);
        if (jours != null) for (int i = 0; i < jours.length(); i++) { JSONArray j = jours.optJSONArray(i); if (minuit(j.optLong(0)) == m) { lever = j.optLong(5); coucher = j.optLong(6); } }
        if (lever <= 0 || coucher <= lever) { long[] s = soleil(m); lever = s[0]; coucher = s[1]; }
        e.nuit = t < lever || t >= coucher;
        double p = !e.nuit ? (t - lever) / (double) (coucher - lever) : t >= coucher ? (t - coucher) / (double) (lever + JOUR - coucher) : (t - (coucher - JOUR)) / (double) (lever - (coucher - JOUR));
        e.arc = Math.max(0, Math.min(1, p)); e.lune = lune(t); Calendar c = Calendar.getInstance(ZONE); c.setTimeInMillis(t); e.jourAnnee = c.get(Calendar.DAY_OF_YEAR); e.derive = (int) (t / (30 * MIN) % 4); e.heure = c.get(Calendar.HOUR_OF_DAY); e.graine = Scene.hash(t / (30 * MIN) % 9973);
    }
    static String heure(long t, boolean minutes) { Calendar c = Calendar.getInstance(ZONE); c.setTimeInMillis(t); return c.get(Calendar.HOUR_OF_DAY) + " h" + (minutes ? String.format(Locale.ROOT, " %02d", c.get(Calendar.MINUTE)) : ""); }

    /** L'état à l'instant t. Si « passage », c'est une étape de la journée rejouée : on écrit l'heure à la place du ressenti. */
    static Etat etat(JSONObject d, long t, boolean f, boolean passage) throws JSONException {
        JSONArray hs = d.getJSONArray("heures"), js = d.getJSONArray("jours"); int i = rang(hs, t); double[] h = ligne(hs.getJSONArray(i)), q = h; long recu = d.getLong("recu");
        if (!passage && t >= recu && t - recu < 50 * MIN) { q = ligne(d.getJSONArray("la")); }
        else if (i + 1 < hs.length()) { double[] s = ligne(hs.getJSONArray(i + 1)); double u = Math.max(0, Math.min(1, (t - h[0]) / (s[0] - h[0]))); q = h.clone(); q[1] = h[1] + (s[1] - h[1]) * u; q[2] = h[2] + (s[2] - h[2]) * u; q[4] = h[4] + (s[4] - h[4]) * u; }
        Etat e = new Etat(); astres(e, js, t); int code = (int) q[3];
        e.unite = f ? "F" : "C"; e.temp = deg(q[1], f); e.celsius = q[1]; e.ressenti = Double.isNaN(q[2]) ? q[1] : q[2]; e.vent = Double.isNaN(q[4]) ? 0 : q[4]; e.neigeSol = Double.isNaN(h[6]) ? -1 : h[6];
        double raf = Double.isNaN(q[5]) ? 0 : q[5]; habille(e, code, raf);
        String souffle = raf >= 50 && raf > e.vent + 10 ? "rafales " + Math.round(raf) : Math.round(e.vent) + " km/h";
        e.ligne = passage ? heure(t, true) : Double.isNaN(q[2]) ? "Vent " + souffle : "Ressenti " + deg(q[2], f) + " · " + souffle; e.ligneCourte = passage || Double.isNaN(q[2]) ? e.ligne : "Ressenti " + deg(q[2], f);
        java.util.List<Etat.Heure> lh = new java.util.ArrayList<Etat.Heure>(); long base = passage ? recu : t;
        for (int k = 0; k < 24; k++) { long at = base - Math.floorMod(base, HEURE) + k * HEURE; JSONArray a = hs.getJSONArray(rang(hs, at)); if (a.getLong(0) + 7 * HEURE < at) break; Etat.Heure x = new Etat.Heure(); x.heure = heure(at, false); x.val = k == 0 && !passage ? q[1] : a.getDouble(1); x.temp = deg(x.val, f); x.genre = genre(k == 0 && !passage ? code : a.getInt(3)); Etat n = new Etat(); astres(n, js, at + 30 * MIN); x.nuit = n.nuit; lh.add(x); }
        e.heures = lh.toArray(new Etat.Heure[0]);
        java.util.List<Etat.Jour> lj = new java.util.ArrayList<Etat.Jour>(); long m = minuit(base); String[] noms = {"Dim", "Lun", "Mar", "Mer", "Jeu", "Ven", "Sam"};
        for (int k = 0; k < js.length() && lj.size() < 6; k++) { JSONArray a = js.getJSONArray(k); long at = minuit(a.getLong(0)); if (at < m) continue; Etat.Jour x = new Etat.Jour(); Calendar c = Calendar.getInstance(ZONE); c.setTimeInMillis(at + 12 * HEURE); x.jour = at == m ? "Auj." : noms[c.get(Calendar.DAY_OF_WEEK) - 1]; x.max = deg(a.getDouble(1), f); x.min = deg(a.getDouble(2), f); x.genre = genre(a.getInt(3)); x.pop = a.getDouble(4) < 0 ? "" : Math.round(a.getDouble(4)) + " %"; lj.add(x); }
        e.jours = lj.toArray(new Etat.Jour[0]); return e;
    }
    /** Le temps qu'il fait, version Québec : poudrerie, tempête, verglas, grand froid, canicule. */
    static void habille(Etat e, int code, double rafales) {
        e.genre = genre(code); e.force = force(code); e.ciel = mot(code); boolean neige = e.genre.equals("snow"), sec = code <= 3; double v = Math.max(e.vent, rafales * .75);
        e.poudrerie = e.celsius <= 0 && (neige && v >= 38 || sec && e.neigeSol >= .03 && v >= 42);
        if (neige && e.force == 2 && v >= 38) e.ciel = "Tempête"; else if (e.poudrerie) e.ciel = "Poudrerie"; else if (sec && v >= 45) e.ciel = "Venteux"; else if (sec && (e.celsius <= -25 || e.ressenti <= -35)) e.ciel = "Grand froid"; else if (sec && e.ressenti >= 38) e.ciel = "Canicule";
    }

    /** Les temps à essayer dans l'app : {nom, code, °C, vent, neige au sol, heure, jour de l'année}. */
    static final Object[][] ESSAIS = {{"Neige", 73, -5, 12, .12, 14, 357}, {"Tempête", 75, -9, 55, .35, 11, 20}, {"Poudrerie", 1, -14, 60, .3, 13, 30}, {"Verglas", 67, -1, 14, 0, 12, 95}, {"Pluie", 63, 12, 24, 0, 13, 150}, {"Bruine", 53, 7, 8, 0, 10, 125}, {"Orage", 95, 23, 38, 0, 21, 200}, {"Vent", 2, 8, 58, 0, 15, 110}, {"Automne", 1, 11, 26, 0, 14, 283}, {"Brouillard", 45, 3, 3, 0, 9, 315}, {"Grand froid", 0, -29, 9, .4, 10, 25}, {"Canicule", 0, 34, 6, 0, 14, 196}, {"Nuit claire", 0, -12, 10, .2, 23, 15}};
    static Etat essai(int i, Etat reel, double heure) {
        Object[] a = ESSAIS[i]; Etat e = new Etat(); double c = ((Number) a[2]).doubleValue(); int an = 2026; Calendar k = Calendar.getInstance(ZONE); k.clear(); k.set(an, 0, 1); k.add(Calendar.DAY_OF_YEAR, ((Number) a[6]).intValue() - 1);
        double h = heure >= 0 ? heure : ((Number) a[5]).doubleValue(); astres(e, null, k.getTimeInMillis() + (long) (h * HEURE)); e.temp = deg(c, false); e.celsius = c; e.vent = ((Number) a[3]).doubleValue(); e.neigeSol = ((Number) a[4]).doubleValue(); e.ressenti = c <= 0 && e.vent >= 5 ? refroidissement(c, e.vent) : c >= 30 ? 42 : c; e.lune = .42;
        habille(e, ((Number) a[1]).intValue(), 0); e.ligneCourte = "Ressenti " + deg(e.ressenti, false); e.ligne = e.ligneCourte + " · " + Math.round(e.vent) + " km/h"; if (reel != null) { e.heures = reel.heures; e.jours = reel.jours; } return e;
    }
}
