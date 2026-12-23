package com.mod;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CarOffset: desplazamiento del auto en pantalla, por NOMBRE INTERNO.
 * Archivo: /sdcard/addcars/assets/car_offsets.txt
 * Formato por linea: Nombre=dx,dy   (dy positivo = hacia abajo, supuesto)
 * Java pura, sin clases del juego (como DealerGears). Nunca lanza.
 */
public class CarOffset {
    private static final String FILE = "/sdcard/addcars/assets/car_offsets.txt";
    public static final int MAX = 40;
    private static Map<String, int[]> cache = null;
    private static long stamp = -1;


    private static java.io.InputStream openAsset(String nombre) throws Exception {
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object app = at.getMethod("currentApplication").invoke(null);
        Object assets = app.getClass().getMethod("getAssets").invoke(app);
        return (java.io.InputStream) assets.getClass()
            .getMethod("open", String.class).invoke(assets, nombre);
    }

    private static synchronized void load() {
        File f = new File(FILE);
        long s = f.exists() ? f.lastModified() : 0;
        if (cache != null && s == stamp) return;
        Map<String, int[]> m = new LinkedHashMap<String, int[]>();
        if (true) {
            try {
                // interno horneado primero
                try {
                    BufferedReader ri = new BufferedReader(new java.io.InputStreamReader(openAsset("car_offsets.txt")));
                    String li;
                    while ((li = ri.readLine()) != null) {
                        li = li.trim();
                        if (li.length() == 0 || li.startsWith("#")) continue;
                        int eqi = li.indexOf('=');
                        if (eqi <= 0) continue;
                        String[] pi = li.substring(eqi + 1).split(",");
                        if (pi.length < 2) continue;
                        try { m.put(li.substring(0, eqi).trim(), new int[]{Integer.parseInt(pi[0].trim()), Integer.parseInt(pi[1].trim())}); } catch (NumberFormatException e) {}
                    }
                    ri.close();
                } catch (Throwable t) {}
                BufferedReader r = f.exists()
                    ? new BufferedReader(new FileReader(f))
                    : new BufferedReader(new java.io.StringReader(""));
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.length() == 0 || line.startsWith("#")) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String[] p = line.substring(eq + 1).split(",");
                    if (p.length < 2) continue;
                    try {
                        m.put(line.substring(0, eq).trim(), new int[] {
                            Integer.parseInt(p[0].trim()),
                            Integer.parseInt(p[1].trim()) });
                    } catch (NumberFormatException e) { }
                }
                r.close();
            } catch (Throwable t) { }
        }
        cache = m;
        stamp = s;
    }

    private static synchronized void save() {
        try {
            File f = new File(FILE);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            File tmp = new File(FILE + ".tmp");
            BufferedWriter w = new BufferedWriter(new FileWriter(tmp));
            for (Map.Entry<String, int[]> e : cache.entrySet()) {
                w.write(e.getKey() + "=" + e.getValue()[0] + "," + e.getValue()[1]);
                w.newLine();
            }
            w.close();
            if (f.exists()) f.delete();
            tmp.renameTo(f);
            stamp = f.lastModified();
        } catch (Throwable t) { }
    }

    public static synchronized int[] get(String name) {
        if (name == null) return null;
        load();
        int[] o = cache.get(name);
        return o == null ? null : o.clone();
    }

    public static synchronized void set(String name, int dx, int dy) {
        if (name == null) return;
        load();
        if (dx == 0 && dy == 0) cache.remove(name);
        else cache.put(name, new int[] { dx, dy });
        save();
    }

    private static int clamp(int v) {
        return v > MAX ? MAX : (v < -MAX ? -MAX : v);
    }

    private static Field field(Class<?> c, String n) throws NoSuchFieldException {
        while (c != null) {
            try {
                Field f = c.getDeclaredField(n);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(n);
    }

    public static float dyFor(Object car) {
        try {
            String name = (String) field(car.getClass(), "carName").get(car);
            if (!DealerGears.isGenerated(name)) return 0f;
            int[] o = get(name);
            return o == null ? 0f : clamp(o[1]);
        } catch (Throwable t) { return 0f; }
    }

    public static float dyForName(String name) {
        try {
            if (!DealerGears.isGenerated(name)) return 0f;
            int[] o = get(name);
            return o == null ? 0f : clamp(o[1]) * 0.42f;
        } catch (Throwable t) { return 0f; }
    }

    public static float dyForCard(Object car) { return dyFor(car) * 0.42f; }

    /** Enganche en Car.createCar, tras el ajuste de frameY. */
    public static void apply(Object car) {
        try {
            if (car == null) return;
            Class<?> c = car.getClass();
            String name = (String) field(c, "carName").get(car);
            if (!DealerGears.isGenerated(name)) return;
            int[] o = get(name);
            if (o == null) return;
            float sc = field(c, "scaleIndex").getFloat(car);
            Field fy = field(c, "frameY");
            fy.setInt(car, fy.getInt(car) + Math.round(clamp(o[1]) * sc));
        } catch (Throwable t) { }
    }
}
