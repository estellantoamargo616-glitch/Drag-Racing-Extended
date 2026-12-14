package com.mod;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * SubLogo - logo personalizado por auto (sub-logo dentro de su marca).
 * Idea de Melissa (7 dic 2026): un auto especifico muestra su propio
 * sub-logo SIN salir de su marca/casilla. Ejemplo: la RAM SRT10 se
 * queda en Dodge, pero en lugar del logo de Dodge muestra el de RAM.
 *
 * NO se toca el campo `logo` del registro (eso moveria el auto de
 * casilla y cambiaria la clave de logros). Solo se cambia LA IMAGEN
 * que se carga para ese auto, en el momento en que el juego arma la
 * ruta "graphics/logos/<logo>.png". El campo `logo` (marca/casilla)
 * queda intacto; el filtro del concesionario, BrandListView, los
 * logros y Flurry no se tocan.
 *
 * ACTUALIZACION 7 dic 2026 (generador de autos): las entradas
 * EXTERNAS ahora tambien valen si la imagen esta HORNEADA en el
 * APK (assets/graphics/logos/<sub>.png, via AssetManager.list,
 * cacheado en bakedLogos). Asi un creado puede elegir un sub-logo
 * ya horneado (RAM, Corvette...) sin copiarlo fuera del APK, y un
 * sub-logo nuevo (Top Secret, solo en /sdcard/addlogo/) se sigue
 * encontrando por la ruta externa. Las raices externas se miran
 * primero. La entrada horneada sigue siendo de confianza (no se
 * comprueba en ejecucion).
 *
 * Puntos de intercepcion (parche smali, instalar_sublogo.txt):
 *   CarLotView.forcePreloadCarTextures (concesionario),
 *   MyGarageView (garage) y DailyDealsView (ofertas): en los tres,
 *   tras getManufacturerLogo() se llama a imageFor(mNextCar,
 *   brandLogo) y el resultado sustituye al brandLogo en la ruta.
 * RaceLobbyView y CarListPanel$ListEntry tambien dibujan logos pero
 * con otro patron (v6 / listener); NO se parchean en esta entrega.
 *
 * Mapa (formato por linea: NombreAuto=SubLogo, se parte por el
 * PRIMER '=', el nombre puede llevar espacios: "Dodge RAM SRT",
 * "Ford F150 SVT Raptor"):
 *   fuente 1 (base, horneada): assets/sublogos.txt (en el APK).
 *     La escribe instalar_sublogo.txt y solo con imagenes YA
 *     horneadas en assets/graphics/logos/, asi que sus entradas
 *     son de confianza: el instalador verifica el PNG antes de
 *     escribir la linea.
 *   fuente 2 (externa, creados): /sdcard/addcars/sublogos.txt.
 *     Sus entradas SOBRESCRIBEN/ANADEN a la base. Como su imagen
 *     vive en /sdcard/addlogo/ (cargada por AddAssets.open), SI se
 *     comprueba que el archivo existe; si no existe, se cae a la
 *     entrada horneada (si la hay) o al logo de marca.
 *   Lineas vacias y lineas que empiezan por '#' se ignoran.
 *   Nombres sensibles a mayusculas (igual que marcas y carName).
 *
 * Comprobacion de existencia de la imagen (decision, actualizada
 * 7 dic 2026 para el generador):
 *   - Entrada HORNEADA: se confia en el instalador (es el unico
 *     escritor del mapa horneado y verifica el PNG antes de
 *     escribir la linea). No se comprueba el asset en tiempo de
 *     ejecucion (requeriria un AssetManager; el instalador ya
 *     garantiza que la imagen esta en el APK).
 *   - Entrada EXTERNA: se comprueba que la imagen exista en
 *     /sdcard/addlogo/<sub>.png, en el directorio de la app
 *     (/sdcard/Android/data/com.creativemobile.DragRacing/files/
 *     addlogo/<sub>.png) - las dos raices que mira AddAssets.open -
 *     O HORNEADA en el APK (assets/graphics/logos/<sub>.png, via
 *     AssetManager.list, cacheado). La tercera es la novedad del
 *     generador: un creado puede elegir un sub-logo ya horneado
 *     (RAM, Corvette, ...) sin copiarlo fuera del APK; la imagen
 *     vive dentro del APK y AddAssets la carga desde ahi. Las
 *     raices externas se miran primero: si hay un PNG externo con
 *     el mismo nombre, ese manda. Si no existe en ningun sitio,
 *     se ignora esa entrada y se cae a la horneada o al logo
 *     de marca.
 *   Si no hay sub-logo valido, se devuelve el brandLogo tal cual.
 *
 * El mapa horneado se lee con el AssetManager obtenido por
 * reflexion (ActivityThread.currentApplication().getAssets());
 * si no hay contexto (no deberia pasar con el juego corriendo),
 * solo se usa el mapa externo. El mapa externo se re-carga si
 * cambia su mtime o su tamano (asi un sub-logo puesto desde el
 * editor se ve al salir y volver a entrar, sin reiniciar).
 *
 * imageFor NUNCA lanza excepcion y NUNCA devuelve null ni vacio:
 * ante cualquier fallo devuelve el brandLogo (y si el brandLogo
 * viniera vacio, "Dodge", un logo real que existe en el APK).
 * Un sub-logo que falte solo hace que se vea el logo de marca;
 * el juego nunca se rompe por un sub-logo.
 *
 * Java 8, sin lambdas, sin clases internas. Solo java.* +
 * reflexion (patron DealerGears/GarageSeed): compila con javac
 * solo, sin android.jar ni clases del juego. El parametro `car`
 * es Object (el Car del juego en tiempo de ejecucion); el nombre
 * se saca con getCarName() por reflexion, como DealerGears.
 */
