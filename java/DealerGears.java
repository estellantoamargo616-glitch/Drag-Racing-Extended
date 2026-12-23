package com.mod;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * DealerGears — relaciones de cambio guardadas por auto GENERADO.
 * Parte del tuner propio para generados (TotalFix, vive en el concesionario).
 *
 * - La clave es el NOMBRE INTERNO del auto (ej. "05_RR", "Golf_GTI_17"),
 *   no el carType posicional, porque el carType cambia cuando se agregan
 *   o se borran creados y el nombre no.
 * - Archivo: /sdcard/addcars/assets/dealer_gears.txt (rutas ORIGINALES).
 * - Formato por línea: nombre:final,g1,g2,g3,...
 *   ej. 05_RR:3.2,3.36,2.09,1.47,1.10,0.87,0.73
 *   (final = relación final / diferencial, luego cada marcha).
 * - Java pura, sin referencias a clases del juego (igual que DealerUpgrades).
 * - Los helpers de reflexión (readFromCar / applyToCar) se llenan cuando
 *   se mapeen los métodos de transmisión de Car / PlayerCarSetting.
 */
public class DealerGears {
    private static final String FILE = "/sdcard/addcars/assets/dealer_gears.txt";
    private static Map<String, float[]> cache = null;

    public static synchronized float[] getGears(String name) {
        load();
        float[] g = cache.get(name);
        if (g == null) return null;
        return g.clone();
    }

    public static synchronized void setGears(String name, float[] gears) {
        if (name == null || gears == null || gears.length == 0) return;
        load();
        cache.put(name, gears.clone());
        save();
    }

    public static synchronized void clear(String name) {
        if (name == null) return;
        load();
        if (cache.remove(name) != null) save();
    }

    public static synchronized boolean hasGears(String name) {
        load();
        return name != null && cache.containsKey(name);
    }

    // --- Mejoras instalables por auto (6 slots, niveles 0-6) ---
    // Slot 0 Motor, 1 Turbo, 2 Admisión, 3 Nitro, 4 Peso, 5 Ruedas.
    // hasNitro() = carUpgrades[3] > 1; hasTurbo() = carUpgrades[1] > 1.
    // Línea en el archivo: nombre#mejoras:u0,u1,u2,u3,u4,u5
    public static final int UPGRADE_SLOTS = 6;
    public static final int UPGRADE_MAX = 6;
    private static Map<String, int[]> upgCache = null;

    public static synchronized int[] getUpgrades(String name) {
        loadUpgrades();
        if (name == null) return null;
        int[] u = upgCache.get(name);
        return u == null ? null : u.clone();
    }

    public static synchronized void setUpgrades(String name, int[] levels) {
        if (name == null || levels == null || levels.length != UPGRADE_SLOTS) return;
        loadUpgrades();
        int[] c = levels.clone();
        for (int i = 0; i < c.length; i++) {
            if (c[i] < 0) c[i] = 0;
            if (c[i] > UPGRADE_MAX) c[i] = UPGRADE_MAX;
        }
        upgCache.put(name, c);
        save();
    }

