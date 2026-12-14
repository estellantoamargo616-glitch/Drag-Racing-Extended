package com.mod;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Selector de traccion en el formulario del generador (TotalFix).
 *
 * El auto nuevo hereda la traccion de su plantilla (ints[7]: 0=AWD,
 * 1=FWD, 2=RWD). El Monte Carlo es RWD pero quedo FWD por usar el
 * Scirocco de plantilla. Este selector deja elegirla sin depender
 * de la plantilla.
 *
 * - driveType = -1 : Automatica (heredar la de la plantilla).
 * - driveType = 0  : Total (AWD).
 * - driveType = 1  : Delantera (FWD).
 * - driveType = 2  : Trasera (RWD).
 *
 * El Spinner se cuelga en el formulario con una linea en
 * CarForm.buildSizeSelector, despues del boton del TemplatePicker:
 *   TractionPicker.addSpinner(p0, p1)
 *
 * El fix se aplica en CarCreator.create, justo despues de
 * CarBuilder.build, con una linea:
 *   invoke-static {v1}, Lcom/mod/TractionPicker;->applyTraction([B)[B
 *   move-result-object v1
 * (ints[7] esta en descEnd+28 del registro; se fija ahi para no
 * tocar la firma de CarBuilder.build).
 *
 * Java 8, sin lambdas: solo clases internas anonimas.
 */
public class TractionPicker {

    // Traccion elegida en el formulario. -1 = Automatica (heredar).
    public static int driveType = -1;

    // Posicion del Spinner -> ints[7]: Automatica=-1, FWD=1, RWD=2, AWD=0.
    private static final int[] DRIVE_VALS = {-1, 1, 2, 0};

    /** Agrega la etiqueta "Traccion" y el Spinner al formulario. */
    public static void addSpinner(LinearLayout root, Activity act) {
        TextView lbl = CarForm.label(act, "Tracción");
        root.addView(lbl);
        final Spinner sp = new Spinner(act);
        List<String> items = new ArrayList<String>();
        items.add("Automática");
        items.add("Delantera (FWD)");
        items.add("Trasera (RWD)");
        items.add("Total (AWD)");
        ArrayAdapter<String> ad = CarForm.whiteSpinnerAdapter(act, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        sp.setSelection(0);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view,
                                       int position, long id) {
                if (position >= 0 && position < DRIVE_VALS.length) {
                    driveType = DRIVE_VALS[position];
                }
            }
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        root.addView(sp, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * Aplica la traccion elegida al registro recien construido por
     * CarBuilder.build. Si driveType < 0 (Automatica) no toca nada y
     * el auto hereda la traccion de su plantilla. Devuelve el mismo
     * registro (o null si venia null).
     */
    public static byte[] applyTraction(byte[] rec) {
        if (rec == null) return null;
        if (driveType < 0 || driveType > 2) return rec;
        try {
            CarBuilder.Rec rr = CarBuilder.rec(rec, 0);
            if (rr != null) {
                CarBuilder.put(rec, rr.descEnd + 28, driveType);
            }
        } catch (Throwable t) {
            // Sin traccion: el auto queda con la de su plantilla.
        }
        return rec;
    }
}
