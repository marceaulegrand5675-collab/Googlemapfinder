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

public class MainActivity extends Activity {
    private static final int PICK_PATCH = 1, PICK_MAP = 2, MAX_SIDE = 2400;

    private Bitmap patch, map;
    private ImageView patchView, mapView;
    private TextView patchInfo, status;
    private EditText topLeft, bottomRight;
    private Button search, pickPatch, pickMap;
    private LinearLayout links;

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
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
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