    private static void loadUpgrades() {
        load();
        if (upgCache != null) return;
        upgCache = new HashMap<String, int[]>();
        try {
            File f = new File(FILE);
            if (!f.exists()) return;
            BufferedReader br = new BufferedReader(new FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.contains("#mejoras:")) continue;
                int h = line.indexOf("#mejoras:");
                String name = line.substring(0, h).trim();
                String[] parts = line.substring(h + 9).split(",");
                if (parts.length != UPGRADE_SLOTS) continue;
                int[] u = new int[UPGRADE_SLOTS];
                boolean ok = true;
                for (int i = 0; i < parts.length; i++) {
                    try {
                        // 5 dic: aceptar "5" y "5.0" (save() viejo
                        // escribía las mejoras como floats "6.0");
                        // Integer.parseInt("5.0") tira excepción y
                        // descartaba la línea entera.
                        u[i] = Math.round(Float.parseFloat(parts[i].trim()));
                        if (u[i] < 0) u[i] = 0;
                        if (u[i] > UPGRADE_MAX) u[i] = UPGRADE_MAX;
                    } catch (NumberFormatException e) {
                        ok = false;
                        break;
                    }
                }
                if (ok) upgCache.put(name, u);
            }
            br.close();
        } catch (IOException e) {
            // sin archivo: vacío
        }
    }

    /** Pone los niveles guardados en el Car (campo privado carUpgrades)
     *  y recalcula la potencia con Car.applyUpgrades(). */
    public static void applyUpgradesToCar(Object car, String name) {
        if (car == null || name == null) return;
        int[] u = getUpgrades(name);
        if (u == null) return;
        try {
            Class<?> c = car.getClass();
            java.lang.reflect.Field f = c.getDeclaredField("carUpgrades");
            f.setAccessible(true);
            f.set(car, u.clone());
            c.getMethod("applyUpgrades").invoke(car);
        } catch (Exception e) {
            // sin mejoras
        }
    }

    // --- Nitro (duración) por auto, persistido en el mismo archivo ---
    // Línea: nombre#nitro:N
    private static Map<String, Integer> nitroCache = null;

    public static synchronized int getNitro(String name) {
        loadNitro();
        if (name == null) return -1;
        Integer v = nitroCache.get(name);
        return v == null ? -1 : v.intValue();
    }

    public static synchronized void setNitro(String name, int duration) {
        if (name == null) return;
        // Guarda nitro (4 dic): duracion 0 divide entre cero en
        // Car.getPowerBonus() (efectos[2]*3000/nitroTime) y la
        // potencia se va al infinito al prender el nitro (le paso
        // al Regera con Regera#nitro:0). Minimo 1 segundo; el nitro
        // se apaga bajando la mejora, no con duracion 0.
        if (duration < 1000) duration = 1000;
        loadNitro();
        nitroCache.put(name, Integer.valueOf(duration));
        save();
    }

    private static void loadNitro() {
        load();
        if (nitroCache != null) return;
        nitroCache = new HashMap<String, Integer>();
        try {
            File f = new File(FILE);
            if (!f.exists()) return;
            BufferedReader br = new BufferedReader(new FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.contains("#nitro:")) continue;
                int h = line.indexOf("#nitro:");
                String name = line.substring(0, h).trim();
                String num = line.substring(h + 7).trim();
                try {
                    // 5 dic: aceptar "9000" y "9000.0" (mismo bug que
                    // en loadUpgrades: el ".0" descartaba la línea).
                    nitroCache.put(name, Integer.valueOf(Math.round(Float.parseFloat(num))));
                } catch (NumberFormatException e) {
                    // ignorar línea
                }
            }
            br.close();
        } catch (IOException e) {
            // sin archivo: vacío
        }
    }

    // --- Reflexión (API mapeada en TuningView.smali, dec_totalfix) ---
    // Car: getFinalDrive()F, setFinalDrive(F)V,
    //      getTransmissionNumbers()[F, setTransmissionNumbers([F)V,
    //      setNitroDuration(I)V (el nitro del tuner es una DURACIÓN).
    // PlayerCarSetting: setFinalDrive(F)V, setTransmission([F)V.
    // El array guardado es {final, g1, g2, ...} (final primero).

    /** Una marcha es valida si es >= 0.5 (minimo del slider del tuner).
     *  Un 0.0 solo sale de la linea base mala (getTransmissionNumbers()
     *  del Car vivo devuelve ceros); ningun tuneo real ni ningun
     *  registro trae una marcha < 0.5. */
    private static boolean gearsValid(float[] gears) {
        if (gears == null) return false;
        for (int i = 0; i < gears.length; i++) {
            float g = gears[i];
            if (Float.isNaN(g) || g < 0.5f) return false;
        }
        return true;
    }

    /** Lee las marchas de un generado DIRECTO de su registro en
     *  cars_extra.bin (sin pasar por el Car vivo). El registro SI
     *  tiene las marchas correctas; el Car del concesionario no las
     *  devuelve por getTransmissionNumbers(). Devuelve solo las
     *  marchas (SIN la final, que no vive en el registro) o null si
     *  no se encuentra el auto o hay error. El recorrido del
     *  registro es el mismo que saveToRecord. */
    public static float[] readGearsFromRecord(String name) {
        if (name == null) return null;
        try {
            java.io.File f = new java.io.File("/sdcard/addcars/cars_extra.bin");
            if (!f.exists()) return null;
            byte[] d = new byte[(int) f.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int read = 0;
            while (read < d.length) {
                int n = fis.read(d, read, d.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            int count = leInt(d, 0);
            int o = 4;
            for (int i = 0; i < count; i++) {
                String[] r = readUtf(d, o);
                String nm = r[0];
                o = Integer.parseInt(r[1]);
                String[] d2 = readUtf(d, o);
                o = Integer.parseInt(d2[1]);
                o += 40;
                int nGear = leInt(d, o);
                int gearOff = o + 4;
                if (nm.equals(name) || normName(nm).equals(normName(name))) {
                    if (nGear <= 0 || nGear > 10) return null;
                    float[] gears = new float[nGear];
                    for (int g = 0; g < nGear; g++) {
                        gears[g] = Float.intBitsToFloat(leInt(d, gearOff + g * 4));
                    }
                    return gears;
                }
                o = gearOff + 4 * nGear;
                int m = leInt(d, o);
                o += 4 + 8 * m;
                o += 48;
                o += 63;
                String[] lg = readUtf(d, o);
                o = Integer.parseInt(lg[1]);
                String[] e1 = readUtf(d, o);
                o = Integer.parseInt(e1[1]);
                String[] e2 = readUtf(d, o);
                o = Integer.parseInt(e2[1]);
                o += 20;
                String[] w1 = readUtf(d, o);
                o = Integer.parseInt(w1[1]);
                String[] w2 = readUtf(d, o);
                o = Integer.parseInt(w2[1]);
                o += 8;
                o += 28;
                o += 1;
                o += 4;
            }
        } catch (Exception e) {
            // sin registro
        }
        return null;
    }

    /** Lee final + marchas de un Car y las devuelve como {final, g1, ...}.
     *  La final sale del Car vivo (getFinalDrive, funciona), pero las
     *  marchas se leen DIRECTO del registro en cars_extra.bin
     *  (readGearsFromRecord): el Car del concesionario NO devuelve sus
     *  marchas por getTransmissionNumbers() (ceros), asi que la linea
     *  base del tuner salia con las marchas 2+ en 0 (bug 7 dic 2026).
     *  Si el registro no se puede leer o trae una marcha invalida
     *  (< 0.5, el minimo del slider), se usa getTransmissionNumbers()
     *  como antes. */
    public static float[] readFromCar(Object car) {
        if (car == null) return null;
        try {
            Class<?> c = car.getClass();
            float fin = ((Float) c.getMethod("getFinalDrive").invoke(car)).floatValue();
            float[] gears = null;
            try {
                String name = (String) c.getMethod("getCarName").invoke(car);
                gears = readGearsFromRecord(name);
            } catch (Exception e2) {
                gears = null;
            }
            if (gears == null || gears.length == 0 || !gearsValid(gears)) {
                gears = (float[]) c.getMethod("getTransmissionNumbers").invoke(car);
            }
            if (gears == null) return null;
            float[] out = new float[gears.length + 1];
            out[0] = fin;
            System.arraycopy(gears, 0, out, 1, gears.length);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** Aplica las relaciones guardadas de un auto a su Car. */
    public static void applyToCar(Object car, String name) {
        if (car == null || name == null) return;
        float[] g = getGears(name);
        if (g != null && g.length >= 2) {
            try {
                Class<?> c = car.getClass();
                c.getMethod("setFinalDrive", float.class).invoke(car, g[0]);
                float[] gears = new float[g.length - 1];
                System.arraycopy(g, 1, gears, 0, gears.length);
                c.getMethod("setTransmissionNumbers", float[].class).invoke(car, (Object) gears);
            } catch (Exception e) {
                // sin aplicar; el auto queda con sus relaciones base
            }
        }
        // Nitro: aplicar la duración guardada (si hay) al Car.
        applyNitroToCar(car, name);
    }

    /** Aplica la duración de nitro guardada a un Car (si hay guardada). */
    public static void applyNitroToCar(Object car, String name) {
        if (car == null || name == null) return;
        int n = getNitro(name);
        if (n < 0) return;
        try {
            car.getClass().getMethod("setNitroDuration", int.class).invoke(car, n);
        } catch (Exception e) {
            // sin nitro
        }
    }

    /** Aplica las relaciones guardadas a un PlayerCarSetting (para la carrera). */
    public static void applyToSetting(Object setting, String name) {
        if (setting == null || name == null) return;
        float[] g = getGears(name);
        if (g == null || g.length < 2) return;
        try {
            Class<?> c = setting.getClass();
            c.getMethod("setFinalDrive", float.class).invoke(setting, g[0]);
            float[] gears = new float[g.length - 1];
            System.arraycopy(g, 1, gears, 0, gears.length);
            c.getMethod("setTransmission", float[].class).invoke(setting, (Object) gears);
        } catch (Exception e) {
            // sin aplicar
        }
    }

    /** Guarda las relaciones actuales de un Car SOLO si aún no hay guardadas
     *  (línea base la primera vez que se abre el tuner para ese auto).
     *  REPARACION (7 dic 2026): si la linea guardada trae una marcha
     *  < 0.5 (imposible en un tuneo real — el slider no baja de 0.5 —,
     *  solo sale de la linea base mala que leia getTransmissionNumbers()),
     *  se sobrescribe con una lectura fresca del registro. Asi los autos
     *  que ya quedaron con ceros se arreglan solos al abrir el tuner,
     *  sin mover sliders a mano. Las lineas buenas no se tocan. */
    public static void saveFromCar(Object car, String name) {
        if (car == null || name == null) return;
        float[] saved = getGears(name);
        if (saved != null) {
            if (saved.length >= 2 && !gearsValid(saved)) {
                float[] fresh = readFromCar(car);
                if (fresh != null && fresh.length >= 2 && gearsValid(fresh)) {
                    setGears(name, fresh);
                }
            }
            return;
        }
        float[] g = readFromCar(car);
        if (g != null && g.length >= 2) setGears(name, g);
    }

    /** Escribe las relaciones tuneadas DENTRO del registro del auto en
     *  cars_extra.bin (mismo nº de marchas, mismos offsets). Así TODAS
     *  las rutas que cargan el auto (concesionario, comprado, carrera)
     *  ven las marchas tuneadas, sin depender del parche flotante.
     *  Devuelve true si escribió. */
    public static synchronized boolean saveToRecord(String name, float[] gears) {
        if (name == null || gears == null || gears.length < 2) return false;
        try {
            java.io.File f = new java.io.File("/sdcard/addcars/cars_extra.bin");
            if (!f.exists()) return false;
            byte[] d = new byte[(int) f.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int read = 0;
            while (read < d.length) {
                int n = fis.read(d, read, d.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            int count = leInt(d, 0);
            int o = 4;
            for (int i = 0; i < count; i++) {
                int recStart = o;
                String[] r = readUtf(d, o);
                String nm = r[0];
                o = Integer.parseInt(r[1]);
                // offset de las marchas: desc + 40 + nGear
                String[] d2 = readUtf(d, o);
                o = Integer.parseInt(d2[1]);
                o += 40;
                int nGear = leInt(d, o);
                int gearOff = o + 4;
                if ((nm.equals(name) || normName(nm).equals(normName(name)))
                        && gears.length - 1 == nGear) {
                    // gears[0] es la final (NO va en el registro); gears[1..] son las marchas
                    for (int g = 0; g < nGear; g++) {
                        int bits = Float.floatToIntBits(gears[g + 1]);
                        d[gearOff + g * 4] = (byte) (bits & 0xFF);
                        d[gearOff + g * 4 + 1] = (byte) ((bits >> 8) & 0xFF);
                        d[gearOff + g * 4 + 2] = (byte) ((bits >> 16) & 0xFF);
                        d[gearOff + g * 4 + 3] = (byte) ((bits >> 24) & 0xFF);
                    }
                    java.io.File tmp = new java.io.File("/sdcard/addcars/cars_extra.bin.tmp");
                    java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp);
                    fos.write(d);
                    fos.close();
                    tmp.renameTo(f);
                    return true;
                }
                // saltar el resto del registro
                o = gearOff + 4 * nGear;
                int m = leInt(d, o);
                o += 4 + 8 * m;
                o += 48;
                o += 63;
                String[] lg = readUtf(d, o);
                o = Integer.parseInt(lg[1]);
                String[] e1 = readUtf(d, o);
                o = Integer.parseInt(e1[1]);
                String[] e2 = readUtf(d, o);
                o = Integer.parseInt(e2[1]);
                o += 20;
                String[] w1 = readUtf(d, o);
                o = Integer.parseInt(w1[1]);
                String[] w2 = readUtf(d, o);
                o = Integer.parseInt(w2[1]);
                o += 8;
                o += 28;
                o += 1;
                o += 4;
            }
        } catch (Exception e) {
            // no se pudo escribir
        }
        return false;
    }

    /** Aplica marchas + nitro a un PlayerCarSetting (al setting y a su Car).
     *  Se llama al devolver getSelectedCar, cubre comprado y flotante. */
    public static void applyToSettingFull(Object setting) {
        if (setting == null) return;
        try {
            // nombre: del Car del setting (probar método y varios campos)
            Object car = null;
            try {
                car = setting.getClass().getMethod("getCar").invoke(setting);
            } catch (Exception e1) {
                String[] fields = {"car", "mCar", "mSelectedCar", "selectedCar", "mCarData"};
                for (String fn : fields) {
                    try {
                        java.lang.reflect.Field fld = setting.getClass().getDeclaredField(fn);
                        fld.setAccessible(true);
                        car = fld.get(setting);
                        if (car != null) break;
                    } catch (Exception e2) {
                        // probar el siguiente
                    }
                }
            }
            if (car == null) {
                // sin Car: aplicar al setting por nombre guardado es imposible;
                // al menos aplicar por el tipo posicional no es fiable, salir
                return;
            }
            String name = (String) car.getClass().getMethod("getCarName").invoke(car);
            // al Car (marchas + nitro)
            applyToCar(car, name);
            // mejoras instalables al Car (potencia + nitro/turbo disponibles)
            applyUpgradesToCar(car, name);
            // al setting (marchas)
            applyToSetting(setting, name);
            // nitro al setting: el método es setNitroTime (no setNitroDuration).
            // RaceView copia CarSetting.getNitroTime() -> Car.setNitroDuration(),
            // así que el tiempo debe estar en el SETTING para que la carrera
            // lo herede; si es 0 el botón no aparece (hasNitro false).
            int n = getNitro(name);
            if (n >= 0) {
                try {
                    setting.getClass().getMethod("setNitroTime", int.class).invoke(setting, n);
                } catch (Exception e3) {
                    // el setting no tiene nitro
                }
            }
        } catch (Exception e) {
            // sin aplicar
        }
    }

    // Número de autos ORIGINALES en cars.bin (TotalFix = 112).
    // Los generados (horneados o no) tienen tipo posicional >= 112.
    // Este número NO cambia al hornear: es la frontera original/generado.
    public static final int ORIGINAL_COUNT = 110;

    // Número de autos base en cars.bin (TotalFix = 112). Si se hornean
    // autos al cars.bin, actualizar este número (ej. 114 tras hornear 2).
    // Se usa para calcular el tipo posicional de un creado sin hornear.
    // 3 dic: 114 tras hornear Monte Carlo (112) + Golf GTI 24 (113).
    // 3 dic: 118 tras hornear los 4 Koenigsegg (114-117). Con 114, el
    // primer creado (Golf Mk1) tomaba tipo 114 = Jesko Attack y en
    // carrera salía el Attack en vez del Golf.
    // 3 dic: 119 tras hornear Golf Mk1 + Vuhl_05_RR + MXT_Carbon y
    // borrar los viejos VUHL_05 (110) y Mastretta_MXT (111).
    // 4 dic: 128 tras hornear los 9 Pronello + Puma (119-127).
    // 4 dic: 129 tras hornear Regera (indice 128: LA PRUEBA del
    // limite del byte con signo; tipo 129 ya dio Index -127).
    public static final int BASE_COUNT = 125;

    // Tipo posicional de un generado (BASE_COUNT + índice en cars_extra.bin).
    // -1 si no es generado.
    public static synchronized int getCarType(String name) {
        if (name == null) return -1;
        try {
            java.io.File f = new java.io.File("/sdcard/addcars/cars_extra.bin");
            if (f.exists()) {
            byte[] d = new byte[(int) f.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int read = 0;
            while (read < d.length) {
                int n = fis.read(d, read, d.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            int count = leInt(d, 0);
            int o = 4;
            for (int i = 0; i < count; i++) {
                String[] r = readUtf(d, o);
                String nm = r[0];
                o = Integer.parseInt(r[1]);
                if (nm.equals(name) || normName(nm).equals(normName(name))) {
                    return BASE_COUNT + i;
                }
                String[] d2 = readUtf(d, o);
                o = Integer.parseInt(d2[1]);
                o += 40;
                int nGear = leInt(d, o);
                o += 4 + 4 * nGear;
                int m = leInt(d, o);
                o += 4 + 8 * m;
                o += 48;
                o += 63;
                String[] lg = readUtf(d, o);
                o = Integer.parseInt(lg[1]);
                String[] e1 = readUtf(d, o);
                o = Integer.parseInt(e1[1]);
                String[] e2 = readUtf(d, o);
                o = Integer.parseInt(e2[1]);
                o += 20;
                String[] w1 = readUtf(d, o);
                o = Integer.parseInt(w1[1]);
                String[] w2 = readUtf(d, o);
                o = Integer.parseInt(w2[1]);
                o += 8;
                o += 28;
                o += 1;
                o += 4;
            }
            }
        } catch (Exception e) {
            // sin tipo
        }
        // No esta en cars_extra.bin: puede ser un generado ya HORNEADO a
        // cars.bin (Monte Carlo, GTI 24, Koenigseggs, Golf Mk1, Vuhl,
        // MXT). Su tipo es su indice real en cars.bin. Lo busco por
        // nombre en el CarModelData que el juego ya tiene cargado
        // (getCarPreloaded(i) devuelve el auto precargado i). Si no se
        // encuentra, -1. Sin esto, el CORRER ponia -1 de seleccionado y
        // la carrera se quedaba en gris (IndexOutOfBoundsException -1).
        try {
            Class<?> appCls = Class.forName("cm.common.gdx.app.App");
            java.lang.reflect.Method getM = appCls.getMethod("get", Class.class);
            Class<?> cmdCls = Class.forName("com.creativemobile.DragRacing.api.CarModelData");
            Object cmd = getM.invoke(null, cmdCls);
            if (cmd != null) {
                java.lang.reflect.Method getPre = cmdCls.getMethod("getCarPreloaded", int.class);
                String norm = normName(name);
                for (int i = 0; i < BASE_COUNT; i++) {
                    Object car;
                    try {
                        car = getPre.invoke(cmd, Integer.valueOf(i));
                    } catch (Exception ex) {
                        break;
                    }
                    if (car == null) continue;
                    String nm = (String) car.getClass().getMethod("getCarName").invoke(car);
                    if (nm != null && (nm.equals(name) || normName(nm).equals(norm))) {
                        return i;
                    }
                }
            }
        } catch (Exception e) {
            // sin tipo
        }
        return -1;
    }

    // Deja el auto seleccionado para correr (CORRER): escribe
    // Options SELECTED_CAR_IDX y el índice en PlayerDataVariables.
    // Todo por reflexión; si algo falla, no rompe (best-effort).
    public static void setSelectedIdx(int idx) {
        try {
            Class<?> appCls = Class.forName("cm.common.gdx.app.App");
            java.lang.reflect.Method getM = appCls.getMethod("get", Class.class);
            // Options
            Class<?> optCls = Class.forName("com.creativemobile.engine.storage.Options");
            Object opt = getM.invoke(null, optCls);
            java.lang.reflect.Method setInt = optCls.getMethod("setIntOption", String.class, int.class);
            setInt.invoke(opt, "SELECTED_CAR_IDX", idx);
            // PlayerDataVariables (en memoria)
            Class<?> holderCls = Class.forName("com.creativemobile.DragRacing.api.PlayerDataHolder");
            Object holder = getM.invoke(null, holderCls);
            java.lang.reflect.Method getVar = holderCls.getMethod("getVar");
            Object vars = getVar.invoke(holder);
            Class<?> varsCls = vars.getClass();
            try {
                java.lang.reflect.Method setSel = varsCls.getMethod("setPlayerSelectedCarIdx", int.class);
                setSel.invoke(vars, idx);
            } catch (NoSuchMethodException e2) {
                // probar campo directo
                try {
                    java.lang.reflect.Field fld = varsCls.getDeclaredField("playerSelectedCarIdx");
                    fld.setAccessible(true);
                    fld.setInt(vars, idx);
                } catch (Exception e3) {
                    // no se pudo poner en memoria; queda solo Options
                }
            }
        } catch (Exception e) {
            // best-effort
        }
    }

    // --- ¿Es un auto generado? (nombre en cars_extra.bin) ---
    private static java.util.Set<String> generatedNames = null;
    // Huella del cars_extra.bin con el que se cargó generatedNames
    // (fecha + tamaño). Si cambia, el caché se recarga solo: al crear
    // o borrar un auto el archivo cambia y el botón CORRER/MI GARAGE
    // se actualiza sin reiniciar la app.
    private static long generatedNamesStamp = -1;
    private static long generatedNamesLen = -1;

    // Autos generados que ya se hornearon a cars.bin (nombres internos).
    // Se reconocen por nombre aunque su tipo baje de 112 o ya no esten
    // en cars_extra.bin. Actualizar aqui cada vez que se hornee uno.
    private static final java.util.Set<String> BAKED_GENERATED =
        new java.util.HashSet<String>();
    static {
        BAKED_GENERATED.add("Bolide");
        BAKED_GENERATED.add("Chiron");
        BAKED_GENERATED.add("Chiron_SS_300");
        BAKED_GENERATED.add("EB110");
        BAKED_GENERATED.add("EB110_GT");
        BAKED_GENERATED.add("EB118");
        BAKED_GENERATED.add("Galibier_16C");
        BAKED_GENERATED.add("La_Voiture_Noire");
        BAKED_GENERATED.add("Type_32_Tank");
        BAKED_GENERATED.add("Type_35B");
        BAKED_GENERATED.add("Type_57G_Tank");
        BAKED_GENERATED.add("Type_57SC_Atlantic");
        BAKED_GENERATED.add("Type_57SC_Atlantic_La_Voiture_Noire");
        BAKED_GENERATED.add("Veyron_GS_LOr_Blanc");
        BAKED_GENERATED.add("W16_Mistral");
    }

    /** Actualiza el texto del botón PROBAR/MEJORAS según el auto seleccionado:
     *  "MEJORAS" si es generado (horneado o no), "PROBAR" si es original.
     *  El botón es un ButtonFixed cuyo texto vive en su campo mText
     *  (un cm.graphics.Text); se cambia con Text.setText(CharSequence).
     *  Se llama desde CarLotView.setCurrentCar cada vez que cambia el auto.
     *  También actualiza el botón COMPRAR/CORRER (mBuyButton, texto fijo
     *  "CORRER" desde setShopButtons): "CORRER" si es generado,
     *  "MI GARAGE" si es original (parche botones 4 dic: en originales
     *  ese botón ya no corre desde el concesionario, lleva al garage).
     *  Todo por reflexión; si algo falla, el botón queda como estaba. */
    public static void updateTestButton(Object carLotView, Object car) {
        if (carLotView == null || car == null) return;
        boolean generated = isGeneratedCar(car);
        try {
            java.lang.reflect.Field testF = findField(carLotView.getClass(), "test");
            if (testF == null) return;
            testF.setAccessible(true);
            Object button = testF.get(carLotView);
            if (button == null) return;
            java.lang.reflect.Field textF = findField(button.getClass(), "mText");
            if (textF == null) return;
            textF.setAccessible(true);
            Object text = textF.get(button);
            if (text == null) return;
            String label = generated ? "MEJORAS" : "PROBAR";
            text.getClass().getMethod("setText", CharSequence.class).invoke(text, label);
        } catch (Exception e) {
            // el botón queda como estaba
        }
        try {
            java.lang.reflect.Field buyF = findField(carLotView.getClass(), "mBuyButton");
            if (buyF == null) return;
            buyF.setAccessible(true);
            Object buy = buyF.get(carLotView);
            if (buy == null) return;
            java.lang.reflect.Field textF = findField(buy.getClass(), "mText");
            if (textF == null) return;
            textF.setAccessible(true);
            Object text = textF.get(buy);
            if (text == null) return;
            String label = generated ? "CORRER" : "MI GARAGE";
            text.getClass().getMethod("setText", CharSequence.class).invoke(text, label);
        } catch (Exception e) {
            // el botón queda como estaba
        }
    }

    /** Busca un campo por nombre subiendo por la jerarquía de clases. */
    private static java.lang.reflect.Field findField(Class<?> c, String name) {
        while (c != null) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    /** ¿Es un auto generado, aunque ya esté horneado en cars.bin?
     *  Un Car es generado si su nombre está en cars_extra.bin (sin hornear)
     *  o si su tipo posicional es >= ORIGINAL_COUNT (horneado: los
     *  originales tienen tipo < 112). El juego distingue generados de
     *  originales por ese tipo posicional. Los generados NO pueden usar
     *  el tuner original (no funciona para ellos), por eso el tuner
     *  propio debe seguir abriéndose aunque ya estén horneados. */
    public static boolean isGeneratedCar(Object car) {
        if (car == null) return false;
        try {
            String name = (String) car.getClass().getMethod("getCarName").invoke(car);
            if (isGenerated(name)) return true;
        } catch (Exception e) {
            // sin nombre: seguir al tipo
        }
        try {
            int type = ((Integer) car.getClass().getMethod("getType").invoke(car)).intValue();
            return type >= ORIGINAL_COUNT;
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized boolean isGenerated(String name) {
        if (name == null) return false;
        // Autos generados ya HORNEADOS a cars.bin: no estan en
        // cars_extra.bin y su tipo posicional puede bajar de 112 si se
        // borran autos base del medio (3 dic: al borrar VUHL_05 y
        // Mastretta_MXT, Monte Carlo bajo a 110 y GTI 24 a 111, y el
        // tuner los tomo por originales). Por nombre siempre son
        // generados, sin importar su tipo ni cars_extra.bin.
        if (BAKED_GENERATED.contains(name)) return true;
        String normB = normName(name);
        for (String b : BAKED_GENERATED) {
            if (normName(b).equals(normB)) return true;
        }
        java.io.File xf = new java.io.File("/sdcard/addcars/cars_extra.bin");
        long stamp = xf.exists() ? xf.lastModified() : -1;
        long len = xf.exists() ? xf.length() : -1;
        if (generatedNames == null || stamp != generatedNamesStamp || len != generatedNamesLen) {
            generatedNames = new java.util.HashSet<String>();
            generatedNamesStamp = stamp;
            generatedNamesLen = len;
            try {
                java.io.File f = xf;
                if (!f.exists()) return false;
                byte[] d = new byte[(int) f.length()];
                java.io.FileInputStream fis = new java.io.FileInputStream(f);
                int read = 0;
                while (read < d.length) {
                    int n = fis.read(d, read, d.length - read);
                    if (n < 0) break;
                    read += n;
                }
                fis.close();
                int count = leInt(d, 0);
                int o = 4;
                for (int i = 0; i < count; i++) {
                    String[] r = readUtf(d, o);
                    String nm = r[0];
                    o = Integer.parseInt(r[1]);
                    generatedNames.add(nm);
                    // saltar el resto del registro
                    String[] d2 = readUtf(d, o);
                    o = Integer.parseInt(d2[1]);
                    o += 40;
                    int nGear = leInt(d, o);
                    o += 4 + 4 * nGear;
                    int m = leInt(d, o);
                    o += 4 + 8 * m;
                    o += 48;
                    o += 63;
                    String[] lg = readUtf(d, o);
                    o = Integer.parseInt(lg[1]);
                    String[] e1 = readUtf(d, o);
                    o = Integer.parseInt(e1[1]);
                    String[] e2 = readUtf(d, o);
                    o = Integer.parseInt(e2[1]);
                    o += 20;
                    String[] w1 = readUtf(d, o);
                    o = Integer.parseInt(w1[1]);
                    String[] w2 = readUtf(d, o);
                    o = Integer.parseInt(w2[1]);
                    o += 8;
                    o += 28;
                    o += 1;
                    o += 4;
                }
            } catch (Exception e) {
                // sin lista: ningún nombre se considera generado
            }
        }
        if (generatedNames.contains(name)) return true;
        // getCarName() puede devolver el nombre visible ("Monte Carlo SS MX")
        // y el registro guarda el interno ("MonteCarlo_SS_MX"): comparar
        // normalizando (solo letras/números, minúsculas) en ambos lados.
        String norm = normName(name);
        for (String g : generatedNames) {
            if (normName(g).equals(norm)) return true;
        }
        return false;
    }

    // Normaliza un nombre: solo [a-z0-9], minúsculas.
    private static String normName(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') b.append((char) (c + 32));
            else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) b.append(c);
        }
        return b.toString();
    }

    private static int leInt(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8)
            | ((d[o + 2] & 0xFF) << 16) | ((d[o + 3] & 0xFF) << 24);
    }

    // Lee un UTF (2 bytes BE = nº de BYTES + UTF-16-LE). Devuelve {texto, nuevoOffset}.
    private static String[] readUtf(byte[] d, int o) throws Exception {
        int n = ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
        o += 2;
        String s = new String(d, o, n, "UTF-16LE");
        return new String[]{s, String.valueOf(o + n)};
    }

    private static void load() {
        if (cache != null) return;
        cache = new HashMap<String, float[]>();
        try {
            File f = new File(FILE);
            if (!f.exists()) return;
            BufferedReader br = new BufferedReader(new FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.length() == 0) continue;
                // 5 dic: las líneas #mejoras: y #nitro: NO son marchas;
                // antes se parseaban como marchas y contaminaban el
                // caché con claves "Nombre#mejoras"/"Nombre#nitro",
                // que save() reescribía como líneas "6.0,6.0,...".
                if (line.contains("#mejoras:") || line.contains("#nitro:")) continue;
                int c = line.indexOf(':');
                if (c <= 0) continue;
                String name = line.substring(0, c).trim();
                String[] parts = line.substring(c + 1).split(",");
                float[] gears = new float[parts.length];
                boolean ok = true;
                for (int i = 0; i < parts.length; i++) {
                    try {
                        gears[i] = Float.parseFloat(parts[i].trim());
                    } catch (NumberFormatException e) {
                        ok = false;
                        break;
                    }
                }
                if (ok && gears.length > 0) cache.put(name, gears);
            }
            br.close();
        } catch (IOException e) {
            // sin archivo o ilegible: arrancar vacío
        }
    }

    private static void save() {
        try {
            File f = new File(FILE);
            File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            File tmp = new File(FILE + ".tmp");
            BufferedWriter bw = new BufferedWriter(new FileWriter(tmp));
            for (Map.Entry<String, float[]> e : cache.entrySet()) {
                StringBuilder sb = new StringBuilder();
                sb.append(e.getKey()).append(':');
                float[] g = e.getValue();
                for (int i = 0; i < g.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append(Float.toString(g[i]));
                }
                bw.write(sb.toString());
                bw.newLine();
            }
            if (nitroCache != null) {
                for (Map.Entry<String, Integer> e : nitroCache.entrySet()) {
                    bw.write(e.getKey() + "#nitro:" + e.getValue().intValue());
                    bw.newLine();
                }
            }
            if (upgCache != null) {
                for (Map.Entry<String, int[]> e : upgCache.entrySet()) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(e.getKey()).append("#mejoras:");
                    int[] u = e.getValue();
                    for (int i = 0; i < u.length; i++) {
                        if (i > 0) sb.append(',');
                        sb.append(u[i]);
                    }
                    bw.write(sb.toString());
                    bw.newLine();
                }
            }
            bw.close();
            tmp.renameTo(f);
        } catch (IOException e) {
            // no se pudo guardar; se reintentará en el próximo set
        }
    }
}
