package com.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

// Selector manual de plantilla.
// La plantilla es automatica por peso y potencia (pickTemplate) y no
// habia forma de forzar una en especifico (ej. el Koenigsegg Agera
// para el Jesko Absolut). Este selector lista TODOS los autos de
// cars.bin y deja elegir uno manual; pickTemplate/pickCamionTemplate
// lo revisan primero y lo devuelven si esta puesto.
// null = automatica (comportamiento de siempre).
public class TemplatePicker {

    public static String manualTemplate = null;

    // Crea el boton "Elegir plantilla..." y lo agrega al layout del
    // formulario (justo despues del sizeSpinner). Al picarlo abre el
    // dialogo con todos los autos. Lo llama el CarForm con una sola
    // linea smali, para no hacer UI en smali.
    public static void addButton(final Activity act, LinearLayout parent) {
        Button b = new Button(act);
        b.setText("Elegir plantilla... (actual: automatica)");
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { show(act); }
        });
        parent.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    // Muestra el dialogo con todos los autos. act = Activity del
    // formulario. Al elegir, guarda manualTemplate y avisa con toast.
    public static void show(final Activity act) {
        final List<String> names = loadNames(act);
        if (names == null || names.size() == 0) {
            Toast.makeText(act, "No se pudo leer la lista de autos", Toast.LENGTH_SHORT).show();
            return;
        }
        final CharSequence[] items = new CharSequence[names.size() + 1];
        items[0] = "Automatica (por peso y potencia)";
        for (int i = 0; i < names.size(); i++) items[i + 1] = names.get(i);
        int checked = 0;
        if (manualTemplate != null) {
            for (int i = 0; i < names.size(); i++) {
                if (names.get(i).equals(manualTemplate)) { checked = i + 1; break; }
            }
        }
        new AlertDialog.Builder(act)
            .setTitle("Plantilla manual")
            .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    if (which == 0) {
                        manualTemplate = null;
                        Toast.makeText(act, "Plantilla: automatica", Toast.LENGTH_SHORT).show();
                    } else {
                        manualTemplate = names.get(which - 1);
                        Toast.makeText(act, "Plantilla: " + manualTemplate, Toast.LENGTH_SHORT).show();
                    }
                    d.dismiss();
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    // Lee los nombres internos de todos los autos de cars.bin
    // usando CarBuilder. Devuelve la lista en orden.
    // El cars.bin base vive en assets como "cars.bin" (no en
    // graphics/cars/); si ahi falla, se intenta /sdcard/addcars/.
    static List<String> loadNames(Activity act) {
        ArrayList<String> out = new ArrayList<String>();
        byte[] all = null;
        try {
            InputStream in = act.getAssets().open("cars.bin");
            all = new byte[in.available()];
            int off = 0, n;
            while (off < all.length && (n = in.read(all, off, all.length - off)) > 0) off += n;
            in.close();
        } catch (Throwable t1) {
            try {
                java.io.FileInputStream fin = new java.io.FileInputStream("/sdcard/addcars/cars.bin");
                all = new byte[fin.available()];
                int off = 0, n;
                while (off < all.length && (n = fin.read(all, off, all.length - off)) > 0) off += n;
                fin.close();
            } catch (Throwable t2) {
                android.util.Log.e("TemplatePicker", "loadNames fallo", t2);
                return null;
            }
        }
        try {
            int count = CarBuilder.le(all, 8);
            int pos = 12;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec r = CarBuilder.rec(all, pos);
                if (r == null) break;
                // El Rec ya trae el nombre interno como String (campo
                // 'name'); no hay nameO ni hace falta CarBuilder.text.
                String name = r.name;
                if (name != null && name.length() > 0) out.add(name);
                pos = r.end;
            }
        } catch (Throwable t) {
            android.util.Log.e("TemplatePicker", "loadNames parse fallo", t);
            return null;
        }
        return out;
    }
}
