package metalfx;

// Keep one JNI class name across all Minecraft rendering backends.
public abstract class NativeMetalFx {
    protected static native boolean setVulkanEnvironment(String icd);
    protected static native long create(String driver, boolean forwardDepth);
    protected static native int composite(long effects, long world, long display);
    protected static native int generate(long effects, long depth, long display,
            float[] transforms, boolean reset, float delta, float fov, boolean eligible);
    protected static native boolean copyGenerated(long effects, long display);
    protected static native void destroy(long handle);
    protected static native boolean asyncReady(long handle);
    protected static native void traceVulkanFrame(long handle, boolean frame);
    protected static native void vulkanFrameSubmitted(long handle);
    protected static native boolean submitEarlyMotion(long handle, long image, float[] matrices);
    protected static native boolean asyncOutputReady(long handle);
    protected static native boolean rescale(long handle, long source, long output);
    protected static native int interpolate(long handle, long scene, long depth, long composited, long output,
                                          long seedColor, long seedDepth, float[] matrices, boolean reset, float delta, float fov,
                                          boolean marker, boolean eligible, boolean profile, boolean halfAuxiliary, boolean metal4,
                                          boolean reuseDepth, boolean asyncProfile, boolean asyncEncoding, int offsetUs, int vulkanLead,
                                          boolean earlyMotion, int inputMode, boolean cameraStationary,
                                          boolean asynchronous);
    protected static native void schedulePresent(long handle, int kind, double seconds);
    protected static native long displayedFrames(long handle, int kind);
    protected static native int displayRefreshRate(long window);
    protected static native boolean fallbackScale(long handle, long source, long output);
}
