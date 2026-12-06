package com.gostupid.launcher.sayit;

/** The same native methods the app's Llama object declares, for checking the bridge on a desktop. */
public class Llama {
    public native long load(String path, int threads, int context);
    public native int prime(long handle, String prefix, String cache);
    public native String ask(long handle, String suffix, String grammar, int maxTokens);
    public native void cancel();
    public native void free(long handle);
}
