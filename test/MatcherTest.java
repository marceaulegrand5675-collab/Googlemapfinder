import com.marceau.mapfinder.Matcher;
import com.marceau.mapfinder.Sweep;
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
                boolean good = Math.abs(res.hits.get(0).x - x) <= size / 4.0 && Math.abs(res.hits.get(0).y - y) <= size / 4.0;
                if (good) ok++;
                System.out.printf("taille %d : %s score %.3f second %.3f%n", size, good ? "ok " : "RATE", res.hits.get(0).score, second(res));
            }
        }
        BufferedImage other = draw(new Random(99), 200, 200);
        for (int i = 0; i < 6; i++) {
            float[][] p = prepare(scale(other.getSubimage(r.nextInt(150), r.nextInt(150), 42, 42)));
            if (p == null) continue;
            Matcher.Result res = Matcher.find(p, pix, 900, 1400);
            if (res.hits.isEmpty()) continue;
            if (res.hits.get(0).score >= 0.92 && res.hits.get(0).score - second(res) >= 0.04) falseSure++;
            System.out.printf("absent : score %.3f second %.3f%n", res.hits.get(0).score, second(res));
        }
        // Vignette réelle 16x16, collée agrandie (x3) sur la carte : test logiciel, pas une localisation.
        BufferedImage real = javax.imageio.ImageIO.read(new java.io.File("test/vignette16.png"));
        BufferedImage with = draw(new Random(1), 900, 1400);
        Graphics2D g = with.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(real, 300, 500, 48, 48, null);
        g.dispose();
        float[][] q = prepare(real);
        Matcher.Result v = Matcher.find(q, with.getRGB(0, 0, 900, 1400, null, 0, 900), 900, 1400);
        boolean found = Math.abs(v.hits.get(0).x - 300) <= 4 && Math.abs(v.hits.get(0).y - 500) <= 4;
        System.out.printf("vignette16 : %s score %.3f%n", found ? "ok" : "RATE", v.hits.get(0).score);
        if (!found) System.exit(1);
        // Balayage : vignette posée à cheval sur deux tuiles et près d'une limite de pavé.
        final int[] zone = { 100, 200, 110, 207 };
        final BufferedImage world = draw(new Random(5), 11 * 256, 8 * 256);
        Graphics2D gw = world.createGraphics();
        gw.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        gw.drawImage(real, 5 * 256 - 20, 1100, 48, 48, null);
        gw.dispose();
        java.util.List<Sweep.Found> all = Sweep.run(q, zone, 16, new Sweep.Source() {
            public int[] tile(int z, int x, int y) {
                return world.getRGB((x - 100) * 256, (y - 200) * 256, 256, 256, null, 0, 256);
            }
        }, new Sweep.Progress() {
            public boolean block(int d, int t, java.util.List<Sweep.Found> b, int m) { return true; }
        });
        Sweep.Found f = all.get(0);
        boolean swept = Math.abs(f.x - (100 * 256 + 1260)) <= 4 && Math.abs(f.y - (200 * 256 + 1100)) <= 4;
        System.out.printf("balayage : %s score %.3f%n", swept ? "ok" : "RATE", f.score);
        int[] paris = Sweep.tiles(48.8566, 2.3522, 1, 16);
        System.out.println("tuile centre Paris z16 : " + paris[0] + "-" + paris[2] + " / " + paris[1] + "-" + paris[3]);
        if (!swept || paris[0] > 33196 || paris[2] < 33196 || paris[1] > 22546 || paris[3] < 22546) System.exit(1);
        System.out.println("retrouvees " + ok + "/" + total + ", faux positifs surs " + falseSure);
        if (ok < total * 0.8 || falseSure > 0) System.exit(1);
    }
    static double second(Matcher.Result r) {
        return r.hits.size() > 1 ? r.hits.get(1).score : -1;
    }
    static float[][] prepare(BufferedImage b) throws Exception {
        java.lang.reflect.Method m = Matcher.class.getDeclaredMethod("prepare", int[].class, int.class, int.class);
        m.setAccessible(true);
        return (float[][]) m.invoke(null, b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()), b.getWidth(), b.getHeight());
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
