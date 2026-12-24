package ca.hucky.meteomtl;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.os.Build;
import java.util.List;

/** Des calques de la scène aux images du téléphone. Les pixels ne sont jamais lissés, les textes le sont. */
final class Peintre {
    private static Typeface maigre, grasse;
    private static synchronized Typeface police(Context c, boolean gras) {
        if (maigre == null) { maigre = c.getResources().getFont(R.font.figtree_500); grasse = c.getResources().getFont(R.font.figtree_600); }
        return gras ? grasse : maigre;
    }
    /** Un calque transparent et sa place, en cases fines. */
    static final class Calque { Bitmap image; int x, y, w, h; }

    static Bitmap agrandis(int[] p, int w, int h, int k, Bitmap.Config f) {
        Bitmap b = Bitmap.createBitmap(w * k, h * k, f); int W = w * k; int[] rang = new int[W * k];
        for (int y = 0; y < h; y++) { for (int x = 0; x < W; x++) rang[x] = p[y * w + x / k]; for (int j = 1; j < k; j++) System.arraycopy(rang, 0, rang, j * W, W); b.setPixels(rang, 0, W, 0, y * k, W, k); }
        return b;
    }
    /** Avant Android 12, c'est à nous d'arrondir les coins du widget. */
    static boolean coins() { return Build.VERSION.SDK_INT < 31; }
    private static Bitmap opaque(Scene s, int[] p, int depuis, int h, int k, float rayon) {
        Bitmap b = agrandis(p, s.L2, h, k, rayon > 0 ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
        if (rayon > 0) { Path f = new Path(); f.setFillType(Path.FillType.INVERSE_WINDING); f.addRoundRect(0, -depuis * k, s.L2 * k, (s.A2 - depuis) * k, rayon * k, rayon * k, Path.Direction.CW); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); q.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR)); new Canvas(b).drawPath(f, q); }
        return b;
    }
    /** rayon : coins arrondis en cases fines, 0 si le téléphone s'en charge. */
    static Bitmap image(Scene s, int etape, int k, float rayon) { return opaque(s, s.image(etape), 0, s.hautAnime(), k, rayon); }
    static Bitmap bande(Context c, Scene s, int k, float rayon) {
        int h = s.hautAnime(); if (h >= s.A2) return null; Bitmap b = opaque(s, s.bande(), h, s.A2 - h, k, rayon); ecris(c, new Canvas(b), s.textesBande(), 0, 0, k); return b;
    }
    /** Les chiffres et le ressenti, au-dessus de la pluie et de la neige. */
    static Calque dessus(Context c, Scene s, int k) {
        int[] z = s.zoneChiffres(), p = s.chiffresSeuls(); List<Scene.Texte> l = s.textesCiel(); double x0 = z[0], y0 = z[1], x1 = z[0] + z[2], y1 = z[1] + z[3];
        for (Scene.Texte t : l) { double w = pinceau(c, t, 1).measureText(t.s), g = t.x - (t.al == 1 ? w / 2 : t.al == 2 ? w : 0); x0 = Math.min(x0, g - 4); x1 = Math.max(x1, g + w + 6); y0 = Math.min(y0, t.y - t.t - 2); y1 = Math.max(y1, t.y + t.t * .4 + 3); }
        Calque q = new Calque(); q.x = (int) Math.max(0, Math.floor(x0)); q.y = (int) Math.max(0, Math.floor(y0)); q.w = (int) Math.min(s.L2, Math.ceil(x1)) - q.x; q.h = (int) Math.min(s.hautAnime(), Math.ceil(y1)) - q.y; q.image = Bitmap.createBitmap(q.w * k, q.h * k, Bitmap.Config.ARGB_8888);
        Canvas v = new Canvas(q.image); v.drawBitmap(agrandis(p, z[2], z[3], k, Bitmap.Config.ARGB_8888), (z[0] - q.x) * k, (z[1] - q.y) * k, null); ecris(c, v, l, q.x, q.y, k); return q;
    }
    private static Paint pinceau(Context c, Scene.Texte t, int k) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setTypeface(police(c, t.gras)); p.setTextSize(t.t * k); p.setColor(0xff000000 | t.c); p.setTextAlign(t.al == 1 ? Paint.Align.CENTER : t.al == 2 ? Paint.Align.RIGHT : Paint.Align.LEFT); if (t.ombre) p.setShadowLayer(2.2f * k, 0, .8f * k, 0xe00a1024); return p; }
    private static void ecris(Context c, Canvas v, List<Scene.Texte> l, int dx, int dy, int k) { for (Scene.Texte t : l) { Paint p = pinceau(c, t, k); float x = (float) (t.x - dx) * k, y = (float) (t.y - dy) * k; v.drawText(t.s, x, y, p); if (t.ombre) v.drawText(t.s, x, y, p); } }
    /** Une étape de la journée rejouée : décor, chiffres et heure sur la même image. */
    static Bitmap etape(Context c, Scene s, int i, int k, float rayon) { Bitmap b = image(s, i, k, 0); Calque q = dessus(c, s, k); new Canvas(b).drawBitmap(q.image, q.x * k, q.y * k, null); if (rayon == 0) return b; int[] p = new int[b.getWidth() * b.getHeight()]; b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight()); Bitmap o = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888); o.setPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight()); return o; }
    /** Un passant sur fond transparent. La densité dit au téléphone de l'afficher à la taille exacte des cases du décor. */
    static Bitmap passant(Vie.Passant p, int etape, int k, int densite) { Bitmap b = agrandis(p.img[etape], p.w, p.h, k, Bitmap.Config.ARGB_8888); b.setDensity(densite); return b; }
}
