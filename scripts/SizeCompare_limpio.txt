// SizeCompare.java — comparador LIMPIO, reconstruido desde el viejo.
// Firmas EXACTAS del viejo (las que CarForm$5 llama):
//   show(Activity), buildRefSpinner(LinearLayout, Activity),
//   loadTemplate(), refreshPreview(), doCreate()
// Todos los campos estaticos del viejo estan (CarForm$5 los escribe
// por nombre: cmpFormDlg, cmpImgNew, cmpImgTpl, cmpBtnRefresh,
// cmpBtnCreate, cmpBtnBack, cmpDlg, cmpAct, cmpRefSpinner...).
// Si falta un campo o cambia una firma, el juego se rompe con
// NoSuchFieldError / NoSuchMethodError al abrir el comparador.
//
// Nuevo en esta version:
// - Fondo GRIS en los lienzos y borde BLANCO = limites reales del lienzo.
// - Deslizadores X/Y para mover el auto dentro del lienzo, ARRIBA de
//   nuestro cuadro.
// - Ruedas a altura distinta: el WheelPicker deja la altura delantera
//   en CarImages.frontWheelY y el CarImages la usa para el disco
//   delantero (si es -1 usa la altura promedio, como antes).
package com.mod;

import com.creativemobile.DragRacing.api.CarModelData;
import cm.common.gdx.app.App;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.File;
import java.io.InputStream;

public class SizeCompare {

    // --- parametros que deja CarForm$5 (NO cambiar nombres ni tipos) ---
    public static byte[] cmpBase;
    public static String cmpRoute;
    public static String cmpPhoto;
    public static String cmpName;
    public static String cmpBrand;
    public static String cmpDesc;
    public static int cmpI1;
    public static int cmpI2;
    public static float cmpF1;
    public static int cmpI3;
    public static float cmpF2;
    public static String cmpSound;
    public static String cmpLogo;
    public static double cmpRear;
    public static double cmpFront;
    public static double cmpWheelY;
    public static double cmpRimR;
    public static boolean cmpIs4x4;
    public static boolean cmpIs3Axle;
    public static boolean cmpIsTruck;
    public static int cmpNitroX;
    public static int cmpNitroY;
    public static String cmpTemplate;
    public static String cmpRef;
    public static String[] cmpRefs;
    public static Spinner cmpRefSpinner;
    public static Activity cmpAct;
    public static Dialog cmpDlg;
    public static ImageView cmpImgNew;
    public static ImageView cmpImgTpl;
    public static Button cmpBtnRefresh;
    public static Button cmpBtnCreate;
    public static Button cmpBtnBack;
    public static Dialog cmpFormDlg;

    // --- nuevos ---
    // Offset para mover el auto dentro del lienzo (px, -100..+100).
    public static int cmpOffX = 0;
    public static int cmpOffY = 0;

    // W/H del lienzo con fallback: si ImageProc.W/H aun son 0, la
    // division daria NaN y el composeCar se saldria del arreglo.
    static int canvasW() {
        int w = ImageProc.W;
        return w > 0 ? w : 272;
    }

    static int canvasH() {
        int h = ImageProc.H;
        return h > 0 ? h : 136;
    }

    static double offXFrac() {
        return cmpOffX / (double) canvasW();
    }

    static double offYFrac() {
        return cmpOffY / (double) canvasH();
    }

    static int dp(Activity act, int v) {
        return (int) (v * act.getResources().getDisplayMetrics().density + 0.5f);
    }

