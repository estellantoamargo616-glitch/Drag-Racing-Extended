package com.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class WheelPicker {
    public interface Callback {
        void onDone(String photo, double rear, double front, double wheelY, double rimR, double rimF,
                    int nitroX, int nitroY, String lockedRim);
    }

    public static final int MAX_SIDE = 1600;

    public static void show(final Activity act, final String photo, final Callback cb) {
        act.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    open(act, photo, cb);
                } catch (Throwable t) {
                    Toast.makeText(act, "No se pudo abrir el selector: " + t, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    static Bitmap load(String photo) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(photo, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int sample = 1;
        while (o.outWidth / sample > MAX_SIDE || o.outHeight / sample > MAX_SIDE) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeFile(photo, o2);
    }

    static int dp(Activity a, float v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    static class PickView extends View {
        final Bitmap bmp;
        final Paint pb = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float dens;
        float scale = 1, ox = 0, oy = 0;
        boolean fitted = false;
        float rx = -1, ry = -1, fx = -1, fy = -1, rim = 0, rimF = 0;
        boolean rimSet = false, rimFSet = false;
        // Rin fijado: ruta del PNG del rin ya cortado (cache),
        // o null si no hay rin fijado. Si hay, CarImages lo usa
        // tal cual y la rueda se puede empujar hasta el borde
        // del lienzo sin que el rin salga roto.
        String lockedRimPath = null;
        boolean lockedRimImported = false;
        final Activity act;
        int mode = 0;
        Runnable onChange;
        int drag = -1;
        boolean moved = false, single = false;
        float lastX, lastY, downX, downY, offX, offY;
        float pinchD = 0, pinchMx, pinchMy;
        // Nitro: posicion de la flama en pixeles del lienzo
        // (la imagen _Detail que genera CarImages). Por defecto
        // escape trasero (-55, 80). Se ajusta en la vista previa
        // arrastrando la flama hasta el escape.
        int nitroX = -55, nitroY = 80;

        PickView(Activity a, Bitmap b) {
            super(a);
            act = a;
            bmp = b;
            dens = a.getResources().getDisplayMetrics().density;
            pl.setTextSize(16 * dens);
            rim = b.getWidth() * 0.05f;
            rimF = rim;
        }

        // Fija el rin: lo recorta AHORA, en la posicion actual
        // de la rueda (bien visible), y lo guarda en cache.
        // Devuelve null si va bien o el error. Si ya habia un
        // rin fijado, lo reemplaza con el de la posicion actual.
        String lockRim() {
            if (!ready()) return "Marca primero las dos ruedas";
            try {
                int w = bmp.getWidth(), h = bmp.getHeight();
                int[] px = new int[w * h];
                bmp.getPixels(px, 0, w, 0, 0, w, h);
                double crop = rim * 18 / 16.9;
                double cy = (ry + fy) / 2;
                int[] dk = ImageProc.disk(px, w, h, rx, cy, crop);
                File f = new File(act.getCacheDir(), "rin_fijado.png");
                Bitmap b = Bitmap.createBitmap(dk, ImageProc.DW, ImageProc.DW, Bitmap.Config.ARGB_8888);
                FileOutputStream os = new FileOutputStream(f);
                try { b.compress(Bitmap.CompressFormat.PNG, 100, os); }
                finally { os.close(); b.recycle(); }
                lockedRimPath = f.getAbsolutePath();
                lockedRimImported = false;
                return null;
            } catch (Throwable t) {
                return "No se pudo fijar el rin: " + t;
            }
        }

        // Quita el rin fijado (vuelve al corte normal).
        void unlockRim() {
            if (lockedRimPath != null) new File(lockedRimPath).delete();
            lockedRimPath = null;
            lockedRimImported = false;
        }

        float sx(float bx) { return bx * scale + ox; }
        float sy(float by) { return by * scale + oy; }
        float bx(float sx) { return (sx - ox) / scale; }
        float by(float sy) { return (sy - oy) / scale; }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (!fitted && w > 0 && h > 0) {
                scale = Math.min(w / (float) bmp.getWidth(), h / (float) bmp.getHeight());
                ox = (w - bmp.getWidth() * scale) / 2;
                oy = (h - bmp.getHeight() * scale) / 2;
                fitted = true;
            }
        }

        int hit(float x, float y) {
            float best = 40 * dens;
            int k = -1;
            if (rx >= 0) {
                float d = (float) Math.hypot(x - sx(rx), y - sy(ry));
                if (d < best) { best = d; k = 0; }
            }
            if (fx >= 0) {
                float d = (float) Math.hypot(x - sx(fx), y - sy(fy));
                if (d < best) { k = 1; }
            }
            return k;
        }

        // Rin independiente: cada rin se auto-ajusta por
        // separado hasta que el usuario mueva su deslizador.
        void defaultRim() {
            float d = bmp.getWidth() * 0.05f;
            if (rx >= 0 && fx > rx) d = 16.9f * (fx - rx) / 170.9f;
            if (!rimSet) rim = d;
            if (!rimFSet) rimF = d;
        }

        void changed() {
            if (onChange != null) onChange.run();
        }

        void place(float x, float y) {
            x = clamp(x, 0, bmp.getWidth());
            y = clamp(y, 0, bmp.getHeight());
            if (mode == 0) { rx = x; ry = y; mode = 1; }
            else if (mode == 1) { fx = x; fy = y; mode = 2; }
            else return;
            defaultRim();
            changed();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (e.getPointerCount() >= 2) {
                float x0 = e.getX(0), y0 = e.getY(0), x1 = e.getX(1), y1 = e.getY(1);
                float d = (float) Math.hypot(x1 - x0, y1 - y0), mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
                single = false;
                drag = -1;
                moved = true;
                if (act == MotionEvent.ACTION_POINTER_DOWN || pinchD == 0) {
                    pinchD = d; pinchMx = mx; pinchMy = my;
                } else if (act == MotionEvent.ACTION_MOVE && pinchD > 0) {
                    float ns = clamp(scale * d / pinchD, 0.2f, 40f);
                    float bpx = (pinchMx - ox) / scale, bpy = (pinchMy - oy) / scale;
                    scale = ns;
                    ox = mx - bpx * ns;
                    oy = my - bpy * ns;
                    pinchD = d; pinchMx = mx; pinchMy = my;
                    invalidate();
                }
                return true;
            }
            pinchD = 0;
            float x = e.getX(), y = e.getY();
            switch (act) {
                case MotionEvent.ACTION_DOWN:
                    single = true;
                    moved = false;
                    downX = x; downY = y; lastX = x; lastY = y;
                    drag = hit(x, y);
                    if (drag == 0) { offX = sx(rx) - x; offY = sy(ry) - y; }
                    if (drag == 1) { offX = sx(fx) - x; offY = sy(fy) - y; }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!single) { single = true; lastX = x; lastY = y; return true; }
                    if (drag >= 0) {
                        float nx = clamp(bx(x + offX), 0, bmp.getWidth());
                        float ny = clamp(by(y + offY), 0, bmp.getHeight());
                        if (drag == 0) { rx = nx; ry = ny; } else { fx = nx; fy = ny; }
                        moved = true;
                        defaultRim();
                        changed();
                    } else {
                        if (!moved && Math.hypot(x - downX, y - downY) > 8 * dens) moved = true;
                        if (moved) { ox += x - lastX; oy += y - lastY; }
                    }
                    lastX = x; lastY = y;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (single && drag < 0 && !moved) place(bx(x), by(y));
                    single = false;
                    drag = -1;
                    invalidate();
                    return true;
                default:
                    single = false;
                    drag = -1;
                    return true;
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawColor(Color.BLACK);
            c.save();
            c.translate(ox, oy);
            c.scale(scale, scale);
            c.drawBitmap(bmp, 0, 0, pb);
            c.restore();
            if (rx >= 0 && fx >= 0) {
                pl.setStyle(Paint.Style.STROKE);
                pl.setStrokeWidth(dens);
                pl.setColor(0x99FFFFFF);
                c.drawLine(sx(rx), sy(ry), sx(fx), sy(fy), pl);
            }
            mark(c, rx, ry, 0xFF00FF66, "T", rim);
            mark(c, fx, fy, 0xFF00CCFF, "D", rimF);
        }

        void mark(Canvas c, float x, float y, int col, String t, float rr) {
            if (x < 0) return;
            float cx = sx(x), cy = sy(y), r = rr * scale, k = 14 * dens;
            pl.setStyle(Paint.Style.STROKE);
            pl.setStrokeWidth(2 * dens);
            pl.setColor(col);
            c.drawCircle(cx, cy, r, pl);
            c.drawLine(cx - k, cy, cx + k, cy, pl);
            c.drawLine(cx, cy - k, cx, cy + k, pl);
            pl.setStyle(Paint.Style.FILL);
            c.drawText(t, cx + k, cy - k, pl);
            pl.setStyle(Paint.Style.STROKE);
        }

        boolean ready() { return rx >= 0 && fx >= 0; }
        double rear() { return rx / (double) bmp.getWidth(); }
        double front() { return fx / (double) bmp.getWidth(); }
        double wheelY() { return ((ry + fy) / 2) / (double) bmp.getHeight(); }
        double wheelYR() { return ry / (double) bmp.getHeight(); }
        double wheelYF() { return fy / (double) bmp.getHeight(); }
        double rimFrac() { return rim / (double) bmp.getWidth(); }
        double rimFFrac() { return rimF / (double) bmp.getWidth(); }

        String problem() {
            if (!ready()) return "Marca primero las dos ruedas";
            if (rx >= fx) return "El FRENTE (rueda delantera) debe quedar a la DERECHA de la foto. Voltea la foto en horizontal y vuelve a intentar.";
            if (rim < 2) return "El circulo del rin trasero es demasiado pequeno";
            if (rimF < 2) return "El circulo del rin delantero es demasiado pequeno";
            return null;
        }
    }

    // Vista previa con ajuste visual del nitro: muestra la
    // imagen del auto (el lienzo _Detail) y la FLAMA REAL del
    // juego (un cuadro 67x22 de nitro.png) que se arrastra
    // hasta el escape. La flama se dibuja con el mismo anclaje
    // que en el juego y que en el editor de PC (translate
    // 5%,-25% + Offset X +4): su esquina superior izquierda
    // queda en (nitroX - 0.65, nitroY - 5.5) pixeles del lienzo.
    // Asi lo que se ve en la vista previa es lo que sale en la
    // carrera. Tocar la imagen mueve la flama ahi; arrastrar la
    // flama la afina. La cruz blanca marca el punto exacto del
    // nitro.
    static class NitroView extends View {
        final Bitmap bmp;
        final Bitmap flame;
        final Paint pb = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float dens;
        final PickView pv;
        float scale = 1, ox = 0, oy = 0;
        boolean fitted = false;
        Runnable onChange;
        boolean drag = false, moved = false;
        float lastX, lastY, downX, downY, offX, offY;

        static Bitmap loadFlame(Activity a) {
            try {
                java.io.InputStream is = a.getAssets().open("graphics/nitro.png");
                Bitmap full = BitmapFactory.decodeStream(is);
                is.close();
                if (full == null) return null;
                // nitro.png es 67x88: 4 cuadros de 67x22 apilados.
                // Se usa solo el cuadro de arriba, como en el juego.
                Bitmap f = Bitmap.createBitmap(full, 0, 0,
                        Math.min(67, full.getWidth()), Math.min(22, full.getHeight()));
                if (f != full) full.recycle();
                return f;
            } catch (Throwable t) {
                return null;
            }
        }

        NitroView(Activity a, Bitmap b, PickView p) {
            super(a);
            bmp = b;
            pv = p;
            flame = loadFlame(a);
            dens = a.getResources().getDisplayMetrics().density;
            pl.setTextSize(16 * dens);
        }

        float sx(float bx) { return bx * scale + ox; }
        float sy(float by) { return by * scale + oy; }
        float bx(float sx) { return (sx - ox) / scale; }
        float by(float sy) { return (sy - oy) / scale; }
        // Esquina superior izquierda de la flama en pixeles del lienzo.
        float flameL() { return pv.nitroX - 0.65f; }
        float flameT() { return pv.nitroY - 5.5f; }
        void setFlame(float l, float t) {
            pv.nitroX = Math.round(clamp(l + 0.65f, -400, 400));
            pv.nitroY = Math.round(clamp(t + 5.5f, -100, 300));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (!fitted && w > 0 && h > 0) {
                scale = Math.min(w / (float) bmp.getWidth(), h / (float) bmp.getHeight());
                ox = (w - bmp.getWidth() * scale) / 2;
                oy = (h - bmp.getHeight() * scale) / 2;
                fitted = true;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    moved = false;
                    downX = x; downY = y; lastX = x; lastY = y;
                    float fw = flame != null ? flame.getWidth() : 67;
                    float fh = flame != null ? flame.getHeight() : 22;
                    float fx0 = sx(flameL()) - 20 * dens, fy0 = sy(flameT()) - 20 * dens;
                    float fx1 = sx(flameL() + fw) + 20 * dens, fy1 = sy(flameT() + fh) + 20 * dens;
                    drag = x >= fx0 && x <= fx1 && y >= fy0 && y <= fy1;
                    if (drag) { offX = sx(flameL()) - x; offY = sy(flameT()) - y; }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (drag) {
                        setFlame(bx(x + offX), by(y + offY));
                        moved = true;
                        if (onChange != null) onChange.run();
                    } else {
                        if (!moved && Math.hypot(x - downX, y - downY) > 8 * dens) moved = true;
                        if (moved) { ox += x - lastX; oy += y - lastY; }
                    }
                    lastX = x; lastY = y;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved) {
                        // Tocar pone la BASE de la flama (no su esquina) en el punto.
                        float fw3 = flame != null ? flame.getWidth() : 67;
                        float fh3 = flame != null ? flame.getHeight() : 22;
                        setFlame(bx(x) - fw3, by(y) - fh3 / 2f);
                        if (onChange != null) onChange.run();
                    }
                    drag = false;
                    invalidate();
                    return true;
                default:
                    drag = false;
                    return true;
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawColor(Color.BLACK);
            c.save();
            c.translate(ox, oy);
            c.scale(scale, scale);
            c.drawBitmap(bmp, 0, 0, pb);
            if (flame != null) {
                c.drawBitmap(flame, flameL(), flameT(), pb);
            }
            c.restore();
            // La cruz marca la BASE de la flama (el punto que toca el escape),
            // no su esquina superior izquierda: la flama mide fw2 x fh2 y su
            // base es el extremo derecho, a media altura.
            float fw2 = flame != null ? flame.getWidth() : 67;
            float fh2 = flame != null ? flame.getHeight() : 22;
            float cx = sx(flameL() + fw2), cy = sy(flameT() + fh2 / 2f);
            float k = 12 * dens;
            if (flame == null) {
                // Sin nitro.png: marcador naranja de respaldo.
                float r = 16 * dens;
                pl.setStyle(Paint.Style.FILL);
                pl.setColor(0xFFFF8800);
                c.drawCircle(cx, cy, r, pl);
                pl.setColor(0xFFFFFF00);
                c.drawCircle(cx, cy, r * 0.55f, pl);
                pl.setStyle(Paint.Style.STROKE);
                pl.setStrokeWidth(2 * dens);
                pl.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, r, pl);
            }
            pl.setStyle(Paint.Style.STROKE);
            pl.setStrokeWidth(2 * dens);
            pl.setColor(0xFFFFFFFF);
            c.drawLine(cx - k, cy, cx + k, cy, pl);
            c.drawLine(cx, cy - k, cx, cy + k, pl);
            pl.setStyle(Paint.Style.FILL);
            pl.setColor(0xFFFFFFFF);
            c.drawText("N", cx + k, cy - k, pl);
            pl.setStyle(Paint.Style.STROKE);
        }
    }

    static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    static void open(final Activity act, final String photo, final Callback cb) {
        final Bitmap bmp = load(photo);
        if (bmp == null) {
            Toast.makeText(act, "No se pudo leer la foto", Toast.LENGTH_LONG).show();
            return;
        }
        final Dialog dlg = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dlg.setCancelable(false);
        final PickView pv = new PickView(act, bmp);
        final TextView hint = new TextView(act);
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(14);
        hint.setPadding(dp(act, 8), dp(act, 4), dp(act, 8), dp(act, 4));
        final TextView lab = new TextView(act);
        lab.setTextColor(Color.WHITE);
        lab.setTextSize(13);
        lab.setPadding(dp(act, 8), 0, dp(act, 8), 0);
        final SeekBar sb = new SeekBar(act);
        sb.setMax(Math.max(20, bmp.getWidth() / 4));
        final TextView labF = new TextView(act);
        labF.setTextColor(Color.WHITE);
        labF.setTextSize(13);
        labF.setPadding(dp(act, 8), 0, dp(act, 8), 0);
        final SeekBar sbF = new SeekBar(act);
        sbF.setMax(Math.max(20, bmp.getWidth() / 4));
        final Runnable upd = new Runnable() {
            public void run() {
                String h;
                if (pv.mode == 0) h = "1) Toca el CENTRO de la rueda TRASERA (la de la izquierda). Pellizca para acercar.";
                else if (pv.mode == 1) h = "2) Toca el CENTRO de la rueda DELANTERA (la de la derecha).";
                else h = "3) Arrastra los puntos para afinar y ajusta el circulo al borde del RIN (no de la llanta). Luego pulsa Vista previa.";
                if (pv.ready()) {
                    h += String.format(Locale.US, "\nEntre ruedas: %d px | altura distinta: %d px", (int) (pv.fx - pv.rx), (int) Math.abs(pv.ry - pv.fy));
                    if (Math.abs(pv.ry - pv.fy) > 0.03f * bmp.getHeight()) h += "  (AVISO: las ruedas estan a distinta altura)";
                }
                hint.setText(h);
                lab.setText(String.format(Locale.US, "Rin trasero: %d px (%.1f%% del ancho)", (int) pv.rim, 100f * pv.rim / bmp.getWidth()));
                sb.setProgress((int) pv.rim);
                labF.setText(String.format(Locale.US, "Rin delantero: %d px (%.1f%% del ancho)", (int) pv.rimF, 100f * pv.rimF / bmp.getWidth()));
                sbF.setProgress((int) pv.rimF);
            }
        };
        pv.onChange = upd;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                pv.rim = Math.max(2, p);
                pv.rimSet = true;
                pv.invalidate();
                lab.setText(String.format(Locale.US, "Rin trasero: %d px (%.1f%% del ancho)", (int) pv.rim, 100f * pv.rim / bmp.getWidth()));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        sbF.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                pv.rimF = Math.max(2, p);
                pv.rimFSet = true;
                pv.invalidate();
                labF.setText(String.format(Locale.US, "Rin delantero: %d px (%.1f%% del ancho)", (int) pv.rimF, 100f * pv.rimF / bmp.getWidth()));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        // Rin fijado: estado + botones. "Fijar rin" recorta el
        // rin en la posicion actual y lo bloquea; despues se
        // puede empujar la rueda hasta el borde del lienzo sin
        // que el rin salga roto. Volver a pulsarlo lo quita.
        // "Importar rin" elige un PNG de rin ya cortado.
        final TextView rimLab = new TextView(act);
        rimLab.setTextColor(Color.WHITE);
        rimLab.setTextSize(13);
        rimLab.setPadding(dp(act, 8), 0, dp(act, 8), 0);
        final Button bFijar = new Button(act); bFijar.setText("Fijar rin");
        final Button bImport = new Button(act); bImport.setText("Importar rin");
        final Runnable updRim = new Runnable() {
            public void run() {
                if (pv.lockedRimPath == null) {
                    rimLab.setText("Rin: se corta en la posicion actual de la rueda.");
                    bFijar.setText("Fijar rin");
                } else if (pv.lockedRimImported) {
                    rimLab.setText("Rin: IMPORTADO (fijado). Ya puedes empujar la rueda hasta el borde.");
                    bFijar.setText("Fijar rin");
                } else {
                    rimLab.setText("Rin: FIJADO. Ya puedes empujar la rueda hasta el borde del lienzo.");
                    bFijar.setText("Quitar rin fijado");
                }
            }
        };
        bFijar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (pv.lockedRimPath != null) {
                    pv.unlockRim();
                    updRim.run();
                    return;
                }
                String e = pv.lockRim();
                if (e != null) { Toast.makeText(act, e, Toast.LENGTH_LONG).show(); return; }
                updRim.run();
                Toast.makeText(act, "Rin fijado. Ahora puedes empujar la rueda hasta el borde.", Toast.LENGTH_SHORT).show();
            }
        });
        bImport.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                File start = new File(photo).getParentFile();
                if (start == null || !start.isDirectory()) start = new File("/sdcard/addcars");
                showRimBrowser(act, start, pv, updRim);
            }
        });
        Button b1 = new Button(act); b1.setText("1 Trasera");
        Button b2 = new Button(act); b2.setText("2 Delantera");
        Button bp = new Button(act); bp.setText("Vista previa");
        Button ba = new Button(act); ba.setText("Aceptar");
        Button bc = new Button(act); bc.setText("Cancelar");
        b1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pv.mode = 0; upd.run(); }
        });
        b2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pv.mode = 1; upd.run(); }
        });
        bp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String p = pv.problem();
                if (p != null) { Toast.makeText(act, p, Toast.LENGTH_LONG).show(); return; }
                preview(act, photo, pv);
            }
        });
        ba.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String p = pv.problem();
                if (p != null) { Toast.makeText(act, p, Toast.LENGTH_LONG).show(); return; }
                double r = pv.rear(), f = pv.front(), wy = pv.wheelY(), rf = pv.rimFrac(), rff = pv.rimFFrac();
                int nx = pv.nitroX, ny = pv.nitroY;
                String lr = pv.lockedRimPath;
                CarImages.frontWheelY = pv.wheelYF();
                dlg.dismiss();
                bmp.recycle();
                cb.onDone(photo, r, f, wy, rf, rff, nx, ny, lr);
            }
        });
        bc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); bmp.recycle(); }
        });
        // Panel izquierdo con scroll: todos los controles en vertical.
        // Asi los botones no reducen la vista del auto (que va a la
        // derecha, con todo el espacio restante). Para añadir algo mas,
        // solo hay que agregar la vista al panel (arriba o abajo).
        LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.addView(hint, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(lab, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(sb, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(labF, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(sbF, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(rimLab, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(bFijar, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(bImport, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(b1, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(b2, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(bp, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(ba, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        panel.addView(bc, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        ScrollView scroll = new ScrollView(act);
        scroll.addView(panel, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Root horizontal: panel con scroll a la izquierda, vista del
        // auto a la derecha con todo el espacio restante.
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Color.BLACK);
        root.addView(scroll, lp(dp(act, 280), ViewGroup.LayoutParams.MATCH_PARENT, 0f));
        root.addView(pv, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        dlg.setContentView(root);
        upd.run();
        updRim.run();
        dlg.show();
    }

    // Explorador simple para importar un rin: muestra carpetas
    // e imagenes (.png/.jpg/.jpeg). Al elegir una imagen la
    // recorta al centro (cuadrada), la deja en DW x DW y la
    // fija como rin. ".." sube un nivel.
    static void showRimBrowser(final Activity act, final File cur, final PickView pv,
                               final Runnable updRim) {
        File[] fs = cur.listFiles();
        final List<File> entries = new ArrayList<File>();
        final List<String> labels = new ArrayList<String>();
        final boolean canGoUp = cur.getParentFile() != null;
        if (canGoUp) { entries.add(null); labels.add(".."); }
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) {
                String n = f.getName().toLowerCase(Locale.US);
                if (f.isDirectory()) { entries.add(f); labels.add(f.getName() + "/"); }
                else if (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")) {
                    entries.add(f); labels.add(f.getName());
                }
            }
        }
        if (labels.size() == (canGoUp ? 1 : 0)) {
            Toast.makeText(act, "Carpeta vacia: no hay carpetas ni imagenes aqui", Toast.LENGTH_LONG).show();
            if (!canGoUp) return;
        }
        String[] items = labels.toArray(new String[labels.size()]);
        new AlertDialog.Builder(act).setTitle("Importar rin — " + cur.getAbsolutePath())
            .setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dlg, int which) {
                    File sel = entries.get(which);
                    if (sel == null) {
                        File parent = cur.getParentFile();
                        showRimBrowser(act, parent == null ? cur : parent, pv, updRim);
                        return;
                    }
                    if (sel.isDirectory()) {
                        showRimBrowser(act, sel, pv, updRim);
                        return;
                    }
                    String e = importRimFile(act, sel, pv);
                    if (e != null) { Toast.makeText(act, e, Toast.LENGTH_LONG).show(); return; }
                    updRim.run();
                    Toast.makeText(act, "Rin importado y fijado. Ya puedes empujar la rueda hasta el borde.", Toast.LENGTH_SHORT).show();
                }
            }).setNegativeButton("Cancelar", null).show();
    }

    // Carga un PNG/JPG de rin, lo recorta al centro en cuadrado,
    // lo deja en DW x DW y lo guarda en cache como rin fijado.
    static String importRimFile(Activity act, File src, PickView pv) {
        try {
            Bitmap b = BitmapFactory.decodeFile(src.getAbsolutePath());
            if (b == null) return "No se pudo leer la imagen del rin";
            int s = Math.min(b.getWidth(), b.getHeight());
            int x0 = (b.getWidth() - s) / 2, y0 = (b.getHeight() - s) / 2;
            Bitmap sq = Bitmap.createBitmap(b, x0, y0, s, s);
            if (sq != b) b.recycle();
            Bitmap rim = Bitmap.createScaledBitmap(sq, ImageProc.DW, ImageProc.DW, true);
            if (rim != sq) sq.recycle();
            File f = new File(act.getCacheDir(), "rin_fijado.png");
            FileOutputStream os = new FileOutputStream(f);
            try { rim.compress(Bitmap.CompressFormat.PNG, 100, os); }
            finally { os.close(); rim.recycle(); }
            pv.lockedRimPath = f.getAbsolutePath();
            pv.lockedRimImported = true;
            return null;
        } catch (Throwable t) {
            return "No se pudo importar el rin: " + t;
        }
    }

    static void preview(final Activity act, String photo, final PickView pv) {
        File dir = new File(act.getCacheDir(), "vista");
        CarImages.frontWheelY = pv.wheelYF();
        String e = CarImages.create(photo, "_vista", dir.getAbsolutePath(), pv.rear(), pv.front(), pv.wheelY(), pv.rimFrac(), pv.rimFFrac(), pv.lockedRimPath);
        if (e != null) {
            Toast.makeText(act, "Vista previa: " + e, Toast.LENGTH_LONG).show();
            return;
        }
        Bitmap det = BitmapFactory.decodeFile(new File(dir, "_vista_Detail.png").getAbsolutePath());
        Bitmap d1 = BitmapFactory.decodeFile(new File(dir, "_vista_Disk.png").getAbsolutePath());
        Bitmap d2 = BitmapFactory.decodeFile(new File(dir, "_vista_Disk_b.png").getAbsolutePath());
        if (det == null || d1 == null || d2 == null) {
            Toast.makeText(act, "Vista previa: no se pudieron leer las imagenes", Toast.LENGTH_LONG).show();
            return;
        }
        final Dialog d = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF707070);
        final TextView nlab = new TextView(act);
        nlab.setTextColor(Color.WHITE);
        nlab.setTextSize(14);
        nlab.setPadding(dp(act, 8), dp(act, 4), dp(act, 8), dp(act, 4));
        final NitroView nv = new NitroView(act, det, pv);
        nv.onChange = new Runnable() {
            public void run() {
                nlab.setText(String.format(Locale.US,
                        "Nitro: (%d, %d)  — arrastra la flama naranja hasta el escape, o toca el escape.",
                        pv.nitroX, pv.nitroY));
            }
        };
        nv.onChange.run();
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        ImageView iv2 = new ImageView(act);
        iv2.setImageBitmap(Bitmap.createScaledBitmap(d1, d1.getWidth() * 6, d1.getHeight() * 6, false));
        iv2.setBackgroundColor(0xFFFF0000);
        iv2.setPadding(dp(act, 2), dp(act, 2), dp(act, 2), dp(act, 2));
        ImageView iv3 = new ImageView(act);
        iv3.setImageBitmap(Bitmap.createScaledBitmap(d2, d2.getWidth() * 6, d2.getHeight() * 6, false));
        iv3.setBackgroundColor(0xFFFF0000);
        iv3.setPadding(dp(act, 2), dp(act, 2), dp(act, 2), dp(act, 2));
        col.addView(iv2, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(iv3, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        row.addView(nv, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 3f));
        row.addView(col, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        Button close = new Button(act);
        close.setText("Listo (guardar nitro y cerrar)");
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        root.addView(nlab, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        root.addView(row, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(close, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        d.setContentView(root);
        d.show();
    }
}
