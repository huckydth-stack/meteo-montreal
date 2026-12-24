package ca.hucky.meteomtl;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * La rue du Plateau en pixel art, une image par étape de la boucle. Java pur : se teste sans téléphone.
 * La boucle se referme : l'étape nb retombe exactement sur l'étape 0.
 *
 * Deux grilles. La ville est dessinée sur une grille de W x H cases, puis doublée par l'algorithme Scale2x qui arrondit les
 * diagonales. Le ciel, l'arbre, la lumière et la pluie sont dessinés directement sur la grille fine de 2W x 2H. Le tout passe enfin
 * dans le « filtre console » : peu de couleurs, tirées d'une gamme propre à l'heure et au temps, et un tramage ordonné qui fait le grain.
 */
public final class Scene {
    /** Un texte à écrire en vraie police par-dessus : positions en cases fines, y sur la ligne de base. al : 0 gauche, 1 centre, 2 droite. */
    public static final class Texte { public String s; public double x, y; public float t; public int c, al; public boolean gras, ombre; }

    public final int nb, L2, A2;     // étapes dans la boucle, grille fine
    static final int GRANDE = 0, LARGE = 1, HAUTE = 2, PETITE = 3, PLATE = 4;

    public final int W, H;
    final int cadre;
    private final Etat d;
    private final int[] g;         // la grille fine
    private int n;                 // étape
    private double ph;             // 0..1 dans la boucle
    private final int[] b;         // la grille de la ville (0 = vide)
    private final List<int[]> calme = new ArrayList<>(), reflets = new ArrayList<>();
    // composition
    private int base, rue, bande, yBande, etages, k, tx, ty, r, yHaut, yFin, cx, rx, hor;
    private int[] panneau;
    // lumière
    private int[] S = new int[6];
    private final double[] mul = new double[3], add = new double[3];
    private double des, monte, tombe, gris;
    private int cote;
    private boolean sombre;
    // climat
    private final boolean neige, glace, orage, mouille;
    private final int sol;         // 0 rien, 1 neige au sol, 2 épais
    private final double vent;
    private int[] enseigne, neon;

    public Scene(int largeur, int hauteur, Etat e) { this(largeur, hauteur, e, 12); }
    public Scene(int largeur, int hauteur, Etat e, int etapes) {
        nb = etapes; L2 = largeur * 2; A2 = hauteur * 2;
        W = largeur; H = hauteur; d = e.copie(); if (tw(d.ligne) > (W > 100 ? 118 : W - 10) || cadreLarge(largeur, hauteur)) d.ligne = d.ligneCourte;
        cadre = W >= 150 ? (H < 74 ? PLATE : H < 150 ? LARGE : GRANDE) : (H < 74 ? PLATE : H >= 134 ? HAUTE : PETITE);
        g = new int[L2 * A2]; enVille = new boolean[L2 * A2]; b = new int[W * H];
        neige = d.genre.equals("snow"); glace = d.genre.equals("ice"); orage = d.genre.equals("storm");
        mouille = orage || glace || d.genre.equals("rain") || d.genre.equals("drizzle");
        sol = d.neigeSol >= .15 || neige && d.force > 0 ? 2 : d.neigeSol >= .01 || neige ? 1 : 0;
        vent = Math.max(0, d.vent);
        plan();
    }

    private static boolean cadreLarge(int w, int h) { return w >= 150 && h < 150; }

    /** Taille de la grille pour un widget de tant de dp : 187 cases de large, ou 90 pour les étroits. */
    public static int[] grille(double dpL, double dpH) {
        int w = dpL >= 250 ? 187 : 90;
        return new int[]{w, (int) Math.max(48, Math.min(420, Math.round(w * dpH / dpL)))};
    }

    private void plan() {
        int gauche = 9 + largeurGros(gros(), 3) / 2;
        cx = W / 2; k = 3; etages = 2;
        switch (cadre) {
            case GRANDE: {
                boolean ample = H >= 180; rue = 23; bande = ample ? 64 : 38; base = H - bande - rue; etages = base >= 112 ? 3 : 2; k = base >= 112 ? 4 : 3; tx = W / 2; ty = base >= 112 ? 18 : 14;
                r = 8; yHaut = 11; rx = W / 2 - 15; break;
            }
            case LARGE: rue = 15; bande = H >= 122 ? 38 : 14; base = H - bande - rue; tx = gauche; ty = H >= 92 ? 17 : 13; r = 6; yHaut = 8; rx = W / 2 - 11; break;
            case HAUTE: rue = 22; bande = H >= 184 ? 71 : 38; base = H - bande - rue; tx = W / 2; ty = base >= 112 ? 22 : 16; r = 7; yHaut = 11; rx = W / 2 - 12; etages = base >= 114 ? 3 : 2; break;
            case PLATE: rue = 0; bande = 0; base = H + 20; tx = gauche; ty = 13; r = 5; yHaut = 7; rx = W / 2 - 10; break;
            default: rue = 13; bande = H >= 116 ? 22 : 13; base = H - bande - rue; tx = W / 2; ty = base >= 82 ? 16 : 11; r = 6; yHaut = 8; rx = W / 2 - 10;
        }
        yFin = cadre == PLATE ? H - 12 : base - etages * 14 + 2; yBande = H - bande; panneau = cadre == PLATE || cadre == PETITE ? null : new int[]{W - 13, 12};
        hor = Math.max(base - 14, 30);
    }

