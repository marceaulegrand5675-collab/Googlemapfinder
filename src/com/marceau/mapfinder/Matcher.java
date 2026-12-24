package com.marceau.mapfinder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Callable;

/** Recherche d'une vignette 14x14 dans une grande carte (corrélation normalisée, plusieurs échelles). */
public class Matcher {
    /** Côté de la vignette : sa taille réelle si elle est carrée (8 à 32), sinon 14. */
    public static int side(int w, int h) {
        return w == h && w >= 8 && w <= 32 ? w : 14;
    }

        static final int MAX_SIZE = 112;
    static final int KEEP = 40;
    public static final int MAX_HITS = 10;
    public static final double MIN_SCORE = 0.60;

    public static class Hit {
        public final double x, y, size, score;
        Hit(double x, double y, double size, double score) {
            this.x = x; this.y = y; this.size = size; this.score = score;
        }
    }

    public static class Result {
        public final List<Hit> hits = new ArrayList<Hit>(); // endroits distincts, du meilleur au moins bon
    }

    /** Images intégrales RGB : moyenne d'un rectangle en temps constant. */
    static class Integral {
        final int w, h;
        final int[][] s;
        Integral(int[] argb, int w, int h) {
            this.w = w; this.h = h;
            s = new int[3][(w + 1) * (h + 1)];
            for (int c = 0; c < 3; c++) {
                int shift = 16 - 8 * c;
                for (int y = 0; y < h; y++) {
                    int row = 0;
                    for (int x = 0; x < w; x++) {
                        row += (argb[y * w + x] >> shift) & 255;
                        s[c][(y + 1) * (w + 1) + x + 1] = s[c][y * (w + 1) + x + 1] + row;
                    }
                }
            }
        }
        private double at(int[] a, double x, double y) {
            int x0 = Math.min((int) x, w - 1), y0 = Math.min((int) y, h - 1);
            double fx = x - x0, fy = y - y0;
            int i = y0 * (w + 1) + x0;
            double top = a[i] + fx * (a[i + 1] - a[i]);
            double bot = a[i + w + 1] + fx * (a[i + w + 2] - a[i + w + 1]);
            return top + fy * (bot - top);
        }
        float mean(int c, double x0, double y0, double x1, double y1) {
            int[] a = s[c];
            return (float) ((at(a, x1, y1) - at(a, x0, y1) - at(a, x1, y0) + at(a, x0, y0))
                    / ((x1 - x0) * (y1 - y0)));
        }
    }

