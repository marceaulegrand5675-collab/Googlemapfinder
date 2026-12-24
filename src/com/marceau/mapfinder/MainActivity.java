package com.marceau.mapfinder;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.util.Locale;
import java.io.IOException;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

public class MainActivity extends Activity {
    private static final int PICK_PATCH = 1, PICK_MAP = 2, MAX_SIDE = 2400;

    private Bitmap patch, map;
    private ImageView patchView, mapView;
    private TextView patchInfo, status, progress;
    private EditText topLeft, bottomRight;
    private Button search, pickPatch, pickMap;
    private LinearLayout links;
    private EditText center, radius;
    private Spinner zoom;
    private Button auto;
    private volatile boolean running, stop;
    private static final int[] ZOOMS = { 17, 16, 15, 14 };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        pickPatch = button(root, "1. Choisir la vignette (14×14 ou 16×16)");
        patchView = new ImageView(this);
        root.addView(patchView, new LinearLayout.LayoutParams(dp(112), dp(112)));
        patchInfo = text(root, "");
        pickMap = button(root, "2. Choisir la carte (capture d'écran)");
        mapView = new ImageView(this);
        mapView.setAdjustViewBounds(true);
        root.addView(mapView, new LinearLayout.LayoutParams(-1, -2));

        text(root, "Facultatif, pour obtenir les coordonnées : GPS des coins de la capture "
                + "(dans Google Maps : appui long, puis copier).");
        topLeft = field(root, "Coin haut gauche : 48.8600, 2.2900");
        bottomRight = field(root, "Coin bas droit : 48.8500, 2.3000");

