package com.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Editor post-creacion de autos creados.
 *
 * La idea (Melissa, 5 dic): no se puede controlar el tamano del PNG
 * antes de crear el auto, asi que se controla DESPUES de crearlo. El
 * editor es un segundo editor: boton EDITAR AUTO junto al CREAR AUTO
 * en la lista de marcas, seccion nueva con el fondo del garage,
 * pellizcar o agrandar el PNG en tiempo real, GUARDAR y que se quede.
 *
 * Fase 1 (VERIFICADA en juego 6 dic 12:59): boton + lista de creados.
 * Fase 2 (VERIFICADA en juego 6 dic 13:12, con captura): al elegir
 * un auto se abre el editor visual (CarEditorView): fondo del
 * garage, el _Detail.png del creado alineado en la linea amarilla,
 * el Impreza P1 al lado como referencia, cuadro del bbox con
 * cruces verdes, marcas de rueda y de nitro. Melissa 13:14: "la
 * vista esta siendo honesta" (la escala del editor es CORRECTA, el
 * Tsuru x0.8 si se ve asi de chico al lado del Impreza P1).
 * Fase 3 (este archivo): la vista ya pellizca y arrastra el auto
 * en vivo (editS/editTx/editTy en coordenadas del lienzo); SOLO
 * VISUAL, sin guardar (Fase 4).
 * Fase 4 (VERIFICAR en juego): GUARDAR escribe el _Detail.png
 * transformado (misma escala+traslacion que la vista, interpolacion
 * bilineal) y parchea el fx en el registro EN SITIO (patron
 * saveToRecord, atomico via .tmp), con respaldo la primera vez y
 * reload() por reflexion. DECISION fuera-de-lienzo (6 dic): si el
 * bbox transformado CABE en el lienzo pero esta desplazado fuera,
 * se RECENTRA al guardar (la posicion no manda en el tamano: el
 * juego encuadra por bbox y cuerpo+fx+nitro se mueven juntos).
 * Tras guardar, el editor se recarga desde disco: el estado
 * guardado es la nueva base (editS=1, tx=ty=0) y un segundo
 * GUARDAR sin editar no escribe nada ("Sin cambios").
 *
 * LISTA DE REFERENCIA + AGRANDAR + MOVER NITRO (6 dic): el dialogo
 * es vertical (fila con la vista 72% + lista deslizable 28% con
 * los 110 originales de cars.bin; abajo GUARDAR/RESTAURAR/NITRO/
 * VOLVER). Al tocar un nombre, ese auto pasa a ser la referencia
 * (cambiarReferencia: su _Detail.png de los assets, su lienzo y
 * su bbox; las bbox salen de diferentes tamanos porque los
 * lienzos son diferentes, y eso es lo que se quiere: comparar
 * lienzo vs lienzo con la escala comun). AVAIL 0.28 -> 0.50 (SOLO
 * visual, los dos autos por el mismo factor). MODO NITRO: con 1
 * dedo se mueve la flama (su base sigue al dedo, como el
 * NitroView del generador, ancla de carrera); GUARDAR escribe la
 * posicion movida (la de la vista, en coordenadas del registro).
 *
 * FIX v2.1 (5 dic): tap() hacia 'if (!(c instanceof Activity))
 * return;' y se salia EN SILENCIO. El contexto que le pasa
 * BrandListView es MainMenu.instance, que al parecer NO es una
 * Activity, asi que el boton aparecia pero al tocarlo no pasaba
 * nada (ni dialogo, ni toast, ni error). Ahora tap NUNCA sale en
 * silencio: resuelve la Activity (contexto directo, cadena de
 * ContextWrapper, o por reflexion desde MainMenu.instance) y si
 * no la puede resolver muestra un toast con la clase real del
 * contexto, para diagnosticar. El posteo al hilo UI se hace con
 * Handler(Looper.getMainLooper()) (patron del GenTuner), asi no
 * depende de tener la Activity para postear.
 *
 * LECCION v2.2 (5 dic): el instalador debe copiar TODOS los
 * CarEditor*.smali y CarEditorView*.smali (incluidas las internas
 * $1, $2...); si solo copia el .smali principal, el tap revienta
 * con NoClassDefFoundError.
 *
 * No toca: precio, curvas, peso, marchas, sonido, guardado,
 * dealer_gears.txt, NitroView ni ningun otro archivo. Solo LEE
 * cars_extra.bin y los PNGs para mostrarlos.
 *
 * FLAMA REAL + ARRASTRE DESDE LA IZQUIERDA (6 dic): la
 * lista tenia las letras grises sobre fondo negro (ahora
 * blancas: AdapterBlanco, getView pone Color.WHITE) y el nitro
 * se dibujaba como una barrita naranja que el dedo tapaba al
 * arrastrar. Ahora la vista dibuja la flama real de nitro.png
 * y en modo NITRO la base sigue a (dedoX + 220, dedoY). Lo que
 * se guarda sigue siendo la posicion de la flama.
 *
 * FASE 6 (6 dic): RUEDA F (altura delantera independiente) y
 * RUEDAS (tamano de llanta por separado). Tres modos excluyentes
 * (NITRO, RUEDA F, RUEDAS) en la barra: GUARDAR/RESTAURAR/NITRO/
 * RUEDA F/RUEDAS/VOLVER. RUEDA F: arrastrar vertical mueve la
 * rueda DELANTERA arriba/abajo (editFy, en coordenadas del lienzo
 * original); al guardar, Y2/d2y quedan distintos de Y1/d1y (el
 * registro ya no pone la misma altura a las dos ruedas). RUEDAS:
 * tocar una rueda y arrastrar vertical cambia SU tamano
 * (editScaleR/F, multiplicadores de wheel1Scale/wheel2Scale, los
 * dos floats tras wheel2Name; los discos de 43 px NO se re-cortan).
 *
 * ESTIRAR (10 dic): escala NO uniforme (editSx, editSy) para
 * estirar/achatar el auto a lo largo (X) y a lo alto (Y). Cuatro
 * modos excluyentes (NITRO, RUEDA F, RUEDAS, ESTIRAR) con el
 * boton ESTIRAR ($10). En modo ESTIRAR, arrastrar con 1 dedo:
 * horizontal = largo, vertical = alto (factor multiplicativo por
 * cada 300 px, clamp por eje 0.2-3.0). GUARDAR remuestrea el
 * _Detail.png con (sxT, syT) = (s*sx, s*sy) y transforma el fx
 * (X x sxT, Y x syT); wheelD NO cambia (ruedas redondas) y el
 * nitro se mueve con el cuerpo. El crecimiento de lienzo y
 * reSellarBorde funcionan por eje.
 *
 * RECORTAR AIRE (10 dic): recorta el relleno transparente del
 * _Detail.png al bbox del contenido + 2 px de margen, SIN cambiar
 * el tamano del auto en juego (el bbox del contenido es el mismo,
 * solo el lienzo queda ajustado). Boton de ACCION ($11), no un
 * modo: se presiona una vez y recorta el aire del auto actual
 * (solo en memoria; GUARDAR lo escribe, RESTAURAR lo descarta).
 * Desplaza todas las coords del fx por el origen del recorte
 * (ruedas, nitro); wheelD NO cambia. El auto en pantalla se ve
 * IGUAL al recortar (la escala comun sigue atada al lienzo
 * original y la traslacion se compensa).
 * El parche al CarBuilder para que al CREAR el registro ya use el
 * frontWheelY del WheelPicker NO va aqui: es instalador aparte
 * (diseno en diseno_fase6_carbuilder_horneados.txt), porque el
 * smali vivo no esta en la VM. Los horneados tampoco se editan
 * todavia (mismo documento: diseno + riesgos).
 *
 * SIN LIMITE DE LIENZO (7 dic, decision de Melissa): el auto se
 * puede poner AL TAMANO QUE SE QUIERA (achique o agrande, sin
 * tope de escala mas alla del pellizco 0.2-3.0); si el bbox
 * transformado NO cabe en el lienzo, el LIENZO CRECE para que
 * quepa (por eje: el eje que no cabe crece a bbox + 2*MARGEN, el
 * que cabe se queda y recentra si esta desplazado). El lienzo
 * nunca se ACHICA. El juego encuadra por bbox del contenido, asi
 * que un lienzo mayor no cambia el tamano del auto: lo que manda
 * es el bbox, y el fx (ruedas, nitro) se transforma con la misma
 * escala+traslacion que el PNG, asi cuerpo y fx quedan
 * coherentes. La validacion del PNG transformado ya NO compara
 * el bbox medido contra el teorico (fix2, 7 dic): el bbox medido
 * es inestable cuando los extremos los definen pixelitos de 1 px
 * (llave de oro) y rechazaba cambios legitimos de tamano/lienzo.
 * Solo se valida lo que de verdad puede salir mal (dimensiones,
 * bbox teorico dentro del lienzo nuevo, PNG no en blanco), y los
 * pixeles del borde del bbox se re-sellan opacos tras el
 * remuestreo para que el bbox guardado sea el que la usuaria
 * puso.
 *
 * Java 8, sin lambdas: solo clases internas anonimas.
 */
public class CarEditor {

    static final String ADD_CARS = "/sdcard/addcars/";

    // Margen (px) que queda alrededor del contenido cuando el
    // lienzo CRECE al guardar (SIN LIMITE DE LIENZO, 7 dic): el
    // lienzo nuevo es bbox + 2*MARGEN, asi el contenido queda
    // centrado y sin tocar el borde. No manda en el tamano del
    // juego (manda el bbox), solo deja el PNG bien formado.
    static final int MARGEN_LIENZO = 4;

    // Fondo del garage y referencia: rutas DENTRO del APK (assets).
    // Nada critico fuera del APK (regla de Melissa).
    static final String FONDO_GARAGE = "graphics/garage/garage.jpg";
    static final String REF_PNG = "graphics/cars/Impreza_P1_Detail.png";

