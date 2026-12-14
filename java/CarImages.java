package com.mod;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;

public class CarImages {

    // Altura delantera (fraccion) que deja el WheelPicker cuando las
    // ruedas estan a alturas distintas. -1 = no hay, usar wheelY.
    public static double frontWheelY = -1;
    public static final int MAX_SIDE = 1600;

    public static String create(String photo, String name, String outDir,
                                double rear, double front, double wheelY) {
        return create(photo, name, outDir, rear, front, wheelY, 0);
    }

    public static String create(String photo, String name, String outDir,
                                double rear, double front, double wheelY, double rimR) {
        return create(photo, name, outDir, rear, front, wheelY, rimR, null);
    }

    // Rin fijado: lockedRim es la ruta de un PNG con el rin ya
    // cortado (DW x DW). Si viene, se usa TAL CUAL como _Disk.png
    // (y su espejo como _Disk_b.png) en vez de recortarlo de la
    // foto en la posicion actual de la rueda. Asi la rueda se
    // puede empujar hasta el borde del lienzo sin que el rin
    // salga roto. null = comportamiento normal (recortar el rin
    // de la foto en la rueda trasera).
    // Rin independiente: rimF es el radio del rin DELANTERO
    // (fraccion del ancho de la foto). Si viene, el rin
    // delantero (_Disk_b.png) se corta DE LA FOTO en la rueda
    // delantera (front) con su propio tamano, en vez de ser el
    // espejo del trasero. Asi autos con ruedas de distinto
    // tamano quedan bien. rimF = rimR = mismo tamano que antes.
    public static String create(String photo, String name, String outDir,
                                double rear, double front, double wheelY, double rimR,
                                String lockedRim) {
        return create(photo, name, outDir, rear, front, wheelY, rimR, rimR, lockedRim);
    }