    // ---------- outils ----------
    static double hash(double v) { double s = Math.sin(v * 127.1 + 11.7) * 43758.5453; return s - Math.floor(s); }
    private static final float[] GRAIN = new float[4096]; static { for (int i = 0; i < 4096; i++) GRAIN[i] = (float) hash(i * 1.7); }
    static double cl(double v, double a, double z) { return Math.max(a, Math.min(z, v)); }
    static double cl(double v) { return cl(v, 0, 1); }
    static int mix(int p, int q, double t) {
        int o = 0;
        for (int s = 16; s >= 0; s -= 8) { double a = p >> s & 255, z = q >> s & 255; o |= (int) Math.round(cl(a + (z - a) * t, 0, 255)) << s; }
        return o;
    }
    private static final int[][] BAY = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};
    static double bay(int x, int y) { return (BAY[y & 3][x & 3] + .5) / 16; }
    private double onde(double decal) { return Math.sin(2 * Math.PI * (ph + decal)); }
    /** La teinte de l'heure et du temps qu'il fait. */
    private int T(int c) {
        double g = (c >> 16 & 255) * .3 + (c >> 8 & 255) * .59 + (c & 255) * .11; int o = 0;
        for (int i = 0, s = 16; i < 3; i++, s -= 8) { double v = c >> s & 255; o |= (int) Math.round(cl((v + (g - v) * des) * mul[i] + add[i], 0, 255)) << s; }
        return o;
    }
    private void put(int x, int y, int c) { if (x >= 0 && y >= 0 && x < W && y < H) b[y * W + x] = 0xff000000 | c; }
    private int get(int x, int y) { return x < 0 || y < 0 || x >= W || y >= H ? 0 : b[y * W + x]; }
    private void R(double x, double y, double w, double h, int c) {
        int X = (int) Math.round(x), Y = (int) Math.round(y), w1 = (int) Math.round(w), h1 = (int) Math.round(h);
        for (int j = 0; j < h1; j++) for (int i = 0; i < w1; i++) put(X + i, Y + j, c);
    }
    private void ligne(double x0, double y0, double x1, double y1, int c, int e) {
        int m = Math.max(1, (int) Math.round(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
        for (int i = 0; i <= m; i++) R(x0 + (x1 - x0) * i / m, y0 + (y1 - y0) * i / m, e, 1, c);
    }

    // ---------- lettres ----------
    private static final String CLES = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789−-–°%.,:/'’+· ";
    private static final String[] LETTRES = {"699f99", "e9e99e", "788887", "e9999e", "f8e88f", "f8e888", "78b997", "99f999", "3722227", "311196", "9aca99", "88888f", "5hrllhh", "9ddbb9", "699996", "e99e88", "6999a5", "e99ea9", "78611e", "3722222", "999996", "5hhhaa4", "5hhllla", "996699", "5hha444", "f1248f",
        "699996", "3262227", "69124f", "e1611e", "99f111", "f8e11e", "78e996", "f11244", "696996", "699716", "3007000", "3007000", "3007000", "3252000", "5pq44bj", "1000001", "1000011", "1010010", "3112244", "1110000", "1110000", "3027200", "1001000", "2000000"};
    private static int[][] accent(char c) {
        switch (c) {
            case '\u0301': return new int[][]{{2, -2}, {1, -1}};
            case '\u0300': return new int[][]{{1, -2}, {2, -1}};
            case '\u0302': return new int[][]{{1, -2}, {2, -2}, {0, -1}, {3, -1}};
            case '\u0308': return new int[][]{{0, -2}, {3, -2}};
            case '\u0327': return new int[][]{{2, 6}};
            default: return null;
        }
    }
    private static String net(String s) { return Normalizer.normalize(s.toUpperCase(Locale.ROOT), Normalizer.Form.NFD).replace('\u00a0', ' ').replace('\u202f', ' '); }
    private static String lettre(char c) { int i = CLES.indexOf(c); return i < 0 ? "2000000" : LETTRES[i]; }
    static int tw(String s) {
        int o = -1;
        for (char c : net(s).toCharArray()) if (accent(c) == null) { String g = lettre(c); o += (g.length() == 7 ? g.charAt(0) - '0' : 4) + 1; }
        return Math.max(0, o);
    }
    /** al : 0 gauche, 1 centre, 2 droite ; bord et ombre : -1 si aucun. */
    private void txt(String s, double x, int y, int c, int al, int bord, int ombre, int max) {
        if (s == null || s.isEmpty()) return;
        if (max > 0) while (s.length() > 1 && tw(s) > max) s = s.substring(0, s.length() - 1).trim();
        int w = tw(s), X = (int) Math.round(al == 1 ? x - w / 2.0 : al == 2 ? x - w : x), p = X, avant = X;
        calme.add(new int[]{X - 2, y - 3, w + 4, 11});
        List<int[]> on = new ArrayList<>();
        for (char ch : net(s).toCharArray()) {
            int[][] m = accent(ch);
            if (m != null) { for (int[] q : m) on.add(new int[]{avant + q[0], y + q[1]}); continue; }
            String g = lettre(ch); int L = 4, o = 0;
            if (g.length() == 7) { L = g.charAt(0) - '0'; o = 1; }
            for (int j = 0; j < 6; j++) { int v = Integer.parseInt(g.substring(j + o, j + o + 1), 32); for (int i = 0; i < L; i++) if ((v >> (L - 1 - i) & 1) == 1) on.add(new int[]{p + i, y + j}); }
            avant = p; p += L + 1;
        }
        if (bord >= 0) for (int[] q : on) R(q[0] - 1, q[1] - 1, 3, 3, bord);
        if (ombre >= 0) for (int[] q : on) put(q[0], q[1] + 1, ombre);
        for (int[] q : on) put(q[0], q[1], c);
    }
    private static final String GCLES = "0123456789−°";
    private static final String[] GROS = {"3f3f333333333f3f", "0e0e060606060f0f", "3f3f033f3f303f3f", "3f3f031f1f033f3f", "3333333f3f030303", "3f3f303f3f033f3f", "3f3f303f3f333f3f", "3f3f0306060c0c0c", "3f3f333f3f333f3f", "3f3f333f3f033f3f", "0000000f0f000000", "0705070000000000"};
    private static int bw(char c) { return c == '1' || c == '−' ? 4 : c == '°' ? 3 : 6; }
    private String gros() { return d.temp == null || d.temp.isEmpty() ? "−" : d.temp.replace('-', '−').replace('–', '−'); }
    private static int largeurGros(String s, int k) { int o = -2; for (char c : s.toCharArray()) if (GCLES.indexOf(c) >= 0) o += bw(c) * k + 2; return o; }
    private void chiffres() {
        String s = gros(); int w = largeurGros(s, k), x0 = (int) Math.round(tx - w / 2.0), x = x0, dx = x0 + w, h = 8 * k;
        boolean[] on = new boolean[W * H]; List<int[]> pts = new ArrayList<>();
        for (char ch : s.toCharArray()) {
            int gi = GCLES.indexOf(ch); if (gi < 0) continue;
            String g = GROS[gi]; int m = bw(ch); int[] l = new int[8];
            for (int j = 0; j < 8; j++) l[j] = Integer.parseInt(g.substring(j * 2, j * 2 + 2), 16);
            if (ch == '°') dx = x;
            for (int j = 0; j < 8; j++) for (int i = 0; i < m; i++) for (int v = 0; v < k; v++) for (int u = 0; u < k; u++) {
                int sx = u < k / 2.0 ? -1 : 1, sy = v < k / 2.0 ? -1 : 1, p = sx < 0 ? u : k - 1 - u, q = sy < 0 ? v : k - 1 - v, cut = k - 3 + (ch == '°' ? 0 : 1);
                boolean ok = a(l, m, i, j), cote = a(l, m, i + sx, j), haut = a(l, m, i, j + sy);
                if (ok) { if (p + q < cut && !cote && !haut) ok = false; } else if (p + q < 1 && cote && haut && ch != '°') ok = true;
                int X = x + i * k + u, Y = ty + j * k + v;
                if (ok && X >= 0 && Y >= 0 && X < W && Y < H) { on[Y * W + X] = true; pts.add(new int[]{X, Y}); }
            }
            x += m * k + 2;
        }
        double c = d.celsius;
        int[] pal = d.temp == null ? new int[]{0xfffaea, 0xf6eeda, 0xe2d8c2} : c <= 0 ? new int[]{0xfffdf4, 0xf2f6f2, 0xc6dcea} : c < 18 ? new int[]{0xfffaea, 0xfff1d0, 0xf6d9a0} : new int[]{0xfff6dc, 0xffe3a8, 0xf8b878};
        int encre = 0x141a38;
        
        for (int[] q : pts) {
            int i = q[0], j = q[1]; boolean haut = !est(on, i, j - 1), bas = !est(on, i, j + 1);
            double v = cl((j - ty) / (double) h) * 2;
            put(i, j, bas ? mix(pal[2], encre, .16) : haut ? 0xffffff : v < 1 ? mix(pal[0], pal[1], v) : mix(pal[1], pal[2], v - 1));
        }
        for (int[] q : pts) {
            int i = q[0], j = q[1];
            boolean dessus = !est(on, i, j - 1) && !est(on, i, j - k - 1) && !est(on, i, j - k) && est(on, i - 1, j) && est(on, i + 1, j);
            if (neige && dessus) { put(i, j - 1, 0xffffff); if (hash(i * 3.1 + j) > .35) put(i, j - 2, 0xffffff); if (hash(i + j * 2) > .5) put(i, j, 0xffffff); }
            boolean dessous = !est(on, i, j + 1) && !est(on, i, j + 2) && !est(on, i, j + k);
            if (glace && dessous && hash(i * 5.7 + j) > .66) { int L = 1 + (int) (hash(i * 2.9 + j) * 4); for (int e = 1; e <= L; e++) put(i, j + e, e == L ? 0xffffff : 0xbfe9ff); }
        }
        if (d.temp != null) txt(d.unite, dx + Math.round(1.5 * k), ty + h - 8, 0xfffaea, 1, -1, -1, 0);
    }
    private static boolean a(int[] l, int m, int i, int j) { return i >= 0 && j >= 0 && i < m && j < 8 && (l[j] >> (m - 1 - i) & 1) == 1; }
    private boolean est(boolean[] on, int x, int y) { return x >= 0 && y >= 0 && x < W && y < H && on[y * W + x]; }

    // ---------- lumière et ciel ----------
    private static double grisDe(String g) { switch (g) { case "clear": return 0; case "partly": return .08; case "cloud": case "snow": return .62; case "fog": return .8; case "drizzle": return .66; case "rain": return .78; case "ice": return .74; default: return .92; } }
    // gammes de six tons, du plus sombre au plus clair
    private static final int[] G_JOUR = {0x0f3346, 0x17587e, 0x2583b2, 0x6fbdd0, 0xc4e2d4, 0xfbf3da}, G_AUBE = {0x2b3054, 0x6d3f62, 0xc45765, 0xee8d70, 0xfbc395, 0xffeccb}, G_SOIR = {0x2f1c2c, 0x7a2b33, 0xbd4231, 0xee8a3e, 0xfbc878, 0xffefbf},
        G_NUIT = {0x0b1028, 0x141d44, 0x25346c, 0x4c62a0, 0xa9b8dc, 0xfff1cc}, G_PLUIE = {0x10222c, 0x1f3f4e, 0x3a6472, 0x779c9c, 0xb9cbb8, 0xf1ebd3}, G_NEIGE = {0x1f2e48, 0x3f5b7c, 0x6e8dae, 0xa5bed2, 0xd9e4e6, 0xfdfaf0}, G_ORAGE = {0x0d1426, 0x1e2a44, 0x3b4a68, 0x6b7a92, 0xb0b7b8, 0xfff0c4}, G_BRUME = {0x26353c, 0x4b6063, 0x7c9291, 0xabbab0, 0xd5d9c6, 0xf6f1de}, G_GLACE = {0x122a3a, 0x265063, 0x4a7d92, 0x8bb7c2, 0xc9e2e2, 0xf8f6ea}, G_NUITGRISE = {0x0c1222, 0x18223a, 0x2c3a58, 0x54658a, 0x9fadc8, 0xfbeecb};
    private final int[] gamme = new int[6];
    private void lumiere(boolean eclair) {
        double a = cl(d.arc), up = cl(1 - a / .2), dn = cl((a - .78) / .2), g = grisDe(d.genre), cr = Math.max(cl(1 - a / .1), cl((a - .9) / .1)) * .45;
        int[] gr = d.nuit ? G_NUITGRISE : orage ? G_ORAGE : neige ? G_NEIGE : glace ? G_GLACE : d.genre.equals("fog") ? G_BRUME : G_PLUIE;
        double[] m = d.nuit ? new double[]{.44, .50, .68} : new double[]{1 + .03 * dn, 1 - .10 * up - .14 * dn, 1 - .05 * up - .26 * dn};
        double[] ad = d.nuit ? new double[]{6, 10, 22} : new double[3]; double dim = d.nuit ? 1 - g * .1 : 1 - g * (orage ? .38 : .10);
        for (int i = 0; i < 6; i++) { gamme[i] = mix(d.nuit ? mix(G_NUIT[i], G_AUBE[i], cr) : mix(mix(G_JOUR[i], G_AUBE[i], up), G_SOIR[i], dn), gr[i], Math.min(1, g * 1.35)); if (i == 0) teinteBande = mix(mix(gamme[0], 0x0c1226, .35), gamme[1], .06); if (eclair) gamme[i] = mix(gamme[i], 0xdfe3f2, .30); }
        // le ciel : du ton moyen en haut au ton clair sur l'horizon ; la nuit et l'orage restent plus bas dans la gamme
        double bas = d.nuit ? .9 : orage ? 1.0 : g > .5 ? 1.7 : 1.75, haut = d.nuit ? 2.9 : orage ? 2.7 : g > .5 ? 3.7 : 4.1; if (dn > 0 || up > 0) { double q = Math.max(up, dn); bas = bas + (2.0 - bas) * q; haut = haut + (4.0 - haut) * q; } if (neige && !d.nuit) { bas = 2.1; haut = 4.1; }
        for (int i = 0; i < 6; i++) S[i] = ton(bas + (haut - bas) * i / 5.0);
        for (int i = 0; i < 3; i++) { mul[i] = m[i] * dim * (eclair ? 1.2 : 1); add[i] = ad[i] + (eclair ? 14 : 0); }
        des = .02 + g * .24; monte = up; tombe = dn; gris = g; cote = a < .5 ? -1 : 1; sombre = d.nuit || orage || up > .8 || dn > .8; VILLE = d.nuit ? .30 : .12 + g * .26 + Math.max(up, dn) * .10; prepareFiltre();
    }
    /** Un ton de la gamme, 0 à 5, avec tous les intermédiaires. */
    private int ton(double v) { v = cl(v, 0, 5); int i = Math.min(4, (int) v); return mix(gamme[i], gamme[i + 1], v - i); }
    private int cielA(double y) { double u = cl(y / hor) * 5; int i = Math.min(4, (int) u); return mix(S[i], S[i + 1], u - i); }
    private double[] arcA(double a) { return new double[]{cx - Math.cos(Math.PI * a) * rx, yFin - Math.pow(Math.max(0, Math.sin(Math.PI * cl(a))), .6) * (yFin - yHaut)}; }

    // ---------- le filtre console ----------
    private int[] palette = {}; private final int[] cache = new int[65536]; private final boolean[] enVille; private boolean peintVille; private int cleFiltre = 0;
    private static double lum(int c) { return (c >> 16 & 255) * .3 + (c >> 8 & 255) * .59 + (c & 255) * .11; }
    /** Tire une couleur vers la gamme du moment, à luminosité égale. */
    private int accorde(int c, double q) { double l = lum(c); int i = 0; while (i < 4 && l > lum(gamme[i + 1])) i++; double a = lum(gamme[i]), z = lum(gamme[i + 1]); return mix(c, mix(gamme[i], gamme[i + 1], cl((l - a) / Math.max(1, z - a))), q); }
    private double VILLE = .3;
    private void prepareFiltre() {
        int cle = Arrays.hashCode(gamme) * 31 + (int) (mul[0] * 1000); if (cle == cleFiltre) return; cleFiltre = cle; Arrays.fill(cache, 0);
        int[] accents = {0xa8473a, 0x7c3430, 0xc9785c, 0xb98a5e, 0x16382f, 0x3f7a6c, 0xc9382f, 0xf6ead2, saison() == 2 ? 0xe07a30 : 0x4c9c46, saison() == 2 ? 0xa8322a : 0x2f6a3c, 0x59606e, 0x7a8290, 0x2a2f42}, vives = {0xffd772, 0xffeebb};
        palette = new int[6 + 5 + accents.length + (sombre ? 2 : 0)]; for (int i = 0; i < 6; i++) palette[i] = gamme[i]; for (int i = 0; i < 5; i++) palette[6 + i] = mix(gamme[i], gamme[i + 1], .5);
        for (int i = 0; i < accents.length; i++) palette[11 + i] = accorde(T(accents[i]), i == 8 || i == 9 ? VILLE * .5 : VILLE); if (sombre) for (int i = 0; i < 2; i++) palette[11 + accents.length + i] = vives[i];
    }
    /** Pour une couleur : les deux tons de la palette et la dose qui la rendent le mieux, sans marier des tons trop éloignés. */
    private int recette(int c, boolean ville) {
        int cle = c >> 9 & 0x7c00 | c >> 6 & 0x3e0 | c >> 3 & 31 | (ville ? 0x8000 : 0), v = cache[cle]; if (v != 0) return v;
        double R = (cle >> 10 & 31) * 8.23, V = (cle >> 5 & 31) * 8.23, B = (cle & 31) * 8.23, best = 1e18; int m = ville ? palette.length : 11;
        for (int i = 0; i < m; i++) for (int j = i; j < m; j++) {
            int p = palette[i], q = palette[j]; double a = p >> 16 & 255, e = p >> 8 & 255, f = p & 255, dr = (q >> 16 & 255) - a, dv = (q >> 8 & 255) - e, db = (q & 255) - f, l = dr * dr * .3 + dv * dv * .59 + db * db * .11;
            int t = l < 1 ? 0 : (int) Math.round(16 * cl(((R - a) * dr * .3 + (V - e) * dv * .59 + (B - f) * db * .11) / l)); double u = t / 16.0, x = a + dr * u - R, y = e + dv * u - V, z = f + db * u - B, er = x * x * .3 + y * y * .59 + z * z * .11 + l * .13 * u * (1 - u) * 4 * .34;
            if (er < best) { best = er; if (lum(p) > lum(q)) v = 1 << 24 | j << 16 | i << 8 | 16 - t; else v = 1 << 24 | i << 16 | j << 8 | t; }
        }
        return cache[cle] = v;
    }
    private void filtre(int bas) {
        for (int y = 0; y < bas; y++) for (int x = 0; x < L2; x++) { int i = y * L2 + x, v = recette(g[i] & 0xffffff, enVille[i]); g[i] = 0xff000000 | palette[(v & 255) > BAY[y & 3][x & 3] ? v >> 8 & 255 : v >> 16 & 255]; }
    }

    // ---------- grille fine ----------
    private void pf(int x, int y, int c) { if (x >= 0 && y >= 0 && x < L2 && y < A2) { g[y * L2 + x] = 0xff000000 | c; if (peintVille) enVille[y * L2 + x] = true; } }
    private void voile(int x, int y, int c, double q) { if (x >= 0 && y >= 0 && x < L2 && y < A2) { if (dansCache) { int k = y * L2 + x; coulNuage[k] = c; opNuage[k] = (float) Math.max(opNuage[k], q); return; } int i = y * L2 + x; g[i] = 0xff000000 | mix(g[i] & 0xffffff, c, q); } }
    private void trait(double x0, double y0, double x1, double y1, int c, int e) { int m = Math.max(1, (int) Math.round(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)))); for (int i = 0; i <= m; i++) { int X = (int) Math.round(x0 + (x1 - x0) * i / m), Y = (int) Math.round(y0 + (y1 - y0) * i / m); for (int k = 0; k < e; k++) pf(X + k, Y, c); } }
    /** Scale2x : double la grille de la ville en arrondissant les coins. 0 reste transparent. */
    private static int[] double2(int[] b, int W, int H) {
        int[] o = new int[W * H * 4];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int p = b[y * W + x], h = y > 0 ? b[(y - 1) * W + x] : p, v = y < H - 1 ? b[(y + 1) * W + x] : p, l = x > 0 ? b[y * W + x - 1] : p, r = x < W - 1 ? b[y * W + x + 1] : p, i = y * 2 * W * 2 + x * 2; boolean ok = h != v && l != r;
            o[i] = ok && l == h ? l : p; o[i + 1] = ok && h == r ? r : p; o[i + 2 * W] = ok && l == v ? l : p; o[i + 2 * W + 1] = ok && v == r ? r : p;
        }
        return o;
    }
    private static double vn(double x, double y) { double i = Math.floor(x), j = Math.floor(y), u = x - i, v = y - j; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); return (hash(i + j * 57.3) * (1 - u) + hash(i + 1 + j * 57.3) * u) * (1 - v) + (hash(i + (j + 1) * 57.3) * (1 - u) + hash(i + 1 + (j + 1) * 57.3) * u) * v; }
    private static double nuee(double x, double y) { return vn(x, y) * .53 + vn(x * 2.1 + 7, y * 2.1 + 3) * .27 + vn(x * 4.3 + 1, y * 4.3 + 9) * .13 + vn(x * 8.7, y * 8.7) * .07; }

    // ---------- ciel ----------
    private int[] cielFixe, horizon; private boolean horizonEclair; private boolean cielEclair;
    private void fond(boolean eclair) {
        if (cielFixe == null || cielEclair != eclair) {
            cielFixe = new int[L2 * A2]; cielEclair = eclair; boolean couvert = gris > .5;
            for (int y = 0; y < A2; y++) { double u = cl(y / (2.0 * hor)); int c = cielA(y / 2.0); for (int x = 0; x < L2; x++) { int v = c; if (couvert) { double q = nuee(x * .013 + d.derive * .7, y * .034) - .5; q = Math.signum(q) * Math.pow(Math.abs(q) * 2, .8); v = ton(tonDe(c) + q * (d.genre.equals("fog") ? .5 : orage ? 1.5 : 1.35) * (1 - u * .35)); } cielFixe[y * L2 + x] = 0xff000000 | v; } }
        }
        System.arraycopy(cielFixe, 0, g, 0, g.length);
    }
    private double tonDe(int c) { double l = lum(c); int i = 0; while (i < 4 && l > lum(gamme[i + 1])) i++; double a = lum(gamme[i]), z = lum(gamme[i + 1]); return i + cl((l - a) / Math.max(1, z - a)); }
    private static final double[][] CRAT = {{-.35, -.35, .27}, {.3, -.05, .2}, {-.1, .42, .24}, {.42, .5, .13}, {.12, -.6, .14}, {-.62, .15, .13}};
    private void astre() {
        double[] f = arcA(cl(d.arc)); double x0 = f[0] * 2, y0 = f[1] * 2, r = this.r * 2 + 1; boolean terne = gris > .5; int halo = d.nuit ? ton(3.4) : ton(5), R2 = (int) (r * (terne ? 3.2 : d.nuit ? 4.6 : 6.5));
        for (int y = -R2; y <= R2; y++) for (int x = -R2; x <= R2; x++) {      // la lueur respire doucement
            double q = Math.hypot(x, y); if (q > R2 || q < r - 1) continue; double u = 1 - (q - r) / (R2 - r); voile((int) x0 + x, (int) y0 + y, halo, cl(Math.pow(u, 2.1) * (terne ? .30 : d.nuit ? .5 : .72) * (1 + .1 * onde(0)) + (q < r + 3 ? .12 : 0)));
        }
        int clair = tombe > .3 ? 0xffe9a0 : monte > .3 ? 0xffeecb : 0xfff6dc; double tour = (d.lune % 1 + 1) % 1, term = Math.cos(tour * 2 * Math.PI);
        for (int y = (int) -r - 1; y <= r + 1; y++) for (int x = (int) -r - 1; x <= r + 1; x++) {
            double q = Math.hypot(x, y); if (q > r) continue; int X = (int) x0 + x, Y = (int) y0 + y;
            if (!d.nuit) { voile(X, Y, mix(clair, ton(4), cl((x * .4 + y * .9) / r - .35) * .7), terne ? .62 : 1); continue; }
            double lim = Math.sqrt(Math.max(0, r * r - y * y)) * term; boolean lit = tour < .5 ? x > lim - .01 : x < -lim + .01; double creux = 0;
            for (double[] p : CRAT) { double e = Math.hypot(x / r - p[0], y / r - p[1]); if (e < p[2]) creux = Math.max(creux, .75); else if (e < p[2] + .09) creux = Math.max(creux, .25); }
            int c = mix(0xfff6dc, ton(3.3), cl(creux + cl((x * .4 + y * .9) / r - .3) * .5)); voile(X, Y, lit ? c : mix(ton(1.6), ton(2.4), creux * .6), terne ? .6 : lit ? 1 : .55);
        }
    }
    private void etoiles() {
        for (int i = 0; i < L2 * hor / 95; i++) {
            int x = (int) (hash(i + 3) * L2), y = (int) (Math.pow(hash(i * 1.7 + 9), 1.25) * hor * 1.8); double q = hash(i * 5.3), s = onde(hash(i * 2.3)); if (q < .7 && hash(i * 9.1) > .8 && s < -.4) continue;
            etoile(x, y, q > .55 ? .55 + .35 * s : .38); if (q > .93) { double k = .25 + .3 * s; etoile(x - 1, y, k); etoile(x + 1, y, k); etoile(x, y - 1, k); etoile(x, y + 1, k); }
        }
    }
    private final List<double[]> pointsClairs = new ArrayList<>();
    private void etoile(int x, int y, double q) { pointsClairs.add(new double[]{x, y, q}); }
    /** Un cumulus à fond plat, éclairé d'en haut. */
    private void nuage(double x, double y, double w, double graine, int c1, int c2, double op) {
        int m = 9; double[][] cs = new double[m][]; for (int i = 0; i < m; i++) { double u = (i + .5) / m, q = w * (.07 + .115 * Math.sin(Math.PI * u) + .06 * hash(graine + i * 1.7)); cs[i] = new double[]{x + u * w, y - q * (.5 + .5 * hash(graine * 3 + i)), q}; }
        int haut = (int) (y - w * .36);
        for (int j = haut; j <= y; j++) for (int i = (int) (x - w * .05); i <= x + w * 1.05; i++) {
            double v = 9, bord = vn(i * .16 + graine, j * .16) * .3 - .15; for (double[] c : cs) { double q = Math.hypot(i - c[0], (j - c[1]) * 1.12) / c[2] + bord; if (q <= 1) v = Math.min(v, .5 + .5 * ((j - c[1]) / c[2] - (i - c[0]) / c[2] * .3 * cote)); }
            if (v > 8) continue; double p = cl(v * .6 + (j - haut) / (y - haut) * .55 - .12 + (vn(i * .09, j * .13 + graine) - .5) * .5); voile(i, j, mix(c1, c2, p), op * (j > y - 2 ? .6 : 1));
        }
    }
    private float[] opNuage; private int[] coulNuage; private boolean dansCache;
    private int decalage() { return (int) Math.round(onde(.3) * (vent > 40 ? 5 : vent > 18 ? 3 : 1.6)); }
    private void nuages(boolean eclair) {
        if (coulNuage == null || nuageEclair != eclair) { nuageEclair = eclair; coulNuage = new int[L2 * A2]; opNuage = new float[L2 * A2]; dansCache = true; peinsNuages(); dansCache = false; }
        int k = decalage(); for (int y = 0; y < Math.min(A2, 2 * hor + 12); y++) for (int x = 0; x < L2; x++) { int X = x - k; if (X < 0 || X >= L2) X = Math.max(0, Math.min(L2 - 1, X)); int i = y * L2 + X; if (opNuage[i] > 0) voile(x, y, coulNuage[i], opNuage[i]); }
    }
    private boolean nuageEclair;
    private void peinsNuages() {
        String t = d.genre; if (t.equals("clear") || t.equals("fog")) return; double h = 2.0 * hor; boolean grand = W > 100;
        int c1 = d.nuit ? ton(3.2) : ton(orage ? 2.6 : 4.9), c2 = d.nuit ? ton(1.7) : ton(orage ? .9 : gris > .5 ? 2.6 : 3.2); double op = gris > .5 ? .55 : 1;
        double[][] l = grand ? new double[][]{{-.10, .40, .24}, {.72, .36, .30}, {.30, .15, .15}, {.50, .62, .13}} : new double[][]{{-.14, .36, .40}, {.62, .30, .44}};
        for (int i = 0; i < l.length; i++) nuage(l[i][0] * L2 + d.derive * 5, l[i][1] * h + 8, l[i][2] * L2, i * 13.7 + 2, c1, c2, op);
    }

    // ---------- la ville ----------
    /** Ce qui se pose sur un rebord : la neige, ou la glace et ses glaçons. */
    private void pose(double X, double Y, double L, int ep) {
        int x = (int) Math.round(X), y = (int) Math.round(Y), w = (int) Math.round(L);
        if (sol > 0) for (int i = 0; i < w; i++) {
            put(x + i, y - 1, T(0xffffff));
            if (sol > 1) { if (ep > 1 && i > 0 && i < w - 1) { put(x + i, y - 2, T(0xffffff)); if (ep > 2 && hash((x + i) >> 1) > .3) put(x + i, y - 3, T(0xffffff)); } if (hash(x + i * 1.3 + y) > .62) put(x + i, y, T(0xdbe6f6)); }
        }
        if (glace) for (int i = 0; i < w; i++) {
            if (sol == 0) put(x + i, y - 1, T(0xc4ecff));
            if (hash(x * 1.7 + i * 3.3 + y) > .7) { int m = 2 + (int) (hash(i * 7.1 + x) * (ep > 1 ? 5 : 2)); for (int e = 1; e <= m; e++) put(x + i, y + e, e == m ? T(0xffffff) : T(0xa9defa)); }
            if (hash(x + i * 5.9 + y * 2.1) > .955) reflets.add(new int[]{(x + i) * 2, y * 2});
        }
    }
    private double bruit(double v) { double i = Math.floor(v), f = v - i; f = f * f * (3 - 2 * f); return hash(i * 1.37 + 3) * (1 - f) + hash(i * 1.37 + 4.37) * f; }
    private void colline(double x0, double y, double larg, double h) {
        int loin = cielA(hor * .86), sa = saison(); double base1 = d.nuit ? .9 : orage ? 1 : 1.9; int om = mix(accorde(T(sol > 0 ? 0x5e6d84 : sa == 2 ? 0x8a4a34 : sa == 1 ? 0x2f5544 : 0x57564c), .5), loin, .28), li = mix(sol > 0 ? ton(d.nuit ? 3.2 : 4.7) : accorde(T(sa == 2 ? 0xd98a3c : sa == 1 ? 0x6f9a68 : 0x86826c), .45), loin, .22);
        for (int x = 0; x < L2; x++) {
            double u = (x - x0) / larg, dent = Math.abs((x * .37 + vn(x * .2, 4) * 3) % 2 - 1) * (1.5 + vn(x * .31, 8) * 3.5), t = y - h * (Math.exp(-u * u * 1.6) + .32 * Math.exp(-Math.pow((u - .8) * 1.8, 2))) - bruit(x * .17) * 4 - dent;
            for (int j = (int) t; j < y + 34; j++) { double q = nuee(x * .05, j * .11) - .5 + (u * cote) * .28, v = cl(.42 + q * 1.5 + (j - t < 3 ? .3 : 0) - (j - t) / (h * 2.4) * .25); int c = mix(om, li, v); pf(x, j, mix(c, loin, cl((j - t) / (h * 1.8)) * .45)); }
        }
        int h1 = (int) (y - h - 6), c = sombre ? 0xfff1cc : mix(ton(1), loin, .3); for (int j = 0; j < 14; j++) pf((int) x0, h1 - 12 + j, c); for (int i = -3; i <= 3; i++) pf((int) x0 + i, h1 - 8, c);
    }
    private static final int[][] TOURS = {{9, 28, 0}, {8, 38, 1}, {11, 33, 3}, {9, 44, 2}, {12, 30, 0}, {8, 36, 1}, {10, 26, 3}};
    private void tours(int x, int y, int m, double ech) {
        int[] tons = {0x6f83a3, 0x8b94a8, 0x5a7296, 0x9a8f92};
        for (int q = 0; q < m; q++) {
            int w = TOURS[q][0] - (ech < 1 ? 1 : 0), h = (int) (TOURS[q][1] * ech), haut = TOURS[q][2], loin = S[4], bs = T(tons[q % 4]), t = y - h;
            int c = mix(bs, loin, .36), cl = mix(mix(bs, 0xffffff, .28), loin, .3), fo = mix(mix(bs, 0x101838, .3), loin, .28);
            R(x, t, w, h + 12, c); R(cote < 0 ? x : x + w - 1, t, 1, h + 12, cl); R(cote < 0 ? x + w - 2 : x, t, 2, h + 12, fo);
            if (haut == 1) { R(x + 2, t - 2, w - 4, 2, c); R(x + (w >> 1), t - 7, 1, 5, fo); if (sombre && n < nb / 2) put(x + (w >> 1), t - 8, 0xff5a4a); }
            if (haut == 2) for (int i = 0; i < w / 2; i++) R(x + i, t - i, w - 2 * i, 1, i % 2 == 1 ? c : cl);
            if (haut == 3) R(x + 1, t - 1, w - 2, 1, cl);
            for (int j = t + 2; j < y + 8; j += 2) for (int i = x + 1; i < x + w - 1; i += 2) {
                double e = hash(i * 3.3 + j * 5.1 + (hash(i + j) > .9 ? n * 2 / nb : 0)); if (sombre ? e > .52 : e > .6) put(i, j, sombre ? (e > .8 ? 0xffe6a0 : 0xc9a866) : cl);
            }
            x += w + q % 2;
        }
    }
    private void fenetre(int x, int y, int w, int h, double g) {
        R(x - 1, y - 2, w + 2, 1, T(0xd9cdb8)); R(x - 1, y - 1, w + 2, h + 1, T(0xefe6d4)); R(x - 1, y + h, w + 2, 1, T(0xcfc2ac));
        boolean on = sombre && hash(g * 7.7 + d.derive * (hash(g) > .7 ? 3 : 0)) > .36, froid = d.celsius <= -18;
        int a = on ? 0xffd772 : T(mix(0x33486b, S[3], .25)), z = on ? 0xfff2b8 : T(mix(0x7fa4c8, S[4], .4)), m = on ? 0xc98a3c : T(0xe6dcc8);
        R(x, y, w, h, a);
        if (on) { R(x, y, w, 2, z); R(x, y + 2, 1, h - 2, 0xe8935a); R(x + w - 1, y + 2, 1, h - 2, 0xe8935a); } else for (int i = 0; i < 3; i++) put(x + i, y + 3 - i, z);
        if (on) lueurs.add(new double[]{x * 2 + w, y * 2 + h, 13, .34}); R(x + (w >> 1), y, 1, h, m); R(x, y + (h >> 1), w, 1, m);
        if (froid) for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) if (Math.min(i, w - 1 - i) + (h - 1 - j) < 3 && hash(i * 3.1 + j * 7 + g) > .3) put(x + i, y + j, T(0xe9f6ff));   // givre
        pose(x - 1, y + h, w + 2, 1);
    }
    private void porte(int x, int y, int h, int c, double g) {
        R(x - 1, y - h - 1, 7, h + 1, T(0xe8dcc4)); R(x, y - h, 5, h, T(c)); R(x + 1, y - h + 3, 3, 3, sombre && hash(g) > .3 ? 0xffdc86 : T(0x8fb0cc)); R(x, y - h, 5, 2, sombre ? 0xffdc86 : T(0xa9c4d8)); put(x + 4, y - 4, T(0xf0c454));
    }
    private void mur(int x, int t, int w, int h, int c, double g) {
        int a = T(c), lo = T(mix(c, 0x2a1024, .28)), hi = T(mix(c, 0xffd9b0, .24)); R(x, t, w, h, a);
        for (int j = 1; j < h; j += 2) for (int i = (j >> 1) % 2 * 3; i < w; i += 6) { double q = hash(i * 1.3 + j * 9.1 + g); if (q > .3) R(x + i, t + j, Math.min(w - i, q > .75 ? 3 : 2), 1, q > .66 ? hi : lo); }
        if (gris < .5 && !d.nuit) { R(cote < 0 ? x : x + w - 1, t, 1, h, hi); R(cote < 0 ? x + w - 2 : x, t, 2, h, lo); } else R(x + w - 1, t, 1, h, lo);
    }
    private void rampe(int x, int y, int w) { int c = T(0x1d2230), c2 = T(0x4b5468); for (int i = 0; i < w; i += 2) R(x + i, y - 4, 1, 4, i % 4 != 0 ? c2 : c); R(x, y - 5, w, 1, c); R(x - 1, y, w + 2, 1, T(0x8a8f98)); R(x, y + 1, w, 1, c); pose(x, y - 5, w, 1); }
    private final List<double[]> cheminees = new ArrayList<>(), lueurs = new ArrayList<>();
    private void fumee(double x, double y) {
        double pli = .35 + Math.min(vent, 70) / 14; int m = d.celsius <= -15 ? 12 : d.celsius < 12 ? 9 : 0, c = d.nuit ? ton(3) : ton(5);
        for (int i = m - 1; i >= 0; i--) { double u = i + ph, q = 2.2 + u * .75, px = x + (u * pli + Math.sin(u * .9) * .8) * 2, py = y - u * 3.6 / (1 + vent / 45), op = (d.nuit ? .3 : .5) * (1 - u / m) * Math.min(1, u + .3); for (int a = -(int) q; a <= q; a++) for (int z = -(int) q; z <= q; z++) { double e = Math.hypot(a, z) / q; if (e < 1) voile((int) Math.round(px + a), (int) Math.round(py + z), c, op * (1 - e * e)); } }
    }
    /** Le fleurdelisé : il pend par temps calme et claque au vent. */
    private void drapeau(int x, int y, int h) {
        int mat = T(0xb9c0cc); R(x, y - h, 1, h, mat); put(x, y - h - 1, T(0xf0c454));
        int bl = T(0x1f55b5), bf = T(0x173f88), wh = T(0xffffff); boolean pend = vent < 9;
        int L = pend ? 4 : 13, A = 9; double amp = vent > 45 ? 1.25 : vent > 22 ? .95 : .6;
        for (int i = 0; i < L; i++) for (int j = 0; j < A; j++) {
            int dy = pend ? (i > 1 ? 1 : 0) : (int) Math.round(Math.sin(2 * Math.PI * (i / 11.0 - ph * (vent > 35 ? 2 : 1))) * amp * i / L + (vent < 22 ? i * .3 : 0));
            boolean croix = pend ? j == 4 || i == 1 : i == 5 || i == 6 || j == 4; boolean ombre = !pend && Math.cos(2 * Math.PI * (i / 11.0 - ph * (vent > 35 ? 2 : 1))) < -.3;
            put(x + 1 + i, y - h + j + dy, croix ? (ombre ? mix(wh, bf, .25) : wh) : ombre ? bf : bl);
        }
    }
    private void triplex(int x, int bb, int w, int fl, int c, int garni, int[] pts, double g, boolean inv, boolean drap) {
        int fh = 14, h = fl * fh + 5, t = bb - h, noir = T(0x1d2230), m = x + (w >> 1);
        cheminees.add(new double[]{x * 2 + 16, t * 2 - 15}); R(x + 6, t - 6, 4, 6, T(0x8a4a3c)); R(x + 5, t - 7, 6, 1, T(0xc9b9a4)); pose(x + 5, t - 7, 6, 2);
        if (drap && cadre != PETITE && (cadre == LARGE || etages > 2)) drapeau(cadre == HAUTE ? x + 8 : m - 1, t - 4, 14);
        mur(x, t, w, h, c, g);
        int q1 = T(garni), q2 = T(mix(garni, 0xffffff, .4)), q3 = T(mix(garni, 0x10142c, .5));
        R(x, t, w, 4, q1); R(x - 1, t - 1, w + 2, 1, q2); R(x, t + 3, w, 1, q3); for (int i = 1; i < w; i += 4) { R(x + i, t + 1, 1, 3, q2); R(x + i + 1, t + 1, 1, 3, q3); }
        R(m - 7, t - 3, 14, 2, q1); R(m - 7, t - 3, 14, 1, q2); R(m - 4, t - 5, 8, 2, q1); R(m - 4, t - 5, 8, 1, q2); R(m - 1, t - 3, 2, 1, q3);
        pose(x - 1, t - 1, m - 6 - x, 3); pose(m + 7, t - 1, x + w - m - 6, 3); pose(m - 4, t - 5, 8, 2);
        for (int f = 0; f < fl; f++) {
            int y = bb - f * fh; fenetre(inv ? x + w - 10 : x + 4, y - fh + 4, 6, fh - 6, g + f * 5);
            if (f > 0) { fenetre(inv ? x + 4 : x + w - 10, y - fh + 4, 6, fh - 6, g + f * 5 + 2); int i = w / 2 - 3; porte(inv ? x + w - i - 5 : x + i, y, fh - 3, pts[f % pts.length], g + f); rampe(x + 3, y, w - 6); }
            else porte(inv ? x + w - 18 : x + 13, y, fh - 3, pts[0], g);
        }
        int nb = fh >> 1; double a0 = inv ? x + 5 : x + w - 5, a1 = inv ? x + w - w / 2.0 : x + w / 2.0, sg = Math.signum(a1 - a0); double[] av = null;
        for (int i = 0; i <= nb; i++) {
            double u = i / (double) nb, s = u * u * (3 - 2 * u), p = a0 + (a1 - a0) * s - sg * Math.sin(u * Math.PI) * 2, y = Math.round(bb - 1 - i * (fh / (double) nb)), q = Math.round(8 - 3 * Math.sin(u * Math.PI)), l = Math.round(p - q / 2);
            R(l, y, q, 1, T(0xa7adb8)); R(l, y + 1, q, 1, noir); pose(l, y, q, 1); R(l, y - 6, 1, 6, noir); R(l + q - 1, y - 6, 1, 6, noir);
            if (av != null) for (int e = 0; e < 2; e++) ligne(av[0] - av[2] / 2 + e * (av[2] - 1), av[1] - 6, p - q / 2 + e * (q - 1), y - 6, noir, 1);
            av = new double[]{p, y, q};
        }
    }
    private void epicerie(int x, int bb, int w, int up, boolean enseigneHaut) {
        int h = 25 + up, t = bb - h; mur(x, t, w, h, 0xb98a5e, 41);
        R(x - 1, t - 1, w + 2, 2, T(0xe9dcc0)); R(x, t + 1, w, 1, T(0x5d4334)); pose(x - 1, t - 1, w + 2, 3);
        if (up > 8) { int m = w / 13; for (int i = 0; i < m; i++) fenetre((int) Math.round(x + (i + .5) * w / m - 3), t + 5, 6, up - 6, 60 + i); }
        int y = bb - 13, g = sombre ? 0xffdf8c : T(0x5f86a6); int[] pr = {0xd8502f, 0x4f9a52, 0xf0a63a, 0xa45ab0};
        R(x + 1, y, w - 2, 13, T(0x234a43)); R(x + 3, y + 2, w - 15, 8, g);
        for (int i = 0; i < w - 16; i += 3) { double q = hash(i + 77); R(x + 4 + i, y + 9 - Math.round(q * 3), 2, 1 + Math.round(q * 3), sombre ? pr[i % 4] : T(pr[i % 4])); }
        R(x + 3 + (w - 15 >> 1), y + 2, 1, 8, T(0x234a43)); if (sombre) { R(x + 3, y + 2, w - 15, 1, 0xfff4c4); for (int i = 8; i < w - 10; i += 10) lueurs.add(new double[]{(x + i) * 2, (y + 8) * 2, 34, .30}); }
        R(x + w - 9, y + 1, 6, 12, T(0xe8dcc4)); R(x + w - 8, y + 2, 4, 6, g); R(x + w - 8, y + 9, 4, 4, T(0xa83a30)); put(x + w - 5, y + 9, T(0xf0c454));
        for (int i = -1; i < w + 1; i++) {      // l'auvent ondule avec le vent
            boolean s = (i + 1 >> 2) % 2 == 1; int on = vent > 15 && Math.sin(2 * Math.PI * (i / 12.0 - ph)) * Math.min(1.4, vent / 30) > .5 ? 1 : 0;
            R(x + i, y - 2, 1, 4 + on, T(s ? 0xc9382f : 0xf6ead2)); if ((i + 1) % 4 != 0 && (i + 1) % 4 != 3) put(x + i, y + 2 + on, T(s ? 0x8f2230 : 0xcbb99c));
        }
        pose(x - 1, y - 2, w + 2, 2); if (glace) pose(x - 1, y + 2, w + 2, 2);
        R(x - 1, y - 13, w + 2, 11, T(0x16382f)); enseigne = new int[]{x + w / 2, y - 9, w - 2, x - 1, y - 13, w + 2};
        if (enseigneHaut) { int q = Math.max(24, Math.min(tw(d.ciel) + 8, W > 100 ? 78 : W - 14)), sx = Math.round(x + w / 2f - q / 2f); neon = new int[]{Math.min(sx, W - 6 - q), t - 15, q, t}; }
    }
    private void lampe(int x, int bb, int h) {
        int c = T(0x161c2c), c2 = T(0x5a657c), t = bb - h;
        R(x, t, 1, h, c); R(x + 1, t, 1, h, c2); R(x - 1, bb - 5, 4, 5, c); R(x - 2, bb - 1, 6, 1, c); R(x - 2, t, 6, 1, c);
        int mt = sombre ? mix(c2, gamme[2], .5) : c; R(x - 2, t - 6, 6, 6, mt); R(x - 1, t - 6, 4, 6, sombre ? 0xffe9a0 : T(0xdfe8ee)); R(x, t - 5, 2, 4, sombre ? 0xfffdf0 : T(0xf8fbff)); R(x + 3, t - 6, 1, 6, mt); c = mt; R(x - 3, t - 7, 8, 1, c); R(x - 1, t - 8, 4, 1, c); put(x, t - 9, c); pose(x - 3, t - 7, 8, 2);
        if (sombre) { lueurs.add(new double[]{x * 2 + 2, (t - 3) * 2, 46, .62}); lueurs.add(new double[]{x * 2 + 2, bb * 2, 40, .28}); }
    }
    /** 0 branches nues, 1 feuilles vertes, 2 couleurs d'automne. */
    private int saison() { int j = d.jourAnnee; return j >= 130 && j < 268 ? 1 : j >= 268 && j < 306 ? 2 : 0; }
    private long alea; private double hasard() { alea = alea * 1103515245L + 12345 & 0x7fffffffL; return alea / (double) 0x7fffffffL; }
    private int aBase; private double aHaut;
    private double plie(double y) { double q = cl((aBase - y) / aHaut), amp = 2 * (vent > 60 ? 3.2 : vent > 40 ? 2.4 : vent > 22 ? 1.5 : vent > 10 ? .8 : .3); return amp * q * (.45 + .75 * Math.sin(2 * Math.PI * ph - q * 1.6)) * (vent > 22 ? 1 : .9); }
    private void branche(double x, double y, double a, double l, double e, int m, List<double[]> bouts) {
        double X = x + Math.cos(a) * l, Y = y + Math.sin(a) * l, x1 = x + plie(y), x2 = X + plie(Y); int c = accorde(T(glace ? 0x5a6c80 : 0x3c2a24), VILLE), w = Math.max(1, (int) Math.round(e));
        trait(x1, y, x2, Y, c, w); if (w > 2) trait(x1 + (cote > 0 ? w - 1 : 0), y, x2 + (cote > 0 ? w - 1 : 0), Y, accorde(T(0x8a6650), VILLE), 1);
        if (sol > 0 && Math.abs(Math.cos(a)) > .25) trait(x1, y - 1, x2, Y - 1, T(0xffffff), 1);
        if (glace) { trait(x1, y - 1, x2, Y - 1, ton(4.6), 1); if (hash(X * 3.7 + Y) > .7) reflets.add(new int[]{(int) x2, (int) Y}); if (m < 2 && hash(X + Y * 2) > .6) for (int i = 1; i < 6; i++) pf((int) Math.round(x2), (int) Math.round(Y) + i, i > 3 ? ton(5) : ton(4)); }
        if (m == 0) { bouts.add(new double[]{x2, Y, X}); return; }
        int q = m > 3 ? 3 : 2; for (int i = 0; i < q; i++) branche(X, Y, a + (i - (q - 1) / 2.0) * (.60 + .2 * hasard()) + (hasard() - .5) * .28, l * (.62 + .15 * hasard()), e * .64, m - 1, bouts);
    }
    private void erable(double x, double bb, double h) {
        List<double[]> bouts = new ArrayList<>(); alea = 7; aBase = (int) bb; aHaut = h; branche(x, bb, -Math.PI / 2, h * .33, 6, 5, bouts);
        int s = saison(); if (s == 0) return; int[] f = s == 1 ? new int[]{0x22553a, 0x3f8a48, 0x9cc46a} : new int[]{0x94302a, 0xd4602e, 0xf4b04a}; double dense = s == 1 ? .22 : .22 + cl((d.jourAnnee - 285) / 30.0) * .6;
        int[] ff = new int[3]; for (int i = 0; i < 3; i++) ff[i] = accorde(T(f[i]), VILLE * .5);
        for (double[] q : bouts) for (int i = -7; i <= 7; i++) for (int j = -6; j <= 6; j++) { double e = Math.hypot(i, j * 1.25) / 7.4; if (e > 1 || hash(q[2] * 1.3 + i * 3 + j * 11 + q[1]) < dense + e * .35) continue; double v = cl(.62 - (q[1] - (bb - h * .72)) / h * .9 - j * .07 + i * cote * .03 + (hash(i * 2.1 + j * 5 + q[2]) - .5) * .5); pf((int) Math.round(q[0]) + i, (int) Math.round(q[1]) + j, v < .5 ? mix(ff[0], ff[1], v * 2) : mix(ff[1], ff[2], v * 2 - 1)); }
    }
    private void rue(int bb) {
        boolean ng = sol > 0; int tr = ng ? 0xe6eefa : 0xb9b4ac, rd = ng ? 0xcddaf0 : mouille ? 0x38435c : 0x59606e, hi = T(ng ? 0xffffff : 0x747c8a), lo = T(ng ? 0xaebfe0 : 0x474d5c);
        if (glace) { tr = mix(tr, 0xaee0f8, .45); rd = mix(rd, 0x8fc4e4, .45); }
        R(0, bb, W, 3, T(tr)); for (int i = 0; i < W; i += 9) R(i, bb, 1, 3, T(ng ? 0xcbd8ee : 0x98938c)); R(0, bb + 3, W, 1, T(ng ? 0x9fb2d6 : 0x7d7a78)); R(0, bb + 4, W, H - bb, T(rd));
        for (int y = bb + 5; y < H; y++) for (int i = 0; i < W / 14; i++) { double q = hash(y * 3.7 + i * 11.3); R((int) (hash(y + i * 5.1) * W), y, 1 + q * 5, 1, q > .55 ? hi : lo); }
        if (!ng) for (int i = 0; i < W; i += 16) R(i, bb + (rue > 18 ? 13 : 10), 9, 1, T(0xe0c46a));
        else for (int o = 7; o <= 13; o += 6) for (int i = 0; i < W; i++) if (hash(i >> 1) > .25) put(i, bb + o + (i % 7 > 3 ? 1 : 0), lo);
        if (d.neigeSol >= .2) for (int i = 0; i < W; i++) {      // bancs de neige le long du trottoir
            int m = (int) Math.round((2 + bruit(i * .11) * 6) * Math.min(1, d.neigeSol / .4)); for (int j = 0; j < m; j++) put(i, bb + 3 - j, T(j == m - 1 ? 0xffffff : j < m / 2 ? 0xc3d2ec : 0xe6eefb));
        }
        if (glace) for (int i = 0; i < W / 9; i++) { int x = (int) (hash(i * 4.1) * W), y = bb + 5 + (int) (hash(i * 6.7) * Math.max(4, H - bb - 8)); R(x, y, 4 + hash(i) * 8, 1, T(0xd9f5ff)); if (hash(i * 9.3) > .5) reflets.add(new int[]{x * 2 + 6, y * 2}); }
    }

    // ---------- la bande de prévisions ----------
    /** Petit dessin du temps, 9 cases de large, posé directement sur la bande. */
    private void icone(int x, int y, String g, boolean nuit) {
        boolean or = g.equals("storm"); int c = x + 4, cl = or ? 0xa9b2c8 : 0xf4f7fc, c2 = or ? 0x7a849e : 0xa9b9d6;
        switch (g) {
            case "clear": soleil(c, y + 4, nuit); break;
            case "partly": soleil(c - 1, y + 3, nuit); bouffee(c + 1, y + 6, cl, c2); break;
            case "cloud": bouffee(c, y + 5, cl, c2); break;
            case "fog": for (int i = 0; i < 4; i++) R(c - 4 + i % 2 * 2, y + 1 + i * 2, 7, 1, i % 2 == 1 ? 0xa9b9d6 : 0xf4f7fc); break;
            default:
                bouffee(c, y + 3, cl, c2);
                if (g.equals("snow")) for (int[] q : new int[][]{{-3, 7}, {0, 7}, {3, 7}, {-1, 9}, {2, 9}}) put(c + q[0], y + q[1], 0xffffff);
                if (g.equals("drizzle")) for (int[] q : new int[][]{{-2, 7}, {1, 8}, {3, 7}}) put(c + q[0], y + q[1], 0x7cc8ff);
                if (g.equals("rain")) for (int i = -3; i <= 3; i += 3) { put(c + i, y + 7, 0x7cc8ff); put(c + i - 1, y + 8, 0x7cc8ff); }
                if (g.equals("ice")) for (int i = -3; i <= 3; i += 3) { put(c + i, y + 7, 0x9fefff); put(c + i, y + 8, 0xffffff); }
                if (or) { R(c, y + 6, 2, 1, 0xffe14a); R(c - 1, y + 7, 2, 1, 0xffe14a); put(c, y + 8, 0xffe14a); put(c - 1, y + 9, 0xffe14a); }
        }
    }
    private void soleil(int a, int y, boolean nuit) {
        if (nuit) { R(a - 1, y - 3, 3, 7, 0xffeeb0); R(a - 2, y - 2, 5, 5, 0xffeeb0); int f = fondBande(); R(a, y - 2, 3, 3, f); put(a + 1, y + 1, f); put(a, y - 3, f); put(a + 1, y - 3, f); return; }
        R(a - 1, y - 2, 3, 5, 0xffd04a); R(a - 2, y - 1, 5, 3, 0xffd04a); for (int[] q : new int[][]{{-4, 0}, {4, 0}, {0, -4}, {0, 4}, {-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) put(a + q[0], y + q[1], 0xe8b04a);
    }
    private void bouffee(int a, int y, int c, int e) { R(a - 4, y, 9, 3, c); R(a - 2, y - 2, 4, 2, c); R(a + 1, y - 1, 3, 1, c); R(a - 1, y - 3, 2, 1, c); R(a - 4, y + 2, 9, 1, e); }
    private int teinteBande;
    private int fondBande() { return teinteBande; }
    private static final int CLAIR = 0xffffff, DOUX = 0xa3b1d6;

    private final List<Texte> textes = new ArrayList<>();
    private void ecrit(String t, double x, double y, float taille, int c, int al, boolean gras, boolean ombre) { if (t == null || t.isEmpty()) return; Texte q = new Texte(); q.s = t; q.x = x; q.y = y; q.t = taille; q.c = c; q.al = al; q.gras = gras; q.ombre = ombre; textes.add(q); }
    /** Le haut de la bande, en silhouette, fait partie du décor. */
    private void lisiere() {
        if (bande == 0) return; int f = teinteAt(0), fondu = cadre == PETITE || cadre == LARGE ? 9 : 15, y0 = 2 * yBande;
        for (int i = 0; i < L2; i++) { int h = (int) Math.round(bruit(i * .07 + 9) * 4.5 + Math.max(0, bruit(i * .61) - .45) * 5 - .8); for (int j = -4; j <= h + fondu; j++) if (j <= h || Math.pow(1 - (j - h) / (fondu + 1.0), 1.6) * 16 > BAY[(y0 - j) & 3][i & 3] + .5) pf(i, y0 - j, f); }
    }
    /** La couleur de la bande à y cases fines sous son bord, avec un léger dégradé tramé. */
    private int teinteAt(int y) { return mix(teinteBande, gamme[1], .16); }
    private int grainBande(int x, int y, int h) { double u = cl(y / (double) h), v = Math.pow(1 - u, 1.4) * 15; return v > BAY[y & 3][x & 3] + .5 ? teinteAt(0) : teinteBande; }
    /** La bande de prévisions, fixe : pixels opaques de L2 x (A2 - hautAnime()). Les textes sont dans textesBande(). */
    public synchronized int[] bande() {
        int h0 = 2 * yBande, h = A2 - h0; if (bande == 0) return new int[0]; n = 0; ph = 0; lumiere(false); vide(); textes.clear(); int f = fondBande(), y = yBande + 5;
        for (int j = h0; j < A2; j++) for (int i = 0; i < L2; i++) g[j * L2 + i] = 0xff000000 | grainBande(i, j - h0, h);
        if (cadre == PETITE) { ecrit(d.ciel, W, (bande > 13 ? y + 6 : yBande + 9) * 2, 13, CLAIR, 1, true, false); if (bande > 13) ecrit(d.ligne, W, (y + 14) * 2, 11.5f, DOUX, 1, false, false); }
        else if (bande < 20) { int m = 4; double p = (L2 - 32) / (double) m; for (int i = 0; i < m && (i + 1) * 4 < d.heures.length; i++) { Etat.Heure q = d.heures[(i + 1) * 4]; double x = 16 + p * (i + .5); ecrit(q.heure, x - 3, h0 + 18, 11.5f, DOUX, 2, false, false); ecrit(q.temp, x + 3, h0 + 18, 12.5f, CLAIR, 0, true, false); } }
        else { barres(y); if (bande > 60) jours(yBande + 41); }
        int[] o = double2(b, W, H); for (int i = 0; i < o.length; i++) if (o[i] != 0) g[i] = o[i]; vide(); return Arrays.copyOfRange(g, h0 * L2, g.length);
    }
    public List<Texte> textesBande() { List<Texte> l = new ArrayList<>(textes); for (Texte t : l) t.y -= 2 * yBande; return l; }
    /** 24 barres fines : la hauteur dit la température, la couleur dit ce qui tombe, tramée quand c'est mouillé ou enneigé. */
    private void barres(int y) {
        int m = Math.min(24, d.heures.length); if (m == 0) return; double lo = 99, hi = -99; for (int i = 0; i < m; i++) { lo = Math.min(lo, d.heures[i].val); hi = Math.max(hi, d.heures[i].val); }
        int bord = W > 100 ? 26 : 22, L = W > 100 ? 8 : 4, pied = 2 * y + 39; double p = (L2 - 2 * bord - L) / 23.0, ec = Math.max(5, hi - lo);
        for (int i = 0; i < m; i++) {
            Etat.Heure q = d.heures[i]; int h = 3 + (int) Math.round((q.val - lo) / ec * 17), c = mix(accorde(teinte(q), .28), fondBande(), i == 0 ? 0 : .12), x = (int) Math.round(bord + i * p); boolean trame = !q.genre.equals("clear") && !q.genre.equals("partly") && !q.genre.equals("cloud");
            for (int j = 0; j < h; j++) for (int k = 0; k < L; k++) pf(x + k, pied - 1 - j, trame && (k + j) % 2 == 0 ? mix(c, fondBande(), .45) : c);
        }
        for (int i = 0, s = W > 100 ? 4 : 8; i < m; i += s) { Etat.Heure q = d.heures[i]; double c = bord + i * p + L / 2.0; ecrit(q.temp, c + 1, 2 * y + 11, 12.5f, CLAIR, 1, true, false); ecrit(i == 0 && W > 100 ? "Maint." : q.heure, i == 0 ? Math.max(c, W > 100 ? 26 : 20) : c, pied + 14, 11, DOUX, 1, false, false); }
    }
    private static int teinte(Etat.Heure q) { switch (q.genre) { case "snow": return 0xf2f4f4; case "ice": return 0x9fe4f0; case "rain": case "drizzle": return 0x62a6dc; case "storm": return 0xf6d25a; default: return q.nuit ? 0x5f6d9c : 0xf0ae5c; } }
    private void jours(int y) {
        boolean etroit = W < 100; int m = Math.min(etroit ? 3 : 5, d.jours.length); if (m == 0) return; double p = (L2 - (etroit ? 20 : 28)) / (double) m;
        for (int i = 0; i < m; i++) {
            Etat.Jour q = d.jours[i]; double c = (etroit ? 10 : 14) + p * (i + .5); int yt = 2 * y + (etroit ? 53 : 36);
            if (etroit) { ecrit(q.jour, c, 2 * y + 9, 12, i == 0 ? CLAIR : DOUX, 1, i == 0, false); icone((int) Math.round(c / 2) - 4, y + 8, q.genre, false); }
            else { ecrit(q.jour, c - 3, 2 * y + 14, 12, i == 0 ? CLAIR : DOUX, 2, i == 0, false); icone((int) Math.round(c / 2) + 1, y, q.genre, false); }
            ecrit(q.max, c - 2, yt, etroit ? 11.5f : 12.5f, 0xffdcaa, 2, true, false); ecrit(q.min, c + (etroit ? 1 : 4), yt, etroit ? 11.5f : 12.5f, 0x9dbbe2, 0, false, false);
        }
    }
    /** La petite flèche d'actualisation, discrète, dans le coin du ciel. */
    private void actualiser(int x, int y) { int[] v = {0x7d, 0xc7, 0x18f, 0x100, 0x101, 0x101, 0x183, 0xc6, 0x7c}; for (int j = 0; j < 9; j++) for (int i = 0; i < 9; i++) if ((v[j] >> (8 - i) & 1) == 1) put(x - 4 + i, y - 4 + j, 0xfffaea); calme.add(new int[]{x - 6, y - 6, 13, 13}); }

    // ---------- les habitués, animés dans la boucle ----------
    private void habitues() {
        if (cadre == PLATE) return; int noir = T(0x23262f);
        // le chat sur le balcon : la queue bat, il cligne
        int cx0 = cadre == GRANDE ? 74 : cadre == LARGE ? 101 : 22, cy = base - 14; if (!mouille) { R(cx0, cy - 8, 4, 3, noir); R(cx0 + 3, cy - 10, 3, 3, noir); put(cx0 + 3, cy - 11, noir); put(cx0 + 5, cy - 11, noir); if (n != 9) put(cx0 + 5, cy - 9, sombre ? 0xffe27a : T(0xd8e07a)); int q = (int) Math.round(onde(0) * 1.6); put(cx0 - 1, cy - 6, noir); put(cx0 - 2, cy - 7, noir); put(cx0 - 2 + (q > 0 ? 1 : 0), cy - 8 - Math.abs(q), noir); }
        if (neige && !d.poudrerie && W > 100) {     // le voisin pellette son entrée
            int x = cadre == GRANDE ? 101 : 109, b0 = base + 2; double u = ph; boolean leve = u > .5; int pl = leve ? -(int) Math.round((u - .5) * 14) : 0;
            R(x - 1, b0 - 3, 1, 4, T(0x2a3048)); R(x + 1, b0 - 3, 1, 4, T(0x2a3048)); int dos = leve ? 0 : 1; R(x - 2 + dos, b0 - 9, 5, 6, T(0xc8443a)); R(x - 1 + 2 * dos, b0 - 12, 3, 3, T(0xf2c8a0)); R(x - 1 + 2 * dos, b0 - 13, 4, 2, T(0x2f7f9a)); put(x + 2 * dos, b0 - 14, T(0xffffff));
            ligne(x + 2, b0 - 6, x + 7, b0 - 1 + pl, T(0xb0703a), 1); R(x + 7, b0 - 2 + pl, 4, 2, T(0x8a93a4)); if (u > .2 && u < .75) R(x + 7, b0 - 4 + pl, 4, 2, T(0xffffff)); if (u >= .75) for (int i = 0; i < 5; i++) put(x + 9 + (int) ((u - .75) * 22) + i % 3, b0 - 8 - i % 2 + (int) ((u - .75) * 20), T(0xffffff));
        } else if (sol == 0 && !mouille && !d.nuit && vent < 45) {   // les pigeons picorent
            int x = cadre == GRANDE ? 82 : cadre == LARGE ? 100 : 26; for (int i = 0; i < (W > 100 ? 3 : 2); i++) { int X = x + i * 7 + (i == 1 ? 1 : 0), y = base + 2; boolean pic = (n + i * 5) % 12 < 4 && (n + i * 5) % 2 == 0; int g = T(0x8a93aa), f = T(0x5a6480); R(X, y - 3, 4, 2, g); put(X - 1, y - 3, f); put(X + 1, y - 1, T(0xd8705a)); put(X + 2, y, T(0xd8705a)); if (pic) { put(X + 4, y - 1, f); put(X + 5, y, T(0xf0c454)); } else { R(X + 3, y - 5, 2, 2, f); put(X + 5, y - 4, T(0xf0c454)); put(X + 3, y - 3, T(0x4a9a8a)); } }
        }
    }
    private void enseignes() {
        if (enseigne != null) {
            int[] f = enseigne; R(f[3], f[4], f[5], 11, 0x12352c); R(f[3], f[4], f[5], 1, 0xd9b45c); R(f[3], f[4] + 10, f[5], 1, 0x8f6f34); txt(d.ville, f[0], f[1] - 1, 0xffeec4, 1, -1, -1, f[2]); calme.add(new int[]{f[3], f[4], f[5], 11}); pose(f[3], f[4], f[5], 1);
        }
        if (neon != null) {
            int x = neon[0], y = neon[1], w = neon[2], bb = neon[3], c = 0x1a2036, s = T(0x59647e);
            for (int i = 3; i < w; i += 8) { R(x + i, y + 11, 1, bb - y - 12, c); ligne(x + i, bb - 2, x + i + 4, y + 11, s, 1); }
            calme.add(new int[]{x, y, w, 12}); boolean baisse = sombre && n == 7;                        // le néon grésille une fois par boucle
            R(x, y, w, 12, c); R(x, y, w, 1, s); R(x, y + 11, w, 1, s); txt(d.ciel, x + w / 2.0, y + 4, baisse ? 0xd88a80 : sombre ? 0xffd0c0 : 0xffb09c, 1, -1, baisse ? 0x8a2a2c : 0xd8332f, w - 3);
            if (sol > 0) for (int i = 0; i < w; i++) { put(x + i, y - 1, 0xffffff); if (sol > 1 && hash(i * 1.7) > .4) put(x + i, y - 2, 0xffffff); }
            if (glace) pose(x, y + 11, w, 2);
        }
    }

    // ---------- ce qui tombe et ce qui vole ----------
    /** Vrai si rien n'interdit de peindre ici : ni la bande, ni les enseignes. */
    private boolean libre(int x, int y) { if (bande > 0 && y >= 2 * yBande - 3) return false; for (int[] q : calme) if (x >= 2 * q[0] && y >= 2 * q[1] && x < 2 * (q[0] + q[2]) && y < 2 * (q[1] + q[3])) return false; return true; }
    private void grain(int x, int y, int c, double q) { x = Math.floorMod(x, L2); if (y >= 0 && y < A2 && libre(x, y)) voile(x, y, c, q); }
    private interface Pinceau { void a(int x, int y, int i); }
    /** Des files de grains : chacune avance d'un intervalle entier par boucle, donc la boucle ne saute pas. « densite » : cases fines par grain. */
    private void chute(double densite, int[] pas, double dxParPas, double balance, double graine, Pinceau p) {
        int i = 0, bas = bande == 0 ? A2 : 2 * yBande; double pose = 0, but = L2 * (double) bas / densite;
        while (pose < but) {
            int s = pas[i % pas.length], X = (int) Math.round(dxParPas * s); double x0 = hash(i * 1.31 + 2 + graine) * L2, y0 = hash(i * 2.17 + 5 + graine) * s;
            for (int q = -1; q * s + y0 < bas + 16; q++) { double y = y0 + (q + ph) * s, x = x0 + (q + ph) * X + balance * Math.sin(2 * Math.PI * (ph + hash(i * 3.1)) + i); p.a((int) Math.floor(x), (int) Math.floor(y), i); }
            pose += bas / (double) s; i++;
        }
    }
    private void pluie(double densite, final int longueur, int[] pas, final double op, double graine) {
        final double q = Math.min(1.0, .24 + vent / 75); final int c = ton(5);
        chute(densite, pas, -q, 0, graine, new Pinceau() { @Override public void a(int x, int y, int i) { int L = longueur + i % 4; for (int j = 0; j < L; j++) grain(x - (int) Math.round(j * q), y + j, c, op * (.35 + .65 * j / L)); } });
    }
    private void precipitations() {
        String t = d.genre; final int blanc = ton(5);
        if (neige) {
            final double v = Math.min(2.4, vent / 20); int[] lent = vent > 40 ? new int[]{72, 84} : new int[]{36, 44, 52}, vite = vent > 40 ? new int[]{120, 144, 132} : d.force == 2 ? new int[]{84, 96, 72} : new int[]{60, 72, 84}; double k = d.force == 2 ? .62 : d.force == 1 ? 1 : 1.9;
            chute(330 * k, lent, v * .8, 2, 300, new Pinceau() { @Override public void a(int x, int y, int i) { grain(x, y, blanc, .5); if (vent > 40) grain(x - 1, y, blanc, .3); } });
            chute(760 * k, vite, v, vent > 30 ? 1 : 3.2, 0, new Pinceau() { @Override public void a(int x, int y, int i) { grain(x, y, blanc, .95); if (vent > 40) { grain(x - 1, y, blanc, .7); grain(x - 2, y - 1, blanc, .4); if (i % 3 == 0) grain(x, y + 1, blanc, .6); } else if (i % 5 < 2) { grain(x + 1, y, blanc, .9); grain(x, y + 1, blanc, .9); grain(x + 1, y + 1, blanc, .7); if (i % 10 == 0) { grain(x - 1, y, blanc, .5); grain(x + 2, y, blanc, .4); grain(x, y - 1, blanc, .5); grain(x + 1, y + 2, blanc, .4); } } } });
        }
        if (t.equals("drizzle")) { pluie(700, 3, new int[]{96, 120}, .42, 40); ronds(.5); }
        if (t.equals("rain") || orage) { double k = d.force == 0 ? 1.7 : d.force == 2 || orage ? .72 : 1; pluie(900 * k, 5, new int[]{168, 192}, .30, 90); pluie(1700 * k, 10, new int[]{240, 264, 216}, .82, 40); ronds(d.force == 0 ? .6 : 1); }
        if (glace) { final int c = ton(4.8); pluie(1000, 4, new int[]{144, 168}, .30, 90); chute(1900, new int[]{168, 192, 216}, -Math.min(1, .15 + vent / 70), 0, 80, new Pinceau() { @Override public void a(int x, int y, int i) { for (int j = 0; j < 6; j++) grain(x - (j >> 2), y + j, c, .35 + j * .1); grain(x - 2, y + 6, blanc, .9); grain(x - 1, y + 6, blanc, .6); } }); ronds(.35); }
        if (!neige && d.celsius <= -20 && gris < .5) for (int i = 0; i < L2 * hor / 320; i++) { double s = onde(hash(i * 7.7)); int x = (int) (hash(i * 1.9) * L2), y = (int) (hash(i * 4.3) * 2 * yBande); if (s > .3) grain(x, y, blanc, s * .9); if (s > .92) { grain(x + 1, y, blanc, .4); grain(x - 1, y, blanc, .4); grain(x, y + 1, blanc, .4); grain(x, y - 1, blanc, .4); } }   // poudrin
    }
    /** Les gouttes font des ronds sur la chaussée mouillée. */
    private void ronds(double dose) {
        if (sol > 0) return; int haut = 2 * base + 10, bas = 2 * yBande - 6; if (bas - haut < 8) return; int m = (int) (L2 * (bas - haut) / 900.0 * dose) + 3, c = ton(4.6);
        for (int i = 0; i < m; i++) { double u = (ph + hash(i * 3.3)) % 1; int x = (int) (hash(i * 5.7) * L2), y = haut + (int) (hash(i * 8.1) * (bas - haut)); double q = 1.5 + u * (6 + 5 * hash(i)), op = .75 * (1 - u); int p = (int) Math.ceil(q * 5); for (int k = 0; k < p; k++) { double a = 2 * Math.PI * k / p; grain((int) Math.round(x + Math.cos(a) * q), (int) Math.round(y + Math.sin(a) * q * .32), c, op); } if (u < .14) { grain(x, y - 2, c, .9); grain(x - 2, y - 3, c, .5); grain(x + 2, y - 3, c, .5); } }
    }
    private void vents() {
        final int blanc = ton(5);
        if (d.poudrerie || sol > 0 && vent >= 30 && d.celsius < 0) {      // la neige court au ras du sol
            int bas = Math.min(2 * yBande - 4, 2 * base + 40), haut = 2 * base - 56; double f = d.poudrerie ? 1 : .45;
            for (int i = 0; i < 95 * f * W / 187 + 20; i++) { double u = hash(i * 2.9), y = bas - u * u * (bas - haut); int L = 10 + (int) (hash(i * 6.1) * 34), x0 = (int) (hash(i * 1.7) * L2 + ph * L2), yy = (int) Math.round(y + Math.sin(2 * Math.PI * ph + i) * 1.5); double op = (.25 + .5 * hash(i * 4.9)) * (1 - u * .5); for (int j = 0; j < L; j++) grain(x0 + j, yy + (int) Math.round(Math.sin(j * .13 + i) * 1.2), blanc, op * Math.sin(Math.PI * (j + 1) / (L + 1))); }
        }
        if (vent >= 32 && !neige) for (int i = 0; i < (vent > 55 ? 7 : 4) * (W > 100 ? 2 : 1); i++) {      // traits de vent, avec leur boucle
            int y = 20 + (int) (hash(i * 3.7 + 1) * Math.max(10, 2 * base - 70)), L = 34 + (int) (hash(i * 5.3) * 34), x = (int) (hash(i * 7.9) * L2 + ph * L2); int e = x + L, ey = y;
            for (int j = 0; j < L; j++) { double a = j / (double) L; ey = y + (int) Math.round(Math.sin(a * 5) * 2.6); grain(x + j, ey, blanc, a * .7); } for (int k = 0; k < 12; k++) { double a = Math.PI / 2 - k * .45; grain(e + (int) Math.round(Math.cos(a) * 3.4), ey - 3 + (int) Math.round(Math.sin(a) * 3.4), blanc, .7 - k * .04); }
        }
        if (saison() == 2 && !mouille && vent >= 6) { final int[] f = {0xd9582c, 0xf2a03a, 0xa8322a, 0xe8c04a}; chute(6200 / Math.min(2.2, .7 + vent / 30), new int[]{96, 120, 72}, Math.min(2.6, vent / 14), 6, 200, new Pinceau() { @Override public void a(int x, int y, int i) { if (y < 2 * base - 100) return; int c = accorde(T(f[i % 4]), .15); boolean t = (n / 2 + i) % 2 == 0; grain(x, y, c, 1); grain(x + 1, y, c, 1); grain(x + (t ? 2 : 0), y + (t ? 0 : 1), c, 1); grain(x + 1, y + 1, c, t ? .5 : 1); } }); }
    }
    private void eclair(double x, double y, double h) {
        double[][] p = {{0, 0}, {-9, .22}, {-2, .30}, {-14, .55}, {-6, .6}, {-20, 1}}; int c = 0xfff6d8;
        for (int i = 1; i < 6; i++) { trait(x + p[i - 1][0], y + p[i - 1][1] * h, x + p[i][0], y + p[i][1] * h, c, 2); for (int k = 0; k < 20; k++) { double u = k / 20.0, X = x + p[i - 1][0] + (p[i][0] - p[i - 1][0]) * u, Y = y + (p[i - 1][1] + (p[i][1] - p[i - 1][1]) * u) * h; for (int a = -6; a <= 7; a++) voile((int) X + a, (int) Y, c, .10 * (1 - Math.abs(a) / 8.0)); } }
        trait(x - 14, y + .55 * h, x - 30, y + .78 * h, mix(c, S[3], .3), 1); trait(x - 9, y + .22 * h, x - 22, y + .36 * h, mix(c, S[3], .4), 1);
    }
    private void brume() {
        double q0 = d.genre.equals("fog") ? 1 : d.poudrerie || neige && d.force == 2 && vent > 40 ? .42 : mouille && !glace ? .22 : neige ? .16 : 0; if (q0 == 0) return; int c = d.nuit ? ton(2.4) : ton(orage ? 3 : 4.3), bas = bande == 0 ? A2 : 2 * yBande;
        for (int y = 0; y < bas; y++) for (int x = 0; x < L2; x++) { double nappe = .5 + .5 * Math.sin(2 * Math.PI * (x / (double) L2 * 2 - ph + Math.sin(y * .055) * .35) + y * .105), q = (cl((y - hor * .4) / (2.0 * hor)) * .55 + .16) * (.45 + .6 * nappe) * q0; voile(x, y, c, cl(q, 0, .74)); }
    }
    /** La chaussée mouillée renvoie la ville, brisée par de petites vagues. */
    private void miroir() {
        if (!mouille || sol > 0 || bande == 0) return; int y0 = 2 * base + 9, bas = 2 * yBande;
        for (int y = bas - 1; y >= y0; y--) { int src = 2 * base - (int) ((y - y0) * 1.7) - 2, dec = (int) Math.round(Math.sin(y * .8 + 2 * Math.PI * ph) * (1 + (y - y0) * .06)); if (src < 0) continue; double q = (glace ? .30 : .46) * (1 - (y - y0) / (double) (bas - y0) * .55); for (int x = 0; x < L2; x++) voile(x, y, g[src * L2 + Math.max(0, Math.min(L2 - 1, x + dec))] & 0xffffff, (y + (x >> 3)) % 5 == 0 ? q * .4 : q); }
    }

    // ---------- une image ----------
    private void vide() { Arrays.fill(b, 0); }

    /** Lignes fines de la partie animée, au-dessus de la bande. */
    public int hautAnime() { return bande == 0 ? A2 : 2 * yBande; }

    /** L2 x hautAnime() pixels ARGB opaques pour l'étape demandée. Les chiffres et la bande sont des calques à part. */
    public synchronized int[] image(int etape) {
        n = Math.floorMod(etape, nb); ph = n / (double) nb; calme.clear(); reflets.clear(); cheminees.clear(); lueurs.clear(); pointsClairs.clear(); enseigne = null; neon = null; vide(); Arrays.fill(enVille, false);
        boolean flash = orage && (n == 2 || n == 4); lumiere(flash); boolean grand = W > 100, large = cadre == LARGE; int bas = hautAnime();
        // 1. la ville, sur la grille moyenne
        int[] p1 = {0x3d6b8c}, p2 = {0x2f6f86, 0xd9a13a}, p3 = {0x7b3148, 0x2f6b52}, p4 = {0x35557c};
        if (cadre == GRANDE) tours(112, base - 14, 6, 1); else if (large) tours(36, base - 4, 4, .55); else if (cadre == PLATE) { if (grand) tours(112, base - 26, 2, 1); } else tours(cadre == HAUTE ? 46 : 44, base - 14, 4, 1);
        int[] loin = double2(b, W, H); vide();
        if (cadre == GRANDE) { triplex(-26, base, 32, etages, 0x8d8a86, 0x5d6a78, p1, 90, true, false); triplex(6, base, 41, etages, 0xa8473a, 0x3f7a6c, p2, 1, false, true); triplex(47, base, 38, etages, 0xc0694a, 0x7a3b46, p3, 21, true, false); epicerie(106, base, 57, etages > 2 ? 13 : 1, true); triplex(166, base, 34, 2, 0x8c4a44, 0xc7a45c, p4, 33, false, false); }
        else if (large) { triplex(-24, base, 30, 1, 0x8d8a86, 0x5d6a78, p1, 90, true, false); triplex(77, base, 37, 2, 0xa8473a, 0x3f7a6c, p2, 1, false, true); epicerie(116, base, 47, 13, true); triplex(166, base, 34, 2, 0x8c4a44, 0xc7a45c, p4, 33, false, false); }
        else if (cadre == PLATE) { triplex(-4, base, 41, 2, 0xa8473a, 0x3f7a6c, p2, 1, false, false); triplex(37, base, 38, 2, 0xc0694a, 0x7a3b46, p3, 21, true, false); triplex(92, base, 42, 2, 0x8c4a44, 0xc7a45c, p4, 33, false, false); }
        else { triplex(-4, base, 38, etages, 0xa8473a, 0x3f7a6c, p2, 1, false, true); epicerie(35, base, 46, cadre == HAUTE && etages > 2 ? 13 : 1, cadre == HAUTE); triplex(83, base, 34, 2, 0x8c4a44, 0xc7a45c, p4, 33, false, false); }
        rue(base); if (large) lampe(74, base + 2, 24); if (cadre == GRANDE) lampe(9, base + 2, 31); if (cadre == HAUTE) lampe(6, base + 3, 30); habitues();
        int[] ville = double2(b, W, H); vide(); enseignes(); if (panneau != null) actualiser(panneau[0], panneau[1]); int[] ens = double2(b, W, H); vide();
        // 2. le fond, sur la grille fine
        fond(flash); if (d.nuit && gris < .5) etoiles(); astre(); nuages(flash); if (flash) eclair(L2 * (n == 2 ? .88 : .2), 20, 2 * hor - 40);
        if (horizon == null || horizonEclair != flash) {      // colline et tours ne bougent pas : on les garde
            horizonEclair = flash; int[] garde = g.clone(); Arrays.fill(g, 0);
            colline(L2 * (large ? .16 : grand ? .56 : .3), 2 * (base - (cadre == PLATE ? 28 : 8)), L2 * (grand ? .3 : .5), 2 * (large ? 16 : cadre == GRANDE ? 30 : 26));
            double voileLoin = d.nuit ? .42 : .5; for (int i = 0; i < loin.length; i++) if (loin[i] != 0) { int c = loin[i] & 0xffffff; g[i] = 0xff000000 | (sombre && lum(c) > 150 ? c : mix(accorde(c, .7), cielA(i / L2 / 2.0), voileLoin * (sombre ? .5 : 1))); }
            horizon = g.clone(); System.arraycopy(garde, 0, g, 0, g.length);
        }
        for (int i = 0; i < horizon.length; i++) if (horizon[i] != 0) g[i] = horizon[i];
        for (double[] q : cheminees) fumee(q[0], q[1]);
        // 3. la ville par-dessus, avec un jour rasant, un peu d'ombre au sol et le grain des briques
        for (int i = 0; i < ville.length; i++) if (ville[i] != 0) {
            int c = ville[i] & 0xffffff, y = i / L2, x = i % L2; double l = lum(c); if (!(sombre && l > 170)) { double h = cl((2 * base - y) / 110.0), k = y > 2 * base + 6 ? 1 : .86 + .20 * h + (GRAIN[(x * 31 + y * 157) & 4095] - .5f) * .11; c = accorde(c, VILLE); c = k < 1 ? mix(c, gamme[0], (1 - k) * 1.1) : mix(c, gamme[5], (k - 1) * .8); }
            g[i] = 0xff000000 | c; enVille[i] = true;
        }
        peintVille = true; if (cadre == GRANDE) erable(190, 2 * base + 2, 94); if (large) erable(32, 2 * base + 2, 66); peintVille = false;
        for (double[] q : lueurs) { int R = (int) q[2]; for (int y = -R; y <= R; y++) for (int x = -R; x <= R; x++) { double e = Math.hypot(x, y) / R; if (e < 1) voile((int) q[0] + x, (int) q[1] + y, 0xffc870, q[3] * (1 - e) * (1 - e)); } }
        miroir(); brume(); if (d.ressenti >= 37 && !d.nuit) chaleur();
        filtre(bas);
        // 4. après le filtre : ce qui doit rester net
        for (double[] q : pointsClairs) { int x = (int) q[0], y = (int) q[1]; if (y >= 0 && y < Math.min(A2, 2 * hor) && opNuage[y * L2 + x] < .3f && ville[y * L2 + x] == 0 && horizon[y * L2 + x] == 0) voile(x, y, 0xfff4da, cl(q[2])); }
        for (int i = ens.length - 1; i >= 0; i--) if (ens[i] != 0) { if (i / L2 < 40 && i % L2 > L2 - 44 && i + 2 * L2 + 1 < ens.length && ens[i + 2 * L2 + 1] == 0 && panneau != null) voile(i % L2 + 1, i / L2 + 2, gamme[0], .5); g[i] = 0xff000000 | mix(ens[i] & 0xffffff, accorde(ens[i] & 0xffffff, 1), .22); }
        precipitations(); vents();
        for (int[] q : reflets) { if (bande > 0 && q[1] >= 2 * yBande - 4 || hash(q[0] * 3.3 + q[1] * 7.1) < .6) continue; double s = Math.sin(2 * Math.PI * (ph + hash(q[0] * 1.3 + q[1]))); if (s > .7) { pf(q[0], q[1], 0xfffdf4); if (s > .88) for (int k = 1; k < 3; k++) { double o = .8 / k; voile(q[0] - k, q[1], 0xfffdf4, o); voile(q[0] + k, q[1], 0xfffdf4, o); voile(q[0], q[1] - k, 0xfffdf4, o); voile(q[0], q[1] + k, 0xfffdf4, o); } } }   // la glace brille tour à tour
        lisiere();
        return Arrays.copyOf(g, L2 * bas);
    }
    private void chaleur() {      // l'air tremble au-dessus de la rue
        int[] l = new int[L2]; for (int y = Math.max(0, 2 * base - 44); y < Math.min(A2, 2 * base + 14); y++) { int s = (int) Math.round(Math.sin(y * .42 + 2 * Math.PI * ph) * .9); if (s == 0) continue; System.arraycopy(g, y * L2, l, 0, L2); for (int x = 0; x < L2; x++) g[y * L2 + x] = l[Math.max(0, Math.min(L2 - 1, x + s))]; }
    }

    /** Le calque des chiffres, transparent autour : {x, y, largeur, hauteur} en cases fines. */
    public int[] zoneChiffres() { int w = largeurGros(gros(), k) + 4 * k + 8, x = (int) Math.round(tx - largeurGros(gros(), k) / 2.0) - 4; x = Math.max(0, x); return new int[]{x * 2, Math.max(0, ty - 5) * 2, Math.min(W - x, w) * 2, (8 * k + 11) * 2}; }
    public synchronized int[] chiffresSeuls() {
        lumiere(false); vide(); chiffres(); int[] o = double2(b, W, H), z = zoneChiffres(), r = new int[z[2] * z[3]]; vide(); int encre = mix(gamme[0], 0x0a1024, .4);
        for (int y = 0; y < z[3]; y++) for (int x = 0; x < z[2]; x++) { int X = z[0] + x, Y = z[1] + y, v = Y < A2 ? o[Y * L2 + X] : 0; if (v == 0) { if (pleinA(o, X - 3, Y - 4) || pleinA(o, X - 2, Y - 3) || pleinA(o, X - 1, Y - 2)) v = 0xe6000000 | encre; else if (pleinA(o, X - 1, Y) || pleinA(o, X + 1, Y) || pleinA(o, X, Y - 1) || pleinA(o, X, Y + 1)) v = 0x8c000000 | encre; } r[y * z[2] + x] = v; }
        return r;
    }
    private boolean pleinA(int[] o, int x, int y) { return x >= 0 && y >= 0 && x < L2 && y < A2 && o[y * L2 + x] != 0; }
    /** Les textes posés sur le ciel, en vraie police. */
    public synchronized List<Texte> textesCiel() {
        textes.clear(); double fy = (ty + 8 * k + 5) * 2 + 12; int c = 0xfffaea;
        if (cadre == PLATE) { double x = (tx + largeurGros(gros(), 3) / 2 + 6) * 2 + 4; ecrit(d.ciel, x, 44, 15, c, 0, true, true); ecrit(d.ville, x, 63, 13, c, 0, false, true); }
        else if (cadre == LARGE) ecrit(d.ligne, Math.max(18, tx * 2 - 42), fy + 1, 13, c, 0, false, true);
        else if (cadre != PETITE && neonHaut() > fy / 2 + 2) ecrit(d.ligne, W, fy + 1, W > 100 ? 14 : 13, c, 1, false, true);
        else if (cadre == GRANDE) ecrit(d.ligneCourte, W - 34, fy, 13, c, 1, false, true);
        return new ArrayList<>(textes);
    }
    private int neonHaut() { return base - 25 - (etages > 2 ? 13 : 1) - 15; }

    public Vie vie() { return cadre == PLATE ? null : new Vie(d, W, base, rue, this); }
    /** La teinte du moment, pour accorder les passants au décor. */
    public synchronized int[] accordePassant(int[] img) { lumiere(false); int[] o = new int[img.length]; for (int i = 0; i < o.length; i++) { int v = img[i]; if (v != 0) o[i] = v & 0xff000000 | accorde(v & 0xffffff, .34); } return o; }
    static int[] fin(int[] img, int w, int h) { return double2(img, w, h); }

    /** Le soleil ou la lune : c'est lui qu'on touche pour revoir la journée. */
    public int[] zoneAstre() { double[] f = arcA(cl(d.arc)); int q = 14; return new int[]{(int) Math.max(0, f[0] - q), (int) Math.max(0, f[1] - q), 2 * q, 2 * q}; }

    /** Zones à toucher, en cases : {gauche, haut, largeur, hauteur}. */
    public int[] zoneTemp() { int w = 24 * k; return new int[]{Math.max(0, tx - w / 2), ty - 3, w, 8 * k + 6}; }
    public int[] zoneActualiser() { return panneau == null ? null : new int[]{W - 26, 0, 26, 26}; }
    public int[] zoneVille() { return cadre == PETITE ? new int[]{34, base - 27, W - 34, 14} : cadre == PLATE ? null : cadre == GRANDE ? new int[]{105, base - 27, 59, 14} : cadre == LARGE ? new int[]{115, base - 27, 49, 14} : new int[]{34, base - 27, 48, 14}; }
}