public class SubLogo {
    /** Mapa horneado dentro del APK (assets/sublogos.txt). */
    private static final String BAKED_MAP = "sublogos.txt";
    /** Mapa externo para creados (lo escribe el generador/editor). */
    private static final String EXT_MAP = "/sdcard/addcars/sublogos.txt";
    /** Raices donde AddAssets.open busca un logo externo. */
    private static final String EXT_LOGO_DIR = "/sdcard/addlogo/";
    private static final String EXT_LOGO_DIR_APP =
            "/sdcard/Android/data/com.creativemobile.DragRacing/files/addlogo/";
    /** Ultimo recurso si el brandLogo viniera vacio (logo real). */
    private static final String FALLBACK_LOGO = "Dodge";

    private static Map<String, String> bakedMap = null;
    private static boolean bakedLoaded = false;
    private static Map<String, String> extMap = null;
    private static long extMtime = -1;
    private static long extSize = -1;

    /**
     * Nombre de imagen a usar en "graphics/logos/<nombre>.png".
     * `car` es el Car del juego (Object para compilar sin las
     * clases del juego); `brandLogo` es el texto de marca del
     * registro (getManufacturerLogo()). Devuelve el sub-logo si
     * el auto tiene uno en el mapa Y su imagen existe; si no, el
     * brandLogo. Nunca lanza, nunca devuelve null ni vacio.
     */
    public static String imageFor(Object car, String brandLogo) {
        try {
            String base = (brandLogo == null) ? "" : brandLogo.trim();
            if (car != null) {
                String name = carName(car);
                if (name != null && name.length() > 0) {
                    String sub = lookup(name);
                    if (sub != null && sub.length() > 0) return sub;
                }
            }
            if (base.length() > 0) return base;
            return FALLBACK_LOGO;
        } catch (Throwable t) {
            try {
                if (brandLogo != null && brandLogo.trim().length() > 0) {
                    return brandLogo.trim();
                }
            } catch (Throwable t2) {
            }
            return FALLBACK_LOGO;
        }
    }

    /**
     * Busca el sub-logo de un auto. La entrada externa manda
     * sobre la horneada, pero solo si su imagen existe (en
     * /sdcard/addlogo/, en el dir de la app, o HORNEADA en el
     * APK); si no, se cae a la horneada (de confianza: el
     * instalador verifico el PNG). Si no hay ninguna valida,
     * null (= logo de marca).
     */
    private static String lookup(String carName) {
        ensureLoaded();
        if (extMap != null) {
            String sub = extMap.get(carName);
            if (sub != null && sub.length() > 0) {
                if (imageExists(sub)) return sub;
                // Imagen ausente en los 3 sitios: se cae a la horneada.
            }
        }
        if (bakedMap != null) {
            String sub = bakedMap.get(carName);
            if (sub != null && sub.length() > 0) return sub;
        }
        return null;
    }

    /** La imagen existe en alguno de los 3 sitios (en este orden):
     *  (1) /sdcard/addlogo/<sub>.png, (2) el mismo en el dir de
     *  la app, (3) HORNEADA en el APK:
     *  assets/graphics/logos/<sub>.png. Sin Context: solo (1)
     *  y (2) (puro File). */
    private static boolean imageExists(String sub) {
        if (extImageExists(sub)) return true;
        return bakedLogoExists(sub);
    }

    /** El PNG esta horneado en el APK. Se lista una sola vez el
     *  dir graphics/logos del AssetManager (via reflexion, como
     *  el mapa horneado) y se cachea el conjunto de nombres.
     *  Si no hay contexto o falla, false (no se rompe nada). */
    private static boolean bakedLogoExists(String sub) {
        try {
            java.util.Set<String> set = bakedLogoNames();
            if (set == null) return false;
            return set.contains(sub + ".png");
        } catch (Throwable t) {
            return false;
        }
    }