    public static String create(String photo, String name, String outDir,
                                double rear, double front, double wheelY, double rimR, double rimF,
                                String lockedRim) {
        try {
            if (rimR < 0 || rimR > 0.5 || rimF < 0 || rimF > 0.5) return "Radio de rin no valido";
            if (name == null || name.length() == 0 || name.indexOf('/') >= 0 || name.indexOf("..") >= 0) return "Nombre no valido";
            if (rear < 0 || rear >= front || front > 1 || wheelY < 0 || wheelY > 1) return "Valores de ruedas no validos";
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(photo, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return "No se pudo leer la foto";
            int sample = 1;
            while (o.outWidth / sample > MAX_SIDE || o.outHeight / sample > MAX_SIDE) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(photo, o2);
            if (b == null) return "No se pudo decodificar la foto";
            int w = b.getWidth(), h = b.getHeight();
            int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            b.recycle();
            ImageProc.removeBg(px, w, h, 30);
            int[] car = ImageProc.composeCar(px, w, h, rear, front, wheelY);
            // El composeCar parcheado (tamaños) devuelve el lienzo de
            // trabajo 400x162, NO W x H. Si se guarda como W x H, las
            // filas se desalinean y la imagen sale rayada. Se guarda
            // con el tamaño real del arreglo.
            int cw = ImageProc.W, ch = ImageProc.H;
            if (car.length == 400 * 162) { cw = 400; ch = 162; }
            else if (car.length == 470 * 239) { cw = 470; ch = 239; }
            else if (car.length != ImageProc.W * ImageProc.H) {
                android.util.Log.e("CarImages", "create: car.len=" + car.length + " no coincide con canvas=" + ImageProc.W + "x" + ImageProc.H + " ni 400x162 ni 470x239");
                double asp = ImageProc.W > 0 && ImageProc.H > 0 ? (double) ImageProc.W / (double) ImageProc.H : 2.0;
                int dw = (int) Math.round(Math.sqrt((double) car.length * asp));
                int dh = (int) Math.round(dw / asp);
                if (dw > 0 && dh > 0 && dw * dh == car.length) { cw = dw; ch = dh; }
            }
            android.util.Log.e("CarImages", "create: W=" + ImageProc.W + " H=" + ImageProc.H + " car.len=" + car.length + " W*H=" + (ImageProc.W * ImageProc.H) + " rear=" + rear + " front=" + front);
            double s = ImageProc.carScale(w, rear, front);
            int[] dk, dkb;
            if (lockedRim != null) {
                dk = loadRim(lockedRim);
                if (dk == null) return "No se pudo leer el rin fijado";
                dkb = ImageProc.spin(dk);
            } else {
                // Corte independiente: el rin trasero se corta en
                // la rueda trasera con su radio, y el delantero
                // se corta EN LA RUEDA DELANTERA con su propio
                // radio (y se le aplica el mismo spin de antes).
                // Altura independiente: si frontWheelY esta puesto
                // (el WheelPicker marco la rueda delantera a otra
                // altura), el disco delantero se corta a esa altura;
                // si no, a wheelY como siempre.
                double cropR = rimR > 0 ? rimR * w * 18 / 16.9 : 18 / s;
                double cropF = rimF > 0 ? rimF * w * 18 / 16.9 : 18 / s;
                double wheelYF = frontWheelY >= 0 ? frontWheelY : wheelY;
                dk = ImageProc.disk(px, w, h, rear * w, wheelY * h, cropR);
                dkb = ImageProc.spin(ImageProc.disk(px, w, h, front * w, wheelYF * h, cropF));
            }
            File dir = new File(outDir);
            if (!dir.isDirectory() && !dir.mkdirs()) return "No se pudo crear la carpeta " + outDir;
            // El rin se guarda con el lado REAL del arreglo (sqrt),
            // no con ImageProc.DW, porque DW es constante en compilación
            // y el ImageProc parcheado puede usar otro valor.
            int dside = (int) Math.round(Math.sqrt((double) dk.length));
            int dsideB = (int) Math.round(Math.sqrt((double) dkb.length));
            android.util.Log.e("CarImages", "create: DW=" + ImageProc.DW + " dk.len=" + dk.length + " dside=" + dside + " dkb.len=" + dkb.length + " dsideB=" + dsideB);
            // BAJAR PNG 5PX (7 dic, idea de Melissa): la llanta del
            // juego asoma por abajo del rin/carroceria al crear el
            // auto. Se baja el cuerpo 5 px dentro del lienzo para
            // que lo tape. Si el contenido llega al borde inferior,
            // el lienzo crece 5 px de alto: el bbox NO cambia de
            // tamano (solo se desplaza), asi que el auto NO se ve
            // mas grande. La base en blanco usa el mismo lienzo.
            // Los discos NO se bajan aqui (su posicion en pantalla
            // la pone el fx; CarCreator los baja 5 px con el cuerpo).
            {
                int dy5 = 5;
                int bottom5 = -1;
                for (int i = car.length - 1; i >= 0; i--) {
                    if ((car[i] >>> 24) != 0) { bottom5 = i / cw; break; }
                }
                int ch5 = ch;
                if (bottom5 >= 0 && bottom5 + dy5 >= ch) ch5 = bottom5 + dy5 + 1;
                int[] car5 = new int[cw * ch5];
                for (int y = 0; y <= bottom5; y++) {
                    System.arraycopy(car, y * cw, car5, (y + dy5) * cw, cw);
                }
                android.util.Log.e("CarImages", "bajar5px: ch " + ch + " -> " + ch5 + ", bottom=" + bottom5);
                car = car5;
                ch = ch5;
            }
            save(new int[cw * ch], cw, ch, new File(dir, name + ".png"));
            save(car, cw, ch, new File(dir, name + "_Detail.png"));
            save(dk, dside, dside, new File(dir, name + "_Disk.png"));
            save(dkb, dsideB, dsideB, new File(dir, name + "_Disk_b.png"));
            return null;
        } catch (Throwable t) {
            android.util.Log.e("CarImages", "create fallo", t);
            return "Error: " + t;
        }
    }

    // Lee un PNG de rin y lo deja en DW x DW (escalado si hace
    // falta). Devuelve sus pixeles o null si no se pudo leer.
    private static int[] loadRim(String path) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1;
            while (o.outWidth / sample > ImageProc.DW || o.outHeight / sample > ImageProc.DW) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(path, o2);
            if (b == null) return null;
            int w = b.getWidth(), h = b.getHeight();
            int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            b.recycle();
            if (w == ImageProc.DW && h == ImageProc.DW) return px;
            int[] out = new int[ImageProc.DW * ImageProc.DW];
            for (int y = 0; y < ImageProc.DW; y++) {
                int sy = y * h / ImageProc.DW;
                for (int x = 0; x < ImageProc.DW; x++) {
                    int sx = x * w / ImageProc.DW;
                    out[y * ImageProc.DW + x] = px[sy * w + sx];
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void save(int[] px, int w, int h, File f) throws Exception {
        Bitmap b = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        FileOutputStream out = new FileOutputStream(f);
        try {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } finally {
            out.close();
            b.recycle();
        }
    }
}
