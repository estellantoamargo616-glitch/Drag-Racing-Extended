package com.mod;

/**
 * BAJAR PNG 5PX (7 dic, idea de Melissa): al crear un auto, el
 * cuerpo (_Detail.png) baja 5 px para tapar la llanta del juego
 * que asoma por abajo (rueda delantera del Supra V12 Top Secret).
 * El rin (d1/d2/d3) y el nitro bajan 5 px CON el cuerpo; la
 * llanta (X1/Y1/X2/Y2) y el wheelD NO se tocan.
 *
 * Se aplica en CarCreator.create, justo despues de
 * CarBuilder.build (patron applyTraction/applyCurve): el registro
 * se parchea antes de guardarlo. Devuelve el mismo registro.
 *
 * d3: solo se baja si hay tercera rueda (d3 != (0,0)); si es
 * (0,0) es el centinela de "no hay tercera rueda" y se deja tal
 * cual (bajarlo a (0,5) podria hacer que el juego dibuje un rin
 * suelto en la esquina).
 */
public class BajarPng {

    /** Cuanto baja el cuerpo (px). */
    public static final int DY = 5;

    public static byte[] apply(byte[] rec) {
        if (rec == null) return null;
        try {
            CarBuilder.Rec rr = CarBuilder.rec(rec, 0);
            if (rr == null) return rec;
            // Rin trasero / delantero: d1y = fO+40, d2y = fO+48.
            shiftFloat(rec, rr.fO + 40, DY);
            shiftFloat(rec, rr.fO + 48, DY);
            // Tercera rueda: d3y = fO+56. Solo si hay tercera
            // rueda (d3 != (0,0)); (0,0) es "no hay tercera".
            float d3x = Float.intBitsToFloat(CarBuilder.le(rec, rr.fO + 52));
            float d3y = Float.intBitsToFloat(CarBuilder.le(rec, rr.fO + 56));
            if (d3x != 0.0f || d3y != 0.0f) {
                shiftFloat(rec, rr.fO + 56, DY);
            }
            // Nitro: nitroY = nitroO + 4 (int, little-endian).
            // nitroO ya viene en Rec (tras el logo y los 2 UTF
            // vacios). La flama baja con el cuerpo para quedar
            // sobre la punta del escape.
            int nitroY = CarBuilder.le(rec, rr.nitroO + 4);
            CarBuilder.put(rec, rr.nitroO + 4, nitroY + DY);
            return rec;
        } catch (Throwable t) {
            return rec;
        }
    }

    private static void shiftFloat(byte[] rec, int off, float dy) {
        int bits = CarBuilder.le(rec, off);
        float v = Float.intBitsToFloat(bits);
        CarBuilder.put(rec, off, Float.floatToIntBits(v + dy));
    }
}
