package net.shieldretro;
final class Engine { static {System.loadLibrary("shieldretro");} static native String open(String core,String game,String bios,String saves); static native int[] step(int[] masks,boolean[] keys); static native short[] audio(); static native double fps(); static native int rate(); static native void close(); }