    // Datos del auto que se esta editando (Fase 2). Todo se carga
    // en cargar() antes de abrir la vista.
    static class Datos {
        String name;
        Bitmap detail;      // _Detail.png del creado
        Bitmap fondo;       // garage.jpg (assets del APK)
        Bitmap ref;         // Impreza P1 (assets del APK)
        String refName;     // nombre de la referencia actual
        int canvasW, canvasH;           // lienzo del creado
        int bboxL, bboxT, bboxR, bboxB; // bbox del contenido
        int refCanvasW, refCanvasH;     // lienzo de la referencia
        int refBboxL, refBboxT, refBboxR, refBboxB;
        float x1, y1, x2, y2;           // esquinas de neumatico
        float d1x, d1y, d2x, d2y;       // esquinas de disco
        // FASE 6: escalas de llanta del registro (trasera/delantera,
        // 1.0 por defecto): wheel1Scale/wheel2Scale, los dos floats
        // tras wheel2Name. Al guardar se multiplican por
        // editScaleR/editScaleF de la vista.
        float wheel1Scale, wheel2Scale;
        int nitroX, nitroY;
        boolean hasFx, hasNitro, hasRef, hasFondo;
        String aviso; // lo que falto cargar (null si todo bien)
    }

    // Lista de referencia: sus items se ven BLANCOS sobre el
    // fondo negro (6 dic, verificado en juego: con
    // simple_list_item_1 salian grises contra el fondo negro y
    // no se leian). Clase interna con NOMBRE propio (no anonima)
    // para no renumerar las $1-$7 de los botones (GUARDAR $3,
    // RESTAURAR $4, VOLVER $5, NITRO $6, lista $7). El fondo
    // negro de la lista no cambia, ni su scroll ni su
    // comportamiento.
    static class AdapterBlanco extends ArrayAdapter<String> {
        AdapterBlanco(Context c, List<String> nombres) {
            super(c, android.R.layout.simple_list_item_1, nombres);
        }
        @Override
        public View getView(int pos, View v, ViewGroup p) {
            View row = super.getView(pos, v, p);
            ((android.widget.TextView) row).setTextColor(
                    Color.WHITE);
            return row;
        }
    }