    // Cuadro del lienzo: fondo GRIS con borde BLANCO (el borde es el
    // limite real del lienzo). Devuelve el ImageView para ponerle el bitmap.
    static ImageView canvasBox(Activity act, LinearLayout root) {
        FrameLayout frame = new FrameLayout(act);
        frame.setBackgroundColor(0xFFFFFFFF);
        frame.setPadding(dp(act, 3), dp(act, 3), dp(act, 3), dp(act, 3));
        ImageView iv = new ImageView(act);
        iv.setBackgroundColor(0xFF808080);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(frame, CarForm.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 250)));
        return iv;
    }

    // Deslizador X/Y (0..200, centro 100 = 0 px). Al soltar regenera.
    static LinearLayout sliderRow(final Activity act, final boolean esX) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.VERTICAL);
        final TextView tv = new TextView(act);
        tv.setText((esX ? "Mover X: " : "Mover Y: ") + "0 px");
        tv.setTextSize(13);
        SeekBar sb = new SeekBar(act);
        sb.setMax(200);
        sb.setProgress(100);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = p - 100;
                if (esX) cmpOffX = v; else cmpOffY = v;
                tv.setText((esX ? "Mover X: " : "Mover Y: ") + v + " px");
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {
                refreshPreview();
            }
        });
        row.addView(tv);
        row.addView(sb, CarForm.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    public static void show(Activity act) {
        cmpAct = act;
        cmpOffX = 0;
        cmpOffY = 0;
        Dialog dlg = new Dialog(act);
        cmpDlg = dlg;
        dlg.setTitle("Comparador de tamaño");
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setPadding(dp(act, 16), dp(act, 16), dp(act, 16), dp(act, 16));

        // Ajustes para mover el auto dentro del lienzo: ARRIBA de
        // nuestro cuadro.
        root.addView(CarForm.label(act, "Mover auto en el lienzo"));
        root.addView(sliderRow(act, true));
        root.addView(sliderRow(act, false));

        // Nuestro auto ARRIBA (fondo gris, borde blanco).
        root.addView(CarForm.label(act, "TU AUTO (nuevo)"));
        cmpImgNew = canvasBox(act, root);

        // Original ABAJO (fijo, fondo gris, borde blanco).
        root.addView(CarForm.label(act, "ORIGINAL (referencia)"));
        cmpImgTpl = canvasBox(act, root);

        root.addView(CarForm.label(act, "Referencia"));
        buildRefSpinner(root, act);
        CarForm.buildSizeSelector(root, act);

        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        cmpBtnRefresh = new Button(act);
        cmpBtnRefresh.setText("Actualizar");
        cmpBtnRefresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { refreshPreview(); }
        });
        btns.addView(cmpBtnRefresh);
        cmpBtnCreate = new Button(act);
        cmpBtnCreate.setText("Crear auto");
        cmpBtnCreate.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doCreate(); }
        });
        btns.addView(cmpBtnCreate);
        cmpBtnBack = new Button(act);
        cmpBtnBack.setText("Volver");
        cmpBtnBack.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                CarImages.offXFrac = 0;
                CarImages.offYFrac = 0;
                cmpOffX = 0;
                cmpOffY = 0;
                if (cmpDlg != null) cmpDlg.dismiss();
            }
        });
        btns.addView(cmpBtnBack);
        root.addView(btns, CarForm.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(act);
        sv.addView(root);
        dlg.setContentView(sv);
        loadTemplate();
        refreshPreview();
        dlg.show();
    }

    public static void buildRefSpinner(LinearLayout layout, Activity act) {
        if (cmpRefs == null) {
            cmpRefs = new String[] {
                "Lotus_Elise_111s", "Golf_GTI", "Firestarter",
                "Peterbilt", "Scirocco", "BMW_M3",
                "Impreza_P1", "McLaren_F1",
                "Lamborghini_Gallardo", "Renault_Clio"
            };
        }
        if (cmpRef == null) cmpRef = cmpRefs[0];
        cmpRefSpinner = new Spinner(act);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(act,
                android.R.layout.simple_spinner_item, cmpRefs);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cmpRefSpinner.setAdapter(ad);
        int sel = 0;
        for (int i = 0; i < cmpRefs.length; i++) {
            if (cmpRefs[i].equals(cmpRef)) sel = i;
        }
        cmpRefSpinner.setSelection(sel);
        cmpRefSpinner.setOnItemSelectedListener(
                new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p,
                    View v, int pos, long id) {
                cmpRef = cmpRefs[pos];
                loadTemplate();
                refreshPreview();
            }
            public void onNothingSelected(android.widget.AdapterView<?> p) {}
        });
        layout.addView(cmpRefSpinner, CarForm.lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public static void loadTemplate() {
        if (cmpAct == null || cmpImgTpl == null || cmpRef == null) return;
        try {
            InputStream in = cmpAct.getAssets().open(
                    "graphics/cars/" + cmpRef + "_Detail.png");
            Bitmap b = BitmapFactory.decodeStream(in, null, null);
            in.close();
            if (b != null) cmpImgTpl.setImageBitmap(b);
        } catch (Throwable t) {
            android.util.Log.e("SizeCompare", "loadTemplate fallo", t);
        }
    }

    public static void refreshPreview() {
        if (cmpAct == null || cmpImgNew == null) return;
        try {
            CarForm.applySize();
            ImageProc.setCanvas(cmpIs4x4);
            String dir = cmpAct.getCacheDir().getAbsolutePath() + "/cmp_preview";
            File d = new File(dir);
            if (!d.isDirectory()) d.mkdirs();
            double offX = offXFrac();
            double offY = offYFrac();
            CarImages.offXFrac = offX;
            CarImages.offYFrac = offY;
            android.util.Log.e("SizeCompare", "refresh: W=" + ImageProc.W + " H=" + ImageProc.H + " offX=" + cmpOffX + " offY=" + cmpOffY + " rear=" + cmpRear + " front=" + cmpFront + " wheelY=" + cmpWheelY + " frontWheelY=" + CarImages.frontWheelY);
            String e = CarImages.create(cmpPhoto, cmpName, dir,
                    cmpRear + offX, cmpFront + offX, cmpWheelY + offY, cmpRimR);
            if (e != null) {
                CarForm.toast(cmpAct, e);
                return;
            }
            Bitmap b = BitmapFactory.decodeFile(dir + "/" + cmpName + "_Detail.png");
            if (b != null) cmpImgNew.setImageBitmap(b);
        } catch (Throwable t) {
            android.util.Log.e("SizeCompare", "refreshPreview fallo", t);
            CarForm.toast(cmpAct, "Error: " + t);
        }
    }

    public static void doCreate() {
        if (cmpAct == null) return;
        try {
            CarForm.applySize();
            ImageProc.setCanvas(cmpIs4x4);
            double offX = offXFrac();
            double offY = offYFrac();
            CarImages.offXFrac = offX;
            CarImages.offYFrac = offY;
            String e = CarCreator.create(cmpBase, cmpRoute, cmpPhoto, cmpName,
                    cmpBrand, cmpDesc, cmpI1, cmpI2, cmpF1, cmpI3, cmpF2,
                    cmpSound, cmpLogo,
                    cmpRear + offX, cmpFront + offX, cmpWheelY + offY,
                    cmpRimR, cmpIs4x4, cmpIs3Axle, cmpIsTruck,
                    cmpNitroX + cmpOffX, cmpNitroY + cmpOffY);
            if (e != null) {
                CarForm.toast(cmpAct, e);
                return;
            }
            CarModelData cmd = (CarModelData) App.get(CarModelData.class);
            if (cmd != null) cmd.reload();
            CarImages.offXFrac = 0;
            CarImages.offYFrac = 0;
            cmpOffX = 0;
            cmpOffY = 0;
            if (cmpDlg != null) cmpDlg.dismiss();
            if (cmpFormDlg != null) cmpFormDlg.dismiss();
            new android.app.AlertDialog.Builder(cmpAct)
                    .setTitle("Auto creado")
                    .setMessage("Creado: " + cmpName)
                    .setPositiveButton("OK", null)
                    .show();
        } catch (Throwable t) {
            android.util.Log.e("SizeCompare", "doCreate fallo", t);
            CarForm.toast(cmpAct, "Error: " + t);
        }
    }
}
