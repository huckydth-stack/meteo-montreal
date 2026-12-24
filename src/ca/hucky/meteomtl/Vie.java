package ca.hucky.meteomtl;

import java.util.ArrayList;
import java.util.List;

/** La vie de la rue : qui passe, selon la saison, l'heure et le temps. Java pur. */
public final class Vie {
    /** Quatre images par passant, tourné vers la droite ou vers la gauche. */
    public static final class Passant { public final String nom; public final int w, h; public final int[][] img = new int[4][]; Passant(String n, int l, int a) { nom = n; w = l; h = a; } Passant(String n, int l, int a, int[][] i) { this(n, l, a); System.arraycopy(i, 0, img, 0, 4); } }
    /** Une file : ses passants, son sens, sa durée de traversée et la ligne où posent les pieds ou les roues. */
    public static final class File { public Passant[] qui; public boolean gauche; public int duree, sol; }

    private static final int PAR_FILE = 3;
    public final File[] files;            // 0 trottoir droite, 1 trottoir gauche, 2 pressés, 3 voie du fond, 4 voie proche
    private final Scene scene; private final Etat d; private final boolean neige, pluie, glace, sombre, chaud; private final double hasard; private int[] t; private int L, A, img;

    public Vie(Etat e, int largeur, int base, int rue, Scene sc) {
        scene = sc; d = e; neige = e.neigeSol >= .01 || e.genre.equals("snow"); glace = e.genre.equals("ice"); pluie = e.genre.equals("rain") || e.genre.equals("drizzle") || e.genre.equals("storm") || glace;
        sombre = e.nuit || e.genre.equals("storm") || e.arc < .06 || e.arc > .95; chaud = e.celsius >= 14; hasard = e.graine;
        boolean etroit = largeur < 150; boolean tard = e.nuit && (e.heure >= 23 || e.heure < 6);
        List<String> pietons = new ArrayList<String>(), presses = new ArrayList<String>(), autos = new ArrayList<String>();
        if (tard) { add(pietons, "chat", "raton", "fetard"); add(autos, "taxi", "auto"); }
        else {
            add(pietons, "marcheur", "marcheuse", "chien");
            if (neige) add(pietons, "luge"); else if (!pluie) add(pietons, "poussette");
            if (e.nuit) add(pietons, "chat", "raton"); add(autos, "auto", "auto2", "camion", "bus", "taxi");
        }
        if (neige || glace) { add(autos, "deneigeuse"); if (e.genre.equals("snow")) add(autos, "deneigeuse"); }
        if (neige || glace) add(presses, "coureurchien", "ecureuil"); else if (pluie) add(presses, "velo", "ecureuil"); else add(presses, "skateur", "velo", "coureurchien", "skateur");
        if (e.nuit) presses.remove("ecureuil"); if (tard) { presses.clear(); add(presses, neige || pluie ? "chat" : "skateur", "raton"); }
        files = new File[]{file(pietons, 0, false, etroit ? 8000 : 13000, base + 3), file(pietons, 1, true, etroit ? 9000 : 15000, base + 2), file(presses, 2, false, etroit ? 4000 : 6500, base + 4), file(autos, 3, true, etroit ? 3600 : 5600, base + (rue > 18 ? 11 : 7)), file(autos, 4, false, etroit ? 3200 : 5000, base + rue - 4)};
    }
    private static void add(List<String> l, String... s) { for (String q : s) l.add(q); }
    private File file(List<String> l, int n, boolean gauche, int duree, int sol) {
        File f = new File(); f.gauche = gauche; f.duree = duree; f.sol = sol; f.qui = new Passant[PAR_FILE]; int depart = (int) (Scene.hash(hasard * 97 + n * 3.7) * l.size());
        for (int i = 0; i < PAR_FILE; i++) f.qui[i] = fais(l.get((depart + i) % l.size()), n * 10 + i + (int) (hasard * 50), gauche); return f;
    }