    /** Vignette centrée par canal et de norme 1. Renvoie null si l'image est quasi unie. */
    static float[][] prepare(int[] argb, int w, int h) {
        int N = side(w, h);
        Integral in = new Integral(argb, w, h);
        float[][] p = new float[3][N * N];
        double energy = 0;
        for (int c = 0; c < 3; c++) {
            double sum = 0;
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    p[c][j * N + i] = in.mean(c, i * (double) w / N, j * (double) h / N,
                            (i + 1) * (double) w / N, (j + 1) * (double) h / N);
                    sum += p[c][j * N + i];
                }
            for (int k = 0; k < N * N; k++) {
                p[c][k] -= sum / (N * N);
                energy += p[c][k] * p[c][k];
            }
        }
        if (energy / (3 * N * N) < 9) return null;
        float norm = (float) Math.sqrt(energy);
        for (int c = 0; c < 3; c++)
            for (int k = 0; k < N * N; k++) p[c][k] /= norm;
        return p;
    }

    /** Score d'une fenêtre 14x14 lue dans les plans img (largeur w) à la position off. */
    static double score(float[][] p, float[][] img, int w, int off) {
        int N = (int) Math.round(Math.sqrt(p[0].length));
        double num = 0, var = 0;
        for (int c = 0; c < 3; c++) {
            float[] a = img[c], q = p[c];
            float sum = 0, sq = 0, dot = 0;
            for (int j = 0; j < N; j++) {
                int o = off + j * w;
                for (int i = 0; i < N; i++) {
                    float v = a[o + i];
                    sum += v;
                    sq += v * v;
                    dot += v * q[j * N + i];
                }
            }
            num += dot;
            var += sq - sum * (double) sum / (N * N);
        }
        return var < 3 * N * N * 4 ? -1 : num / Math.sqrt(var);
    }

    static void keep(List<Hit> top, Hit h) {
        for (int i = 0; i < top.size(); i++) {
            Hit o = top.get(i);
            if (Math.abs(o.x - h.x) < h.size / 2 && Math.abs(o.y - h.y) < h.size / 2) {
                if (h.score > o.score) top.set(i, h);
                return;
            }
        }
        if (top.size() < KEEP) { top.add(h); return; }
        int worst = 0;
        for (int i = 1; i < top.size(); i++)
            if (top.get(i).score < top.get(worst).score) worst = i;
        if (h.score > top.get(worst).score) top.set(worst, h);
    }

    static List<Hit> scan(float[][] p, Integral in, double size) {
        int N = (int) Math.round(Math.sqrt(p[0].length));
        double step = size / N;
        int w = (int) (in.w / step), h = (int) (in.h / step);
        List<Hit> top = new ArrayList<Hit>();
        if (w < N || h < N) return top;
        float[][] img = new float[3][w * h];
        for (int c = 0; c < 3; c++)
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    img[c][y * w + x] = in.mean(c, x * step, y * step,
                            Math.min(in.w, (x + 1) * step), Math.min(in.h, (y + 1) * step));
        double floor = -1;
        for (int y = 0; y <= h - N; y++)
            for (int x = 0; x <= w - N; x++) {
                double s = score(p, img, w, y * w + x);
                if (s > floor) {
                    keep(top, new Hit(x * step, y * step, size, s));
                    if (top.size() == KEEP) {
                        floor = 1;
                        for (Hit t : top) floor = Math.min(floor, t.score);
                    }
                }
            }
        return top;
    }

    static Hit refine(float[][] p, Integral in, Hit seed) {
        int N = (int) Math.round(Math.sqrt(p[0].length));
        Hit best = seed;
        float[][] win = new float[3][N * N];
        double r = seed.size / N;
        for (double k = 0.97; k <= 1.0301; k += 0.01) {
            double size = seed.size * k, step = size / N;
            for (double dy = -r; dy <= r + 1e-9; dy += r / 6)
                for (double dx = -r; dx <= r + 1e-9; dx += r / 6) {
                    double x = seed.x + dx, y = seed.y + dy;
                    if (x < 0 || y < 0 || x + size > in.w || y + size > in.h) continue;
                    for (int c = 0; c < 3; c++)
                        for (int j = 0; j < N; j++)
                            for (int i = 0; i < N; i++)
                                win[c][j * N + i] = in.mean(c, x + i * step, y + j * step,
                                        x + (i + 1) * step, y + (j + 1) * step);
                    double s = score(p, win, N, 0);
                    if (s > best.score) best = new Hit(x, y, size, s);
                }
        }
        return best;
    }

    public static Result find(final float[][] p, int[] map, int w, int h) throws Exception {
        final Integral in = new Integral(map, w, h);
        int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Hit> all = new ArrayList<Hit>();
        try {
            List<Future<List<Hit>>> jobs = new ArrayList<Future<List<Hit>>>();
            for (double s = Math.round(Math.sqrt(p[0].length)); s <= MAX_SIZE; s *= 1.05) {
                final double size = s;
                jobs.add(pool.submit(new Callable<List<Hit>>() {
                    public List<Hit> call() { return scan(p, in, size); }
                }));
            }
            for (Future<List<Hit>> f : jobs) all.addAll(f.get());
        } finally {
            pool.shutdown();
        }
        Comparator<Hit> byScore = new Comparator<Hit>() {
            public int compare(Hit a, Hit b) { return Double.compare(b.score, a.score); }
        };
        Collections.sort(all, byScore);
        List<Hit> refined = new ArrayList<Hit>();
        for (int i = 0; i < Math.min(150, all.size()); i++) refined.add(refine(p, in, all.get(i)));
        Collections.sort(refined, byScore);
        Result res = new Result();
        refined.addAll(all);
        Collections.sort(refined, byScore);
        for (Hit o : refined) {
            if (res.hits.size() == MAX_HITS || o.score < MIN_SCORE) break;
            boolean distinct = true;
            for (Hit k : res.hits) {
                double d = Math.max(k.size, o.size);
                if (Math.abs(o.x + o.size / 2 - k.x - k.size / 2) <= d
                        && Math.abs(o.y + o.size / 2 - k.y - k.size / 2) <= d) distinct = false;
            }
            if (distinct) res.hits.add(o);
        }
        return res;
    }

    /** Position GPS du point (fx, fy) (entre 0 et 1) d'une carte nord en haut, projection Web Mercator. */
    public static double[] gps(double latTop, double lonLeft, double latBottom, double lonRight,
                               double fx, double fy) {
        double a = merc(latTop), b = merc(latBottom);
        double lat = Math.toDegrees(2 * Math.atan(Math.exp(a + fy * (b - a))) - Math.PI / 2);
        double span = lonRight - lonLeft;
        if (span < 0) span += 360;
        double lon = lonLeft + fx * span;
        if (lon > 180) lon -= 360;
        return new double[] { lat, lon };
    }

    static double merc(double lat) {
        return Math.log(Math.tan(Math.PI / 4 + Math.toRadians(lat) / 2));
    }
}
