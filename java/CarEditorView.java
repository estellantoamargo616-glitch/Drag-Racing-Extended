package com.mod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * Vista del editor post-creacion, FASE 3 (pellizcar y arrastrar)
 * + REVERT ESCALA INICIAL (6 dic): AVAIL volvio a 0.28 y
 * LINEA_Y_FRAC a 368/480 (0.7667). El AJUSTE A TAMANO GARAGE
 * (AVAIL 0.37, LINEA 0.74) se revertio porque la referencia
 * quedo MUY GRANDE en el juego: al igualar el Tsuru al Impreza
 * en el editor, el Tsuru salio gigantesco. Las bbox iniciales
 * (AVAIL 0.28) son la medida real para el fondo garage.jpg
 * (una toma mas abierta que la escena 3D del garage). El
 * pellizco/arrastre no cambia: sigue siendo relativo (factor
 * 1.00 al abrir).
 *
 * + ESCALA COMUN (6 dic): la referencia se dibuja con la
 * ESCALA del creado (px por px de lienzo), no al mismo ancho
 * (AVAIL/lienzoW). Dibujar los dos lienzos al mismo ancho
 * hacia ver la referencia 400/305 = 1.31 veces mas grande de
 * lo que debe respecto al creado, y al igualar el Tsuru al
 * Impreza salia gigantesco en el juego aunque AVAIL ya era
 * 0.28. La referencia ahora mide 0.28 x (305/400) = 0.2135
 * del fondo. El creado NO cambia: mismo s0, mismo left/top.
 *
 * Dibuja lo mismo que la Fase 2 (fondo del garage, creado alineado
 * en la linea amarilla, Impreza P1 de referencia fijo, cuadro del
 * bbox con cruces verdes, marcas de rueda y de nitro) y ANADIE el
 * toque: 2 dedos pellizcan el auto creado (escala alrededor del
 * punto medio) y 1 dedo lo arrastra. La referencia NO se mueve ni
 * se escala. SOLO VISUAL: sin guardar (Fase 4) ni RESTAURAR.
 *
 * --- PATRON TACTIL (copiado de WheelPicker.PickView) ---
 * Pellizco: al ACTION_POINTER_DOWN se guarda la distancia d y el
 * punto medio; en ACTION_MOVE escala = clamp(escala * d/pinchD)
 * ANCLADA al punto del bitmap bajo el punto medio (ox = mx -
 * bpx*ns). Arrastre: ACTION_DOWN hace hit-test sobre el bbox del
 * auto (con margen); ACTION_MOVE mueve el punto agarrado (aqui:
 * el auto entero) o no hace nada si no agarro nada.
 *
 * --- MODELO DE TRANSFORMACION (lo que guardara la Fase 4) ---
 * El estado vivo es (editS, editTx, editTy) en coordenadas del
 * LIENZO: todo punto p del registro/PNG se transforma como
 * p' = p * editS + (editTx, editTy). El lienzo (W x H del IHDR)
 * NO cambia. El ancla del pellizco ya queda metida dentro de
 * editTx/editTy (la formula del PickView), asi que la Fase 4 solo
 * necesita estos tres numeros: misma escala+traslacion para el
 * _Detail.png y para el fx (X1/Y1/X2/Y2, d1/d2/d3 con centros de
 * disco transformados y menos 21.5, wheelD x s, nitro con el
 * cuerpo), como el experimento de la Fase 0.
 * El factor total se limita a 0.2..3.0 (el experimento de la Fase
 * 0 aceptaba 0 < s <= 3.0). El arrastre es libre en pantalla: el
 * centro del bbox se mantiene dentro de la VISTA (clamp de
 * visibilidad), no dentro del lienzo (ver SUPERPONER abajo).
 * La escala base NO cambia: el pellizco multiplica el factor s
 * relativo al estado al abrir (1.00). La referencia se dibuja con
 * su escala base, sin editar.
 *
 * --- DECISIONES ---
 * - Si el dedo baja FUERA del bbox del creado (con margen de
 *   24dp), el arrastre NO hace nada (no se panea la vista: el
 *   fondo es fijo y panearlo no sirve para nada). El pellizco de
 *   2 dedos funciona caigan donde caigan los dedos.
 * - El boton VOLVER sigue cerrando sin guardar.
 *
 * FANTASMA (6 dic): la referencia se dibuja semi-transparente
 * (alpha 128, 50%) ATRAS, antes que el creado, para traslapar y
 * medir largo contra largo, lienzo vs lienzo, en tiempo real.
 * Sus dos verticales del bbox se extienden de arriba a abajo
 * como guias tenues. El bbox NO incluye las ruedas (el juego las
 * dibuja aparte en d1/d2 y sobresalen ~10 px por abajo del bbox):
 * el largo del bbox ES el largo de la carroceria; las ruedas no
 * lo alargan.
 *
 * SUPERPONER (6 dic): el creado ARRANCA superpuesto a la
 * referencia (centro 0.56, en la linea amarilla, la posicion del
 * garage), con el fantasma atras y el creado opaco encima: desde
 * que se abre el editor se ve la diferencia de largo y se
 * pellizca para igualarla. El arrastre es LIBRE en pantalla: el
 * clamp viejo dejaba el centro del bbox dentro del LIENZO
 * (400x162) y para llegar a la referencia hacian falta ~400 px
 * de lienzo a la derecha pero solo dejaba ~208, asi que no se
 * podia superponer arrastrando. El clamp nuevo es solo de
 * VISIBILIDAD: el centro del bbox editado se queda dentro de la
 * vista, para que el auto siempre quede al menos parcialmente
 * visible y se pueda volver a agarrar.
 * IMPLICACION FASE 4: con el arrastre libre, la transformacion
 * guardada (editS, editTx, editTy) puede dejar el auto FUERA de
 * su lienzo; al aplicar el transform al _Detail.png el contenido
 * se recortaria. DECISION FASE 4 (6 dic): si el bbox
 * transformado CABE en el lienzo pero esta desplazado fuera, se
 * RECENTRA al guardar (la posicion dentro del lienzo no manda
 * en el tamano: el juego encuadra por bbox y cuerpo+fx+nitro se
 * mueven juntos, asi que el tamano queda intacto; se avisa en el
 * toast). Si el bbox es MAS GRANDE que el lienzo (escala
 * demasiado alta), NO se guarda y el toast dice la escala maxima
 * que cabe. NO se expande el lienzo: con el mismo PNG un lienzo
 * mayor saca el auto mas grande (MC12/RX8), asi que expandirlo
 * cambiaria el tamano que Melissa ajusto. El estado (editS,
 * editTx, editTy) sigue siendo la transformacion exacta de la
 * Fase 0 (p' = p*s + t).
 *
 * LISTA DE REFERENCIA + AGRANDAR + MOVER NITRO (6 dic):
 * AVAIL 0.28 -> 0.50 (SOLO visual, los dos autos por el mismo
 * factor: la calibracion relativa no cambia). La referencia se
 * elige de una lista deslizable (CarEditor) y se dibuja con la
 * escala comun sComun. MODO NITRO: con 1 dedo se mueve la flama
 * (su base sigue al dedo, como el NitroView del generador); el
 * pellizco sigue escalando el auto. GUARDAR escribe la posicion
 * movida (ver CarEditor.guardar).
 *
 * FLAMA REAL + ARRASTRE DESDE LA IZQUIERDA (6 dic): el
 * nitro se dibujaba como una barrita naranja que el dedo tapaba
 * al arrastrar. Ahora se dibuja la flama real de nitro.png
 * (67x22, cuadro de arriba, misma posicion y tamano que la
 * barrita) y en modo NITRO la base sigue a (dedoX + 220,
 * dedoY): el dedo queda a la izquierda y la flama a la derecha,
 * visible. Lo que se guarda sigue siendo la posicion de la
 * flama. La lista tenia las letras grises sobre fondo negro
 * (ahora blancas, ver CarEditor.AdapterBlanco).
 *
 * FASE 6 (6 dic): RUEDA F (altura delantera independiente) y
 * RUEDAS (tamano de llanta por separado). Tres modos excluyentes
 * (NITRO, RUEDA F, RUEDAS). RUEDA F: arrastrar vertical mueve la
 * rueda DELANTERA arriba/abajo (editFy, en coordenadas del lienzo
 * original, como el nitro: se suma a Y2/d2y antes de la
 * transformacion, asi escala con el cuerpo). RUEDAS: tocar una
 * llanta y arrastrar vertical cambia SU tamano (editScaleR/F,
 * multiplicadores de wheel1Scale/wheel2Scale del registro; los
 * discos de 43 px NO se re-cortan). El tamano de la llanta se
 * muestra con un circulo amarillo punteado alrededor del disco.
 * GUARDAR escribe Y2/d2y distintos de Y1/d1y y las escalas.
 *
 * ESTIRAR (10 dic): escala NO uniforme (editSx, editSy) para
 * estirar/achatar el auto a lo largo (X) y a lo alto (Y). Cuatro
 * modos excluyentes (NITRO, RUEDA F, RUEDAS, ESTIRAR). En modo
 * ESTIRAR, arrastrar con 1 dedo: horizontal = largo (derecha =
 * mas largo), vertical = alto (abajo = mas alto), factor
 * multiplicativo por cada 300 px (igual que RUEDAS), clamp por
 * eje 0.2-3.0. La escala efectiva es (editS*editSx,
 * editS*editSy): se compone con el pellizco uniforme. Las
 * ruedas se quedan REDONDAS (wheelD no cambia, solo se mueven
 * sus centros) y el nitro se mueve con el cuerpo. GUARDAR
 * remuestrea el _Detail.png con (sxT, syT) = (s*sx, s*sy).
 *
 * RECORTAR AIRE (10 dic): recorta el relleno transparente del
 * _Detail.png al bbox del contenido + 2 px de margen, SIN cambiar
 * el tamano del auto en juego (el bbox del contenido es el mismo,
 * solo el lienzo queda ajustado). Es una ACCION (boton), no un
 * modo: se aplica al estado de TRABAJO (bitmap + fx en memoria);
 * GUARDAR lo escribe, RESTAURAR lo descarta. La escala comun
 * sigue atada al lienzo ORIGINAL (canvasWBase), asi el auto en
 * pantalla se ve IGUAL al recortar (mismo tamano y posicion) y
 * la referencia tampoco salta.
 *
 * Java 8, sin lambdas. Sin clases internas.
 */
public class CarEditorView extends View {

    // Linea amarilla inferior: y=368 de 480 px del fondo
    // (0.7667). REVERT ESCALA INICIAL (6 dic): el ajuste a
    // tamano garage (355/480 = 0.74) dejo la referencia MUY
    // GRANDE en el juego; al igualar el Tsuru al Impreza en
    // el editor, el Tsuru salio gigantesco. Las bbox iniciales
    // (0.7667) son la medida real para el fondo garage.jpg
    // (una toma mas abierta que la escena 3D del garage).
    static final float LINEA_Y_FRAC = 368f / 480f;
    // Plataforma: x=31..557 de 800 px del fondo.
    static final float PLAT_IZQ_FRAC = 31f / 800f;
    static final float PLAT_DER_FRAC = 557f / 800f;
    // Ancho comun de referencia para la escala (fraccion del ancho
    // del fondo en pantalla). Cada auto: escala = AVAIL / lienzoW.
    // AGRANDAR VISUAL (6 dic): 0.28 -> 0.50 (1.79x). Los autos se
    // veian demasiado chiquitos y sobraba espacio. Es SOLO
    // VISUAL: los dos autos suben por el MISMO factor (la escala
    // comun sComun/s0), asi que el tamano RELATIVO no cambia y la
    // calibracion sigue intacta (al igualar bbox con bbox en el
    // editor, en el juego quedan del mismo tamano). Geometria
    // (la lista ocupa la derecha, la vista es ~72% del ancho):
    // el lienzo del creado abarca 0.56 +/- 0.25 = 0.31..0.81 del
    // fondo y su bbox 0.35..0.77 (Tsuru 342/400); la referencia
    // queda a 0.50 x (305/400) = 0.381 del fondo. Nada se sale ni
    // tapa la lista (que esta FUERA de la vista, a la derecha).
    // El 0.28 era la medida real para el fondo garage.jpg (una
    // toma mas abierta que la escena 3D); el 0.50 solo lo
    // agranda en pantalla, no cambia lo que se guarda.
    static final float AVAIL_FRAC = 0.50f;
    // Centros horizontales de cada auto (fraccion del ancho del
    // fondo en pantalla). SUPERPONER (6 dic): el creado arranca
    // EN LA POSICION DE LA REFERENCIA (0.56, la posicion del
    // garage), con el fantasma atras y el creado opaco encima:
    // desde que se abre se ve la diferencia de largo y se
    // pellizca para igualarla. Antes el creado estaba a la
    // izquierda (0.19) y el arrastre no llegaba a superponerlo
    // (el clamp del lienzo lo frenaba a ~208 px de ~400).
    static final float CENTRO_CREADO_FRAC = 0.56f;
    static final float CENTRO_REF_FRAC = 0.56f;
    // El centro real de la rueda es d + 21.5 (el disco mide 43 px):
    // verificado en la Fase 0 (d1x + 21.5 = 97.9, la posicion de
    // rueda del documento rescatado).
    static final float DISCO_RADIO = 21.5f;
    // Ancla de la flama en carrera (verificado 6 dic 04:43):
    // esquina sup-izq = (nitroX - 0.65, nitroY - 5.5), flama 67x22.
    static final float FLAMA_L = 0.65f;
    static final float FLAMA_T = 5.5f;
    static final float FLAMA_W = 67f;
    static final float FLAMA_H = 22f;
    static final float FLAMA_BASE_X = 66.35f;
    static final float FLAMA_BASE_Y = 5.5f;
    // ARRASTRE DESDE LA IZQUIERDA (6 dic, verificado en juego
    // que el dedo tapa la flama): en modo NITRO la base de la
    // flama sigue al punto (dedoX + ARRASTRE_DX, dedoY), no al
    // dedo directo: el dedo queda a la izquierda y la flama a
    // la derecha, visible sin que el dedo la tape. 220 px de
    // pantalla: la flama mide 67*es en pantalla (~130 px a
    // x1.00 con AVAIL 0.50 y lienzo 400) y el dedo tapa ~60-70
    // px a la derecha del punto de contacto; 220 px deja el
    // borde izquierdo de la flama ~89 px a la derecha del dedo
    // a x1.00 (entera visible, con margen). A x1.48 la flama
    // mide ~195 px y su borde izquierdo cae ~26 px a la derecha
    // del centro del dedo (el cuerpo y la cruz quedan visibles).
    // Es un desplazamiento FIJO en pantalla (no en lienzo): la
    // posicion que se guarda sigue siendo la de la flama, no la
    // del dedo.
    static final float ARRASTRE_DX = 220f;
    // Limites del factor de escala total (Fase 0: 0 < s <= 3.0).
    static final float ESC_MIN = 0.2f;
    static final float ESC_MAX = 3.0f;
    // Margen del hit-test del bbox (dp).
    static final float HIT_MARGEN_DP = 24f;
    // Alpha del fantasma de la referencia (0-255): 128 = 50%.
    static final int FANTASMA_ALPHA = 128;

    final CarEditor.Datos d;
    final Bitmap flame; // flama real de nitro.png (67x22)
    final Paint paint;
    final Paint paintTxt;
    final Paint paintDash;
    final Paint paintVerde;
    final Paint paintNaranja;
    final Paint paintFantasma;
    final Paint paintGuia;
    final Paint paintFlama; // dibuja la flama con filtro
    final Paint paintLlanta; // FASE 6: circulo de la llanta
    final float dens;

    // Estado vivo de la edicion (coordenadas del LIENZO).
    float editS = 1f;
    float editTx = 0f;
    float editTy = 0f;

    // Estado del toque (patron PickView).
    float pinchD = 0f, pinchMx, pinchMy;
    boolean dragging = false;
    float lastX, lastY;

    // Transformacion base del creado (lienzo -> pantalla), la
    // calcula onDraw y la usa onTouchEvent. baseS = escala base
    // (AVAIL/lienzoW); baseLeft/baseTop = esquina sup-izq del
    // lienzo en pantalla SIN editar.
    float baseLeft, baseTop, baseS;
    // Rectangulo en pantalla del bbox EDITADO (para el hit-test).
    float carL, carT, carR, carB;

    // MODO NITRO (lista de referencia, 6 dic): si esta activo, el
    // arrastre de 1 dedo mueve la FLAMA del nitro (no el auto).
    // La flama es la misma del generador (rectangulo 67x22 + cruz
    // en su base, ancla de carrera). nitroX/nitroY son la posicion
    // en coordenadas del LIENZO ORIGINAL (las del registro); al
    // escalar/mover el auto la flama se mueve con el cuerpo (se
    // dibuja con la edicion, como antes). nitroMovido = el usuario
    // movio la flama en este modo (para que GUARDAR la escriba).
    boolean modoNitro = false;
    int nitroX, nitroY;
    boolean nitroMovido = false;

    // FASE 6 - ALTURA DELANTERA (RUEDA F) y TAMANO DE RUEDA
    // (RUEDAS). Los tres modos (NITRO, RUEDA F, RUEDAS) son
    // excluyentes: activar uno apaga los otros dos.
    // editFy: desplazamiento vertical de la rueda DELANTERA, en
    // coordenadas del LIENZO ORIGINAL (como el nitro: se suma a
    // Y2/d2y ANTES de la transformacion del auto, asi escala con
    // el cuerpo). Al guardar, Y2 y d2y quedan distintos de Y1/d1y
    // (el registro ya no pone la misma altura a las dos ruedas).
    // editScaleR/editScaleF: multiplicadores del tamano de la
    // llanta trasera/delantera (1.0 = como esta); al guardar se
    // multiplican por wheel1Scale/wheel2Scale del registro (los
    // dos floats tras wheel2Name, 1.0 por defecto). Los discos
    // (_Disk.png, 43 px) NO se re-cortan: escalan solos con el
    // scaleIndex, como en la Fase 4.
    boolean modoRuedaF = false;
    float editFy = 0f;
    boolean ruedaFMovido = false;
    boolean modoRuedas = false;
    float editScaleR = 1f, editScaleF = 1f;
    boolean ruedasMovido = false;
    // Radio de la llanta en el lienzo (para dibujar su circulo y
    // para el hit-test del modo RUEDAS): promedio de
    // (centroDisco - esquinaNeumatico) en X e Y. Se calcula en el
    // constructor desde el registro (d.x1/d.y1/d.d1x/d.d1y...).
    float tireR_R = 0f, tireR_F = 0f;
    // Rueda que se esta redimensionando en modo RUEDAS
    // (0=ninguna, 1=trasera, 2=delantera). Se decide en
    // ACTION_DOWN por hit-test sobre el circulo de la llanta.
    int ruedaActiva = 0;
    // Centros y radios EN PANTALLA de las llantas (los calcula
    // onDraw y los usa onTouchEvent para el hit-test).
    float fRcx, fRcy, fRr, fFcx, fFcy, fFr;

    // ESTIRAR (10 dic): escala NO uniforme (sx, sy) para
    // estirar/achatar el auto a lo largo (X) y a lo alto (Y).
    // editSx/editSy son multiplicadores del largo/alto (1.0 =
    // como esta); se componen con la escala uniforme editS: el
    // factor total es (editS*editSx, editS*editSy). Las ruedas
    // se quedan REDONDAS (wheelD no cambia, solo se mueven sus
    // centros) y el nitro se mueve con el cuerpo. Los cuatro
    // modos (NITRO, RUEDA F, RUEDAS, ESTIRAR) son excluyentes:
    // activar uno apaga los otros tres.
    boolean modoEstirar = false;
    float editSx = 1f, editSy = 1f;

    // RECORTAR AIRE (10 dic): recorte del relleno transparente
    // del _Detail.png (el "aire" alrededor del auto) al bbox del
    // contenido + 2 px de margen, SIN cambiar el tamano del auto
    // en juego (el bbox del contenido es el mismo, solo el lienzo
    // queda ajustado). Es una ACCION (boton), no un modo: se
    // aplica al estado de TRABAJO (bitmap + fx en memoria);
    // GUARDAR lo escribe, RESTAURAR lo descarta. recorteX/Y es el
    // origen del recorte en coordenadas de DISCO (las del PNG
    // original); al recortar dos veces se acumula. canvasWBase es
    // el ancho de lienzo que define la escala comun s0 (el del
    // PNG original): NO cambia al recortar, asi el auto en
    // pantalla se ve IGUAL (mismo tamano y posicion) y la
    // referencia tampoco salta. detailOrig y los orig* guardan el
    // estado al cargar, para que RESTAURAR revierta el recorte.
    static final int MARGEN_RECORTE = 2;
    boolean recortado = false;
    int recorteX = 0, recorteY = 0;
    int canvasWBase;
    Bitmap detailOrig = null;
    int origCanvasW, origCanvasH;
    int origBboxL, origBboxT, origBboxR, origBboxB;
    float origX1, origY1, origX2, origY2;
    float origD1x, origD1y, origD2x, origD2y;
    int origNitroX, origNitroY;

    public CarEditorView(Context ctx, CarEditor.Datos datos) {
        super(ctx);
        d = datos;
        // RECORTAR AIRE: la escala comun se ata al lienzo
        // ORIGINAL (no cambia al recortar).
        canvasWBase = datos.canvasW;
        flame = loadFlame(ctx);
        nitroX = datos.nitroX;
        nitroY = datos.nitroY;
        // FASE 6: radio de cada llanta en el lienzo (para dibujar
        // su circulo y el hit-test del modo RUEDAS): promedio de
        // (centroDisco - esquinaNeumatico) en X e Y. Si el registro
        // no trae fx, queda el radio del disco (21.5).
        if (datos.hasFx) {
            tireR_R = (((datos.d1x + DISCO_RADIO) - datos.x1)
                    + ((datos.d1y + DISCO_RADIO) - datos.y1)) / 2f;
            tireR_F = (((datos.d2x + DISCO_RADIO) - datos.x2)
                    + ((datos.d2y + DISCO_RADIO) - datos.y2)) / 2f;
            if (tireR_R <= 0f) tireR_R = DISCO_RADIO;
            if (tireR_F <= 0f) tireR_F = DISCO_RADIO;
        } else {
            tireR_R = DISCO_RADIO;
            tireR_F = DISCO_RADIO;
        }
        dens = ctx.getResources().getDisplayMetrics().density;
        paint = new Paint();
        paint.setAntiAlias(true);
        paintTxt = new Paint();
        paintTxt.setAntiAlias(true);
        paintTxt.setColor(Color.WHITE);
        paintTxt.setShadowLayer(4f, 2f, 2f, Color.BLACK);
        paintDash = new Paint();
        paintDash.setAntiAlias(true);
        paintDash.setStyle(Paint.Style.STROKE);
        paintDash.setColor(Color.WHITE);
        paintDash.setStrokeWidth(2f);
        paintDash.setPathEffect(
                new DashPathEffect(new float[]{12f, 10f}, 0f));
        paintVerde = new Paint();
        paintVerde.setAntiAlias(true);
        paintVerde.setColor(Color.rgb(0, 220, 0));
        paintVerde.setStyle(Paint.Style.STROKE);
        paintVerde.setStrokeWidth(3f);
        paintNaranja = new Paint();
        paintNaranja.setAntiAlias(true);
        paintNaranja.setColor(Color.rgb(255, 140, 0));
        paintNaranja.setStyle(Paint.Style.FILL);
        // Flama real: con filtro para que escale suave.
        paintFlama = new Paint(Paint.FILTER_BITMAP_FLAG);
        // Fantasma de la referencia: todo el bitmap al 50%.
        paintFantasma = new Paint();
        paintFantasma.setAlpha(FANTASMA_ALPHA);
        // Guias de largo: blancas tenues, punteadas.
        paintGuia = new Paint();
        paintGuia.setAntiAlias(true);
        paintGuia.setStyle(Paint.Style.STROKE);
        paintGuia.setColor(Color.WHITE);
        paintGuia.setAlpha(90);
        paintGuia.setStrokeWidth(2f);
        paintGuia.setPathEffect(
                new DashPathEffect(new float[]{10f, 12f}, 0f));
        // FASE 6: circulo de la llanta (amarillo tenue, punteado):
        // muestra el tamano de la llanta, que es lo que cambia
        // wheel1Scale/wheel2Scale. El disco (verde, 21.5) no
        // cambia de tamano al cambiar la llanta.
        paintLlanta = new Paint();
        paintLlanta.setAntiAlias(true);
        paintLlanta.setStyle(Paint.Style.STROKE);
        paintLlanta.setColor(Color.YELLOW);
        paintLlanta.setAlpha(160);
        paintLlanta.setStrokeWidth(2f);
        paintLlanta.setPathEffect(
                new DashPathEffect(new float[]{8f, 8f}, 0f));
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // Para la Fase 4: la transformacion viva en coordenadas del
    // lienzo (p' = p * s + (tx, ty)).
    float getEditS() { return editS; }
    float getEditTx() { return editTx; }
    float getEditTy() { return editTy; }
    CarEditor.Datos getDatos() { return d; }

    // MODO NITRO: getters/setters para CarEditor (el boton NITRO)
    // y para GUARDAR (la posicion movida). Los cuatro modos son
    // excluyentes: activar uno apaga los otros tres (FASE 6 +
    // ESTIRAR).
    void setModoNitro(boolean b) {
        modoNitro = b;
        if (b) { modoRuedaF = false; modoRuedas = false; modoEstirar = false; }
        invalidate();
    }
    boolean isModoNitro() { return modoNitro; }
    int getNitroX() { return nitroX; }
    int getNitroY() { return nitroY; }
    boolean isNitroMovido() { return nitroMovido; }

    // FASE 6: getters/setters para CarEditor (botones RUEDA F y
    // RUEDAS) y para GUARDAR.
    void setModoRuedaF(boolean b) {
        modoRuedaF = b;
        if (b) { modoNitro = false; modoRuedas = false; modoEstirar = false; }
        invalidate();
    }
    boolean isModoRuedaF() { return modoRuedaF; }
    float getEditFy() { return editFy; }
    boolean isRuedaFMovido() { return ruedaFMovido; }
    void setModoRuedas(boolean b) {
        modoRuedas = b;
        if (b) { modoNitro = false; modoRuedaF = false; modoEstirar = false; }
        ruedaActiva = 0;
        invalidate();
    }
    boolean isModoRuedas() { return modoRuedas; }
    float getEditScaleR() { return editScaleR; }
    float getEditScaleF() { return editScaleF; }
    boolean isRuedasMovido() { return ruedasMovido; }

    // ESTIRAR (10 dic): getters/setters para CarEditor (boton
    // ESTIRAR) y para GUARDAR (los factores sx/sy). Los cuatro
    // modos son excluyentes: activar uno apaga los otros tres.
    void setModoEstirar(boolean b) {
        modoEstirar = b;
        if (b) { modoNitro = false; modoRuedaF = false; modoRuedas = false; }
        invalidate();
    }
    boolean isModoEstirar() { return modoEstirar; }
    float getEditSx() { return editSx; }
    float getEditSy() { return editSy; }

    // RECORTAR AIRE: getters para CarEditor (boton RECORTAR AIRE
    // y GUARDAR). recorteX/Y es el origen acumulado del recorte
    // en coordenadas de disco.
    boolean isRecortado() { return recortado; }
    int getRecorteX() { return recorteX; }
    int getRecorteY() { return recorteY; }
    static int clampInt(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // Carga la FLAMA REAL del juego (mismo codigo que
    // NitroView.loadFlame del generador): assets
    // "graphics/nitro.png" (67x88, 4 cuadros de 67x22 apilados);
    // se usa solo el cuadro de arriba, como en el juego. null =
    // no se pudo cargar (entonces se dibuja el marcador de
    // respaldo del generador, un circulo naranja, no un cuadro).
    static Bitmap loadFlame(Context ctx) {
        try {
            java.io.InputStream is =
                    ctx.getAssets().open("graphics/nitro.png");
            Bitmap full = BitmapFactory.decodeStream(is);
            try { is.close(); } catch (Throwable t) {}
            if (full == null) return null;
            Bitmap f = Bitmap.createBitmap(full, 0, 0,
                    Math.min(67, full.getWidth()),
                    Math.min(22, full.getHeight()));
            if (f != full) full.recycle();
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    // Mueve la flama: la BASE sigue al dedo (como el NitroView del
    // generador: al tocar, la base cae en el punto). La base es
    // (nitroX + 66.35, nitroY + 5.5) en coordenadas del lienzo
    // ORIGINAL (antes de la edicion): aLienzoX/aLienzoY invierten
    // la transformacion completa, asi que la flama queda donde el
    // dedo la puso aunque el auto este escalado/movido. Enteros,
    // con el clamp del generador (-400..400 / -100..300).
    void moverNitroA(float sx, float sy) {
        if (!d.hasNitro) return;
        // ARRASTRE DESDE LA IZQUIERDA: la base de la flama sigue
        // al punto (dedoX + ARRASTRE_DX, dedoY), no al dedo
        // directo: el dedo queda a la izquierda y la flama a la
        // derecha, visible sin que el dedo la tape. La posicion
        // que se guarda sigue siendo la de la flama (aLienzoX/Y
        // invierten la transformacion completa); el desplazamiento
        // es solo visual, en pantalla.
        nitroX = clampInt(Math.round(
                aLienzoX(sx + ARRASTRE_DX) - FLAMA_BASE_X),
                -400, 400);
        nitroY = clampInt(Math.round(aLienzoY(sy) - FLAMA_BASE_Y),
                -100, 300);
        nitroMovido = true;
        invalidate();
    }

    // RESTAURAR (Fase 4): vuelve la vista a los valores con los
    // que se abrio (editS=1, tx=ty=0). Solo en pantalla, no toca
    // el disco. VOLVER tambien descarta, pero cerrando el editor.
    // FASE 6: tambien resetea la altura delantera, los tamanos de
    // rueda y los tres modos. ESTIRAR: tambien resetea (editSx,
    // editSy) y el modo. RECORTAR AIRE: tambien revierte el
    // recorte (vuelve el bitmap y el fx al estado al cargar).
    void restaurar() {
        if (recortado) revertirRecorte();
        editS = 1f; editTx = 0f; editTy = 0f;
        pinchD = 0f; dragging = false;
        nitroX = d.nitroX; nitroY = d.nitroY;
        nitroMovido = false; modoNitro = false;
        editFy = 0f; ruedaFMovido = false; modoRuedaF = false;
        editScaleR = 1f; editScaleF = 1f;
        ruedasMovido = false; modoRuedas = false; ruedaActiva = 0;
        editSx = 1f; editSy = 1f; modoEstirar = false;
        invalidate();
    }

    // RECORTAR AIRE (10 dic): recorta el relleno transparente del
    // _Detail.png al bbox del contenido + MARGEN_RECORTE px por
    // lado, SIN cambiar el tamano del auto: el bbox del contenido
    // es el mismo (los pixelitos de la llave de oro, alfa 12-25,
    // definen su borde y NO se quitan: bbox() usa alfa > 10,
    // igual que el juego), solo el lienzo queda ajustado.
    // Desplaza todas las coords del fx por el origen del recorte
    // (ruedas X1/Y1/X2/Y2 y d1/d2, nitro); wheelD NO cambia. El
    // auto en pantalla se ve IGUAL: la escala comun sigue atada
    // al lienzo ORIGINAL (canvasWBase, no cambia) y la
    // traslacion se compensa por el recorte (editTx += cropX *
    // editS * editSx; editTy += cropT * (editS * editSy - 1)).
    // Solo en memoria: GUARDAR lo escribe (PNG recortado + fx
    // desplazado), RESTAURAR lo descarta. Devuelve el mensaje
    // para el toast ("Sin aire que recortar" si el bbox ya llena
    // el lienzo dentro del margen; null si no hay bitmap).
    String recortarAire() {
        if (d.detail == null) return null;
        int cw = d.detail.getWidth(), ch = d.detail.getHeight();
        int[] bb = CarEditor.bbox(d.detail);
        int m = MARGEN_RECORTE;
        int cropL = Math.max(0, bb[0] - m);
        int cropT = Math.max(0, bb[1] - m);
        int cropR = Math.min(cw, bb[2] + m);
        int cropB = Math.min(ch, bb[3] + m);
        if (cropL == 0 && cropT == 0 && cropR == cw && cropB == ch) {
            return "Sin aire que recortar";
        }
        int nW = cropR - cropL, nH = cropB - cropT;
        if (nW <= 0 || nH <= 0) return "Sin aire que recortar";
        Bitmap rec;
        try {
            rec = Bitmap.createBitmap(d.detail, cropL, cropT,
                    nW, nH);
        } catch (Throwable t) {
            return "No se pudo recortar: " + t;
        }
        if (rec == null) return "No se pudo recortar";
        // Guardar los originales (solo la primera vez) para
        // RESTAURAR. Si ya se recorto antes, el origen se ACUMULA
        // (en coordenadas de disco) y los originales no cambian.
        if (!recortado) {
            detailOrig = d.detail;
            origCanvasW = d.canvasW; origCanvasH = d.canvasH;
            origBboxL = d.bboxL; origBboxT = d.bboxT;
            origBboxR = d.bboxR; origBboxB = d.bboxB;
            origX1 = d.x1; origY1 = d.y1;
            origX2 = d.x2; origY2 = d.y2;
            origD1x = d.d1x; origD1y = d.d1y;
            origD2x = d.d2x; origD2y = d.d2y;
            origNitroX = d.nitroX; origNitroY = d.nitroY;
            recorteX = cropL;
            recorteY = cropT;
        } else {
            recorteX += cropL;
            recorteY += cropT;
        }
        // Desplazar el fx por el origen del recorte (en el marco
        // actual): ruedas y nitro se mueven con el contenido.
        // wheelD NO cambia (el tamano de la llanta no depende
        // del lienzo). El nitro de la vista (movible en modo
        // NITRO) se desplaza igual que el del registro.
        if (d.hasFx) {
            d.x1 -= cropL; d.y1 -= cropT;
            d.x2 -= cropL; d.y2 -= cropT;
            d.d1x -= cropL; d.d1y -= cropT;
            d.d2x -= cropL; d.d2y -= cropT;
        }
        if (d.hasNitro) {
            d.nitroX -= cropL; d.nitroY -= cropT;
            nitroX -= cropL; nitroY -= cropT;
        }
        // El bitmap viejo (que no sea el original guardado) se
        // recicla: era el recorte anterior, ya no se usa.
        Bitmap viejo = d.detail;
        d.detail = rec;
        d.canvasW = nW; d.canvasH = nH;
        d.bboxL = bb[0] - cropL; d.bboxT = bb[1] - cropT;
        d.bboxR = bb[2] - cropL; d.bboxB = bb[3] - cropT;
        // Compensar la traslacion para que el auto NO salte en
        // pantalla: el contenido debe caer en los mismos pixeles
        // (la escala comun no cambia porque sigue atada al
        // lienzo original, canvasWBase). X: el contenido se
        // desplaza cropL en el lienzo, asi que editTx suma
        // cropL * escalaX. Y: ademas el tope del lienzo (baseTop)
        // sube cropT * baseS porque el bboxB bajo cropT, asi
        // que editTy suma cropT * (escalaY - 1).
        editTx = editTx + cropL * editS * editSx;
        editTy = editTy + cropT * (editS * editSy - 1f);
        clampTxTy();
        recortado = true;
        if (viejo != null && viejo != detailOrig) {
            try { viejo.recycle(); } catch (Throwable t) {}
        }
        invalidate();
        return "Aire recortado: lienzo " + cw + "x" + ch
                + " -> " + nW + "x" + nH;
    }

    // Revierte el recorte (RESTAURAR): vuelve el bitmap, el lienzo,
    // el bbox y el fx al estado al cargar. No toca la escala ni la
    // traslacion (restaurar() las resetea aparte).
    void revertirRecorte() {
        if (!recortado) return;
        Bitmap viejo = d.detail;
        d.detail = detailOrig;
        d.canvasW = origCanvasW; d.canvasH = origCanvasH;
        d.bboxL = origBboxL; d.bboxT = origBboxT;
        d.bboxR = origBboxR; d.bboxB = origBboxB;
        d.x1 = origX1; d.y1 = origY1;
        d.x2 = origX2; d.y2 = origY2;
        d.d1x = origD1x; d.d1y = origD1y;
        d.d2x = origD2x; d.d2y = origD2y;
        d.nitroX = origNitroX; d.nitroY = origNitroY;
        nitroX = origNitroX; nitroY = origNitroY;
        recorteX = 0; recorteY = 0;
        recortado = false;
        detailOrig = null;
        if (viejo != null && viejo != d.detail) {
            try { viejo.recycle(); } catch (Throwable t) {}
        }
    }

    // Punto del lienzo (SIN editar) bajo un punto de pantalla:
    // inversa de pantalla = base + (p * editS + editT) * baseS.
    // ESTIRAR: la escala efectiva es por eje (editS*editSx en X,
    // editS*editSy en Y). La traslacion (editTx, editTy) se suma
    // ANTES de la escala, como antes.
    float aLienzoX(float sx) {
        return ((sx - baseLeft) / baseS - editTx) / (editS * editSx);
    }
    float aLienzoY(float sy) {
        return ((sy - baseTop) / baseS - editTy) / (editS * editSy);
    }

    // Punto de pantalla de un punto del lienzo (CON la edicion).
    float aPantallaX(float px) {
        return baseLeft + (px * editS * editSx + editTx) * baseS;
    }
    float aPantallaY(float py) {
        return baseTop + (py * editS * editSy + editTy) * baseS;
    }

    // Clamp de VISIBILIDAD (6 dic, superponer): el centro del
    // bbox editado se queda dentro de la VISTA (pantalla), para
    // que el auto siempre quede al menos parcialmente visible y
    // se pueda volver a agarrar. El arrastre es libre: se puede
    // llevar el creado hasta la referencia y mas alla, y
    // separarlos para verlos lado a lado.
    // ANTES el centro se quedaba dentro del LIENZO (400x162):
    // para llegar a la referencia hacian falta ~400 px de lienzo
    // a la derecha pero el clamp solo dejaba ~208, asi que no se
    // podia superponer arrastrando (en la captura a x1.48 solo
    // se tocaban porque el pellizco agrando el bbox).
    // IMPLICACION FASE 4: con el arrastre libre, la
    // transformacion guardada (editS, editTx, editTy) puede dejar
    // el auto FUERA de su lienzo; al aplicar el transform al
    // _Detail.png el contenido se recortaria. La Fase 4 debera
    // resolverlo (p. ej. expandir el lienzo al guardar, o avisar
    // si el auto queda fuera). El estado sigue siendo la
    // transformacion exacta de la Fase 0 (p' = p*s + t).
    void clampTxTy() {
        if (d.detail == null || baseS <= 0) return;
        // ESTIRAR: el centro del bbox usa la escala efectiva
        // por eje (editS*editSx, editS*editSy).
        float bcx = ((d.bboxL + d.bboxR) / 2f) * editS * editSx + editTx;
        float bcy = ((d.bboxT + d.bboxB) / 2f) * editS * editSy + editTy;
        float sx = baseLeft + bcx * baseS;
        float sy = baseTop + bcy * baseS;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float csx = clamp(sx, 0f, w);
        float csy = clamp(sy, 0f, h);
        if (csx != sx) editTx += (csx - sx) / baseS;
        if (csy != sy) editTy += (csy - sy) / baseS;
    }

    // Hit-test: el dedo esta dentro del bbox editado (con margen).
    boolean dentroBbox(float x, float y) {
        float m = HIT_MARGEN_DP * dens;
        return x >= carL - m && x <= carR + m
                && y >= carT - m && y <= carB + m;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (d.detail == null || baseS <= 0) return false;
        int act = e.getActionMasked();
        // --- 2 dedos: pellizco (patron PickView) ---
        if (e.getPointerCount() >= 2) {
            float x0 = e.getX(0), y0 = e.getY(0);
            float x1 = e.getX(1), y1 = e.getY(1);
            float dd = (float) Math.hypot(x1 - x0, y1 - y0);
            float mx = (x0 + x1) / 2f, my = (y0 + y1) / 2f;
            dragging = false;
            if (act == MotionEvent.ACTION_POINTER_DOWN
                    || pinchD == 0) {
                pinchD = dd; pinchMx = mx; pinchMy = my;
            } else if (act == MotionEvent.ACTION_MOVE && pinchD > 0) {
                float ns = clamp(editS * dd / pinchD,
                        ESC_MIN, ESC_MAX);
                // Punto del lienzo bajo el punto medio: se queda
                // fijo en pantalla al escalar (ancla del pellizco).
                float bpx = aLienzoX(pinchMx);
                float bpy = aLienzoY(pinchMy);
                editS = ns;
                editTx = (pinchMx - baseLeft) / baseS - bpx * ns;
                editTy = (pinchMy - baseTop) / baseS - bpy * ns;
                clampTxTy();
                pinchD = dd; pinchMx = mx; pinchMy = my;
                invalidate();
            }
            return true;
        }
        pinchD = 0;
        float x = e.getX(), y = e.getY();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
                lastX = x; lastY = y;
                if (modoNitro) {
                    // MODO NITRO: la base de la flama sigue al
                    // dedo (como el NitroView del generador). El
                    // auto NO se mueve. El pellizco (2 dedos)
                    // sigue escalando el auto en los dos modos.
                    moverNitroA(x, y);
                    dragging = false;
                } else if (modoRuedaF) {
                    // FASE 6, RUEDA F: cualquier arrastre vertical
                    // mueve la rueda DELANTERA arriba/abajo (el
                    // modo ya dice que se esta editando la altura;
                    // no hace falta acertar al circulo). El auto
                    // NO se mueve.
                    dragging = true;
                } else if (modoRuedas) {
                    // FASE 6, RUEDAS: hit-test sobre el circulo
                    // de cada llanta (centros y radios en
                    // pantalla que calculo onDraw). La rueda
                    // agarrada es la que se redimensiona; si no
                    // se agarro ninguna, no pasa nada.
                    float m = HIT_MARGEN_DP * dens;
                    if (dist(x, y, fFcx, fFcy) <= fFr + m) {
                        ruedaActiva = 2;
                        dragging = true;
                    } else if (dist(x, y, fRcx, fRcy) <= fRr + m) {
                        ruedaActiva = 1;
                        dragging = true;
                    } else {
                        ruedaActiva = 0;
                        dragging = false;
                    }
                } else if (modoEstirar) {
                    // ESTIRAR: cualquier arrastre estira/achata
                    // el auto (el modo ya dice que se esta
                    // editando el largo/alto; no hace falta
                    // acertar al bbox). El auto NO se mueve.
                    dragging = true;
                } else {
                    dragging = dentroBbox(x, y);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (modoNitro) {
                    moverNitroA(x, y);
                } else if (modoRuedaF && dragging) {
                    // FASE 6, RUEDA F: solo VERTICAL. El delta de
                    // pantalla pasa a coordenadas del lienzo
                    // ORIGINAL (dividido por baseS*editS, como el
                    // arrastre del auto): la altura escala con el
                    // cuerpo al guardar. Arriba = rueda mas
                    // arriba (editFy negativo = mas arriba en el
                    // lienzo). Clamp +-100 px de lienzo.
                    editFy = clamp(editFy
                            + (y - lastY) / (baseS * editS),
                            -100f, 100f);
                    if (Math.abs(editFy) > 0.5f) ruedaFMovido = true;
                    lastX = x; lastY = y;
                    invalidate();
                } else if (modoRuedas && dragging
                        && ruedaActiva > 0) {
                    // FASE 6, RUEDAS: solo VERTICAL. Arriba =
                    // mas grande, abajo = mas chica (factor por
                    // cada 300 px de arrastre). La escala es un
                    // multiplicador de wheel1Scale/wheel2Scale.
                    float f = 1f - (y - lastY) / 300f;
                    if (ruedaActiva == 1) {
                        editScaleR = clamp(editScaleR * f,
                                0.5f, 2.0f);
                    } else {
                        editScaleF = clamp(editScaleF * f,
                                0.5f, 2.0f);
                    }
                    if (Math.abs(editScaleR - 1f) > 0.001f
                            || Math.abs(editScaleF - 1f) > 0.001f) {
                        ruedasMovido = true;
                    }
                    lastX = x; lastY = y;
                    invalidate();
                } else if (modoEstirar && dragging) {
                    // ESTIRAR: horizontal = largo, vertical =
                    // alto. Derecha = mas largo, izquierda = mas
                    // corto; abajo = mas alto, arriba = mas
                    // chato. Factor multiplicativo por cada 300 px
                    // de arrastre (igual que RUEDAS): el arrastre
                    // es relativo (delta desde el ultimo evento)
                    // y acumulativo con lo ya ajustado. Clamp por
                    // eje 0.2-3.0 (igual que la escala uniforme).
                    float fx = 1f + (x - lastX) / 300f;
                    float fy = 1f + (y - lastY) / 300f;
                    editSx = clamp(editSx * fx, ESC_MIN, ESC_MAX);
                    editSy = clamp(editSy * fy, ESC_MIN, ESC_MAX);
                    lastX = x; lastY = y;
                    invalidate();
                } else if (dragging) {
                    // Desplazamiento de pantalla -> lienzo.
                    editTx += (x - lastX) / baseS;
                    editTy += (y - lastY) / baseS;
                    clampTxTy();
                    lastX = x; lastY = y;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                ruedaActiva = 0;
                return true;
            default:
                return true;
        }
    }

    // Distancia entre dos puntos (para el hit-test de RUEDAS).
    static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    // Rectangulo del fondo en pantalla: el mayor 5:3 centrado en la
    // vista (el juego hace letterbox, no estira). Todo lo demas se
    // coloca en coordenadas de ESE rectangulo, no de la vista.
    Rect fondoRect(int w, int h) {
        float escala = Math.min(w / 800f, h / 480f);
        int bw = (int) (800f * escala + 0.5f);
        int bh = (int) (480f * escala + 0.5f);
        int l = (w - bw) / 2;
        int t = (h - bh) / 2;
        return new Rect(l, t, l + bw, t + bh);
    }

    // Transformacion lienzo -> pantalla para un auto: devuelve
    // {escala, left, top}. El fondo del bbox cae en lineaY.
    // sFija > 0 fija la escala (px por px de lienzo); sFija = 0
    // usa la escala propia AVAIL/lienzoW, como antes.
    // ESCALA COMUN (6 dic): la referencia NO usa su escala
    // propia: se dibuja con la escala del creado (sComun),
    // porque en el juego el tamano sale en proporcion al
    // lienzo (lienzo mayor = auto mayor). Dibujar los dos
    // lienzos al mismo ancho (AVAIL/lienzoW) hacia ver la
    // referencia 400/305 = 1.31 veces mas grande de lo que
    // debe respecto al creado, y al igualar el Tsuru al
    // Impreza en el editor salia gigantesco en el juego.
    float[] transform(int lienzoW, int bboxB, float cx,
                      float lineaY, int fondoW, float sFija) {
        float s = sFija > 0f ? sFija
                : AVAIL_FRAC * fondoW / lienzoW;
        float left = cx - lienzoW * s / 2f;
        float top = lineaY - bboxB * s;
        return new float[]{s, left, top};
    }

    // Dibuja un auto: el bitmap, y si conCuadro, el cuadro del bbox
    // con lineas punteadas. Devuelve su transformacion.
    // sFija se pasa a transform (0 = escala propia, como antes).
    float[] dibujarAuto(Canvas c, Bitmap bm, int lienzoW, int lienzoH,
                        int bl, int bt, int br, int bb,
                        float cx, float lineaY, int fondoW,
                        boolean conCuadro, Paint bmpPaint, float sFija) {
        float[] tr = transform(lienzoW, bb, cx, lineaY, fondoW, sFija);
        float s = tr[0], left = tr[1], top = tr[2];
        c.drawBitmap(bm, null,
                new RectF(left, top,
                        left + lienzoW * s, top + lienzoH * s),
                bmpPaint);
        if (conCuadro) {
            float bxl = left + bl * s;
            float bxt = top + bt * s;
            float bxr = left + br * s;
            float bxb = top + bb * s;
            c.drawRect(bxl, bxt, bxr, bxb, paintDash);
            cruz(c, bxl, bxt, Color.rgb(0, 220, 0), 14f);
            cruz(c, bxr, bxt, Color.rgb(0, 220, 0), 14f);
            cruz(c, bxl, bxb, Color.rgb(0, 220, 0), 14f);
            cruz(c, bxr, bxb, Color.rgb(0, 220, 0), 14f);
        }
        return tr;
    }

    // Cruz "+" en (x, y), de tamano brazo a, color dado.
    void cruz(Canvas c, float x, float y, int color, float a) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setStrokeWidth(3f);
        c.drawLine(x - a, y, x + a, y, paint);
        c.drawLine(x, y - a, x, y + a, paint);
    }

    // Rueda: circulo verde en el centro del disco (d + 21.5) con
    // radio 21.5*escala, y una cruz amarilla chica en la esquina
    // del neumatico (X1/Y1 o X2/Y2). Letra R (trasera) o F
    // (delantera) al lado.
    void rueda(Canvas c, float cx, float cy, float radio,
               float ex, float ey, String letra) {
        paintVerde.setStyle(Paint.Style.STROKE);
        c.drawCircle(cx, cy, radio, paintVerde);
        cruz(c, ex, ey, Color.YELLOW, 8f);
        paintTxt.setTextSize(radio);
        c.drawText(letra, cx + radio + 4f, cy + radio / 2f, paintTxt);
    }

    // Formato con decimales sin depender de la locale (en es_MX
    // String.format daria "204,1" con coma).
    static String fmt1(float v) {
        int w = Math.round(v * 10f);
        int ent = w / 10;
        int dec = Math.abs(w % 10);
        return ent + "." + dec;
    }
    static String fmt2(float v) {
        int w = Math.round(v * 100f);
        int ent = w / 100;
        int dec = Math.abs(w % 100);
        return ent + "." + (dec < 10 ? "0" : "") + dec;
    }
    static String sgn(int v) {
        return (v >= 0 ? "+" : "") + v;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        Rect fr = fondoRect(w, h);
        // Fondo del garage (o gris oscuro si no cargo).
        if (d.fondo != null) {
            c.drawBitmap(d.fondo, null, fr, null);
        } else {
            c.drawColor(Color.rgb(30, 30, 34));
        }
        float lineaY = fr.top + LINEA_Y_FRAC * fr.height();
        // Linea amarilla fina, para ver donde cae la alineacion.
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Color.YELLOW);
        paint.setStrokeWidth(2f);
        c.drawLine(fr.left, lineaY, fr.right, lineaY, paint);

        float txt = fr.width() * 0.022f;
        paintTxt.setTextSize(txt);

        // Auto de referencia (derecha): FANTASMA semi-transparente
        // (alpha 128) dibujado ATRAS, antes que el creado. Solo
        // imagen + cuadro punteado, sin marcas de rueda: es la
        // regla para medir el largo del creado contra el de la
        // referencia, lienzo vs lienzo. El bbox NO incluye las
        // ruedas (el juego las dibuja aparte en d1/d2 y sobresalen
        // ~10 px por abajo): el largo del bbox ES el largo de la
        // carroceria.
        // Escala comun (px por px de lienzo): la del creado. La
        // referencia se dibuja con ESTA escala, no con su AVAIL
        // propia. Si no hay creado, sComun = 0 y la referencia
        // usa su escala propia como antes (fallback, no se rompe).
        // RECORTAR AIRE: la escala comun sigue atada al lienzo
        // ORIGINAL (canvasWBase), no al recortado: asi el auto y
        // la referencia no cambian de tamano al recortar el aire.
        float sComun = 0f;
        if (d.detail != null && canvasWBase > 0) {
            sComun = AVAIL_FRAC * fr.width() / canvasWBase;
        }
        float refBxl = 0f, refBxr = 0f;
        boolean hayRef = false;
        if (d.ref != null) {
            float cx = fr.left + CENTRO_REF_FRAC * fr.width();
            float[] trRef = dibujarAuto(c, d.ref, d.refCanvasW,
                    d.refCanvasH,
                    d.refBboxL, d.refBboxT, d.refBboxR, d.refBboxB,
                    cx, lineaY, fr.width(), true, paintFantasma,
                    sComun);
            refBxl = trRef[1] + d.refBboxL * trRef[0];
            refBxr = trRef[1] + d.refBboxR * trRef[0];
            hayRef = true;
            c.drawText("Referencia: "
                            + (d.refName != null ? d.refName : "?"),
                    fr.left + CENTRO_REF_FRAC * fr.width()
                            - fr.width() * 0.10f,
                    fr.top + txt + 8f, paintTxt);
        }

        // Auto creado (arranca SUPERPUESTO a la referencia, centro
        // 0.56), CON la edicion viva: escala
        // efectiva es = baseS * editS y origen desplazado por
        // editT * baseS. El cuadro, las ruedas y el nitro se
        // mueven/escalan con el auto.
        if (d.detail != null) {
            float cx = fr.left + CENTRO_CREADO_FRAC * fr.width();
            // RECORTAR AIRE: la escala base (s0) sigue atada al
            // lienzo ORIGINAL (canvasWBase); el tope (baseTop)
            // usa el bboxB ACTUAL (recortado), y la traslacion
            // compensada en recortarAire() deja el contenido en
            // los mismos pixeles de pantalla.
            float[] tr = transform(canvasWBase, d.bboxB, cx, lineaY,
                    fr.width(), 0f);
            float s0 = tr[0];
            baseLeft = tr[1]; baseTop = tr[2]; baseS = s0;
            // ESTIRAR: escala efectiva por eje (la uniforme por
            // el pellizco, compuesta con el estiramiento). es es
            // la uniforme (para lo REDONDO: discos, flama y
            // circulos de llanta, que no se deforman).
            float es = s0 * editS;
            float esx = s0 * editS * editSx;
            float esy = s0 * editS * editSy;
            float eLeft = tr[1] + editTx * s0;
            float eTop = tr[2] + editTy * s0;
            c.drawBitmap(d.detail, null,
                    new RectF(eLeft, eTop,
                            eLeft + d.canvasW * esx,
                            eTop + d.canvasH * esy),
                    null);
            // Cuadro del bbox editado + cruces verdes.
            float bxl = eLeft + d.bboxL * esx;
            float bxt = eTop + d.bboxT * esy;
            float bxr = eLeft + d.bboxR * esx;
            float bxb = eTop + d.bboxB * esy;
            c.drawRect(bxl, bxt, bxr, bxb, paintDash);
            cruz(c, bxl, bxt, Color.rgb(0, 220, 0), 14f);
            cruz(c, bxr, bxt, Color.rgb(0, 220, 0), 14f);
            cruz(c, bxl, bxb, Color.rgb(0, 220, 0), 14f);
            cruz(c, bxr, bxb, Color.rgb(0, 220, 0), 14f);
            carL = bxl; carT = bxt; carR = bxr; carB = bxb;
            c.drawText("Editar: " + d.name,
                    fr.left + 12f, fr.top + txt + 8f, paintTxt);
            // Ruedas (del registro) y nitro, con la edicion.
            if (d.hasFx) {
                float r = DISCO_RADIO * es;
                // Trasera (sin cambios).
                float rCx = eLeft + (d.d1x + DISCO_RADIO) * esx;
                float rCy = eTop + (d.d1y + DISCO_RADIO) * esy;
                // Delantera (FASE 6): con la altura independiente
                // editFy (en coordenadas del lienzo original, asi
                // que pasa por la transformacion del auto como
                // todo lo demas: (d2y + 21.5 + editFy) * esy).
                float fCx = eLeft + (d.d2x + DISCO_RADIO) * esx;
                float fCy = eTop
                        + (d.d2y + DISCO_RADIO + editFy) * esy;
                // Centros y radios EN PANTALLA de las llantas
                // (para el hit-test del modo RUEDAS): el radio de
                // la llanta es tireR * escalaDeRueda * es (las
                // llantas se quedan REDONDAS: el estiramiento
                // solo mueve sus centros, no las deforma).
                fRcx = rCx; fRcy = rCy;
                fRr = tireR_R * editScaleR * es;
                fFcx = fCx; fFcy = fCy;
                fFr = tireR_F * editScaleF * es;
                // Circulos de las llantas (FASE 6): se dibujan
                // cuando se esta editando el tamano (modo RUEDAS)
                // o cuando alguna escala cambio (para que el cambio
                // se vea). El disco verde (21.5) NO cambia: es el
                // rin, y el tamano de la llanta es otra cosa.
                if (modoRuedas || ruedasMovido) {
                    c.drawCircle(rCx, rCy, fRr, paintLlanta);
                    c.drawCircle(fCx, fCy, fFr, paintLlanta);
                }
                rueda(c, rCx, rCy, r,
                        eLeft + d.x1 * esx, eTop + d.y1 * esy, "R");
                rueda(c, fCx, fCy, r,
                        eLeft + d.x2 * esx,
                        eTop + (d.y2 + editFy) * esy, "F");
            }
            if (d.hasNitro) {
                // La flama usa nitroX/nitroY (movibles en modo
                // NITRO), no d.nitroX/d.nitroY: al moverla en el
                // editor, se dibuja donde se puso.
                float fx = eLeft + (nitroX - FLAMA_L) * esx;
                float fy = eTop + (nitroY - FLAMA_T) * esy;
                float fw = FLAMA_W * es;
                float fh = FLAMA_H * es;
                // FLAMA REAL: el bitmap de nitro.png (no la
                // barrita naranja). Misma posicion y tamano.
                if (flame != null) {
                    c.drawBitmap(flame, null,
                            new RectF(fx, fy, fx + fw, fy + fh),
                            paintFlama);
                } else {
                    // Sin flame (no cargo nitro.png): el marcador
                    // de respaldo del generador (circulo naranja
                    // en la base), no un cuadro.
                    float bcx = eLeft
                            + (nitroX + FLAMA_BASE_X) * esx;
                    float bcy = eTop
                            + (nitroY + FLAMA_BASE_Y) * esy;
                    float rr = Math.max(16f * es, 8f);
                    c.drawCircle(bcx, bcy, rr, paintNaranja);
                }
                cruz(c,
                        eLeft + (nitroX + FLAMA_BASE_X) * esx,
                        eTop + (nitroY + FLAMA_BASE_Y) * esy,
                        Color.rgb(255, 140, 0), 8f);
                paintTxt.setTextSize(txt * 0.8f);
                c.drawText("N", fx + fw + 4f, fy + fh, paintTxt);
                paintTxt.setTextSize(txt);
            }
        }

        // Guias de largo de la referencia: sus dos verticales del
        // bbox (bordes izq/der) extendidas de arriba a abajo,
        // tenues y punteadas, para medir largo contra largo al
        // traslapar el creado sobre el fantasma.
        if (hayRef) {
            c.drawLine(refBxl, fr.top, refBxl, fr.bottom, paintGuia);
            c.drawLine(refBxr, fr.top, refBxr, fr.bottom, paintGuia);
        }

        // Lectura viva de la edicion (lienzo): escala, desplaza-
        // miento y distancia de ruedas actual.
        // ESTIRAR: la distancia entre ruedas y el bbox usan la
        // escala efectiva por eje (editS*editSx, editS*editSy).
        float ruedas = d.hasFx ? (d.x2 - d.x1) * editS * editSx : 0f;
        boolean est = Math.abs(editSx - 1f) > 0.001f
                || Math.abs(editSy - 1f) > 0.001f;
        String vivo = "x" + fmt2(editS)
                + "   dx " + sgn(Math.round(editTx))
                + " dy " + sgn(Math.round(editTy)) + " px"
                + (d.hasFx ? "   ruedas " + fmt1(ruedas) + " px" : "")
                + "   bbox "
                + Math.round((d.bboxR - d.bboxL) * editS * editSx) + "x"
                + Math.round((d.bboxB - d.bboxT) * editS * editSy)
                + (modoNitro ? "   NITRO " + nitroX + "," + nitroY
                        : "")
                + (modoRuedaF ? "   RUEDA F"
                        : "")
                + (ruedaFMovido ? "   altF "
                        + sgn(Math.round(editFy)) + "px" : "")
                + (modoRuedas ? "   RUEDAS" : "")
                + (ruedasMovido ? "   llanta T x" + fmt2(editScaleR)
                        + " F x" + fmt2(editScaleF) : "")
                + (modoEstirar ? "   ESTIRAR" : "")
                + (est ? "   largo x" + fmt2(editSx)
                        + " alto x" + fmt2(editSy) : "")
                + (recortado ? "   AIRE recortado" : "");
        c.drawText(vivo, fr.left + 12f,
                fr.bottom - 12f - txt - 6f, paintTxt);

        // Pie: datos del lienzo/bbox + aviso de fase.
        String pie = "lienzo " + d.canvasW + "x" + d.canvasH
                + "  bbox " + (d.bboxR - d.bboxL) + "x"
                + (d.bboxB - d.bboxT)
                + "  - Fase 4: GUARDAR escribe el PNG + fx "
                + "(RESTAURAR vuelve al inicio, VOLVER descarta)";
        c.drawText(pie, fr.left + 12f,
                fr.bottom - 12f, paintTxt);
    }
}