    /** Pour l'app et la démo : pose les passants à l'instant t (ms) sur l'image fine de la scène. Le widget, lui, les fait glisser tout seul. */
    public void dessine(int[] o, int W, int bas, long temps) {
        int[] ordre = {1, 0, 2, 3, 4};
        for (int n : ordre) {
            File f = files[n]; long cycle = temps + (n * 2700L) + f.duree; int c = (int) (cycle / f.duree % (PAR_FILE * 2)); if (c % 2 == 0) continue;
            Passant p = f.qui[c / 2]; double u = cycle % f.duree / (double) f.duree; int x = (int) Math.round(-p.w + u * (W + p.w)); if (f.gauche) x = W - p.w - x; int[] m = p.img[(int) (temps / 130 % 4)];
            for (int j = 0; j < p.h; j++) { int y = 2 * (f.sol + 1) - p.h + j; if (y < 0 || y >= bas) continue; for (int i = 0; i < p.w; i++) { int X = x + i, v = m[j * p.w + i], al = v >>> 24; if (al == 0 || X < 0 || X >= W) continue; int k = y * W + X; o[k] = al == 255 ? v : 0xff000000 | Scene.mix(o[k] & 0xffffff, v & 0xffffff, al / 255.0); } }
        }
    }

    // ---------- pinceaux ----------
    private int T(int c) { double k = d.nuit ? .56 : sombre ? .78 : 1; int o = 0; for (int s = 16; s >= 0; s -= 8) { double v = (c >> s & 255) * k * (d.nuit && s > 0 ? .92 : 1) + (d.nuit ? s == 0 ? 26 : 10 : 0); o |= (int) Math.min(255, v) << s; } return o; }
    private void px(int x, int y, int c) { if (x >= 0 && y >= 0 && x < L && y < A) t[y * L + x] = 0xff000000 | T(c); }
    private void lum(int x, int y, int c) { if (x >= 0 && y >= 0 && x < L && y < A) t[y * L + x] = 0xff000000 | c; }
    private void voile(int x, int y, int c, int a) { if (x >= 0 && y >= 0 && x < L && y < A && t[y * L + x] == 0) t[y * L + x] = a << 24 | c; }
    private void R(int x, int y, int w, int h, int c) { for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) px(x + i, y + j, c); }

    private Passant fais(String nom, int g, boolean gauche) {
        int[] taille = taille(nom); Passant p = new Passant(nom, taille[0], taille[1]); L = p.w; A = p.h;
        for (img = 0; img < 4; img++) {
            t = new int[L * A]; peins(nom, g);
            if (gauche) for (int j = 0; j < A; j++) for (int i = 0; i < L / 2; i++) { int q = t[j * L + i]; t[j * L + i] = t[j * L + L - 1 - i]; t[j * L + L - 1 - i] = q; }
            p.img[img] = scene.accordePassant(Scene.fin(t, L, A));
        }
        return new Passant(p.nom, L * 2, A * 2, p.img);
    }
    private static int[] taille(String n) {
        switch (n) {
            case "auto": case "auto2": case "taxi": return new int[]{42, 13}; case "camion": return new int[]{53, 19}; case "bus": return new int[]{66, 19}; case "deneigeuse": return new int[]{58, 19};
            case "chat": return new int[]{12, 8}; case "raton": return new int[]{13, 8}; case "ecureuil": return new int[]{10, 8}; case "chien": return new int[]{25, 18}; case "coureurchien": return new int[]{24, 18}; case "luge": return new int[]{25, 18}; case "poussette": return new int[]{20, 18};
            case "velo": return new int[]{18, 17}; case "skateur": return new int[]{14, 17}; default: return new int[]{13, 18};
        }
    }
    private void peins(String n, int g) {
        int[] manteaux = {0xc8443a, 0x2f7f9a, 0xe0a030, 0x5a9a4a, 0x8a4aa0, 0xe8e0d0, 0x3a4a78}, autos = {0xd23c32, 0x2f74c8, 0xe8ecf0, 0x3f9a6a, 0xe2a83a, 0x8a93a4}; int m = manteaux[Math.floorMod(g * 3 + 1, 7)], b = manteaux[Math.floorMod(g * 5 + 3, 7)], a = autos[Math.floorMod(g * 5 + 2, 6)];
        switch (n) {
            case "auto": auto(a, false, false); break; case "auto2": auto(a, true, false); break; case "taxi": auto(0xf0f2f4, false, true); break;
            case "camion": camion(a); break; case "bus": bus(); break; case "deneigeuse": deneigeuse(); break;
            case "chat": bete(5, 0x2c2f3c, 0xffe27a, true); break; case "raton": raton(); break; case "ecureuil": ecureuil(); break;
            case "chien": personne(6, m, b, false, false); bete(18, g % 2 == 0 ? 0xc98a4a : 0xf0ece2, 0x1a1a1a, false); laisse(9, 11, 16, 13); break;
            case "coureurchien": personne(6, m, b, true, false); bete(17, 0x6a4a34, 0x1a1a1a, false); laisse(9, 10, 15, 13); break;
            case "luge": personne(18, m, b, false, false); laisse(10, 14, 15, 11); R(0, 16, 10, 1, 0xb0703a); px(10, 15, 0xb0703a); R(1, 17, 9, 1, 0x7a4a2a); R(3, 12, 4, 4, b); R(4, 9, 3, 3, 0xf2c8a0); R(4, 8, 3, 1, m); px(5, 7, 0xffffff); break;
            case "poussette": personne(6, m, b, false, false); R(12, 9, 6, 4, b); R(12, 8, 3, 1, b); R(15, 8, 1, 1, 0xf2c8a0); R(9, 10, 3, 1, 0x444a58); R(12, 13, 6, 1, 0x444a58); px(13, 14 + 1, 0x444a58); roue(13, 16, 1); roue(17, 16, 1); break;
            case "velo": velo(m, b); break; case "skateur": skateur(m, b); break; case "fetard": personne(6, m, b, false, true); break; default: personne(6, m, b, false, n.equals("marcheuse"));
        }
    }
    private void laisse(int x0, int y0, int x1, int y1) { int k = Math.max(1, Math.abs(x1 - x0)); for (int i = 0; i <= k; i++) { int x = x0 + (x1 - x0) * i / k, y = (int) Math.round(y0 + (y1 - y0) * i / (double) k + Math.sin(Math.PI * i / k)); if (x >= 0 && x < L && y < A && t[y * L + x] == 0) px(x, y, 0x3a3f50); } }
    /** Une personne de 12 cases, les pieds en bas ; c : centre. L'habit suit la météo. */
    private void personne(int c, int manteau, int accent, boolean court, boolean cheveux) {
        boolean froid = d.celsius < 6, glisse = glace && !court; int bas = A - 1, saut = court ? (img % 2 == 0 ? 1 : 0) : (img % 2 == 1 ? 0 : 0), y = bas - 3 - saut, jambe = froid ? 0x2a3048 : chaud ? 0xf2c8a0 : 0x3a4a70, soulier = froid ? 0x4a2f22 : 0xf0f0f0;
        int e = glisse ? 2 : img % 2 == 0 ? (court ? 3 : 2) : 0;                 // écart des jambes
        int av = img < 2 ? 1 : -1;
        for (int s = -1; s <= 1; s += 2) { int q = s * av, dx = e == 0 ? (s > 0 ? 1 : 0) : s * e; int tj = s == 1 ? jambe : Scene.mix(jambe, 0x10142c, .3); px(c + (dx > 0 ? 1 : 0), y, tj); px(c + (int) Math.round(dx * .5) + (e == 0 ? 0 : s > 0 ? 1 : 0), y + 1, tj); px(c + dx, y + 2, tj); px(c + dx, y + 3 - (court && q < 0 ? 1 : 0), soulier); px(c + dx + 1, y + 3 - (court && q < 0 ? 1 : 0), soulier); }
        int hb = froid ? 6 : 5, lb = froid ? 5 : 4, x0 = c - 1 - (froid ? 1 : 0); R(x0, y - hb, lb, hb, manteau); R(x0, y - hb, 1, hb, Scene.mix(manteau, 0x10142c, .35)); if (!froid) R(x0, y - 1, lb, 1, 0x39466a);
        int bras = img % 2 == 1 ? 0 : av; int tb = chaud ? 0xf2c8a0 : Scene.mix(manteau, 0xffffff, .22);
        boolean para = pluie && !court; if (para || glisse && !para) { R(c + 2, y - hb + 1, 2, 1, tb); } else { px(c + (bras > 0 ? 1 : 0), y - hb + 1, tb); px(c + bras + (bras > 0 ? 1 : 0), y - hb + 2, tb); px(c + bras * 2 + (bras > 0 ? 1 : 0), y - hb + 3, froid ? accent : 0xf2c8a0); }
        int h = y - hb - 3; R(c - 1, h, 4, 3, 0xf2c8a0); px(c + 2, h + 1, 0x2a1c1c);
        if (froid) { R(c - 1, h - 1, 4, 2, accent); R(c - 1, h, 4, 1, Scene.mix(accent, 0xffffff, .45)); px(c, h - 2, 0xffffff); px(c + 1, h - 2, 0xffffff); R(c - 1, h + 3, 4, 1, accent); int v = d.vent > 20 ? 3 : 2; for (int i = 0; i < v; i++) px(c - 2 - i, h + 3 + (img + i) % 2, accent); }
        else { int ch = accent == 0xe8e0d0 ? 0xd9a650 : 0x4a2f22; R(c - 1, h - 1, 4, 1, ch); R(c - 1, h, 1, cheveux ? 4 : 2, ch); if (cheveux) px(c - 2, h + 2 + img % 2, ch); }
        if (para) { int p = Math.max(1, h - 3); R(c - 3, p, 9, 1, accent); R(c - 2, p - 1, 7, 1, Scene.mix(accent, 0xffffff, .3)); for (int i = -4; i <= 6; i += 2) px(c + i, p + 1, accent); for (int j = p + 1; j < y - hb + 2; j++) px(c + 4, j, 0x5a6278); }
    }
    private void bete(int c, int poil, int oeil, boolean chat) {
        int bas = A - 1, q = img % 2, f = Scene.mix(poil, 0x10142c, .3); R(c - 3, bas - 4, 6, 3, poil); R(c + 2, bas - 6, 3, 3, poil); px(c + 2, bas - 7, f); px(c + 4, bas - 7, chat ? f : poil); if (chat) lum(c + 4, bas - 5, d.nuit ? oeil : T(oeil)); else { px(c + 3, bas - 5, 0x1a1a1a); px(c + 5, bas - 4, poil); px(c + 5, bas - 5, 0x1a1a1a); }
        px(c - 3 + q, bas - 1, poil); px(c - 3 + q, bas, f); px(c - 1 - q, bas - 1, f); px(c - 1 - q, bas, f); px(c + 1 + q, bas - 1, poil); px(c + 1 + q, bas, f); px(c + 3 - q, bas - 1, f); px(c + 3 - q, bas, f);
        if (chat) { px(c - 4, bas - 5, poil); px(c - 5, bas - 6, poil); px(c - 5 + q, bas - 7, poil); } else { px(c - 4, bas - 5, poil); px(c - 5 + q, bas - 6, poil); }
    }
    private void raton() { bete(6, 0x7a8090, 0xffffff, true); int b = A - 1; for (int i = 0; i < 5; i++) { px(1 + i / 2, b - 4 - i / 2, i % 2 == 0 ? 0x2a2e3a : 0xb8bcc8); } R(8, b - 5, 3, 1, 0x1c1f2a); lum(10, b - 5, d.nuit ? 0xfff2a8 : T(0xffffff)); px(11, b - 4, 0x1c1f2a); }
    private void ecureuil() { int b = A - 1, q = img % 2, c = 0x8a5a3a; if (q == 0) { R(3, b - 3, 4, 2, c); R(7, b - 5, 2, 2, c); px(2, b, c); px(8, b - 1, c); R(0, b - 5, 2, 3, 0xb0805a); px(2, b - 3, 0xb0805a); } else { R(3, b - 4, 4, 2, c); R(7, b - 6, 2, 2, c); px(4, b - 1, c); px(6, b - 1, c); R(0, b - 6, 3, 2, 0xb0805a); px(2, b - 4, 0xb0805a); } px(8, b - 5 - q, 0x1a1a1a); }
    private void roue(int x, int y, int r) { if (r == 1) { px(x, y, 0x20242e); px(x + 1, y, 0x20242e); px(x, y + 1, 0x20242e); px(x + 1, y + 1, img % 2 == 0 ? 0x9098a8 : 0x20242e); return; } for (int j = -r; j <= r; j++) for (int i = -r; i <= r; i++) { double q = Math.hypot(i, j); if (q <= r + .3) px(x + i, y + j, q < 1.2 ? 0xc8ced8 : 0x1c2029); } int[][] ray = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}}; px(x + ray[img][0], y + ray[img][1], 0x5a6272); }
    private void velo(int m, int b) {
        int s = A - 1; for (int[] c : new int[][]{{3, s - 3}, {13, s - 3}}) { for (int k = 0; k < 16; k++) { double an = k * Math.PI / 8; px((int) Math.round(c[0] + Math.cos(an) * 3), (int) Math.round(c[1] + Math.sin(an) * 3), 0x20242e); } double an = img * Math.PI / 4; for (int k = -2; k <= 2; k++) px((int) Math.round(c[0] + Math.cos(an) * k), (int) Math.round(c[1] + Math.sin(an) * k), 0x9aa2b2); }
        for (int i = 0; i <= 5; i++) { px(3 + i, s - 3 - i * 3 / 5, b); px(8 + i / 2, s - 3 - i / 2, b); px(6 + i, s - 6, b); } px(12, s - 7, 0x444a58); px(12, s - 6, 0x444a58); px(13, s - 8, 0x444a58);
        int pd = img % 2; px(7, s - 6, 0x2a3048); px(8, s - 5 + pd, 0x2a3048); px(8, s - 4 + pd, 0x2a3048); px(9, s - 3 + pd, 0xf0f0f0); R(5, s - 11, 4, 4, m); px(6, s - 7, 0x2a3048); px(9, s - 10, m); px(10, s - 9, 0xf2c8a0); px(11, s - 8, 0xf2c8a0); R(7, s - 14, 3, 3, 0xf2c8a0); R(6, s - 15, 4, 2, b); px(5, s - 14, b); if (sombre) { lum(14, s - 8, 0xfff6c0); lum(0, s - 6, 0xff4030); }
    }
    private void skateur(int m, int b) {
        int s = A - 1; boolean pousse = img < 2; R(1, s - 2, 11, 1, b); px(0, s - 3, b); px(12, s - 3, b); px(3, s - 1, 0xf0ead8); px(9, s - 1, 0xf0ead8); if (img % 2 == 0) { px(2, s - 1, 0x5a6272); px(10, s - 1, 0x5a6272); }
        px(8, s - 3, 0xf0f0f0); px(9, s - 3, 0xf0f0f0); px(7, s - 4, 0x3a4a70); px(8, s - 4, 0x3a4a70); px(7, s - 5, 0x3a4a70);
        if (pousse) { px(5, s - 5, 0x3a4a70); px(4, s - 4, 0x3a4a70); px(3, s - 3 + img, 0x3a4a70); px(2, s - 2 + img, 0xf0f0f0); } else { px(5, s - 5, 0x3a4a70); px(4, s - 4, 0x3a4a70); px(4, s - 3, 0xf0f0f0); px(3, s - 3, 0xf0f0f0); }
        int y = s - 6 + (pousse ? 0 : 1); R(5, y - 4, 4, 5, m); px(9, y - 3, m); px(10, y - 3 + img % 2, 0xf2c8a0); px(4, y - 3, m); px(3, y - 3 - (pousse ? 0 : 1), 0xf2c8a0); R(6, y - 7, 3, 3, 0xf2c8a0); R(5, y - 8, 4, 2, b); px(4, y - 7, b); px(8, y - 6, 0x2a1c1c);
    }
    private void phares(int x, int y, int l) { lum(x, y, sombre || pluie ? 0xfffbd8 : T(0xf6f0d0)); lum(x, y + 1, sombre || pluie ? 0xffe9a0 : T(0xe8dcae)); if (sombre) for (int i = 1; i <= l; i++) for (int j = -i / 4; j <= 1 + i / 3; j++) voile(x + i, y + j, 0xffeaa0, Math.max(20, 120 - i * 8)); }
    private void toitBlanc(int x, int y, int w) { if (!neige) return; R(x, y - 1, w, 1, 0xffffff); }
    private void auto(int c, boolean familiale, boolean taxi) {
        int s = A - 1, f = Scene.mix(c, 0x10142c, .32), cl = Scene.mix(c, 0xffffff, .35), v = sombre ? 0x2a3658 : 0x9fc6e0; int arr = familiale ? 2 : 6;
        R(1, s - 6, 27, 4, c); R(0, s - 5, 29, 3, c); R(1, s - 6, 26, 1, cl); R(0, s - 3, 29, 1, f); for (int j = 0; j < 4; j++) R(arr + (familiale ? 0 : 1) - Math.min(j, 1) + (3 - j > 2 ? 0 : 0), s - 10 + j, (familiale ? 17 : 12) + j, 1, j == 0 ? cl : c);
        R(arr + 2, s - 9, familiale ? 6 : 4, 3, v); R(arr + (familiale ? 9 : 7), s - 9, familiale ? 6 : 5, 3, v); px(arr + (familiale ? 15 : 12), s - 7, v); px(arr + 2, s - 9, 0xe8f4fc); px(arr + (familiale ? 9 : 7), s - 9, 0xe8f4fc);
        R(14, s - 5, 1, 2, f); R(16, s - 5, 2, 1, f); roue(6, s - 2, 2); roue(22, s - 2, 2); toitBlanc(arr + 1, s - 10, familiale ? 17 : 12); if (neige) R(22, s - 7, 5, 1, 0xffffff);
        if (taxi) { R(arr + 5, s - 12, 5, 2, 0x20242e); for (int i = 0; i < 5; i++) lum(arr + 5 + i, s - 12, sombre ? 0xffe27a : T(0xf0c454)); for (int i = 0; i < 27; i += 2) px(1 + i, s - 4, 0x20242e); }
        lum(0, s - 5, sombre ? 0xff4a3a : T(0xc83a30)); phares(28, s - 5, 12);
    }
    private void camion(int c) {
        int s = A - 1; R(0, s - 16, 26, 14, 0xf0ece0); R(0, s - 16, 26, 1, 0xffffff); R(0, s - 7, 26, 3, c); R(0, s - 3, 38, 1, 0x3a4050); R(4, s - 13, 14, 4, Scene.mix(c, 0xffffff, .55)); for (int i = 0; i < 4; i++) R(6 + i * 3, s - 12, 2, 2, c); R(25, s - 16, 1, 13, 0xc8c2b4);
        R(27, s - 12, 9, 10, c); R(27, s - 12, 7, 1, Scene.mix(c, 0xffffff, .35)); R(36, s - 7, 3, 5, c); R(30, s - 11, 5, 4, sombre ? 0x2a3658 : 0x9fc6e0); px(35, s - 8, sombre ? 0x2a3658 : 0x9fc6e0); R(29, s - 6, 2, 1, 0x20242e); roue(7, s - 2, 2); roue(32, s - 2, 2); toitBlanc(0, s - 16, 26); lum(0, s - 4, sombre ? 0xff4a3a : T(0xc83a30)); phares(39, s - 5, 12);
    }
    private void bus() {
        int s = A - 1, b = 0x1f7fc4; R(0, s - 15, 52, 13, 0xf2f5f8); R(0, s - 15, 52, 2, b); R(0, s - 6, 52, 4, b); R(0, s - 3, 52, 1, 0x155a90); int v = sombre ? 0xffe6a0 : 0x9fc6e0;
        for (int i = 0; i < 6; i++) { for (int j = 0; j < 5; j++) for (int k = 0; k < 6; k++) { if (sombre) lum(2 + i * 7 + k, s - 12 + j, v); else px(2 + i * 7 + k, s - 12 + j, v); } if (i % 2 == 0 || i == 3) { R(4 + i * 7, s - 10, 2, 3, 0x3a4a70); R(4 + i * 7, s - 12 + 1, 2, 1, 0x5a3a2a); } }
        R(44, s - 12, 4, 9, sombre ? 0x7a8ab0 : 0xb8d8ec); R(46, s - 12, 1, 9, 0x2a3048); R(49, s - 12, 3, 6, sombre ? 0x2a3658 : 0x9fc6e0); for (int i = 0; i < 7; i++) lum(41 + i, s - 14, img < 2 == (i % 2 == 0) ? 0xffb43a : T(0x7a5a20)); roue(9, s - 2, 2); roue(39, s - 2, 2); toitBlanc(0, s - 15, 52); lum(0, s - 4, sombre ? 0xff4a3a : T(0xc83a30)); phares(52, s - 5, 12);
    }
    private void deneigeuse() {
        int s = A - 1, c = 0xf0a020, f = 0xb86c10; R(4, s - 11, 20, 8, c); R(4, s - 11, 20, 1, 0xffd070); R(6, s - 13, 16, 2, neige ? 0xffffff : 0xc8ced8); R(4, s - 4, 34, 2, 0x3a4050); for (int i = 0; i < 4; i++) R(8 + i * 4, s - 10, 1, 6, f);
        R(26, s - 14, 9, 11, c); R(26, s - 14, 8, 1, 0xffd070); R(29, s - 13, 6, 4, sombre ? 0x2a3658 : 0x9fc6e0); R(35, s - 8, 5, 5, c); R(40, s - 5, 3, 1, 0x3a4050); for (int j = 0; j < 8; j++) { int x = 43 + (j < 3 ? 1 : j > 5 ? 2 : 0); R(x, s - 8 + j, 2, 1, j % 3 == 0 ? 0xe8ecf4 : 0x9aa4b8); }
        lum(29, s - 16, img < 2 ? 0xffd23a : 0xff8a1a); lum(30, s - 16, img < 2 ? 0xffe88a : 0xff8a1a); lum(29, s - 15, 0xff9a1a); lum(30, s - 15, 0xff9a1a); if (img < 2) for (int i = -3; i <= 4; i++) for (int j = -2; j <= 1; j++) voile(29 + i, s - 16 + j, 0xffc040, 90);
        if (neige) for (int i = 0; i < 16; i++) { double h = Scene.hash(i * 3.3 + img * 7.1), q = Scene.hash(i * 1.7 + img * 2.9); px(45 + (int) (h * 10), s - (int) (q * q * 9), h > .5 ? 0xffffff : 0xdce8f8); } for (int i = 0; i < 4; i++) px((int) (Scene.hash(i * 5.1 + img) * 4), s - i % 2 - (int) (Scene.hash(i + img * 3) * 2), 0xe8ecf4);
        roue(9, s - 2, 2); roue(17, s - 2, 2); roue(33, s - 2, 2); phares(40, s - 7, 3);
    }
}
