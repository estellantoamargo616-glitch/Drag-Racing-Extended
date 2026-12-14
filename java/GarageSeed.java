package com.mod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * GarageSeed - siembra los 110 autos ORIGINALES en el garage por
 * defecto (6 dic 2026).
 *
 * Los 4x4 y los autos que originalmente eran de CM (como el Aston
 * One-77) y los Jaguar nunca estuvieron comprados por defecto; el
 * mod original de mucho dinero los desbloqueaba, pero ESA FUNCION
 * SE ELIMINO y NO se toca (ni la compra ni el desbloqueo). En su
 * lugar, cada vez que se abre el menu principal, si falta un
 * original en la lista de poseidos, se anade: asi quedan en el
 * garage "por defecto" aunque se desinstale y se reinstale la app
 * (al reinstalar, el menu vuelve a sembrar los que falten).
 *
 * Mecanismo (verificado en PlayerLayer.smali): los poseidos viven
 * en UNA lista, PlayerDataVariables.getPlayerCars() ->
 * ArrayList<PlayerCarSetting>. El garage enumera LA LISTA
 * (getCarCount() = getPlayerCars().size()), asi que hay que anadir
 * un PlayerCarSetting por cada original que falte; enganchar solo
 * hasPlayerCar no bastaria. El unico sitio que anade es
 * buyNewCar(Car;IIII): CarModelData.getCar(null, type) -> new
 * PlayerCarSetting(car, findFreeIdx(0)) -> playerCars.add(idx,
 * setting). Aqui se replica SOLO esa parte (sin cobrar, sin
 * Flurry, sin logros, SIN llamar a buyNewCar).
 *
 * Gancho: ModeSelectionView.initPins() (menu principal, primera
 * pantalla tras arrancar; el dato del jugador ya esta cargado ahi,
 * lo prueba initCashBar en la misma clase, que lee el dinero).
 *
 * Idempotente: solo anade los que faltan (ningun setting con ese
 * tipo); los que ya estan no se tocan (ni sus mejoras/tuneos).
 * Solo type < 110 (BASE_COUNT); creados/horneados (>= 110) NO se
 * tocan. Todo con try/catch: si algo falla, el arranque sigue
 * igual (lo reintenta en el siguiente arranque).
 *
 * Java 8, sin lambdas, sin clases internas. Solo reflexion
 * (patron DealerGears): javac compila solo contra android.jar,
 * sin las clases del juego.
 */
public class GarageSeed {
    /** Autos originales en cars.bin (TotalFix limpio = 110).
     *  Los generados (horneados o no) tienen tipo >= 110. */
    public static final int BASE_COUNT = 110;

    /** Siembra los originales que falten en el garage. Nunca
     *  tira excepcion: un fallo aqui no debe romper el arranque. */
    public static void seedOriginals() {
        try {
            seedInner();
        } catch (Throwable t) {
            // No romper el arranque por ningun motivo; el menu
            // vuelve a intentarlo en el siguiente arranque.
        }
    }

    private static void seedInner() throws Exception {
        // App.get(PlayerDataHolder.class).getVar().getPlayerCars()
        Class<?> appCls = Class.forName("cm.common.gdx.app.App");
        Method appGet = appCls.getMethod("get", Class.class);
        Class<?> holderCls = Class.forName(
                "com.creativemobile.DragRacing.api.PlayerDataHolder");
        Object holder = appGet.invoke(null, holderCls);
        if (holder == null) return;
        Object vars = getMethod(holderCls, "getVar").invoke(holder);
        if (vars == null) return;
        Object carsObj = getMethod(vars.getClass(), "getPlayerCars")
                .invoke(vars);
        if (!(carsObj instanceof ArrayList)) return;
        ArrayList owned = (ArrayList) carsObj;

        // CarModelData.getCar(EngineInterface, int) (como
        // buyNewCar: con EngineInterface null, que es lo que el
        // propio juego pasa al comprar).
        Class<?> cmdCls = Class.forName(
                "com.creativemobile.DragRacing.api.CarModelData");
        Object cmd = appGet.invoke(null, cmdCls);
        if (cmd == null) return;
        Class<?> engineIfCls = Class.forName("cm.graphics.EngineInterface");
        Method getCar = getMethod(cmdCls, "getCar",
                new Class[]{engineIfCls, int.class});

        // new PlayerCarSetting(Car, idx) (como buyNewCar).
        Class<?> carCls = Class.forName(
                "com.creativemobile.engine.game.Car");
        Class<?> settingCls = Class.forName(
                "com.creativemobile.engine.game.PlayerCarSetting");
        Constructor<?> settingCtor = getCtor(settingCls,
                new Class[]{carCls, int.class});
        Method getCarType = getMethod(settingCls, "getCarType");
        Method getIdx = getMethod(settingCls, "getIdx");

        // Todo el escaneo + siembra bajo el mismo candado de la
        // lista (R4): initPins es un momento tranquilo, pero otro
        // hilo podria estar recorriendola. En la practica la
        // mayoria ya esta (solo faltan los 4x4, los de CM y los
        // Jaguar), asi que getCar se llama pocas veces.
        synchronized (owned) {
            Set<Integer> haveTypes = new HashSet<Integer>();
            Set<Integer> usedIdx = new HashSet<Integer>();
            int n = owned.size();
            for (int i = 0; i < n; i++) {
                Object s = owned.get(i);
                if (s == null) continue;
                try {
                    haveTypes.add((Integer) getCarType.invoke(s));
                } catch (Throwable t) {
                    // setting sin tipo: no se cuenta
                }
                try {
                    usedIdx.add((Integer) getIdx.invoke(s));
                } catch (Throwable t) {
                    // setting sin idx: no se cuenta
                }
            }
            for (int type = 0; type < BASE_COUNT; type++) {
                if (haveTypes.contains(Integer.valueOf(type))) continue;
                Object car;
                try {
                    car = getCar.invoke(cmd, null, Integer.valueOf(type));
                } catch (Throwable t) {
                    continue;
                }
                if (car == null) continue;
                // Menor slot libre (misma logica que
                // PlayerLayer.findFreeIdx, que es privado).
                int idx = 0;
                while (usedIdx.contains(Integer.valueOf(idx))) idx++;
                Object setting;
                try {
                    setting = settingCtor.newInstance(
                            car, Integer.valueOf(idx));
                } catch (Throwable t) {
                    continue;
                }
                if (setting == null) continue;
                // idx <= size() siempre: si todos los slots
                // 0..size-1 estan usados, idx == size y
                // add(size, x) es anexar; si hay hueco, idx es
                // ese hueco (< size). Nunca tira.
                owned.add(idx, setting);
                usedIdx.add(Integer.valueOf(idx));
                haveTypes.add(Integer.valueOf(type));
            }
        }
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

    private static Constructor<?> getCtor(Class<?> c,
            Class<?>... params) throws Exception {
        try {
            return c.getConstructor(params);
        } catch (NoSuchMethodException e) {
            Constructor<?> k = c.getDeclaredConstructor(params);
            k.setAccessible(true);
            return k;
        }
    }
}
