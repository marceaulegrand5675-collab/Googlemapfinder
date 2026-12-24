import com.marceau.mapfinder.Matcher;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Test sur une carte synthétique : des vignettes découpées doivent être retrouvées. */
public class MatcherTest {
    public static void main(String[] args) throws Exception {
        Random r = new Random(1);
        BufferedImage map = draw(r, 900, 1400);
        int ok = 0, total = 0, falseSure = 0;
        int[] pix = map.getRGB(0, 0, 900, 1400, null, 0, 900);
        for (int size : new int[] { 14, 28, 45, 70 }) {
            for (int t = 0; t < 5; ) {
                int x = r.nextInt(900 - size), y = r.nextInt(1400 - size);
                BufferedImage small = scale(map.getSubimage(x, y, size, size));
                float[][] p = prepare(small);
                if (p == null) continue;
                t++; total++;
                Matcher.Result res = Matcher.find(p, pix, 900, 1400);
                boolean good = Math.abs(res.best.x - x) <= size / 4.0 && Math.abs(res.best.y - y) <= size / 4.0;
                if (good) ok++;
                System.out.printf("taille %d : %s score %.3f second %.3f%n", size, good ? "ok " : "RATE", res.best.score, res.second);
            }
        }
        BufferedImage other = draw(new Random(99), 200, 200);
        for (int i = 0; i < 6; i++) {
            float[][] p = prepare(scale(other.getSubimage(r.nextInt(150), r.nextInt(150), 42, 42)));
            if (p == null) continue;
            Matcher.Result res = Matcher.find(p, pix, 900, 1400);
            if (res.best.score >= 0.92 && res.best.score - res.second >= 0.04) falseSure++;
            System.out.printf("absent : score %.3f second %.3f%n", res.best.score, res.second);
        }
        System.out.println("retrouvees " + ok + "/" + total + ", faux positifs surs " + falseSure);
        if (ok < total * 0.8 || falseSure > 0) System.exit(1);
    }
    static float[][] prepare(BufferedImage b) throws Exception {
        java.lang.reflect.Method m = Matcher.class.getDeclaredMethod("prepare", int[].class, int.class, int.class);
        m.setAccessible(true);
        return (float[][]) m.invoke(null, b.getRGB(0, 0, 14, 14, null, 0, 14), 14, 14);
    }
    static BufferedImage scale(BufferedImage src) {
        BufferedImage out = new BufferedImage(14, 14, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src.getScaledInstance(14, 14, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        g.dispose();
        return out;
    }
    static BufferedImage draw(Random r, int w, int h) {
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = b.createGraphics();
        g.setColor(new Color(232, 228, 220));
        g.fillRect(0, 0, w, h);
        Color[] c = { new Color(170, 211, 223), new Color(200, 230, 180), Color.WHITE,
                new Color(252, 214, 110), new Color(210, 200, 190), new Color(120, 120, 130) };
        for (int i = 0; i < w * h / 600; i++) {
            g.setColor(c[r.nextInt(c.length)]);
            if (r.nextBoolean()) g.fillRect(r.nextInt(w), r.nextInt(h), 4 + r.nextInt(30), 4 + r.nextInt(30));
            else {
                g.setStroke(new BasicStroke(2 + r.nextInt(6)));
                int x = r.nextInt(w), y = r.nextInt(h);
                g.drawLine(x, y, x + r.nextInt(120) - 60, y + r.nextInt(120) - 60);
            }
        }
        g.dispose();
        return b;
    }
}
