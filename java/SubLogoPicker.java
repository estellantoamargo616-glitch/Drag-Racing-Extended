package com.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * SubLogoPicker - elegir sub-logo en el generador de autos
 * (7 dic 2026, idea de Melissa: poder ponerle un sub-logo a un
 * auto al crearlo, y que los sub-logos que ya tenemos aparezcan
 * como opciones, como ya lo hace la lista de logos principal).
 *
 * La fila es espejo de la fila "Logo:": un LinearLayout vertical
 * con el label "Sub-logo:" y un Button "Elegir sub-logo...".
 * Se cuelga en el formulario con UNA linea en CarForm.show(),
 * tras el boton "Elegir logo...":
 *   SubLogoPicker.addRow(act, root)
 * (el instalador inserta esa linea; no se toca CarForm$5 ni
 * CarCreator a mano: el mapa se escribe desde CarCreator.create,
 * ver writeMap).
 *
 * COMO SE LISTAN LAS OPCIONES (listOptions):
 *   (a) los 14 sub-logos HORNEADOS: los VALORES del mapa horneado
 *       assets/sublogos.txt (RAM, Corvette, Mustang, Shelby, SVT,
 *       Viper, SRT, Nismo, AMG, Bowler, Brabus, Hamann,
 *       NovitecRosso, 9FF). Se leen del AssetManager en tiempo de
 *       ejecucion, asi la lista siempre esta en sync con el mapa
 *       horneado (no hay una lista fija que se pueda desfasar).
 *   (b) los que haya en /sdcard/addlogo/ (y en el dir de la app)
 *       que no esten ya en (a): el nombre es el basename del PNG
 *       sin extension (p. ej. "Top Secret Logo" de
 *       "Top Secret Logo.png", el Top Secret reservado). Un
 *       sub-logo nuevo solo tiene que estar ahi (processLogo lo
 *       deja) para aparecer como opcion.
 *   Primero va "Ninguno" (sin sub-logo: el comportamiento actual).
 *   La lista sale ordenada (TreeSet) y sin duplicados: si un
 *   externo tiene el mismo nombre que un horneado, sale una vez.
 *
 * COMO SE GUARDA LA ELECCION:
 *   `selected` es un estatico (null = ninguno). El picker lo pone
 *   al elegir; CarForm.show() lo resetea a null cada vez que se
 *   abre el formulario (en addRow). Al crear el auto con exito,
 *   CarCreator.create (parche del instalador, en su return de
 *   exito) llama a writeMap(nombreInterno, selected) y luego
 *   resetea selected a null. El nombre interno es el que
 *   CarForm$5 le pasa a CarCreator.create (del nameEdit o de
 *   toInternalName(desc)); la escritura va TRAS crear, no antes,
 *   porque el nombre solo es definitivo cuando el auto existe.
 *   Si no se eligio sub-logo (selected null/vacio), no se escribe
 *   nada y el auto queda con el logo de su marca.
 *
 * writeMap: escribe/actualiza la linea <nombreInterno>=<sublogo>
 * en /sdcard/addcars/sublogos.txt (el mapa externo que lee
 * SubLogo.imageFor). Si la linea ya existe para ese auto, se
 * reemplaza; si no, se anade. Si sub es vacio, se BORRA la linea
 * (vuelve al logo de marca). Nunca lanza: si falla, el auto ya
 * esta creado y el sub-logo es secundario.
 *
 * PROCESADO (7 dic 2026, confirmación de Melissa: los sub-logos
 * deben ajustarse COMO LOS PRINCIPALES, con la fórmula del
 * generador). Al elegir un sub-logo EXTERNO (de /sdcard/addlogo/,
 * p. ej. el Top Secret, que NO está procesado), se procesa ANTES
 * de guardar la selección con CarForm.processLogo (la misma
 * fórmula del picker de logos principal: removeBg tol 30 +
 * encajar en 140x100, sin ampliar; el resultado se guarda en
 * /sdcard/addlogo/<nombre>.png y el original se respalda la
 * primera vez en <nombre>.png.antes_sublogo). Los HORNEADOS no
 * se procesan (ya están en 140x100: los horneó fijar_sublogo.txt
 * con esa fórmula). processLogo NO detecta que la imagen quede
 * en blanco tras quitar el fondo, así que tras procesar se
 * verifica el resultado (isBlankPng): si quedó en blanco, se
 * restaura el respaldo (o se borra el blanco si no había
 * destino previo), NO se guarda la selección y se avisa con
 * toast. Si processLogo devuelve error, tampoco se guarda la
 * selección y se muestra el error con toast. Nada de esto rompe
 * el generador: cualquier fallo solo deja el botón como estaba.
 * processLogo es estático y package-private en CarForm (mismo
 * paquete com.mod que esta clase, igual que label y toast, que
 * ya se llaman desde aquí); para compilar, el stub de CarForm
 * del instalador lo declara con la misma firma. NO hay crop a
 * bbox en processLogo (eso es solo del fijar_sublogo.txt de la
 * PC): el generador escala la imagen ENTERA (tras removeBg) a
 * que quepa en 140x100, igual que los logos principales.
 *
 * La imagen NO se copia a ningun lado: si el sub-logo es horneado,
 * vive en el APK (assets/graphics/logos/<sub>.png) y SubLogo
 * (actualizado 7 dic) lo encuentra por assets; si es nuevo, ya
 * esta en /sdcard/addlogo/ (processLogo lo dejo ahi). Regla de
 * Melissa: nada critico solo fuera del APK; aqui lo critico (la
 * imagen horneada) sigue dentro del APK y el mapa externo solo
 * afecta a creados (su ausencia solo devuelve el logo de marca).
 *
 * Java 8, sin lambdas y SIN clases internas anonimas: esta clase
 * implementa View.OnClickListener (el boton) y
 * DialogInterface.OnClickListener (los items del dialogo), asi
 * javac produce UNA sola clase (sin $1, $2). Compila con
 * android.jar (patron TractionPicker/CurvePicker); CarForm.label
 * se resuelve con un stub en el instalador (solo para compilar,
 * no se instala).
 */
