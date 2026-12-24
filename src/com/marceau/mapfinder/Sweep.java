package com.marceau.mapfinder;

import java.util.ArrayList;
import java.util.List;

/** Balayage d'une zone, pavé par pavé, à partir de tuiles de carte Web Mercator 256×256. */
public class Sweep {
    public static final int TILE = 256, BLOCK = 6, MAX_TILES = 20000, KEEP = 50;

    public interface Source {
        /** Pixels ARGB de la tuile, ou null si elle est indisponible. */
        int[] tile(int z, int x, int y);
    }

    public interface Progress {
        /** Appelé après chaque pavé ; renvoie false pour arrêter. */
        boolean block(int done, int total, List<Found> best, int missing);
    }

    public static class Found {
        public final double x, y, size, score; // pixels globaux au zoom choisi
        public final double lat, lon;
        public final int[] pixels; // extrait 64×64 pour comparer à l'œil
        public Found(double score, double lat, double lon, int[] pixels) { // résultat relu du disque
            this.x = this.y = this.size = 0;
            this.score = score; this.lat = lat; this.lon = lon; this.pixels = pixels;
        }
        Found(double x, double y, double size, double score, int z, int[] pixels) {
            this.x = x; this.y = y; this.size = size; this.score = score; this.pixels = pixels;
            double world = TILE * (double) (1 << z);
            lon = (x + size / 2) / world * 360 - 180;
            lat = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * (y + size / 2) / world))));
        }
    }

    /** Rectangle de tuiles {x0, y0, x1, y1} couvrant le rayon autour du point. */
    public static int[] tiles(double lat, double lon, double radiusKm, int z) {
        double dLat = radiusKm / 111.32;
        double dLon = radiusKm / (111.32 * Math.cos(Math.toRadians(lat)));
        return new int[] { tileX(lon - dLon, z), tileY(lat + dLat, z),
                tileX(lon + dLon, z), tileY(lat - dLat, z) };
    }

    static int tileX(double lon, int z) {
        return (int) Math.floor((lon + 180) / 360 * (1 << z));
    }

    static int tileY(double lat, int z) {
        return (int) Math.floor((1 - Matcher.merc(lat) / Math.PI) / 2 * (1 << z));
    }

    public static int count(int[] r) {
        return (r[2] - r[0] + 1) * (r[3] - r[1] + 1);
    }

    public static List<Found> run(float[][] patch, int[] r, int z, Source source, Progress progress)
            throws Exception {
        List<Found> best = new ArrayList<Found>();
        int step = BLOCK - 1; // une tuile de recouvrement entre pavés
        int nx = Math.max(1, (r[2] - r[0] + step - 1) / step);
        int ny = Math.max(1, (r[3] - r[1] + step - 1) / step);
        int done = 0, missing = 0;
        for (int by = 0; by < ny; by++) {
            for (int bx = 0; bx < nx; bx++) {
                int tx = r[0] + bx * step, ty = r[1] + by * step;
                int cols = Math.min(BLOCK, r[2] - tx + 1), rows = Math.min(BLOCK, r[3] - ty + 1);
                int w = cols * TILE, h = rows * TILE;
                int[] img = new int[w * h]; // les tuiles manquantes restent unies, donc ignorées
                for (int j = 0; j < rows; j++)
                    for (int i = 0; i < cols; i++) {
                        int[] t = source.tile(z, tx + i, ty + j);
                        if (t == null) { missing++; continue; }
                        for (int line = 0; line < TILE; line++)
                            System.arraycopy(t, line * TILE, img, (j * TILE + line) * w + i * TILE, TILE);
                    }
                Matcher.Result res = Matcher.find(patch, img, w, h);
                for (Matcher.Hit m : res.hits)
                    add(best, new Found(tx * (double) TILE + m.x, ty * (double) TILE + m.y,
                            m.size, m.score, z, crop(img, w, m)));
                if (!progress.block(++done, nx * ny, new ArrayList<Found>(best), missing)) return best;
            }
        }
        return best;
    }

    static int[] crop(int[] img, int w, Matcher.Hit m) {
        int h = img.length / w;
        int[] out = new int[64 * 64];
        for (int j = 0; j < 64; j++)
            for (int i = 0; i < 64; i++) {
                int x = Math.min(w - 1, (int) (m.x + (i + 0.5) * m.size / 64));
                int y = Math.min(h - 1, (int) (m.y + (j + 0.5) * m.size / 64));
                out[j * 64 + i] = img[y * w + x] | 0xff000000;
            }
        return out;
    }

    /** Garde les meilleurs endroits distincts, classés. */
    static void add(List<Found> best, Found f) {
        for (int i = 0; i < best.size(); i++) {
            Found o = best.get(i);
            double d = Math.max(o.size, f.size);
            if (Math.abs(o.x - f.x) <= d && Math.abs(o.y - f.y) <= d) {
                if (f.score <= o.score) return;
                best.remove(i--);
            }
        }
        int at = 0;
        while (at < best.size() && best.get(at).score >= f.score) at++;
        best.add(at, f);
        if (best.size() > KEEP) best.remove(KEEP);
    }
}