        search = button(root, "3. Trouver");
        status = text(root, "");
        status.setTextSize(17);
        text(root, "\nOU recherche automatique sur les photos aériennes IGN (France, internet requis). "
                + "Laisse l'appli ouverte pendant la recherche.");
        center = field(root, "Centre : 48.8566, 2.3522");
        radius = field(root, "Rayon en km (ex. 3)");
        radius.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        zoom = new Spinner(this);
        zoom.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[] { "Détail fin (carré de 15 à 90 m)", "Détail moyen (30 à 180 m)",
                        "Large (60 à 360 m)", "Très large (120 à 750 m)" }));
        zoom.setSelection(1);
        root.addView(zoom, new LinearLayout.LayoutParams(-1, -2));
        auto = button(root, "Chercher automatiquement");
        progress = text(root, "");

        links = new LinearLayout(this);
        links.setOrientation(LinearLayout.VERTICAL);
        root.addView(links, new LinearLayout.LayoutParams(-1, -2));

        pickPatch.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pick(PICK_PATCH); }
        });
        pickMap.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pick(PICK_MAP); }
        });
        search.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { search(); }
        });
        auto.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (running) {
                    stop = true;
                    progress.setText("Arrêt à la fin du pavé en cours…");
                } else {
                    sweep();
                }
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        restore();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private Button button(LinearLayout root, String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        root.addView(b, new LinearLayout.LayoutParams(-1, -2));
        return b;
    }

    private TextView text(LinearLayout root, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        root.addView(t);
        return t;
    }

    private EditText field(LinearLayout root, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        root.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private void pick(int code) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, code);
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Bitmap b = load(data.getData());
            status.setText("");
            links.removeAllViews();
            if (code == PICK_PATCH) {
                patch = b;
                BitmapDrawable d = new BitmapDrawable(getResources(), b);
                d.setFilterBitmap(false);
                patchView.setImageDrawable(d);
                int n = Matcher.side(b.getWidth(), b.getHeight());
                patchInfo.setText(b.getWidth() == n && b.getHeight() == n ? n + "×" + n + " : OK"
                        : "Image de " + b.getWidth() + "×" + b.getHeight()
                        + " : elle sera réduite à 14×14. Recadre-la sur les seuls pixels.");
            } else {
                map = b;
                mapView.setImageBitmap(b);
            }
        } catch (Throwable e) {
            status.setText("Impossible de lire cette image.");
        }
    }

    private Bitmap load(Uri uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(in, null, o);
        in.close();
        int side = Math.max(o.outWidth, o.outHeight);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (side / o.inSampleSize > MAX_SIDE * 2) o.inSampleSize *= 2;
        in = getContentResolver().openInputStream(uri);
        Bitmap b = BitmapFactory.decodeStream(in, null, o);
        in.close();
        int s = Math.max(b.getWidth(), b.getHeight());
        if (s > MAX_SIDE) {
            b = Bitmap.createScaledBitmap(b, b.getWidth() * MAX_SIDE / s,
                    b.getHeight() * MAX_SIDE / s, true);
        }
        return b;
    }

    private static int[] pixels(Bitmap b) {
        int[] p = new int[b.getWidth() * b.getHeight()];
        b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        return p;
    }

    private void openMaps(String coords) {
        String url = "https://www.google.com/maps/search/?api=1&query=" + coords;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            status.setText("Aucune appli pour ouvrir la carte : " + url);
        }
    }

    /** Lit "lat, lon". Renvoie null si le texte est invalide. */
    private static double[] parse(String s) {
        String[] p = s.trim().split("\\s*[,;]\\s*|\\s+");
        if (p.length != 2) return null;
        try {
            double lat = Double.parseDouble(p[0]), lon = Double.parseDouble(p[1]);
            return Math.abs(lat) < 85 && Math.abs(lon) <= 180 ? new double[] { lat, lon } : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void busy(boolean b) {
        search.setEnabled(!b);
        pickPatch.setEnabled(!b);
        pickMap.setEnabled(!b);
        auto.setEnabled(!b || running);
    }

    private void search() {
        if (patch == null || map == null) {
            status.setText("Choisis d'abord les deux images.");
            return;
        }
        final Bitmap m = map;
        final float[][] p = Matcher.prepare(pixels(patch), patch.getWidth(), patch.getHeight());
        if (p == null) {
            status.setText("Cette image est presque d'une seule couleur : impossible à localiser.");
            return;
        }
        final String a = topLeft.getText().toString(), b = bottomRight.getText().toString();
        busy(true);
        links.removeAllViews();
        mapView.setImageBitmap(m);
        status.setText("Recherche en cours (cela peut prendre une minute)…");
        new Thread(new Runnable() {
            public void run() {
                Matcher.Result r = null;
                try {
                    r = Matcher.find(p, pixels(m), m.getWidth(), m.getHeight());
                } catch (Throwable e) {
                    r = null;
                }
                final Matcher.Result res = r;
                runOnUiThread(new Runnable() {
                    public void run() { show(m, res, a, b); }
                });
            }
        }).start();
    }

    private void sweep() {
        if (patch == null) {
            progress.setText("Choisis d'abord la vignette (étape 1).");
            return;
        }
        final float[][] p = Matcher.prepare(pixels(patch), patch.getWidth(), patch.getHeight());
        double[] c = parse(center.getText().toString());
        double km = 0;
        try {
            km = Double.parseDouble(radius.getText().toString().replace(',', '.'));
        } catch (NumberFormatException e) {
            km = 0;
        }
        if (p == null || c == null || !(km > 0 && km <= 50)) {
            progress.setText("Vérifie la vignette, le centre (lat, lon) et le rayon (50 km maximum).");
            return;
        }
        final int z = ZOOMS[zoom.getSelectedItemPosition()];
        final int[] zone = Sweep.tiles(c[0], c[1], km, z);
        final int total = Sweep.count(zone);
        if (total > Sweep.MAX_TILES) {
            progress.setText("Zone trop grande (" + total + " tuiles, maximum " + Sweep.MAX_TILES
                    + ") : réduis le rayon ou choisis un détail plus large.");
            return;
        }
        running = true;
        stop = false;
        busy(true);
        auto.setText("Arrêter");
        links.removeAllViews();
        status.setText("");
        progress.setText(total + " tuiles à parcourir…");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        brightness(0.01f); // écran au minimum pour la nuit
        new Thread(new Runnable() {
            public void run() {
                final int[] ok = { 0 }, failed = { 0 };
                String error = null;
                try {
                    Sweep.run(p, zone, z, new Sweep.Source() {
                        public int[] tile(int tz, int x, int y) {
                            // Réseau coupé : inutile d'attendre les milliers de tuiles restantes.
                            if (stop || (ok[0] == 0 && failed[0] >= 12)) return null;
                            // Coupure passagère pendant la nuit : on réessaie avant d'abandonner la tuile.
                            int[] t = download(tz, x, y);
                            for (int wait = 2; t == null && ok[0] > 0 && wait <= 18 && !stop; wait *= 3) {
                                android.os.SystemClock.sleep(wait * 1000L);
                                t = download(tz, x, y);
                            }
                            if (t == null) failed[0]++; else ok[0]++;
                            return t;
                        }
                    }, new Sweep.Progress() {
                        public boolean block(final int done, final int all,
                                             final List<Sweep.Found> best, final int missing) {
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    save(done, all, best, missing);
                                    list(done, all, best, missing);
                                }
                            });
                            return !stop && ok[0] > 0;
                        }
                    });
                    if (ok[0] == 0 && !stop) {
                        error = "Aucune image reçue : vérifie internet et que la zone est en France.";
                    }
                } catch (Throwable e) {
                    error = "Recherche interrompue : " + e.getClass().getSimpleName();
                }
                final String message = error;
                runOnUiThread(new Runnable() {
                    public void run() {
                        running = false;
                        busy(false);
                        auto.setText("Chercher automatiquement");
                        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
                        if (message != null) progress.setText(message);
                        else progress.append(stop ? "\nArrêtée." : "\nTerminée.");
                    }
                });
            }
        }).start();
    }

    private void list(int done, int all, List<Sweep.Found> best, int missing) {
        progress.setText("Pavé " + done + " / " + all
                + (missing > 0 ? " (" + missing + " tuiles manquantes)" : "")
                + "\nSource : IGN. Compare chaque extrait à ta vignette.");
        links.removeAllViews();
        for (int i = 0; i < best.size(); i++) {
            Sweep.Found f = best.get(i);
            ImageView v = new ImageView(this);
            v.setImageBitmap(Bitmap.createBitmap(f.pixels, 64, 64, Bitmap.Config.ARGB_8888));
            links.addView(v, new LinearLayout.LayoutParams(dp(112), dp(112)));
            final String coords = String.format(Locale.US, "%.6f,%.6f", f.lat, f.lon);
            Button b = button(links, String.format(Locale.FRANCE, "n°%d : %.0f %% – ", i + 1,
                    f.score * 100) + coords);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) { openMaps(coords); }
            });
        }
    }

    private void brightness(float value) {
        WindowManager.LayoutParams a = getWindow().getAttributes();
        a.screenBrightness = value;
        getWindow().setAttributes(a);
    }

    /** Résultats écrits après chaque pavé, pour les retrouver même si l'appli est fermée. */
    private void save(int done, int all, List<Sweep.Found> best, int missing) {
        File tmp = new File(getFilesDir(), "resultats.tmp");
        try {
            DataOutputStream out = new DataOutputStream(new FileOutputStream(tmp));
            out.writeInt(done);
            out.writeInt(all);
            out.writeInt(missing);
            out.writeInt(best.size());
            for (Sweep.Found f : best) {
                out.writeDouble(f.score);
                out.writeDouble(f.lat);
                out.writeDouble(f.lon);
                for (int px : f.pixels) out.writeInt(px);
            }
            out.close();
            tmp.renameTo(new File(getFilesDir(), "resultats.bin"));
        } catch (IOException e) {
            progress.append("\nSauvegarde impossible.");
        }
    }

    private void restore() {
        File file = new File(getFilesDir(), "resultats.bin");
        if (!file.exists()) return;
        try {
            DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new FileInputStream(file)));
            int done = in.readInt(), all = in.readInt(), missing = in.readInt(), n = in.readInt();
            List<Sweep.Found> best = new ArrayList<Sweep.Found>();
            for (int i = 0; i < n; i++) {
                double score = in.readDouble(), lat = in.readDouble(), lon = in.readDouble();
                int[] px = new int[64 * 64];
                for (int k = 0; k < px.length; k++) px[k] = in.readInt();
                best.add(new Sweep.Found(score, lat, lon, px));
            }
            in.close();
            list(done, all, best, missing);
            progress.append("\n(Dernière recherche enregistrée.)");
        } catch (IOException e) {
            file.delete();
        }
    }

    private static int[] download(int z, int x, int y) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile"
                    + "&VERSION=1.0.0&LAYER=ORTHOIMAGERY.ORTHOPHOTOS&STYLE=normal&FORMAT=image/jpeg"
                    + "&TILEMATRIXSET=PM&TILEMATRIX=" + z + "&TILEROW=" + y + "&TILECOL=" + x)
                    .openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Googlemapfinder/1.2");
            if (c.getResponseCode() != 200) throw new IOException("HTTP");
            InputStream in = c.getInputStream();
            Bitmap b = BitmapFactory.decodeStream(in);
            in.close();
            return b != null && b.getWidth() == 256 && b.getHeight() == 256 ? pixels(b) : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    @Override
    protected void onDestroy() {
        stop = true;
        super.onDestroy();
    }

    private void show(Bitmap m, Matcher.Result r, String a, String b) {
        busy(false);
        if (r == null) {
            status.setText("La recherche a échoué (carte trop petite ou mémoire insuffisante).");
            return;
        }
        if (r.hits.isEmpty()) {
            status.setText("Aucune correspondance sur cette carte.");
            return;
        }
        double[] tl = parse(a), br = parse(b);
        boolean geo = tl != null && br != null && tl[0] > br[0];
        double first = r.hits.get(0).score;
        double second = r.hits.size() > 1 ? r.hits.get(1).score : -1;
        String msg = first >= 0.92 && first - second >= 0.04
                ? "Le n°1 se détache nettement." : "Aucune certitude : vérifie chaque cadre.";

        Bitmap out = m.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float stroke = Math.max(2, m.getWidth() / 200f);
        paint.setStrokeWidth(stroke);
        paint.setTextSize(Math.max(16, m.getWidth() / 25f));
        for (int i = r.hits.size() - 1; i >= 0; i--) {
            Matcher.Hit h = r.hits.get(i);
            float x = (float) h.x, y = (float) h.y, s = (float) h.size;
            paint.setColor(i == 0 ? Color.RED : Color.YELLOW);
            paint.setStyle(Paint.Style.STROKE);
            c.drawRect(x, y, x + s, y + s, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawText(String.valueOf(i + 1), x, Math.max(paint.getTextSize(), y - stroke), paint);
        }
        mapView.setImageBitmap(out);

        for (int i = 0; i < r.hits.size(); i++) {
            Matcher.Hit h = r.hits.get(i);
            String line = String.format(Locale.FRANCE, "n°%d : ressemblance %.0f %%", i + 1, h.score * 100);
            msg += "\n" + line;
            if (geo) {
                double[] g = Matcher.gps(tl[0], tl[1], br[0], br[1],
                        (h.x + h.size / 2) / m.getWidth(), (h.y + h.size / 2) / m.getHeight());
                final String coords = String.format(Locale.US, "%.6f,%.6f", g[0], g[1]);
                Button link = button(links, "Ouvrir le n°" + (i + 1) + " : " + coords);
                link.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { openMaps(coords); }
                });
            }
        }
        if (!geo && (a.length() > 0 || b.length() > 0)) {
            msg += "\nCoordonnées des coins invalides.";
        }
        status.setText(msg);
    }
}
