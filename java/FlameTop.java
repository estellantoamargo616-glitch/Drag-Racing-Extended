package com.mod;
import java.io.*;
import java.util.*;
public class FlameTop {
 static File f(){return new File("/sdcard/addcars/assets/nitro_top.txt");}
 static BufferedReader abrir()throws Exception{if(f().exists())return new BufferedReader(new FileReader(f()));Class<?> at=Class.forName("android.app.ActivityThread");Object app=at.getMethod("currentApplication").invoke(null);Object assets=app.getClass().getMethod("getAssets").invoke(app);java.io.InputStream is=(java.io.InputStream)assets.getClass().getMethod("open",String.class).invoke(assets,"nitro_top.txt");return new BufferedReader(new InputStreamReader(is));}
 public static boolean get(String n){
  // externo
  try{BufferedReader r=new BufferedReader(new FileReader(f()));String l;while((l=r.readLine())!=null){if(l.trim().equals(n)){r.close();return true;}}r.close();}catch(Throwable t){}
  // interno horneado
  try{Class<?> at=Class.forName("android.app.ActivityThread");Object app=at.getMethod("currentApplication").invoke(null);Object assets=app.getClass().getMethod("getAssets").invoke(app);java.io.InputStream is=(java.io.InputStream)assets.getClass().getMethod("open",String.class).invoke(assets,"nitro_top.txt");BufferedReader r=new BufferedReader(new InputStreamReader(is));String l;while((l=r.readLine())!=null){if(l.trim().equals(n)){r.close();return true;}}r.close();}catch(Throwable t){}
  return false;
}
 public static void set(String n,boolean top){try{Set<String> s=new HashSet<String>();try{BufferedReader r=new BufferedReader(new FileReader(f()));String l;while((l=r.readLine())!=null)if(l.trim().length()>0)s.add(l.trim());r.close();}catch(Throwable t){}if(top)s.add(n);else s.remove(n);f().getParentFile().mkdirs();PrintWriter w=new PrintWriter(new FileWriter(f()));for(String x:s)w.println(x);w.close();}catch(Throwable t){}}
 static String getName(Object c)throws Exception{java.lang.reflect.Field f=c.getClass().getDeclaredField("carName");f.setAccessible(true);return (String)f.get(c);}
 public static int layer(Object car,int def){try{String n=(String)getName(car);if(DealerGears.isGenerated(n)&&get(n))return def-4;}catch(Throwable t){}return def;}
 public static void applyPending(String n){set(n,!WheelPicker.flameTop);}
}