    private static java.util.Set<String> bakedLogos = null;

    private static synchronized java.util.Set<String> bakedLogoNames() {
        if (bakedLogos != null) return bakedLogos;
        java.util.Set<String> set = new java.util.HashSet<String>();
        bakedLogos = set;
        try {
            Object app = currentApplication();
            if (app == null) return set;
            Method getAssets = getMethod(app.getClass(), "getAssets");
            Object assets = getAssets.invoke(app);
            if (assets == null) return set;
            Method list = getMethod(assets.getClass(), "list",
                    String.class);
            Object v = list.invoke(assets, "graphics/logos");
            if (v instanceof String[]) {
                for (String n : (String[]) v) {
                    if (n != null) set.add(n);
                }
            }
        } catch (Throwable t) {
        }
        return set;
    }

    /** La imagen externa existe en alguna de las raices de
     *  AddAssets.open (y pesa algo). Sin Context: puro File. */
    private static boolean extImageExists(String sub) {
        try {
            File f1 = new File(EXT_LOGO_DIR + sub + ".png");
            if (f1.isFile() && f1.length() > 0) return true;
            File f2 = new File(EXT_LOGO_DIR_APP + sub + ".png");
            if (f2.isFile() && f2.length() > 0) return true;
        } catch (Throwable t) {
        }
        return false;
    }

    /** Carga el mapa horneado una sola vez y re-carga el externo
     *  si cambio su mtime o su tamano. Todo con try/catch: si
     *  algo falla, el mapa queda vacio y se usa el logo de marca.
     */
    private static synchronized void ensureLoaded() {
        if (!bakedLoaded) {
            bakedLoaded = true;
            bakedMap = new HashMap<String, String>();
            try {
                InputStream is = openBakedMap();
                if (is != null) {
                    try {
                        readMap(is, bakedMap);
                    } finally {
                        try { is.close(); } catch (Throwable t) { }
                    }
                }
            } catch (Throwable t) {
            }
        }
        try {
            File f = new File(EXT_MAP);
            long mt = f.isFile() ? f.lastModified() : -1;
            long sz = f.isFile() ? f.length() : -1;
            if (extMap == null || mt != extMtime || sz != extSize) {
                extMtime = mt;
                extSize = sz;
                Map<String, String> m = new HashMap<String, String>();
                if (f.isFile() && sz > 0) {
                    InputStream is = new FileInputStream(f);
                    try {
                        readMap(is, m);
                    } finally {
                        try { is.close(); } catch (Throwable t) { }
                    }
                }
                extMap = m;
            }
        } catch (Throwable t) {
            if (extMap == null) extMap = new HashMap<String, String>();
        }
    }

    /** Abre assets/sublogos.txt con el AssetManager de la app,
     *  obtenido por reflexion (sin importar clases android, para
     *  compilar con javac solo). Null si no hay contexto. */
    private static InputStream openBakedMap() {
        try {
            Object app = currentApplication();
            if (app == null) return null;
            Method getAssets = getMethod(app.getClass(), "getAssets");
            Object assets = getAssets.invoke(app);
            if (assets == null) return null;
            Method open = getMethod(assets.getClass(), "open",
                    String.class);
            Object is = open.invoke(assets, BAKED_MAP);
            if (is instanceof InputStream) return (InputStream) is;
        } catch (Throwable t) {
        }
        return null;
    }

    /** ActivityThread.currentApplication() por reflexion (patron
     *  GarageSeed): la clase es oculta, solo se nombra por
     *  string, no se importa. */
    private static Object currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            return m.invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Lee el mapa: una linea por auto, NombreAuto=SubLogo.
     *  Se parte por el PRIMER '=' (el nombre puede llevar
     *  espacios). Se ignoran lineas vacias y las que empiezan
     *  por '#'. */
    private static void readMap(InputStream is,
            Map<String, String> out) {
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
                String car = line.substring(0, eq).trim();
                String sub = line.substring(eq + 1).trim();
                if (car.length() == 0 || sub.length() == 0) continue;
                out.put(car, sub);
            }
        } catch (Throwable t) {
        }
    }

    /** Nombre interno del auto (el que carga
     *  graphics/cars/<carName>.png), por reflexion. */
    private static String carName(Object car) {
        try {
            Method m = car.getClass().getMethod("getCarName");
            Object v = m.invoke(car);
            if (v instanceof String) return (String) v;
        } catch (Throwable t) {
        }
        return null;
    }

    // --- Reflexion con fallback (patron DealerGears) ---
    private static Method getMethod(Class<?> c, String name,
            Class<?>... params) throws Exception {
        try {
            return c.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            Method m = c.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        }
    }
}
