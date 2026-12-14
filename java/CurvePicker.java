package com.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Selector de curva de potencia en el formulario del generador (TotalFix).
 *
 * El auto nuevo hereda la curva de su plantilla: CarBuilder.build
 * copia la curva de la plantilla (m puntos en t.cO, 8 bytes por punto:
 * X int + Y int) y escala Y por k = hp/maxY, asi que la FORMA de la
 * curva es la de la plantilla. Si la plantilla revoluciona lento de
 * entrada (ej. MC12 Corsa), la curva base queda floja abajo. Este
 * selector deja elegir de que auto se toma la curva, como el
 * TemplatePicker.
 *
 * Sin opcion "Automatica": siempre un auto concreto. Por defecto la
 * curva es la de la plantilla (el boton muestra su nombre cuando la
 * plantilla es manual, o "plantilla" si es automatica); al elegir
 * otro auto en el dialogo queda fijado en ese.
 *
 * El fix se aplica en CarCreator.create, justo despues de
 * CarBuilder.build (y despues de TractionPicker.applyTraction):
 *   invoke-static {vBase}, Lcom/mod/CurvePicker;->setBase([B)V
 *     ... antes del build, con vBase = primer registro del rango
 *     del build (la base, cars.bin) ...
 *   invoke-static {v1, vHp}, Lcom/mod/CurvePicker;->applyCurve([BF)[B
 *   move-result-object v1
 * La base se guarda con setBase porque despues del build ya no esta
 * en ningun registro (el resultado la pisa). La curva vive entre las
 * marchas y los 12 floats fO del registro; como el m puede diferir
 * del de la plantilla, applyCurve rearma el registro: cabecera hasta
 * mO + curva nueva + resto desde fO.
 *
 * Java 8, sin lambdas: solo clases internas anonimas.
 */
public class CurvePicker {

    // Nombre interno del auto del que se toma la curva.
    // null = aun no elegido: usar la curva de la plantilla (la que
    // CarBuilder.build ya copio; applyCurve no toca nada).
    public static String curveSource = null;

    // La base (cars.bin) del ultimo build. La guarda CarCreator con
    // setBase antes de llamar a CarBuilder.build, porque despues del
    // build la base ya no esta en ningun registro.
    public static byte[] lastBase = null;

    public static void setBase(byte[] base) { lastBase = base; }

    // Crea el boton "curva: <nombre>" y lo agrega al layout del
    // formulario (justo despues del spinner de traccion). Al picarlo
    // abre el dialogo con todos los autos. Lo llama el CarForm con
    // una sola linea smali, para no hacer UI en smali.
    public static void addButton(final Activity act, LinearLayout parent) {
        final Button b = new Button(act);
        refreshLabel(b);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { show(act, b); }
        });
        parent.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    // Pone la etiqueta del boton con el auto del que se toma la
    // curva: el elegido, o la plantilla manual si hay una, o
    // "plantilla" si la plantilla es automatica (su nombre no se
    // conoce desde Java; lo anuncia el aviso al crear).
    public static void refreshLabel(Button b) {
        String s = curveSource;
        if (s == null) s = TemplatePicker.manualTemplate;
        if (s == null) s = "plantilla";
        b.setText("curva: " + s);
    }

    // Muestra el dialogo con todos los autos de cars.bin. Al elegir,
    // guarda curveSource, actualiza la etiqueta del boton y avisa con
    // toast. Sin opcion "Automatica": siempre un auto concreto.
    public static void show(final Activity act, final Button b) {
        final List<String> names = loadNames(act);
        if (names == null || names.size() == 0) {
            Toast.makeText(act, "No se pudo leer la lista de autos", Toast.LENGTH_SHORT).show();
            return;
        }
        final CharSequence[] items = new CharSequence[names.size()];
        for (int i = 0; i < names.size(); i++) items[i] = names.get(i);
        int checked = -1;
        String cur = curveSource;
        if (cur == null) cur = TemplatePicker.manualTemplate;
        if (cur != null) {
            for (int i = 0; i < names.size(); i++) {
                if (names.get(i).equals(cur)) { checked = i; break; }
            }
        }
        new AlertDialog.Builder(act)
            .setTitle("Curva de potencia")
            .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    curveSource = names.get(which);
                    refreshLabel(b);
                    Toast.makeText(act, "Curva: " + curveSource, Toast.LENGTH_SHORT).show();
                    d.dismiss();
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    // Lee los nombres internos de todos los autos de cars.bin
    // usando CarBuilder (igual que TemplatePicker.loadNames).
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
                android.util.Log.e("CurvePicker", "loadNames fallo", t2);
                return null;
            }
        }
        try {
            int count = le(all, 8);
            int pos = 12;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec r = CarBuilder.rec(all, pos);
                if (r == null) break;
                String name = r.name;
                if (name != null && name.length() > 0) out.add(name);
                pos = r.end;
            }
        } catch (Throwable t) {
            android.util.Log.e("CurvePicker", "loadNames parse fallo", t);
            return null;
        }
        return out;
    }

    // Aplica la curva elegida al registro recien construido por
    // CarBuilder.build, usando la base guardada por setBase.
    // Si curveSource es null (sin elegir) no toca nada: el auto queda
    // con la curva de su plantilla. Devuelve el registro nuevo (o el
    // mismo si no habia nada que cambiar).
    public static byte[] applyCurve(byte[] rec, float hp) {
        return applyCurve(rec, hp, lastBase);
    }

    // Nucleo: reemplaza la curva del registro por la del auto
    // curveSource, tomada de base (cars.bin), escalando Y por
    // hp/maxY_de_esa_curva (igual que hace CarBuilder.build con la
    // plantilla). Como el m puede diferir, rearma el registro:
    // cabecera hasta mO + curva nueva + resto desde fO.
    public static byte[] applyCurve(byte[] rec, float hp, byte[] base) {
        if (rec == null || base == null) return rec;
        if (curveSource == null) return rec;
        if (hp <= 0) return rec;
        try {
            CarBuilder.Rec nr = CarBuilder.rec(rec, 0);
            if (nr == null) return rec;
            CarBuilder.Rec cr = find(base, curveSource);
            if (cr == null || cr.m <= 0 || cr.m > 200) return rec;
            int maxY = 1;
            for (int i = 0; i < cr.m; i++) {
                int y = le(base, cr.cO + 8 * i + 4);
                if (y > maxY) maxY = y;
            }
            double k = hp / (double) maxY;
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(rec, 0, nr.mO);
            writeInt(o, cr.m);
            for (int i = 0; i < cr.m; i++) {
                int x = le(base, cr.cO + 8 * i);
                int y = le(base, cr.cO + 8 * i + 4);
                writeInt(o, x);
                writeInt(o, (int) Math.round(y * k));
            }
            o.write(rec, nr.fO, nr.end - nr.fO);
            return o.toByteArray();
        } catch (Throwable t) {
            // Sin curva nueva: el auto queda con la de su plantilla.
            return rec;
        }
    }

    // Busca un auto por nombre interno en cars.bin (base). Igual que
    // CarBuilder.find del Java de referencia.
    static CarBuilder.Rec find(byte[] b, String name) {
        try {
            int count = le(b, 8);
            int pos = 12;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec r = CarBuilder.rec(b, pos);
                if (r == null) return null;
                if (r.name != null && r.name.equals(name)) return r;
                pos = r.end;
            }
        } catch (Throwable t) {
            return null;
        }
        return null;
    }

    // Entero little-endian de 4 bytes (igual que CarBuilder.le).
    static int le(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8)
            | ((b[p + 2] & 0xFF) << 16) | ((b[p + 3] & 0xFF) << 24);
    }

    static void writeInt(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }
}