    // Punto de entrada desde la casilla EDITAR AUTO de la lista de
    // marcas (BrandListView). Mismo patron que Creator.tap, pero sin
    // salidas silenciosas: si algo falla, se muestra con toast.
    public static void tap(final Context c) {
        final String ctxCls = (c == null) ? "null"
                : c.getClass().getName();
        final Activity act = resolveActivity(c);
        // Posteo al hilo UI sin depender de la Activity (GenTuner
        // usa este mismo patron).
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            public void run() {
                try {
                    if (act == null) {
                        // Sin Activity no hay dialogo posible, pero
                        // NUNCA en silencio: el toast dice que clase
                        // es el contexto que nos pasaron.
                        if (c != null) {
                            toast(c, "CarEditor: contexto no es "
                                    + "Activity: " + ctxCls);
                        }
                        return;
                    }
                    showList(act);
                } catch (Throwable t) {
                    Context cc = (act != null) ? act : c;
                    if (cc != null) toast(cc, "Error: " + t);
                }
            }
        });
    }

    // Resuelve la Activity a partir del contexto que nos pasan.
    // Orden: (a) el contexto mismo es una Activity; (b) cadena de
    // ContextWrapper (getBaseContext); (c) por reflexion desde
    // MainMenu.instance (getActivity/getCurrentActivity, o un campo
    // que guarde la Activity); (d) los mismos metodos sobre el
    // contexto recibido. null si no se puede resolver.
    static Activity resolveActivity(Context c) {
        if (c == null) return null;
        if (c instanceof Activity) return (Activity) c;
        try {
            Context cur = c;
            for (int i = 0; i < 10 && cur != null; i++) {
                if (cur instanceof Activity) return (Activity) cur;
                if (cur instanceof ContextWrapper) {
                    cur = ((ContextWrapper) cur).getBaseContext();
                } else {
                    break;
                }
            }
        } catch (Throwable t) {
        }
        try {
            Class<?> mm = Class.forName(
                    "com.creativemobile.DragRacing.menus.MainMenu");
            Field f = null;
            try {
                f = mm.getField("instance");
            } catch (Throwable t) {
                try {
                    f = mm.getDeclaredField("instance");
                    f.setAccessible(true);
                } catch (Throwable t2) {
                }
            }
            if (f != null) {
                Object inst = f.get(null);
                if (inst instanceof Activity) return (Activity) inst;
                Activity a = tryActivityMethods(inst);
                if (a != null) return a;
            }
        } catch (Throwable t) {
        }
        try {
            return tryActivityMethods(c);
        } catch (Throwable t) {
            return null;
        }
    }

    // Intenta getActivity()/getCurrentActivity()/getContext() sobre
    // un objeto, y campos publicos que guarden una Activity.
    static Activity tryActivityMethods(Object o) {
        if (o == null) return null;
        String[] names = {"getActivity", "getCurrentActivity",
                "getContext"};
        for (int i = 0; i < names.length; i++) {
            try {
                Method m = o.getClass().getMethod(names[i]);
                Object r = m.invoke(o);
                if (r instanceof Activity) return (Activity) r;
                if (r instanceof Context) {
                    Activity a = resolveActivity((Context) r);
                    if (a != null) return a;
                }
            } catch (Throwable t) {
            }
        }
        try {
            Field[] fs = o.getClass().getFields();
            for (int i = 0; i < fs.length; i++) {
                try {
                    Object v = fs[i].get(o);
                    if (v instanceof Activity) return (Activity) v;
                } catch (Throwable t) {
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }

    // Lista de creados: dialogo con los nombres de cars_extra.bin.
    // Al elegir uno se abre el editor (Fase 2).
    static void showList(final Activity act) {
        List<String> names = extraNames();
        if (names == null) {
            toast(act, "No se pudo leer cars_extra.bin");
            return;
        }
        if (names.isEmpty()) {
            toast(act, "No hay autos creados para editar");
            return;
        }
        final String[] items = names.toArray(new String[names.size()]);
        new AlertDialog.Builder(act)
            .setTitle("Editar auto creado")
            .setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                    openEditor(act, items[which]);
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    // Abre el editor visual (Fase 2) para un creado. Dialogo a
    // pantalla completa (patron GenTuner) con la vista y un boton
    // VOLVER abajo. Si algo critico falla, toast y no se abre.
    static void openEditor(Activity act, String name) {
        Datos d;
        try {
            d = cargar(act, name);
        } catch (Throwable t) {
            toast(act, "Error al cargar " + name + ": " + t);
            return;
        }
        if (d == null || d.detail == null) {
            toast(act, "No se pudo cargar el auto: " + name);
            return;
        }
        final Dialog dlg = new Dialog(act,
            android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        // Layout (lista de referencia, 6 dic): vertical. Arriba la
        // fila con la vista (72%) y la lista deslizable (28%);
        // abajo la barra de botones. Antes era un FrameLayout con
        // la vista a pantalla completa y la barra flotando encima.
        final LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout fila = new LinearLayout(act);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        final CarEditorView[] vista = new CarEditorView[1];
        vista[0] = new CarEditorView(act, d);
        // La vista recibe los toques (pellizco/arrastre, Fase 3).
        vista[0].setClickable(true);
        final LinearLayout.LayoutParams paramsVista =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.MATCH_PARENT, 72f);
        fila.addView(vista[0], paramsVista);
        // Lista deslizable de referencia (derecha, 28%): los 110
        // originales de cars.bin. Al tocar un nombre, ese auto
        // pasa a ser la referencia (cambiarReferencia). No
        // interfiere con el pellizco/arrastre: es otra vista, los
        // toques caen en ella, no en el CarEditorView. Su listener
        // se pone DESPUES de los botones (ver abajo), para que el
        // orden de las clases internas no cambie (GUARDAR $3,
        // RESTAURAR $4, VOLVER $5, NITRO $6, lista $7).
        final List<String> nombres = nombresOriginales(act);
        final ListView lista = new ListView(act);
        lista.setBackgroundColor(Color.rgb(20, 20, 24));
        if (nombres != null && !nombres.isEmpty()) {
            // AdapterBlanco: texto BLANCO sobre el fondo negro
            // (con el adapter por defecto salia gris y no se
            // leia). La lista, su scroll y su comportamiento no
            // cambian.
            ArrayAdapter<String> adap = new AdapterBlanco(act,
                    nombres);
            lista.setAdapter(adap);
            int idxRef = nombres.indexOf("Impreza P1");
            if (idxRef >= 0) lista.setSelection(idxRef);
        } else if (nombres == null) {
            toast(act, "No se pudo leer cars.bin (lista vacia)");
        }
        fila.addView(lista, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 28f));
        root.addView(fila, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // Barra inferior (Fase 4 + lista/nitro + Fase 6 +
        // ESTIRAR + RECORTAR AIRE): GUARDAR escribe PNG + fx y
        // recarga la vista desde disco; RESTAURAR vuelve la vista
        // a los valores con los que se abrio (solo en pantalla);
        // NITRO activa el modo mover-nitro (arrastrar mueve la
        // flama, no el auto); RUEDA F activa el modo altura
        // delantera (arrastrar vertical mueve la rueda delantera
        // arriba/abajo); RUEDAS activa el modo tamano de llanta
        // (tocar una rueda y arrastrar vertical cambia SU
        // tamano); ESTIRAR activa el modo estirar/achatar
        // (arrastrar horizontal = largo, vertical = alto);
        // RECORTAR AIRE recorta el aire del PNG (una vez, en
        // memoria; GUARDAR lo escribe, RESTAURAR lo descarta);
        // VOLVER cierra sin guardar. Al guardar, la vista se
        // recrea en la fila (indice 0, con los mismos params 72%).
        LinearLayout barra = new LinearLayout(act);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_HORIZONTAL);
        // NITRO se declara ANTES que GUARDAR: su handler resetea
        // el texto al recargar la vista tras guardar.
        final Button nitroB = new Button(act);
        nitroB.setText("NITRO");
        // FASE 6: los botones de modo se declaran aqui (para el
        // orden de la barra) pero sus listeners se ponen DESPUES
        // del listener de la lista, para no renumerar las clases
        // internas existentes (GUARDAR $3, RESTAURAR $4, VOLVER
        // $5, NITRO $6, lista $7; RUEDA F $8, RUEDAS $9).
        final Button ruedaFB = new Button(act);
        ruedaFB.setText("RUEDA F");
        final Button ruedasB = new Button(act);
        ruedasB.setText("RUEDAS");
        // ESTIRAR: boton de modo (10 dic). Se declara aqui (para
        // el orden de la barra) pero su listener se pone DESPUES
        // del de RUEDAS, para no renumerar las clases internas
        // existentes (GUARDAR $3, RESTAURAR $4, VOLVER $5, NITRO
        // $6, lista $7, RUEDA F $8, RUEDAS $9; ESTIRAR $10).
        final Button estirarB = new Button(act);
        estirarB.setText("ESTIRAR");
        // RECORTAR AIRE: boton de ACCION (10 dic), no un modo.
        // Se declara aqui (para el orden de la barra) pero su
        // listener se pone DESPUES del de ESTIRAR, para no
        // renumerar las clases internas existentes (GUARDAR $3,
        // RESTAURAR $4, VOLVER $5, NITRO $6, lista $7, RUEDA F
        // $8, RUEDAS $9, ESTIRAR $10; RECORTAR AIRE $11).
        final Button recortarB = new Button(act);
        recortarB.setText("RECORTAR AIRE");
        Button guardarB = new Button(act);
        guardarB.setText("GUARDAR");
        guardarB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (guardar(act, name, vista[0])) {
                        // Estado guardado = nueva base: recargar
                        // la vista desde disco (editS=1, tx=ty=0).
                        // Si no se puede recargar, se cierra el
                        // editor (al reabrirlo ya trae lo guardado).
                        Datos nd = null;
                        try {
                            nd = cargar(act, name);
                        } catch (Throwable t) {
                        }
                        if (nd != null && nd.detail != null) {
                            CarEditorView nv =
                                    new CarEditorView(act, nd);
                            nv.setClickable(true);
                            fila.removeView(vista[0]);
                            fila.addView(nv, 0, paramsVista);
                            vista[0] = nv;
                            // La vista nueva trae los cuatro modos
                            // apagados: los cuatro botones vuelven
                            // a su texto de reposo (FASE 6 +
                            // ESTIRAR).
                            nitroB.setText("NITRO");
                            ruedaFB.setText("RUEDA F");
                            ruedasB.setText("RUEDAS");
                            estirarB.setText("ESTIRAR");
                        } else {
                            toast(act, "Guardado, pero no se pudo "
                                    + "recargar la vista: vuelve a "
                                    + "abrir el editor");
                            dlg.dismiss();
                        }
                    }
                } catch (Throwable t) {
                    toast(act, "Error al guardar: " + t);
                }
            }
        });
        Button restaurarB = new Button(act);
        restaurarB.setText("RESTAURAR");
        restaurarB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                vista[0].restaurar();
                // restaurar() apaga los cuatro modos en la vista:
                // los cuatro botones vuelven a su texto de reposo.
                nitroB.setText("NITRO");
                ruedaFB.setText("RUEDA F");
                ruedasB.setText("RUEDAS");
                estirarB.setText("ESTIRAR");
            }
        });
        Button volver = new Button(act);
        volver.setText("VOLVER");
        volver.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        nitroB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!vista[0].getDatos().hasNitro) {
                    toast(act, "Este auto no tiene nitro");
                    return;
                }
                boolean on = !vista[0].isModoNitro();
                vista[0].setModoNitro(on);
                nitroB.setText(on ? "NITRO: ON" : "NITRO");
                // Los modos son excluyentes: al encender NITRO,
                // los otros tres botones vuelven a su texto de
                // reposo (la vista ya apago esos modos).
                if (on) {
                    ruedaFB.setText("RUEDA F");
                    ruedasB.setText("RUEDAS");
                    estirarB.setText("ESTIRAR");
                }
                toast(act, on
                        ? "Mover nitro: arrastra con 1 dedo (la "
                        + "flama queda a la derecha del dedo)"
                        : "Mover nitro: OFF (arrastrar mueve el auto)");
            }
        });
        // Listener de la lista (DESPUES de los botones, para que
        // el orden de las clases internas no cambie: GUARDAR $3,
        // RESTAURAR $4, VOLVER $5, NITRO $6, lista $7).
        lista.setOnItemClickListener(
                new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v,
                    int pos, long id) {
                cambiarReferencia(act, vista[0], nombres.get(pos));
            }
        });
        // FASE 6: listeners de RUEDA F ($8) y RUEDAS ($9), DESPUES
        // del de la lista para no renumerar las $1-$7. Los modos
        // son excluyentes: al encender uno, los otros dos botones
        // vuelven a su texto de reposo (la vista ya apago esos
        // modos con setModoRuedaF/setModoRuedas).
        ruedaFB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!vista[0].getDatos().hasFx) {
                    toast(act, "Este auto no tiene registro "
                            + "de ruedas");
                    return;
                }
                boolean on = !vista[0].isModoRuedaF();
                vista[0].setModoRuedaF(on);
                ruedaFB.setText(on ? "RUEDA F: ON" : "RUEDA F");
                if (on) {
                    nitroB.setText("NITRO");
                    ruedasB.setText("RUEDAS");
                    estirarB.setText("ESTIRAR");
                }
                toast(act, on
                        ? "Rueda delantera: arrastrala arriba/abajo "
                        + "con 1 dedo (solo la altura)"
                        : "Rueda delantera: OFF");
            }
        });
        ruedasB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!vista[0].getDatos().hasFx) {
                    toast(act, "Este auto no tiene registro "
                            + "de ruedas");
                    return;
                }
                boolean on = !vista[0].isModoRuedas();
                vista[0].setModoRuedas(on);
                ruedasB.setText(on ? "RUEDAS: ON" : "RUEDAS");
                if (on) {
                    nitroB.setText("NITRO");
                    ruedaFB.setText("RUEDA F");
                    estirarB.setText("ESTIRAR");
                }
                toast(act, on
                        ? "Tamano de rueda: toca una rueda y "
                        + "arrastra arriba/abajo (arriba = mas grande)"
                        : "Tamano de rueda: OFF");
            }
        });
        // ESTIRAR: listener ($10), DESPUES del de RUEDAS para no
        // renumerar las $1-$9. Los modos son excluyentes: al
        // encender uno, los otros tres botones vuelven a su texto
        // de reposo (la vista ya apago esos modos con
        // setModoEstirar). No pide hasFx: estirar trabaja sobre
        // el PNG del cuerpo (siempre presente); el fx se
        // transforma solo si el registro lo trae.
        estirarB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !vista[0].isModoEstirar();
                vista[0].setModoEstirar(on);
                estirarB.setText(on ? "ESTIRAR: ON" : "ESTIRAR");
                if (on) {
                    nitroB.setText("NITRO");
                    ruedaFB.setText("RUEDA F");
                    ruedasB.setText("RUEDAS");
                }
                toast(act, on
                        ? "Estirar: arrastra con 1 dedo (derecha "
                        + "= mas largo, abajo = mas alto)"
                        : "Estirar: OFF");
            }
        });
        // RECORTAR AIRE: boton de ACCION ($11), DESPUES del de
        // ESTIRAR para no renumerar las $1-$10. No es un modo:
        // se presiona una vez y recorta el aire del auto actual
        // (solo en memoria; GUARDAR lo escribe, RESTAURAR lo
        // descarta). No pide hasFx: recortar trabaja sobre el
        // PNG del cuerpo (siempre presente); el fx se desplaza
        // solo si el registro lo trae. El mensaje del recorte
        // (cuanto se recorto, o "Sin aire que recortar") sale
        // con toast.
        recortarB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String msg = vista[0].recortarAire();
                if (msg != null) toast(act, msg);
            }
        });
        barra.addView(guardarB);
        barra.addView(restaurarB);
        barra.addView(nitroB);
        barra.addView(ruedaFB);
        barra.addView(ruedasB);
        barra.addView(estirarB);
        barra.addView(recortarB);
        barra.addView(volver);
        root.addView(barra, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.setContentView(root);
        if (d.aviso != null) toast(act, d.aviso);
        dlg.show();
    }

    // Carga todo lo que la vista necesita: fondo del garage (assets
    // del APK), _Detail.png del creado, Impreza P1 de referencia
    // (assets del APK) y el registro (fx + nitro). Lo que no es
    // critico (fondo, referencia, registro) se marca en aviso y la
    // vista sigue sin ello; sin el _Detail.png no se abre.
    static Datos cargar(Activity act, String name) {
        Datos d = new Datos();
        d.name = name;
        // Fondo del garage (assets del APK, vista lateral).
        try {
            InputStream in = act.getAssets().open(FONDO_GARAGE);
            try {
                d.fondo = BitmapFactory.decodeStream(in);
            } finally {
                try { in.close(); } catch (Throwable t) {}
            }
            d.hasFondo = (d.fondo != null);
        } catch (Throwable t) {
            d.hasFondo = false;
        }
        // _Detail.png del creado (assets/ primero, si no addcars/).
        d.detail = cargarDetail(name);
        if (d.detail == null) return null;
        d.canvasW = d.detail.getWidth();
        d.canvasH = d.detail.getHeight();
        int[] bb = bbox(d.detail);
        d.bboxL = bb[0]; d.bboxT = bb[1];
        d.bboxR = bb[2]; d.bboxB = bb[3];
        // Referencia: Impreza P1 (assets del APK).
        try {
            InputStream in = act.getAssets().open(REF_PNG);
            try {
                d.ref = BitmapFactory.decodeStream(in);
            } finally {
                try { in.close(); } catch (Throwable t) {}
            }
            if (d.ref != null) {
                d.hasRef = true;
                d.refName = "Impreza P1";
                d.refCanvasW = d.ref.getWidth();
                d.refCanvasH = d.ref.getHeight();
                int[] rb = bbox(d.ref);
                d.refBboxL = rb[0]; d.refBboxT = rb[1];
                d.refBboxR = rb[2]; d.refBboxB = rb[3];
            }
        } catch (Throwable t) {
            d.hasRef = false;
        }
        // Registro del creado (fx + nitro + escalas de llanta).
        float[] fx = leerFx(name);
        if (fx != null) {
            d.hasFx = true;
            d.x1 = fx[0]; d.y1 = fx[1];
            d.x2 = fx[2]; d.y2 = fx[3];
            d.d1x = fx[4]; d.d1y = fx[5];
            d.d2x = fx[6]; d.d2y = fx[7];
            d.nitroX = (int) fx[8]; d.nitroY = (int) fx[9];
            // FASE 6: escalas de llanta (1.0 si no las trae).
            d.wheel1Scale = fx[10]; d.wheel2Scale = fx[11];
            // (0,0) es "sin nitro": el default es (-55, 80).
            d.hasNitro = (d.nitroX != 0 || d.nitroY != 0);
        }
        if (!d.hasFondo) {
            d.aviso = "Sin fondo del garage (se ve oscuro)";
        } else if (!d.hasRef) {
            d.aviso = "Sin auto de referencia";
        } else if (!d.hasFx) {
            d.aviso = "Sin registro (sin marcas de rueda/nitro)";
        }
        return d;
    }

    // _Detail.png del creado: primero /sdcard/addcars/assets/, si
    // no /sdcard/addcars/ (mismo orden que el juego).
    static Bitmap cargarDetail(String name) {
        String[] rutas = {
            ADD_CARS + "assets/" + name + "_Detail.png",
            ADD_CARS + name + "_Detail.png",
        };
        for (int i = 0; i < rutas.length; i++) {
            try {
                Bitmap bm = BitmapFactory.decodeFile(rutas[i]);
                if (bm != null) return bm;
            } catch (Throwable t) {
            }
        }
        return null;
    }

    // Bbox del contenido: primer/ultimo pixel con alfa > 10.
    // Devuelve {l, t, r, b} con r/b EXCLUYENTES (como la Fase 0:
    // el Tsuru dio (16,4,368,130) en un lienzo 400x162). Si no hay
    // nada opaco, devuelve el lienzo completo.
    static int[] bbox(Bitmap bm) {
        int w = bm.getWidth(), h = bm.getHeight();
        int l = w, t = h, r = 0, b = 0;
        int[] px = new int[w];
        for (int y = 0; y < h; y++) {
            bm.getPixels(px, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((px[x] >>> 24) > 10) {
                    if (x < l) l = x;
                    if (x + 1 > r) r = x + 1;
                    if (y < t) t = y;
                    if (y + 1 > b) b = y + 1;
                }
            }
        }
        if (r <= l || b <= t) return new int[]{0, 0, w, h};
        return new int[]{l, t, r, b};
    }

    // Lee fx + nitro + escalas de llanta del registro del creado
    // en cars_extra.bin. Devuelve
    // {x1,y1,x2,y2,d1x,d1y,d2x,d2y,nitroX,nitroY,
    //  wheel1Scale,wheel2Scale} o null.
    // Offsets (diseno, confirmados en CarBuilder.java): X1 fO+20,
    // Y1 fO+24, X2 fO+28, Y2 fO+32, d1x fO+36, d1y fO+40, d2x
    // fO+44, d2y fO+48. Nitro: 2 ints LE tras logo + 2 UTF vacios.
    // Escalas (FASE 6): wheel1Scale/wheel2Scale son los dos floats
    // tras wheel2Name (ver offEscalas): 1.0 por defecto en los
    // creados. Si el registro no las trae (corto), quedan en 1.0.
    static float[] leerFx(String name) {
        try {
            byte[] b = leerBin();
            if (b == null) return null;
            int count = CarBuilder.le(b, 0);
            if (count <= 0 || count > 500) return null;
            int p = 4;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec r = CarBuilder.rec(b, p);
                if (r == null) return null;
                if (r.name.equals(name)) {
                    float[] f = new float[12];
                    f[0] = bits(b, r.fO + 20); // X1
                    f[1] = bits(b, r.fO + 24); // Y1
                    f[2] = bits(b, r.fO + 28); // X2
                    f[3] = bits(b, r.fO + 32); // Y2
                    f[4] = bits(b, r.fO + 36); // d1x
                    f[5] = bits(b, r.fO + 40); // d1y
                    f[6] = bits(b, r.fO + 44); // d2x
                    f[7] = bits(b, r.fO + 48); // d2y
                    int c2 = CarBuilder.utf(b,
                            CarBuilder.utf(b, r.logoEnd));
                    f[8] = CarBuilder.le(b, c2);     // nitroX
                    f[9] = CarBuilder.le(b, c2 + 4); // nitroY
                    f[10] = 1f; f[11] = 1f;
                    int w2 = offEscalas(b, r);
                    if (w2 > 0 && w2 + 8 <= r.end) {
                        f[10] = bits(b, w2);     // wheel1Scale
                        f[11] = bits(b, w2 + 4); // wheel2Scale
                        if (!Float.isFinite(f[10])
                                || f[10] <= 0f) f[10] = 1f;
                        if (!Float.isFinite(f[11])
                                || f[11] <= 0f) f[11] = 1f;
                    }
                    return f;
                }
                p = r.end;
            }
        } catch (Throwable t) {
        }
        return null;
    }

    // Offset de wheel1Scale en el registro (FASE 6): tras el
    // nitro (2 ints) + 3 floats de color de caliper (20 B) van
    // wheel1Name y wheel2Name (UTF); wheel1Scale es el float
    // justo despues de wheel2Name, wheel2Scale el siguiente.
    // Es el mismo recorrido que CarBuilder.rec usa para sO
    // (sO = w2 + 8). -1 si el registro no llega ahi.
    static int offEscalas(byte[] b, CarBuilder.Rec r) {
        try {
            int c2 = CarBuilder.utf(b,
                    CarBuilder.utf(b, r.logoEnd));
            if (c2 + 20 > r.end) return -1;
            int w2 = CarBuilder.utf(b,
                    CarBuilder.utf(b, c2 + 20));
            if (w2 + 8 > r.end) return -1;
            return w2;
        } catch (Throwable t) {
            return -1;
        }
    }

    static float bits(byte[] b, int p) {
        return Float.intBitsToFloat(CarBuilder.le(b, p));
    }

    static void putF(byte[] b, int p, float f) {
        CarBuilder.put(b, p, Float.floatToIntBits(f));
    }

    static int clampInt(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // Clamp para floats (FASE 6: escalas de llanta).
    static float clampF(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // Recarga la lista de autos en caliente (sin reiniciar), por
    // reflexion: CarModelData.reload() vive en el dex del juego
    // (smali_classes2), no en el classpath de compilacion, asi que
    // no se puede llamar directo. Si no existe o falla, no pasa
    // nada (el auto aparece al reiniciar, como antes). Mismo codigo
    // que Creator.reloadLists() (verificado para crear/borrar).
    static void reloadLists() {
        try {
            Class<?> appClass = Class.forName("cm.common.gdx.app.App");
            Method get = appClass.getMethod("get", Class.class);
            Class<?> cmdClass = Class.forName(
                    "com.creativemobile.DragRacing.api.CarModelData");
            Object cmd = get.invoke(null, cmdClass);
            if (cmd != null) {
                Method reload = cmdClass.getMethod("reload");
                reload.invoke(cmd);
            }
        } catch (Throwable ignored) {
        }
    }

    // cars_extra.bin: primero /sdcard/addcars/, si no
    // /sdcard/addcars/assets/. El juego lo lee de addcars/; el
    // fallback es solo defensivo. Se escribe en la MISMA ruta de
    // donde se leyo.
    static File rutaBin() {
        File f = new File(ADD_CARS + "cars_extra.bin");
        if (f.isFile()) return f;
        f = new File(ADD_CARS + "assets/cars_extra.bin");
        if (f.isFile()) return f;
        return null;
    }

    // _Detail.png del creado: primero /sdcard/addcars/assets/, si
    // no /sdcard/addcars/ (mismo orden que el juego y que
    // cargarDetail). Se escribe en la MISMA ruta de donde se leyo.
    static File rutaDetail(String name) {
        File f = new File(ADD_CARS + "assets/" + name + "_Detail.png");
        if (f.isFile()) return f;
        f = new File(ADD_CARS + name + "_Detail.png");
        if (f.isFile()) return f;
        return null;
    }

    static byte[] leerArchivo(File f) {
        try {
            byte[] b = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            try {
                int o = 0, r;
                while (o < b.length
                        && (r = in.read(b, o, b.length - o)) > 0) {
                    o += r;
                }
                if (o != b.length) return null;
            } finally {
                in.close();
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean copiar(File src, File dst) {
        try {
            FileInputStream in = new FileInputStream(src);
            FileOutputStream out = new FileOutputStream(dst);
            try {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            } finally {
                try { out.close(); } catch (Throwable t) {}
                try { in.close(); } catch (Throwable t) {}
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // Escritura atomica: a <nombre>.tmp y renameTo (patron
    // saveToRecord). Si el rename falla, el original queda
    // intacto y el .tmp queda para recuperar a mano.
    static boolean escribirAtomico(File dst, byte[] datos) {
        File tmp = new File(dst.getParent(), dst.getName() + ".tmp");
        try {
            FileOutputStream fos = new FileOutputStream(tmp);
            try {
                fos.write(datos);
            } finally {
                fos.close();
            }
            return tmp.renameTo(dst);
        } catch (Throwable t) {
            try { tmp.delete(); } catch (Throwable t2) {}
            return false;
        }
    }

    // Valida un bin parcheado: recorre limpio (mismo conteo, el
    // ultimo registro termina justo en el final del archivo), el
    // auto sigue estando, y sus floats/nitro estan en rango y son
    // finitos. Si algo no cuadra, NO se escribe nada.
    static boolean validarBin(byte[] b, String name) {
        try {
            if (b == null || b.length < 4) return false;
            int count = CarBuilder.le(b, 0);
            if (count <= 0 || count > 500) return false;
            int p = 4;
            boolean hallado = false;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec r = CarBuilder.rec(b, p);
                if (r == null) return false;
                if (r.name.equals(name)) {
                    hallado = true;
                    int[] offs = {0, 20, 24, 28, 32, 36, 40, 44,
                            48, 52, 56};
                    for (int k = 0; k < offs.length; k++) {
                        float v = bits(b, r.fO + offs[k]);
                        if (Float.isNaN(v) || Float.isInfinite(v)) {
                            return false;
                        }
                        if (v < -5000f || v > 5000f) return false;
                    }
                    float wd = bits(b, r.fO + 0);
                    if (wd < 0.001f || wd > 100f) return false;
                    int c2 = CarBuilder.utf(b,
                            CarBuilder.utf(b, r.logoEnd));
                    if (c2 + 8 > r.end) return false;
                    int nx = CarBuilder.le(b, c2);
                    int ny = CarBuilder.le(b, c2 + 4);
                    if (nx < -400 || nx > 400) return false;
                    if (ny < -100 || ny > 300) return false;
                    // FASE 6: escalas de llanta (si el registro las
                    // trae): finitas y en rango sensato. Si no las
                    // trae, no se comprueban (guardar tampoco las
                    // escribe).
                    int w2v = offEscalas(b, r);
                    if (w2v > 0 && w2v + 8 <= r.end) {
                        float s1 = bits(b, w2v);
                        float s2 = bits(b, w2v + 4);
                        if (Float.isNaN(s1) || Float.isInfinite(s1)
                                || Float.isNaN(s2)
                                || Float.isInfinite(s2)) return false;
                        if (s1 < 0.1f || s1 > 5f) return false;
                        if (s2 < 0.1f || s2 > 5f) return false;
                    }
                }
                p = r.end;
            }
            if (!hallado) return false;
            return p == b.length;
        } catch (Throwable t) {
            return false;
        }
    }

    // SIN MEDICION DE BBOX (fix2, 7 dic): la validacion del PNG
    // transformado YA NO compara el bbox medido (alfa>10) contra
    // el teorico. Razon: el bbox medido es INESTABLE cuando los
    // extremos del bbox los definen los pixelitos (llave de oro,
    // marcas de 1 px): al remuestrear, su alfa queda al borde del
    // umbral 10 y el bbox medido salta entre "cuerpo+pixelitos" y
    // "solo cuerpo" segun la fase sub-pixel. En juego, x0.86 con
    // dx chico GUARDA pero con dx=-291 mide 304 en vez de 330 y
    // rechaza; y cambiar a otro lienzo/tamano tambien fallaba con
    // el mismo error, aunque la transformada estaba bien. La
    // transformada es matematica exacta (p' = p*s + t) y el fx se
    // calcula con la MISMA formula, asi que PNG y fx son
    // coherentes POR CONSTRUCCION: comparar el bbox medido no caza
    // ningun error real, solo falsos positivos. Lo que se valida
    // ahora es solo lo que de verdad puede salir mal (ver
    // guardar()): dimensiones del PNG, bbox TEORICO dentro del
    // lienzo nuevo, y que el PNG no este en blanco. Y para que el
    // bbox que el juego mida sea el que la usuaria puso (y no el
    // del cuerpo solo), los pixeles del borde del bbox fuente se
    // RE-SELLAN opacos en sus posiciones transformadas
    // (reSellarBorde): se escriben DESPUES del remuestreo, asi
    // que ningun remuestreador los puede desvanecer.

    // El bitmap tiene algun pixel con alfa>0? (no esta en blanco).
    static boolean tieneContenido(Bitmap bm) {
        int w = bm.getWidth(), h = bm.getHeight();
        int[] px = new int[w];
        for (int y = 0; y < h; y++) {
            bm.getPixels(px, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((px[x] >>> 24) > 0) return true;
            }
        }
        return false;
    }

    // RE-SELLAR EL BORDE DEL BBOX (fix2, 7 dic): copia los pixeles
    // del borde del bbox fuente (los que definen el bbox: los
    // pixelitos de la llave de oro y los bordes del cuerpo) a sus
    // posiciones transformadas en el bitmap de salida, forzando
    // alfa a 255. Sin esto, al remuestrear los pixelitos (1 px,
    // alfa al borde del umbral) se desvanecen y el bbox que el
    // juego mide sale mas chico que el que la usuaria puso (en el
    // Tsuru, 304 en vez de 330 a x0.86), asi que el auto saldria
    // mas grande en el juego de lo que ella ajusto. El re-sellado
    // se hace DESPUES del remuestreo, asi que es inmune al
    // remuestreador. Solo toca 1 px en los extremos del bbox (los
    // mismos pixeles que ya estaban ahi); no se nota.
    // ESTIRAR (10 dic): sobrecarga no uniforme (esx, esy). La
    // version de un solo factor delega con esx=esy=s: mismo
    // resultado que fix3. El sellado sigue corriendo DESPUES del
    // remuestreo, asi que es inmune al remuestreador.
    static void reSellarBorde(Bitmap src, Bitmap out,
                              int l, int t, int r, int b,
                              float s, float ftx, float fty) {
        reSellarBorde(src, out, l, t, r, b, s, s, ftx, fty);
    }

    static void reSellarBorde(Bitmap src, Bitmap out,
                              int l, int t, int r, int b,
                              float esx, float esy,
                              float ftx, float fty) {
        int nW = out.getWidth(), nH = out.getHeight();
        for (int x = l; x < r; x++) {
            reSellarPixel(src, out, x, t, esx, esy, ftx, fty,
                    nW, nH);
            reSellarPixel(src, out, x, b - 1, esx, esy, ftx, fty,
                    nW, nH);
        }
        for (int y = t; y < b; y++) {
            reSellarPixel(src, out, l, y, esx, esy, ftx, fty,
                    nW, nH);
            reSellarPixel(src, out, r - 1, y, esx, esy, ftx, fty,
                    nW, nH);
        }
    }

    static void reSellarPixel(Bitmap src, Bitmap out,
                              int sx, int sy,
                              float s, float ftx, float fty,
                              int nW, int nH) {
        reSellarPixel(src, out, sx, sy, s, s, ftx, fty, nW, nH);
    }

    static void reSellarPixel(Bitmap src, Bitmap out,
                              int px, int py,
                              float esx, float esy,
                              float ftx, float fty,
                              int nW, int nH) {
        int c = src.getPixel(px, py);
        if ((c >>> 24) <= 10) return;
        int dx = Math.round(px * esx + ftx);
        int dy = Math.round(py * esy + fty);
        if (dx < 0 || dy < 0 || dx >= nW || dy >= nH) return;
        out.setPixel(dx, dy, c | 0xFF000000);
    }

    // REMUESTREO LANCZOS-3 (fix3, 8 dic): reemplaza el bilineal
    // de Canvas.drawBitmap en el GUARDAR. El bilineal suaviza por
    // diseno (promedia vecinos) y el juego vuelve a escalar el
    // sprite al dibujarlo: doble remuestreo = auto borroso al
    // agrandar y al achicar. Lanczos-3 (sinc ventaneado, a=3) es
    // el remuestreador de referencia (PIL, ImageMagick): al
    // achicar ensancha el kernel 1/s (antialiasing correcto, no
    // promedia a ciegas) y al agrandar interpola mucho mas
    // nitido que el bilineal, con un ringing leve y controlado.
    // Java puro, sin dependencias nativas, separable en dos
    // pasadas (horizontal + vertical). Con los tamanos del juego
    // (lienzo hasta ~1160 px) tarda decimas de segundo.
    // Trabaja sobre ARGB premultiplicado (lo que devuelve
    // getPixels): remuestrear en premultiplicado es lo correcto
    // para componer (el transparente tiene color 0 y no
    // contamina), y el clamp final a [0,255] absorbe el sobretiro
    // de los lobulos negativos del kernel. Los bordes se sujetan
    // (el pixel del borde se repite, como Skia), asi no hay
    // franjas oscuras ni halos en los extremos.
    // Convencion de centros de pixel (igual que Skia/Canvas): el
    // centro del pixel destino (dx,dy) cae en la fuente en
    // u = (dx+0.5-ftx)/s - 0.5, v = (dy+0.5-fty)/s - 0.5.
    // reSellarBorde sigue corriendo DESPUES, como antes.
    // ESTIRAR (10 dic): sobrecarga no uniforme (sx, sy). La
    // version de un solo factor delega con sx=sy=s: mismo
    // resultado que fix3.
    static Bitmap remuestrearLanczos(Bitmap src, float s,
                                     float ftx, float fty,
                                     int nW, int nH) {
        return remuestrearLanczos(src, s, s, ftx, fty, nW, nH);
    }

    static Bitmap remuestrearLanczos(Bitmap src, float sx, float sy,
                                     float ftx, float fty,
                                     int nW, int nH) {
        int sw = src.getWidth(), sh = src.getHeight();
        int[] srcPx = new int[sw * sh];
        src.getPixels(srcPx, 0, sw, 0, 0, sw, sh);
        int[] outPx = lanczosResample(srcPx, sw, sh, sx, sy,
                ftx, fty, nW, nH);
        Bitmap out = Bitmap.createBitmap(nW, nH,
                Bitmap.Config.ARGB_8888);
        out.setPixels(outPx, 0, nW, 0, 0, nW, nH);
        return out;
    }

    // Kernel Lanczos a=3: L(x) = sinc(x)*sinc(x/3) si |x|<3.
    static float lanczosK(float x) {
        if (x == 0f) return 1f;
        float ax = x < 0f ? -x : x;
        if (ax >= 3f) return 0f;
        float px = (float) Math.PI * x;
        float px3 = px / 3f;
        return (float) (Math.sin(px) / px * Math.sin(px3) / px3);
    }

    // Nucleo puro del remuestreo (int[] -> int[], sin Android):
    // asi se prueba fuera del telefono con la misma matematica
    // que corre en el juego. f = min(1,s): al achicar (s<1) el
    // kernel se ensancha 1/s; al agrandar (s>=1) f=1. Los pesos
    // de cada columna/fila destino se precalculan una vez (el
    // sinc es caro) y se normalizan por la suma TOTAL (sin
    // recortar en los bordes: fuera se sujeta al pixel del
    // borde). Dos pasadas separables: horizontal a tmp float
    // (A,R,G,B) y vertical con clamp a [0,255].
    // ESTIRAR (10 dic): sobrecarga no uniforme (sx, sy). La
    // version de un solo factor delega con sx=sy=s: mismo
    // resultado que fix3. Cada eje tiene su propio f/radio/ancho
    // de kernel (al achicar en un eje, ese kernel se ensancha
    // 1/s de ese eje); las dos pasadas siguen siendo separables
    // (horizontal con sx, vertical con sy). Convencion de centros
    // de pixel: u = (x+0.5-ftx)/sx - 0.5, v = (y+0.5-fty)/sy - 0.5.
    static int[] lanczosResample(int[] srcPx, int sw, int sh,
                                 float s, float ftx, float fty,
                                 int nW, int nH) {
        return lanczosResample(srcPx, sw, sh, s, s, ftx, fty,
                nW, nH);
    }

    static int[] lanczosResample(int[] srcPx, int sw, int sh,
                                 float sx, float sy,
                                 float ftx, float fty,
                                 int nW, int nH) {
        float fH = sx < 1f ? sx : 1f;
        float radioH = 3f / fH;
        int anchoH = 2 * ((int) Math.ceil(radioH)) + 1;
        float fV = sy < 1f ? sy : 1f;
        float radioV = 3f / fV;
        int anchoV = 2 * ((int) Math.ceil(radioV)) + 1;
        // --- pesos horizontales (una vez por columna destino) ---
        int[] hStart = new int[nW];
        int[] hCnt = new int[nW];
        float[] hW = new float[nW * anchoH];
        for (int x = 0; x < nW; x++) {
            float u = (x + 0.5f - ftx) / sx - 0.5f;
            int i0 = (int) Math.ceil(u - radioH);
            int i1 = (int) Math.floor(u + radioH);
            float suma = 0f;
            int k = 0;
            for (int i = i0; i <= i1; i++) {
                float w = lanczosK((u - i) * fH);
                hW[x * anchoH + k] = w;
                suma += w;
                k++;
            }
            hStart[x] = i0;
            hCnt[x] = k;
            if (suma != 0f) {
                for (int j = 0; j < k; j++) {
                    hW[x * anchoH + j] /= suma;
                }
            }
        }
        // --- pesos verticales (una vez por fila destino) ---
        int[] vStart = new int[nH];
        int[] vCnt = new int[nH];
        float[] vW = new float[nH * anchoV];
        for (int y = 0; y < nH; y++) {
            float v = (y + 0.5f - fty) / sy - 0.5f;
            int j0 = (int) Math.ceil(v - radioV);
            int j1 = (int) Math.floor(v + radioV);
            float suma = 0f;
            int k = 0;
            for (int j = j0; j <= j1; j++) {
                float w = lanczosK((v - j) * fV);
                vW[y * anchoV + k] = w;
                suma += w;
                k++;
            }
            vStart[y] = j0;
            vCnt[y] = k;
            if (suma != 0f) {
                for (int j = 0; j < k; j++) {
                    vW[y * anchoV + j] /= suma;
                }
            }
        }
        // --- pasada horizontal: tmp[y*nW + x] en float A,R,G,B ---
        float[] tmp = new float[nW * sh * 4];
        for (int y = 0; y < sh; y++) {
            int fila = y * sw;
            int tFila = y * nW * 4;
            for (int x = 0; x < nW; x++) {
                float a = 0f, r = 0f, g = 0f, b = 0f;
                int i0 = hStart[x];
                int base = x * anchoH;
                for (int k = 0; k < hCnt[x]; k++) {
                    int i = i0 + k;
                    if (i < 0) i = 0;
                    else if (i >= sw) i = sw - 1;
                    float w = hW[base + k];
                    int c = srcPx[fila + i];
                    a += w * ((c >>> 24) & 0xFF);
                    r += w * ((c >> 16) & 0xFF);
                    g += w * ((c >> 8) & 0xFF);
                    b += w * (c & 0xFF);
                }
                int t = tFila + x * 4;
                tmp[t] = a; tmp[t + 1] = r;
                tmp[t + 2] = g; tmp[t + 3] = b;
            }
        }
        // --- pasada vertical + clamp a [0,255] ---
        int[] outPx = new int[nW * nH];
        for (int y = 0; y < nH; y++) {
            int j0 = vStart[y];
            int base = y * anchoV;
            for (int x = 0; x < nW; x++) {
                float a = 0f, r = 0f, g = 0f, b = 0f;
                for (int k = 0; k < vCnt[y]; k++) {
                    int j = j0 + k;
                    if (j < 0) j = 0;
                    else if (j >= sh) j = sh - 1;
                    float w = vW[base + k];
                    int t = (j * nW + x) * 4;
                    a += w * tmp[t];
                    r += w * tmp[t + 1];
                    g += w * tmp[t + 2];
                    b += w * tmp[t + 3];
                }
                int ia = a < 0f ? 0 : (a > 255f ? 255
                        : Math.round(a));
                int ir = r < 0f ? 0 : (r > 255f ? 255
                        : Math.round(r));
                int ig = g < 0f ? 0 : (g > 255f ? 255
                        : Math.round(g));
                int ib = b < 0f ? 0 : (b > 255f ? 255
                        : Math.round(b));
                outPx[y * nW + x] = (ia << 24) | (ir << 16)
                        | (ig << 8) | ib;
            }
        }
        return outPx;
    }

    // GUARDAR (Fase 4 + SIN LIMITE DE LIENZO 7 dic + ESTIRAR
    // 10 dic): aplica la transformacion viva (editS, editTx,
    // editTy, editSx, editSy) al _Detail.png y al fx del
    // registro, EN SITIO (misma longitud, patron saveToRecord).
    // Devuelve true si se guardo. NUNCA en silencio: cada salida
    // tiene toast. NO toca dealer_gears.txt ni el guardado del
    // jugador. Misma transformacion para TODO (Fase 0): p' =
    // p*sT + t, con sT = (s*sx, s*sy) por eje (ESTIRAR). Si el
    // bbox transformado no cabe en el lienzo, el LIENZO CRECE
    // (por eje) para que quepa; el lienzo nunca se achica.
    // wheelD NO se estira (las ruedas se quedan redondas, solo
    // se mueven sus centros) y el nitro se mueve con el cuerpo.
    static boolean guardar(Activity act, String name,
                           CarEditorView view) {
        float s = view.getEditS();
        float tx = view.getEditTx();
        float ty = view.getEditTy();
        // ESTIRAR (10 dic): factores no uniformes (sx, sy) y sus
        // totales con la escala uniforme: sxT = s*sx, syT = s*sy.
        // Todo punto p del registro/PNG se transforma como
        // p' = p*sT + t, por eje (X con sxT, Y con syT).
        float sx = view.getEditSx();
        float sy = view.getEditSy();
        float sxT = s * sx, syT = s * sy;
        // Sin cambios -> nada que guardar (asi un segundo GUARDAR
        // tras recargar no re-escribe ni re-muestrea el PNG).
        // El nitro movido en modo NITRO tambien cuenta como cambio,
        // y en FASE 6 la altura delantera (RUEDA F) y los tamanos
        // de llanta (RUEDAS). ESTIRAR tambien cuenta: si sx=sy=1
        // (y no hay otro cambio) no hay nada que guardar.
        // RECORTAR AIRE tambien cuenta: si se recorto el aire,
        // hay que guardar aunque no se haya tocado nada mas.
        boolean cambioRuedaF = view.isRuedaFMovido()
                || Math.abs(view.getEditFy()) > 0.5f;
        boolean cambioRuedas = view.isRuedasMovido()
                || Math.abs(view.getEditScaleR() - 1f) > 0.001f
                || Math.abs(view.getEditScaleF() - 1f) > 0.001f;
        if (Math.abs(s - 1f) < 0.001f && Math.abs(tx) < 0.5f
                && Math.abs(ty) < 0.5f && !view.isNitroMovido()
                && !cambioRuedaF && !cambioRuedas
                && Math.abs(sx - 1f) < 0.001f
                && Math.abs(sy - 1f) < 0.001f
                && !view.isRecortado()) {
            toast(act, "Sin cambios: nada que guardar");
            return false;
        }
        // PNG actual de disco (fuente de verdad) y su bbox.
        Bitmap src = cargarDetail(name);
        if (src == null) {
            toast(act, "No se pudo leer el _Detail.png de " + name);
            return false;
        }
        int cw = src.getWidth(), ch = src.getHeight();
        int[] bb = bbox(src);
        // RECORTAR AIRE (10 dic): si la vista recorto el aire, el
        // marco de trabajo es el recortado: la traslacion se
        // corrige por el origen del recorte (p'' = (p - crop) *
        // sT + t) y el lienzo base es el recortado (nW x nH de la
        // vista), no el de disco. El bbox del contenido es el
        // mismo, solo el lienzo queda ajustado; el auto en juego
        // NO cambia de tamano.
        float ftx0 = tx, fty0 = ty;
        int baseW = cw, baseH = ch;
        if (view.isRecortado()) {
            ftx0 = tx - view.getRecorteX() * sxT;
            fty0 = ty - view.getRecorteY() * syT;
            baseW = view.getDatos().canvasW;
            baseH = view.getDatos().canvasH;
        }
        float nL = bb[0] * sxT + ftx0, nT = bb[1] * syT + fty0;
        float nR = bb[2] * sxT + ftx0, nB = bb[3] * syT + fty0;
        float bbW = nR - nL, bbH = nB - nT;
        // SIN LIMITE DE LIENZO (7 dic, Melissa): si el bbox
        // transformado NO cabe en el lienzo, el LIENZO CRECE para
        // que quepa (por eje: el eje que no cabe crece a bbox +
        // 2*MARGEN_LIENZO y el contenido queda con ese margen, lo
        // que lo centra; el eje que cabe se queda como esta). El
        // lienzo nunca se ACHICA. Si el bbox cabe pero esta
        // desplazado fuera del lienzo, se RECENTRA (solo
        // traslacion, como antes: el tamano NO cambia y la
        // posicion dentro del lienzo no manda en el tamano del
        // juego, que encuadra por bbox). ftx/fty finales son LOS
        // MISMOS para el PNG y para el fx (ruedas, nitro): cuerpo
        // y fx se mueven juntos y quedan coherentes.
        boolean crecioLienzo = false;
        boolean recentrado = false;
        // RECORTAR AIRE: el lienzo base es el recortado (baseW x
        // baseH), no el de disco, y la traslacion inicial es la
        // corregida por el recorte (ftx0/fty0).
        float ftx = ftx0, fty = fty0;
        int nW = baseW, nH = baseH;
        if (bbW <= baseW + 0.5f) {
            if (nL < 0 || nR > baseW) {
                ftx += baseW / 2f - (nL + nR) / 2f;
                recentrado = true;
            }
        } else {
            nW = (int) Math.ceil(bbW) + 2 * MARGEN_LIENZO;
            ftx += MARGEN_LIENZO - nL;
            crecioLienzo = true;
        }
        if (bbH <= baseH + 0.5f) {
            if (nT < 0 || nB > baseH) {
                fty += baseH / 2f - (nT + nB) / 2f;
                recentrado = true;
            }
        } else {
            nH = (int) Math.ceil(bbH) + 2 * MARGEN_LIENZO;
            fty += MARGEN_LIENZO - nT;
            crecioLienzo = true;
        }
        // Bin actual de disco (fuente de verdad) y su registro.
        File binFile = rutaBin();
        if (binFile == null) {
            toast(act, "No esta cars_extra.bin");
            return false;
        }
        byte[] bin = leerArchivo(binFile);
        if (bin == null) {
            toast(act, "No se pudo leer cars_extra.bin");
            return false;
        }
        int count = CarBuilder.le(bin, 0);
        if (count <= 0 || count > 500) {
            toast(act, "cars_extra.bin corrupto (conteo)");
            return false;
        }
        int p = 4;
        CarBuilder.Rec rec = null;
        for (int i = 0; i < count; i++) {
            CarBuilder.Rec r = CarBuilder.rec(bin, p);
            if (r == null) {
                toast(act, "cars_extra.bin corrupto (registro "
                        + i + ")");
                return false;
            }
            if (r.name.equals(name)) { rec = r; break; }
            p = r.end;
        }
        if (rec == null) {
            toast(act, "No esta " + name + " en cars_extra.bin");
            return false;
        }
        int fO = rec.fO;
        int c2 = CarBuilder.utf(bin,
                CarBuilder.utf(bin, rec.logoEnd));
        if (c2 + 8 > rec.end) {
            toast(act, "Registro corrupto (nitro)");
            return false;
        }
        // Valores actuales del fx + nitro (de disco).
        float wheelD = bits(bin, fO + 0);
        float x1 = bits(bin, fO + 20), y1 = bits(bin, fO + 24);
        float x2 = bits(bin, fO + 28), y2 = bits(bin, fO + 32);
        float d1x = bits(bin, fO + 36), d1y = bits(bin, fO + 40);
        float d2x = bits(bin, fO + 44), d2y = bits(bin, fO + 48);
        float d3x = bits(bin, fO + 52), d3y = bits(bin, fO + 56);
        int nitroX = CarBuilder.le(bin, c2);
        int nitroY = CarBuilder.le(bin, c2 + 4);
        // FASE 6: escalas de llanta actuales (de disco; 1.0 si el
        // registro no las trae). Su offset lo da offEscalas.
        float w1s = 1f, w2s = 1f;
        int w2 = offEscalas(bin, rec);
        if (w2 > 0 && w2 + 8 <= rec.end) {
            w1s = bits(bin, w2);
            w2s = bits(bin, w2 + 4);
            if (!Float.isFinite(w1s) || w1s <= 0f) w1s = 1f;
            if (!Float.isFinite(w2s) || w2s <= 0f) w2s = 1f;
        }
        // Si el nitro se movio en el editor (modo NITRO), manda
        // la posicion de la vista (en coordenadas del registro);
        // si no, la de disco (como antes, sin cambios).
        if (view.isNitroMovido()) {
            nitroX = view.getNitroX();
            nitroY = view.getNitroY();
        }
        // Misma transformacion para TODO (Fase 0 + ESTIRAR):
        // p' = p*sT + t, por eje (X con sxT, Y con syT).
        // Los centros de disco se transforman como (d+21.5) y se
        // resta 21.5 (escalar d directo deja el rin corrido
        // 21.5-21.5*s px, efecto media luna). wheelD NO cambia
        // con ESTIRAR (las ruedas se quedan redondas: solo se
        // mueven sus centros); sigue multiplicandose por la
        // escala UNIFORME s, como antes.
        float nWheelD = wheelD * s;
        float nX1 = x1 * sxT + ftx, nY1 = y1 * syT + fty;
        float nX2 = x2 * sxT + ftx, nY2 = y2 * syT + fty;
        float nD1x = (d1x + 21.5f) * sxT + ftx - 21.5f;
        float nD1y = (d1y + 21.5f) * syT + fty - 21.5f;
        float nD2x = (d2x + 21.5f) * sxT + ftx - 21.5f;
        float nD2y = (d2y + 21.5f) * syT + fty - 21.5f;
        boolean hasD3 = !(d3x == 0f && d3y == 0f);
        float nD3x = 0f, nD3y = 0f;
        if (hasD3) {
            nD3x = (d3x + 21.5f) * sxT + ftx - 21.5f;
            nD3y = (d3y + 21.5f) * syT + fty - 21.5f;
        }
        // FASE 6, RUEDA F: la altura delantera (editFy, en
        // coordenadas del lienzo ORIGINAL) se suma a Y2/d2y ANTES
        // de la transformacion del auto: al guardar, Y2 y d2y
        // quedan distintos de Y1/d1y (el registro ya no pone la
        // misma altura a las dos ruedas). La trasera no se toca.
        // Con ESTIRAR, editFy pasa por syT (el eje Y).
        float editFy = view.getEditFy();
        if (Math.abs(editFy) > 0.5f) {
            nY2 = (y2 + editFy) * syT + fty;
            nD2y = (d2y + 21.5f + editFy) * syT + fty - 21.5f;
        }
        // FASE 6, RUEDAS: las escalas de llanta se multiplican por
        // los factores de la vista (1.0 = sin cambio). No tocan
        // X1/Y1/X2/Y2 ni d1/d2 (la llanta se centra en el disco y
        // escala con wheel1Scale/wheel2Scale). Clamp 0.25..4.0
        // para no escribir un valor absurdo si algo falla.
        float nW1s = clampF(w1s * view.getEditScaleR(),
                0.25f, 4.0f);
        float nW2s = clampF(w2s * view.getEditScaleF(),
                0.25f, 4.0f);
        // El nitro se mueve con el cuerpo (misma sT+t, por eje),
        // entero y con clamp (ancla de carrera, -400..400 /
        // -100..300).
        int nNitroX = clampInt(Math.round(nitroX * sxT + ftx),
                -400, 400);
        int nNitroY = clampInt(Math.round(nitroY * syT + fty),
                -100, 300);
        // Parche en una COPIA del bin (el original no se toca si
        // la validacion falla).
        byte[] nb = bin.clone();
        putF(nb, fO + 0, nWheelD);
        putF(nb, fO + 20, nX1); putF(nb, fO + 24, nY1);
        putF(nb, fO + 28, nX2); putF(nb, fO + 32, nY2);
        putF(nb, fO + 36, nD1x); putF(nb, fO + 40, nD1y);
        putF(nb, fO + 44, nD2x); putF(nb, fO + 48, nD2y);
        if (hasD3) {
            putF(nb, fO + 52, nD3x); putF(nb, fO + 56, nD3y);
        }
        CarBuilder.put(nb, c2, nNitroX);
        CarBuilder.put(nb, c2 + 4, nNitroY);
        // FASE 6: escalas de llanta (solo si el registro las trae;
        // si w2 es -1 no se tocan). Misma longitud: dos floats.
        if (w2 > 0 && w2 + 8 <= rec.end) {
            putF(nb, w2, nW1s);
            putF(nb, w2 + 4, nW2s);
        }
        // Validar el bin parcheado ANTES de escribir nada.
        if (!validarBin(nb, name)) {
            toast(act, "El bin parcheado no valida: "
                    + "no se guardo nada");
            return false;
        }
        // PNG transformado (lienzo NUEVO nW x nH si crecio,
        // LANCZOS-3, fix3): reemplaza el bilineal de
        // Canvas.drawBitmap, que suavizaba el auto (doble
        // remuestreo con el escalado del juego). DESPUES del
        // remuestreo se RE-SELLAN los pixeles del borde del bbox
        // fuente (reSellarBorde): los pixelitos de la llave de
        // oro (1 px) se desvanecen al remuestrear y sin ellos el
        // bbox que el juego mide sale mas chico que el que la
        // usuaria puso; al re-sellarlos opacos en sus posiciones
        // transformadas el bbox guardado ES el esperado, y
        // ningun remuestreador lo puede desvanecer (se escribe
        // despues del remuestreo).
        // ESTIRAR: el PNG se remuestrea con (sxT, syT) y el
        // re-sellado del borde usa los mismos factores por eje.
        Bitmap out = remuestrearLanczos(src, sxT, syT,
                ftx, fty, nW, nH);
        reSellarBorde(src, out, bb[0], bb[1], bb[2], bb[3],
                sxT, syT, ftx, fty);
        byte[] pngBytes;
        try {
            ByteArrayOutputStream baos =
                    new ByteArrayOutputStream();
            out.compress(Bitmap.CompressFormat.PNG, 100, baos);
            pngBytes = baos.toByteArray();
        } catch (Throwable t) {
            toast(act, "No se pudo codificar el PNG: " + t);
            return false;
        }
        Bitmap chk = BitmapFactory.decodeByteArray(pngBytes, 0,
                pngBytes.length);
        if (chk == null || chk.getWidth() != nW
                || chk.getHeight() != nH) {
            toast(act, "El PNG transformado salio mal: "
                    + "no se guardo nada");
            return false;
        }
        // VALIDACION (fix2, 7 dic): YA NO se compara el bbox
        // medido (alfa>10) contra el teorico. El bbox medido es
        // INESTABLE cuando los extremos los definen pixelitos de
        // 1 px (su alfa queda al borde del umbral y el bbox salta
        // entre "cuerpo+pixelitos" y "solo cuerpo" segun la fase
        // sub-pixel), asi que esa comparacion rechazaba cambios
        // legitimos de tamano/lienzo (achique, agrande, otros
        // lienzos) aunque la transformada estaba bien. La
        // transformada es exacta (p' = p*s + t) y el fx usa la
        // MISMA formula, asi que PNG y fx son coherentes POR
        // CONSTRUCCION. Solo se valida lo que de verdad puede
        // salir mal: (1) dimensiones del PNG (arriba); (2) el bbox
        // TEORICO dentro del lienzo nuevo (matematica exacta: el
        // crecimiento/recentrado ya lo garantiza; si falla es un
        // bug, no un falso positivo); (3) que el PNG no este en
        // blanco (tieneContenido). Un PNG en blanco, sin escalar
        // o con dimensiones mal sigue siendo rechazado.
        // ESTIRAR: el bbox teorico usa los factores por eje.
        float eL = bb[0] * sxT + ftx, eT = bb[1] * syT + fty;
        float eR = bb[2] * sxT + ftx, eB = bb[3] * syT + fty;
        if (eL < -0.5f || eT < -0.5f || eR > nW + 0.5f
                || eB > nH + 0.5f) {
            toast(act, "El bbox teorico quedo fuera del lienzo "
                    + "nuevo: no se guardo nada");
            return false;
        }
        if (!tieneContenido(chk)) {
            toast(act, "El PNG transformado salio en blanco: "
                    + "no se guardo nada");
            return false;
        }
        // Respaldos LA PRIMERA VEZ (no sobrescribir si ya existen).
        File pngFile = rutaDetail(name);
        if (pngFile == null) {
            toast(act, "No esta el _Detail.png de " + name);
            return false;
        }
        File binBak = new File(binFile.getParent(),
                "cars_extra.bin.antes_editor");
        if (!binBak.exists() && !copiar(binFile, binBak)) {
            toast(act, "No se pudo respaldar cars_extra.bin");
            return false;
        }
        File pngBak = new File(pngFile.getParent(),
                pngFile.getName() + ".antes_editor");
        if (!pngBak.exists() && !copiar(pngFile, pngBak)) {
            toast(act, "No se pudo respaldar el _Detail.png");
            return false;
        }
        // Escritura atomica: .tmp + renameTo (patron
        // saveToRecord). PNG primero, luego el bin.
        if (!escribirAtomico(pngFile, pngBytes)) {
            toast(act, "No se pudo escribir el _Detail.png");
            return false;
        }
        if (!escribirAtomico(binFile, nb)) {
            toast(act, "Se escribio el PNG pero NO cars_extra.bin: "
                    + "revisa el auto o restaura "
                    + "cars_extra.bin.antes_editor");
            return false;
        }
        // Recarga en caliente para que el juego re-lea el bin.
        reloadLists();
        toast(act, "Guardado: " + name
                + (view.isRecortado()
                        ? " (aire recortado, lienzo " + nW + "x" + nH
                                + ")"
                        : (crecioLienzo
                                ? " (lienzo nuevo " + nW + "x" + nH
                                        + ")"
                                : ""))
                + ". Vuelve a entrar al auto para verlo"
                + (recentrado ? " (posicion centrada en el lienzo)"
                        : ""));
        return true;
    }

    // cars_extra.bin completo: primero /sdcard/addcars/, si no
    // /sdcard/addcars/assets/.
    static byte[] leerBin() {
        String[] rutas = {ADD_CARS + "cars_extra.bin",
                          ADD_CARS + "assets/cars_extra.bin"};
        for (int i = 0; i < rutas.length; i++) {
            try {
                File ex = new File(rutas[i]);
                if (!ex.isFile()) continue;
                byte[] b = new byte[(int) ex.length()];
                FileInputStream in = new FileInputStream(ex);
                try {
                    int o = 0, r;
                    while (o < b.length
                            && (r = in.read(b, o, b.length - o)) > 0) {
                        o += r;
                    }
                    if (o != b.length) continue;
                } finally {
                    in.close();
                }
                return b;
            } catch (Throwable t) {
            }
        }
        return null;
    }

    // Nombres internos de TODOS los autos originales de cars.bin
    // (assets "cars.bin": conteo en offset 8, registros desde
    // 12). Mismo recorrido que TemplatePicker.loadNames (con su
    // fallback a /sdcard/addcars/cars.bin). null = error de
    // lectura (la lista queda vacia, no se rompe nada).
    static List<String> nombresOriginales(Activity act) {
        ArrayList<String> out = new ArrayList<String>();
        byte[] all = null;
        try {
            InputStream in = act.getAssets().open("cars.bin");
            all = new byte[in.available()];
            int off = 0, n;
            while (off < all.length
                    && (n = in.read(all, off, all.length - off)) > 0) {
                off += n;
            }
            in.close();
        } catch (Throwable t1) {
            try {
                FileInputStream fin = new FileInputStream(
                        "/sdcard/addcars/cars.bin");
                all = new byte[fin.available()];
                int off = 0, n;
                while (off < all.length
                        && (n = fin.read(all, off,
                                all.length - off)) > 0) {
                    off += n;
                }
                fin.close();
            } catch (Throwable t2) {
                return null;
            }
        }
        try {
            int count = CarBuilder.le(all, 8);
            int pos = 12;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec r = CarBuilder.rec(all, pos);
                if (r == null) break;
                if (r.name != null && r.name.length() > 0) {
                    out.add(r.name);
                }
                pos = r.end;
            }
        } catch (Throwable t) {
            return null;
        }
        return out;
    }

    // Cambia la referencia del editor a otro auto original: carga
    // su _Detail.png de los assets del APK (graphics/cars/<nombre>
    // _Detail.png), mide su lienzo y su bbox (escaneo de alfa,
    // como cargar()) y actualiza Datos. Como los lienzos son de
    // diferentes tamanos, las bbox salen de diferentes tamanos:
    // eso es CORRECTO (comparar lienzo vs lienzo con la escala
    // comun, asi la comparacion es honesta). La referencia
    // inicial sigue siendo el Impreza P1. Si el PNG no esta, se
    // avisa y la referencia no cambia.
    static void cambiarReferencia(Activity act, CarEditorView view,
                                   String nombre) {
        if (view == null || nombre == null) return;
        CarEditor.Datos d = view.getDatos();
        if (d == null) return;
        Bitmap ref = null;
        try {
            InputStream in = act.getAssets().open(
                    "graphics/cars/" + nombre + "_Detail.png");
            try {
                ref = BitmapFactory.decodeStream(in);
            } finally {
                try { in.close(); } catch (Throwable t) {}
            }
        } catch (Throwable t) {
            ref = null;
        }
        if (ref == null) {
            toast(act, "No esta el _Detail.png de " + nombre);
            return;
        }
        int[] rb = bbox(ref);
        Bitmap viejo = d.ref;
        d.ref = ref;
        d.refName = nombre;
        d.refCanvasW = ref.getWidth();
        d.refCanvasH = ref.getHeight();
        d.refBboxL = rb[0]; d.refBboxT = rb[1];
        d.refBboxR = rb[2]; d.refBboxB = rb[3];
        d.hasRef = true;
        if (viejo != null && viejo != ref) {
            try { viejo.recycle(); } catch (Throwable t) {}
        }
        view.invalidate();
        toast(act, "Referencia: " + nombre);
    }

    // Nombres de los autos creados (solo cars_extra.bin).
    // null = error de lectura (no confundir con "no hay creados").
    // Mismo recorrido que Creator.extraNames(): cabecera de 4 bytes
    // con el contador, registros desde el offset 4. Strings con
    // prefijo 2 B BE = conteo de BYTES + UTF-16-LE (CarBuilder.rec).
    static List<String> extraNames() {
        List<String> out = new ArrayList<String>();
        try {
            File ex = new File(ADD_CARS, "cars_extra.bin");
            if (!ex.isFile()) return out;
            byte[] b = new byte[(int) ex.length()];
            FileInputStream in = new FileInputStream(ex);
            try {
                int o = 0, r;
                while (o < b.length && (r = in.read(b, o, b.length - o)) > 0) o += r;
                if (o != b.length) return null;
            } finally {
                in.close();
            }
            int count = CarBuilder.le(b, 0);
            if (count <= 0 || count > 500) return out;
            int p = 4;
            for (int i = 0; i < count; i++) {
                CarBuilder.Rec rec = CarBuilder.rec(b, p);
                if (rec == null) break;
                out.add(rec.name);
                p = rec.end;
            }
        } catch (Throwable t) {
            return null;
        }
        return out;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }
}