public class SubLogoPicker implements View.OnClickListener,
        DialogInterface.OnClickListener {

    /** Seleccion actual (null = ninguno). La pone el picker, la
     *  lee CarCreator.create tras crear el auto, y se resetea
     *  en addRow (al abrir el formulario) y tras escribir el mapa. */
    public static String selected = null;

    /** Primera opcion del dialogo: sin sub-logo. */
    public static final String NONE = "Ninguno";

    private static final String BAKED_MAP = "sublogos.txt";
    private static final String EXT_MAP = "/sdcard/addcars/sublogos.txt";
    private static final String EXT_LOGO_DIR = "/sdcard/addlogo/";
    private static final String EXT_LOGO_DIR_APP =
            "/sdcard/Android/data/com.creativemobile.DragRacing/files/addlogo/";

    /** Sufijo del respaldo del original al procesar un externo. */
    private static final String BAK_SUFFIX = ".antes_sublogo";

    /**
     * Fuente externa por basename (solo los de /sdcard/addlogo/ y
     * del dir de la app): basename -> ruta absoluta del archivo.
     * Lo llena listOptions() cada vez que se abre el dialogo; un
     * nombre que NO esta aqui es solo horneado (no se procesa).
     * Si un basename existe como .png y como .jpg, el .png manda
     * (es el que carga SubLogo.imageFor).
     */
    private static final Map<String, String> externalSrc =
            new HashMap<String, String>();

    private final Activity act;
    private final Button btn;
    private List<String> items;

    public SubLogoPicker(Activity act, Button btn) {
        this.act = act;
        this.btn = btn;
    }

    /**
     * Construye la fila "Sub-logo:" + boton "Elegir sub-logo..."
     * y la cuelga al final de `root` (el LinearLayout raiz del
     * formulario). Resetea `selected` a null (cada vez que se
     * abre el formulario se empieza sin sub-logo). El label usa
     * CarForm.label para que se vea igual que las demas filas.
     */
    public static void addRow(Activity act, LinearLayout root) {
        try {
            selected = null;
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.VERTICAL);
            TextView label = CarForm.label(act, "Sub-logo:");
            row.addView(label);
            Button b = new Button(act);
            b.setText("Elegir sub-logo...");
            row.addView(b, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            b.setOnClickListener(new SubLogoPicker(act, b));
        } catch (Throwable t) {
            // Si la fila no se puede construir, el formulario
            // sigue funcionando sin sub-logo (no se rompe nada).
        }
    }

    /** Click del boton "Elegir sub-logo...": muestra el dialogo
     *  con las opciones (Ninguno + horneados + externos). */
    public void onClick(View v) {
        try {
            List<String> opts = listOptions(act);
            items = opts;
            String[] names = opts.toArray(new String[opts.size()]);
            new AlertDialog.Builder(act).setTitle("Elige el sub-logo")
                    .setItems(names, this).show();
        } catch (Throwable t) {
            try {
                CarForm.toast(act, "No se pudo listar los sub-logos");
            } catch (Throwable t2) {
            }
        }
    }

    /** Click de un item del dialogo: guarda la eleccion y pone
     *  el nombre en el boton ("Sub-logo: <nombre>"); "Ninguno"
     *  limpia la eleccion y deja el boton como estaba. Si el
     *  sub-logo es EXTERNO (hay archivo en addlogo), se procesa
     *  con la fórmula del generador ANTES de guardar la selección;
     *  si el procesado falla (o queda en blanco), NO se guarda
     *  la selección y se avisa con toast, sin romper nada. Los
     *  horneados no se procesan (ya están en 140x100). */
    public void onClick(DialogInterface d, int which) {
        try {
            if (items == null || which < 0 || which >= items.size()) {
                return;
            }
            String sel = items.get(which);
            if (NONE.equals(sel)) {
                selected = null;
                btn.setText("Elegir sub-logo...");
            } else {
                String src = externalSrc.get(sel);
                if (src != null) {
                    String err = processExternal(sel, src);
                    if (err != null) {
                        try {
                            CarForm.toast(act, err);
                        } catch (Throwable t2) {
                        }
                        return;
                    }
                }
                selected = sel;
                btn.setText("Sub-logo: " + sel);
            }
        } catch (Throwable t) {
        }
    }

    /**
     * Opciones del picker: "Ninguno" primero, luego los valores
     * del mapa horneado (los 14) y los basenames de los PNG de
     * /sdcard/addlogo/ (y del dir de la app) que no esten ya.
     * Ordenados, sin duplicados. Nunca lanza; si todo falla,
     * solo queda "Ninguno".
     */
    public static List<String> listOptions(Activity act) {
        TreeSet<String> set = new TreeSet<String>();
        externalSrc.clear();
        // (a) Horneados: valores de assets/sublogos.txt.
        try {
            InputStream is = act.getAssets().open(BAKED_MAP);
            try {
                BufferedReader br = new BufferedReader(
                        new InputStreamReader(is, "UTF-8"));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.length() == 0) continue;
                    if (line.startsWith("#")) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String sub = line.substring(eq + 1).trim();
                    if (sub.length() > 0) set.add(sub);
                }
            } finally {
                try { is.close(); } catch (Throwable t) { }
            }
        } catch (Throwable t) {
        }
        // (b) Externos: basenames de PNG/JPG en addlogo/.
        addExternalNames(set, EXT_LOGO_DIR);
        addExternalNames(set, EXT_LOGO_DIR_APP);
        List<String> out = new ArrayList<String>();
        out.add(NONE);
        out.addAll(set);
        return out;
    }

    private static void addExternalNames(TreeSet<String> set,
            String dir) {
        try {
            File d = new File(dir);
            File[] fs = d.listFiles();
            if (fs == null) return;
            for (int i = 0; i < fs.length; i++) {
                File f = fs[i];
                if (f == null || !f.isFile()) continue;
                String n = f.getName();
                String low = n.toLowerCase(Locale.US);
                if (!low.endsWith(".png") && !low.endsWith(".jpg")
                        && !low.endsWith(".jpeg")) continue;
                int dot = n.lastIndexOf('.');
                if (dot <= 0) continue;
                String base = n.substring(0, dot).trim();
                if (base.length() == 0) continue;
                set.add(base);
                // Registrar la fuente externa (basename -> ruta).
                // Si el mismo basename ya esta, el .png manda
                // (es el que carga SubLogo.imageFor); si no, el
                // primero queda. /sdcard/addlogo/ se escanea
                // antes que el dir de la app, asi que manda.
                String prev = externalSrc.get(base);
                if (prev == null) {
                    externalSrc.put(base, f.getAbsolutePath());
                } else if (!prev.toLowerCase(Locale.US)
                        .endsWith(".png") && low.endsWith(".png")) {
                    externalSrc.put(base, f.getAbsolutePath());
                }
            }
        } catch (Throwable t) {
        }
    }

    /**
     * Procesa un sub-logo EXTERNO con la fórmula del generador
     * (CarForm.processLogo: removeBg tol 30 + encajar en 140x100,
     * sin ampliar, la misma que los logos principales). El
     * resultado se guarda en /sdcard/addlogo/<nombre>.png; el
     * original se respalda la primera vez en
     * <nombre>.png.antes_sublogo. Devuelve null si quedó listo
     * y no en blanco; si no, el mensaje de error para el toast
     * (y NO se guarda la selección). Nunca lanza.
     *
     * processLogo NO detecta que la imagen quede en blanco tras
     * quitar el fondo, así que el resultado se verifica con
     * isBlankPng: si quedó en blanco, se restaura el respaldo
     * (o se borra el blanco si no había destino previo) y se
     * devuelve el error. Si processLogo devuelve error, el
     * destino (si se tocó) queda como estaba o no se escribió.
     */
    private static String processExternal(String name, String src) {
        try {
            if (name == null || src == null) {
                return "Sub-logo no válido";
            }
            String destPath = EXT_LOGO_DIR + name + ".png";
            File dest = new File(destPath);
            File backup = new File(destPath + BAK_SUFFIX);
            boolean hadDest = dest.isFile();
            // Respaldo del original la primera vez.
            if (hadDest && !backup.isFile()) {
                copyFile(dest, backup);
            }
            String err = CarForm.processLogo(src, name);
            if (err != null && err.length() > 0) {
                return "Sub-logo: " + err;
            }
            if (isBlankPng(destPath)) {
                if (backup.isFile()) {
                    copyFile(backup, dest);
                } else if (!hadDest) {
                    try { dest.delete(); } catch (Throwable t) { }
                }
                return "El sub-logo quedó en blanco tras quitar "
                        + "el fondo";
            }
            return null;
        } catch (Throwable t) {
            return "No se pudo procesar el sub-logo";
        }
    }

    /**
     * ¿El PNG es todo transparente (sin contenido)? Decodifica
     * y busca un pixel con alfa > 0. true si esta en blanco o
     * no se puede leer (en ese caso se trata como fallo).
     * Nunca lanza.
     */
    private static boolean isBlankPng(String path) {
        try {
            Bitmap bmp = BitmapFactory.decodeFile(path);
            if (bmp == null) return true;
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w <= 0 || h <= 0) {
                try { bmp.recycle(); } catch (Throwable t) { }
                return true;
            }
            int[] px = new int[w * h];
            bmp.getPixels(px, 0, w, 0, 0, w, h);
            try { bmp.recycle(); } catch (Throwable t) { }
            for (int i = 0; i < px.length; i++) {
                if (((px[i] >>> 24) & 255) > 0) return false;
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    /** Copia un archivo (best effort). Devuelve true si se copió. */
    private static boolean copyFile(File src, File dst) {
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable t) { }
            try { if (out != null) out.close(); } catch (Throwable t) { }
        }
    }

    /**
     * Escribe/actualiza <carName>=<sub> en el mapa externo
     * /sdcard/addcars/sublogos.txt (lo crea con cabecera si no
     * existe). Si la linea ya existe para ese auto, se reemplaza;
     * si sub es vacio/null, se BORRA la linea. Nunca lanza.
     */
    public static void writeMap(String carName, String sub) {
        try {
            if (carName == null) return;
            String car = carName.trim();
            if (car.length() == 0) return;
            if (sub == null) sub = "";
            sub = sub.trim();
            File f = new File(EXT_MAP);
            List<String> lines = new ArrayList<String>();
            if (f.isFile()) {
                BufferedReader br = new BufferedReader(
                        new InputStreamReader(
                                new FileInputStream(f), "UTF-8"));
                try {
                    String line;
                    while ((line = br.readLine()) != null) {
                        lines.add(line);
                    }
                } finally {
                    try { br.close(); } catch (Throwable t) { }
                }
            }
            boolean done = false;
            for (int i = 0; i < lines.size(); i++) {
                String t = lines.get(i).trim();
                if (t.length() == 0 || t.startsWith("#")) continue;
                int eq = t.indexOf('=');
                if (eq <= 0) continue;
                if (!t.substring(0, eq).trim().equals(car)) continue;
                if (sub.length() == 0) {
                    lines.remove(i);
                } else {
                    lines.set(i, car + "=" + sub);
                }
                done = true;
                break;
            }
            if (!done && sub.length() > 0) {
                if (lines.isEmpty()) {
                    lines.add("# sublogos.txt (externo) - sub-logo "
                            + "por auto creado.");
                    lines.add("# Formato: NombreAuto=SubLogo "
                            + "(se parte por el PRIMER '=').");
                    lines.add("# Lo escribe el generador al crear "
                            + "un auto con sub-logo.");
                }
                lines.add(car + "=" + sub);
            }
            File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            OutputStreamWriter w = new OutputStreamWriter(
                    new FileOutputStream(f, false), "UTF-8");
            try {
                for (int i = 0; i < lines.size(); i++) {
                    w.write(lines.get(i));
                    w.write("\n");
                }
            } finally {
                try { w.close(); } catch (Throwable t) { }
            }
        } catch (Throwable t) {
            // Nunca lanzar: el auto ya se creo; el sub-logo es
            // secundario y su falta solo muestra el logo de marca.
        }
    }
}
