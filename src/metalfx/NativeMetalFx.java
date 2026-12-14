package metalfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.device.SurfaceException;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.Platform;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.Logger;

public final class NativeMetalFx extends metalfx.NativeMetalFx {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean PROFILE_GPU_OVERLAP = "1".equals(System.getenv("METALFX_GPU_OVERLAP"));
    private static final boolean ENABLE_GPU_LEAD = Boolean.getBoolean("metalfx.liveGpuLead");
    private static final int PRESENT_REAL_WITH_DEADLINE = 6;
    private static final int PRESENT_REAL_AFTER_ASYNC_DELAY = 7;
    private static final int PRESENT_REAL_AFTER_GENERATED_REQUEST = 8;
    private static final double UNSYNCED_REAL_FRAME_OFFSET_SECONDS = 0.00025;
    private static final float[] MATRICES = new float[64];
    private static final Matrix4f previousViewProjection = new Matrix4f();
    private static Vec3 previousCamera;
    private static Vec3 previousDirection;
    private static boolean canPresentGenerated;
    private static long previousTime;
    private static int previousInputWidth, previousInputHeight, previousOutputWidth, previousOutputHeight;
    private static final FrameGenerationBudget frameBudget = new FrameGenerationBudget();
    private static int refreshRate = 60;
    private static long refreshCheckedAt;
    private static FrameGenerationBudget.State generationStatus;
    private static Options.GenerationMode statusMode;
    private static int statusBaselineFps, statusGeneratedFps;
    private static long renderer;
    private static Path runtime;
    private static TextureTarget reduced;
    private static TextureTarget generated;
    private static final ThreadLocal<Boolean> writableOutput = new ThreadLocal<>();
    private static GpuTexture asynchronousGui;
    private static boolean asynchronousInUse;
    private static final int BUFFERED_REAL_FRAMES = Math.max(5, Math.min(8, Integer.getInteger("metalfx.liveBufferFrames", 8)));
    private static final int EXPERIMENTAL_CADENCE = 12;
    private static final GpuTexture[] bufferedReal = new GpuTexture[BUFFERED_REAL_FRAMES];
    private static final GpuTextureView[] bufferedViews = new GpuTextureView[BUFFERED_REAL_FRAMES];
    private static final PresentationTarget[] renderTargets = new PresentationTarget[BUFFERED_REAL_FRAMES + 2];
    private static final GpuTextureView[] retainedViews = new GpuTextureView[BUFFERED_REAL_FRAMES];
    private static TextureTarget presentationTarget, asyncReader;
    private static boolean experimentalFrame;
    private static boolean generatedWritable;
    private static int retainedWidth, retainedHeight;
    private static GpuTexture asyncSeedDepth;
    private static TextureTarget lastPresentationTarget;
    private static boolean loggedDirectTargets;
    private static long bufferedCount, asynchronousOutputFrame = -1;
    private static long bufferedAttempts, bufferedQueued, bufferedLate, bufferedBusy;
    private static final TextureTarget[] sceneSnapshots = new TextureTarget[2];
    private static int snapshotSlot;
    private static TextureTarget frameScene;
    private static GpuTexture frameDepth;
    private static GpuTexture seedColor, seedDepth;
    private static boolean deferFrameSeed;
    private static boolean resetFrameHistory;
    private static boolean resetInterpolationHistory;
    private static float frameDelta, frameFov;
    private static GpuTextureView pendingReal;
    private static boolean captured;
    private static boolean earlyMotionForFrame;
    private static boolean cameraStationary;
    private static boolean worldEffectsActive;
    private static boolean spatialApplied;
    private static int scaled;
    private static boolean failed;
    private static boolean loggedResize;
    private static int presented;
    private static long debugVulkan, debugMetal;
    private static int activeCadence, cadencePhase;
    private static String capturedSample;
    private static long lastDiagnostic;

    private NativeMetalFx() {}

    public static boolean creatingWritableOutput() {
        return writableOutput.get() == Boolean.TRUE;
    }

    public static void configureLocalRuntime() {
        if (Platform.get() != Platform.MACOSX || Platform.getArchitecture() != Platform.Architecture.ARM64
                || runtime != null) return;
        try {
            Path candidate = BundledRuntime.ensureExtracted();
            System.load(candidate.resolve(BundledRuntime.INTEROP).toString());
            if (!setVulkanEnvironment(candidate.resolve(BundledRuntime.ICD).toString())) {
                throw new IllegalStateException("Could not configure the bundled Vulkan ICD");
            }
            Configuration.VULKAN_LIBRARY_NAME.set(candidate.resolve(BundledRuntime.LOADER).toString());
            runtime = candidate;
            LOGGER.info("MetalFX configured its bundled KosmicKrisp Vulkan runtime");
        } catch (IOException | RuntimeException | LinkageError error) {
            fail(error);
        }
    }

    public static boolean supported() {
        var device = RenderSystem.tryGetDevice();
        return !failed && runtime != null && device != null
                && device.getDeviceInfo().driverInfo().contains("KosmicKrisp");
    }

    private static boolean active() {
        if (!supported() || Minecraft.getInstance().level == null) return false;
        if (renderer != 0) return true;
        try {
            renderer = create(runtime.resolve(BundledRuntime.DRIVER).toString(), false);
            if (renderer == 0) throw new IllegalStateException("MetalFX interop unavailable");
            LOGGER.info("MetalFX initialized on native Vulkan");
            return true;
        } catch (RuntimeException | LinkageError error) {
            fail(error);
            return false;
        }
    }

    private static void fail(Throwable error) {
        if (!failed) LOGGER.error("MetalFX stopped", error);
        failed = true;
        captured = false;
        previousCamera = null;
    }

    private static final class PresentationTarget extends TextureTarget {
        private RenderTarget guiDepthSource;

        private PresentationTarget(String name, RenderTarget original) {
            super(name, original.width, original.height,
                    original.getColorTexture().getFormat(), original.getDepthTexture().getFormat());
        }

        @Override
        public GpuTexture getDepthTexture() {
            return guiDepthSource == null ? super.getDepthTexture() : guiDepthSource.getDepthTexture();
        }

        @Override
        public GpuTextureView getDepthTextureView() {
            return guiDepthSource == null ? super.getDepthTextureView() : guiDepthSource.getDepthTextureView();
        }
    }

    public static void beginPresentationGui(RenderTarget target, RenderTarget original) {
        if (target instanceof PresentationTarget direct && (experimentalFrame || Boolean.getBoolean("metalfx.liveReuseDepth"))) {
            direct.guiDepthSource = original;
        }
    }

    public static void endPresentationTarget(RenderTarget target) {
        if (target instanceof PresentationTarget direct) direct.guiDepthSource = null;
    }

    public static RenderTarget lastPresentationTarget(RenderTarget original) {
        var target = lastPresentationTarget;
        return target != null && target.width == original.width && target.height == original.height ? target : original;
    }

    public static RenderTarget beginPresentationTarget(RenderTarget original, boolean renderingLevel) {
        presentationTarget = null;
        experimentalFrame = false;
        var client = Minecraft.getInstance();
        var settings = Options.current();
        // Release only at a frame boundary. Pausing or opening the options screen
        // must not rebuild the scaler and frame history every frame.
        if (renderer != 0 && (failed || client.level == null
                || (!settings.frameGeneration() && (!settings.upscale() || frameScene != null))
                || (!settings.upscale() && reduced != null))) {
            close();
        }
        if (!renderingLevel || client.level == null) return original;
        String testProfile = System.getProperty("metalfx.liveProfile");
        boolean experiment = testProfile == null && settings.generationMode() == Options.GenerationMode.FORCED;
        boolean testing = "pipeline-pair".equals(testProfile) && Boolean.getBoolean("metalfx.liveRotateTargets");
        if (!experiment && !testing) return original;
        if (!settings.frameGeneration() || (settings.upscale() && settings.renderScaleTenths() != 10)
                || client.options.enableVsync().get() || client.gui.screen() != null
                || client.isPaused() || IrisCompatibility.shaderPackActive() || !active()) return original;
        if (retainedWidth != original.width || retainedHeight != original.height) {
            resetBufferedPresentation();
            // A seed refers to the previous target's VkImages, not just its size.
            seedColor = seedDepth = null;
            cadencePhase = 0;
            previousCamera = null;
            resetInterpolationHistory = true;
            retainedWidth = original.width;
            retainedHeight = original.height;
        }
        if (asyncReader != null && asyncReady(renderer)) {
            asyncReader = null;
            asyncSeedDepth = null;
        }
        int replacing = (int) (bufferedCount % BUFFERED_REAL_FRAMES);
        for (int i = 0; i < renderTargets.length; i++) {
            var candidate = renderTargets[i];
            if (candidate != null && (candidate == asyncReader || candidate.getDepthTexture() == asyncSeedDepth)) continue;
            boolean retained = false;
            if (candidate != null) {
                for (int view = 0; view < retainedViews.length; view++) {
                    if (view != replacing && retainedViews[view] == candidate.getColorTextureView()) {
                        retained = true;
                        break;
                    }
                }
            }
            if (retained) continue;
            if (candidate == null) {
                candidate = new PresentationTarget("MetalFX Vulkan render target " + i, original);
                renderTargets[i] = candidate;
            } else if (candidate.width != original.width || candidate.height != original.height) {
                candidate.resize(original.width, original.height);
            }
            presentationTarget = candidate;
            experimentalFrame = experiment;
            if (!loggedDirectTargets) {
                LOGGER.info("MetalFX reusing Vulkan world and GUI render targets at {}x{}", original.width, original.height);
                loggedDirectTargets = true;
            }
            return candidate;
        }
        return original;
    }

    // Iris caches the main textures by their per-target version numbers.
    // Our targets can replace one another (or the vanilla target) with the
    // same dimensions and local version. Give each texture pair its own
    // negative version so Iris refreshes its bindings on every replacement.
    private static final class WorldTarget extends TextureTarget {
        private static int nextVersion = Integer.MIN_VALUE;
        private int version = nextVersion++;

        WorldTarget(RenderTarget full, int width, int height) {
            super("MetalFX world", width, height,
                    full.getColorTexture().getFormat(), full.getDepthTexture().getFormat());
        }

        @Override
        public void destroyBuffers() {
            super.destroyBuffers();
            version = nextVersion++;
        }

        // These override Blaze3dRenderTargetExt only when Iris is installed.
        public int iris$getDepthBufferVersion() { return version; }
        public int iris$getColorBufferVersion() { return version; }
    }

    public static RenderTarget beginWorld(RenderTarget full) {
        captured = false;
        earlyMotionForFrame = false;
        spatialApplied = false;
        var settings = Options.current();
        worldEffectsActive = (settings.upscale() || settings.frameGeneration()) && active();
        if (!worldEffectsActive || !settings.frameGeneration()) previousCamera = null;
        if (!worldEffectsActive || !settings.upscale()) return unscaled(full);
        var device = RenderSystem.getDevice();
        double renderScale = settings.renderScaleTenths() == Options.AUTO ? 0.90
                : settings.renderScaleTenths() / 10.0;
        if (settings.renderScaleTenths() == Options.AUTO && IrisCompatibility.iterationRpActive()) {
            renderScale = Math.min(1.0, Math.max(renderScale, Math.max(1708.0 / full.width, 960.0 / full.height)));
        }
        var limits = device.getDeviceInfo().limits();
        int maxSize = Math.min(limits.maxTextureSizeForFormat(full.getColorTexture().getFormat()),
                limits.maxTextureSizeForFormat(full.getDepthTexture().getFormat()));
        renderScale = Math.min(renderScale, (double) maxSize / Math.max(full.width, full.height));
        int width = Math.max(1, (int) Math.round(full.width * renderScale));
        int height = Math.max(1, (int) Math.round(full.height * renderScale));
        if (width == full.width && height == full.height) return unscaled(full);
        if (reduced == null) {
            reduced = new WorldTarget(full, width, height);
        } else if (reduced.width != width || reduced.height != height) {
            reduced.resize(width, height);
            loggedResize = false;
        }
        device.createCommandEncoder().clearColorAndDepthTextures(reduced.getColorTexture(),
                new Vector4f(), reduced.getDepthTexture(), 0.0);
        return reduced;
    }

    private static RenderTarget unscaled(RenderTarget full) {
        loggedResize = false;
        return full;
    }

    private static long image(GpuTexture texture) {
        return ((VulkanGpuTexture) texture).vkImage();
    }

    private static boolean drainVulkan() {
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var fence = encoder.createFence()) {
            encoder.submit();
            return fence.awaitCompletion(TimeUnit.SECONDS.toNanos(5));
        }
    }

    public static void submitRealFrame(CommandEncoder encoder) {
        if ((!PROFILE_GPU_OVERLAP && !ENABLE_GPU_LEAD) || renderer == 0) {
            encoder.submit();
            return;
        }
        if (PROFILE_GPU_OVERLAP) traceVulkanFrame(renderer, true);
        try {
            encoder.submit();
            if (ENABLE_GPU_LEAD) vulkanFrameSubmitted(renderer);
        } finally {
            if (PROFILE_GPU_OVERLAP) traceVulkanFrame(renderer, false);
        }
    }

    private static void updateRefreshRate(Minecraft client, long now) {
        if (now - refreshCheckedAt < TimeUnit.SECONDS.toNanos(1)) return;
        refreshCheckedAt = now;
        long handle = client.getWindow().handle();
        int properties = SDLVideo.SDL_GetWindowProperties(handle);
        long cocoaWindow = SDLProperties.SDL_GetPointerProperty(properties,
                SDLVideo.SDL_PROP_WINDOW_COCOA_WINDOW_POINTER, 0);
        int nativeRate = displayRefreshRate(cocoaWindow);
        if (nativeRate > 0) {
            refreshRate = nativeRate;
            return;
        }
        var mode = client.getWindow().getActiveVideoMode();
        refreshRate = mode != null && mode.getRefreshRate() > 0 ? Math.round(mode.getRefreshRate()) : 60;
    }

    private static void snapshotScene(RenderTarget scene, RenderTarget full) {
        snapshotSlot ^= 1;
        boolean directDepth = scene instanceof PresentationTarget
                && (experimentalFrame || Boolean.getBoolean("metalfx.liveReuseDepth"));
        var sceneSnapshot = sceneSnapshots[snapshotSlot];
        if (sceneSnapshot == null || sceneSnapshot.hasDepth() == directDepth) {
            if (sceneSnapshot != null) sceneSnapshot.destroyBuffers();
            sceneSnapshot = new TextureTarget("MetalFX scene snapshot", full.width, full.height,
                    full.getColorTexture().getFormat(), directDepth ? null : full.getDepthTexture().getFormat());
            sceneSnapshots[snapshotSlot] = sceneSnapshot;
        } else if (sceneSnapshot.width != full.width || sceneSnapshot.height != full.height) {
            sceneSnapshot.resize(full.width, full.height);
        }
        frameScene = sceneSnapshot;
        sceneSnapshot.copyColorFrom(full);
        if (scene == full && !directDepth) {
            sceneSnapshot.copyDepthFrom(full);
            frameDepth = sceneSnapshot.getDepthTexture();
        } else {
            frameDepth = scene.getDepthTexture();
        }
    }

    public static void finishWorld(GameRenderer game, RenderTarget scene, RenderTarget full) {
        if (!worldEffectsActive || failed) {
            frameBudget.reset();
            activeCadence = 0;
            return;
        }
        var client = Minecraft.getInstance();
        var settings = Options.current();
        boolean requested = settings.frameGeneration() && client.gui.screen() == null && !client.isPaused();
        long now = System.nanoTime();
        int cadence = 0;
        if (requested) {
            boolean vsync = client.options.enableVsync().get();
            if (vsync) updateRefreshRate(client, now);
            var mode = settings.generationMode();
            int limit = vsync ? client.options.framerateLimit().get() : 0;
            long surfaceSize = ((long) full.width << 32) | Integer.toUnsignedLong(full.height);
            cadence = frameBudget.update(now, vsync ? refreshRate : 0, limit, surfaceSize,
                    displayedFrames(renderer, 0), displayedFrames(renderer, 1), mode);
            if (cadence > 0) cadence = experimentalFrame ? EXPERIMENTAL_CADENCE : Integer.getInteger("metalfx.liveFrequency", cadence);
            generationStatus = frameBudget.state();
            statusMode = mode;
            statusBaselineFps = (int) Math.round(frameBudget.baselineFps());
            statusGeneratedFps = (int) Math.round(frameBudget.generatedFps());
        } else {
            frameBudget.suspendSampling();
        }
        if (cadence != activeCadence) {
            activeCadence = cadence;
            cadencePhase = 0;
            previousCamera = null;
            seedColor = seedDepth = null;
            resetInterpolationHistory = true;
        }
        // A generated frame needs its immediately preceding real frame. Other
        // real frames can go straight to Vulkan presentation without a snapshot.
        int phase = cadence > 0 ? cadencePhase : 0;
        if (cadence > 0) cadencePhase = (cadencePhase + 1) % cadence;
        String profile = System.getProperty("metalfx.liveProfile", "");
        boolean capture = cadence > 0 && phase <= 1 && !profile.equals("present-only");
        if (capture && asynchronousInUse && !asyncReady(renderer)) {
            if (phase == 1 && (experimentalFrame || profile.equals("pipeline-pair"))) bufferedBusy++;
            capture = false;
        }
        deferFrameSeed = capture && cadence > 1 && phase == 0 && scene == full
                && (experimentalFrame || Boolean.getBoolean("metalfx.liveSeedOnDemand"));
        if (scene == full && !capture) return;
        try {
            if (scene != full) {
                long vulkanStart = System.nanoTime();
                if (!drainVulkan()) throw new IllegalStateException("Vulkan scene fence timed out");
                debugVulkan = System.nanoTime() - vulkanStart;
                if (!rescale(renderer, image(scene.getColorTexture()), image(full.getColorTexture()))) {
                    fallbackScale(renderer, image(scene.getColorTexture()), image(full.getColorTexture()));
                    throw new IllegalStateException("MetalFX render resampling failed");
                }
                spatialApplied = scene.width < full.width || scene.height < full.height;
                if (spatialApplied) scaled++;
                if (!loggedResize) {
                    String mode = spatialApplied ? "Spatial" : "Supersampling";
                    LOGGER.info("MetalFX {} {}x{} -> {}x{}", mode, scene.width, scene.height, full.width, full.height);
                    loggedResize = true;
                }
            }
            if (!capture) return;
            long time = System.nanoTime();
            var camera = game.mainCamera();
            Vec3 position = camera.position();
            var iris = IrisCompatibility.cameraMatrices();
            Matrix4f projection;
            Matrix4f view;
            if (iris != null) {
                projection = new Matrix4f(iris.projection());
                view = new Matrix4f(iris.view());
            } else {
                var state = game.gameRenderState().levelRenderState.cameraRenderState;
                // Convert Vulkan reversed [0, 1] depth to the same clip space used by Iris.
                projection = new Matrix4f().m22(-2.0f).m32(1.0f).mul(state.projectionMatrix);
                view = new Matrix4f(state.viewRotationMatrix);
            }
            var viewProjection = projection.mul(view, new Matrix4f());
            long elapsed = time - previousTime;
            var forward = camera.forwardVector();
            var direction = new Vec3(forward.x(), forward.y(), forward.z()).normalize();
            double distanceSquared = previousCamera == null ? 0 : previousCamera.distanceToSqr(position);
            boolean reset = previousCamera == null || distanceSquared > 16
                    || elapsed > TimeUnit.MILLISECONDS.toNanos(350)
                    || previousInputWidth != scene.width || previousInputHeight != scene.height
                    || previousOutputWidth != full.width || previousOutputHeight != full.height;
            double angle = previousDirection == null ? 0
                    : Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(direction.dot(previousDirection), 1.0))));
            canPresentGenerated = !reset && elapsed <= TimeUnit.MILLISECONDS.toNanos(335)
                    && distanceSquared <= 0.9 * 0.9 && angle <= 6.0;
            canPresentGenerated &= cadence == 1 || phase == 1;
            cameraStationary = !reset && position.equals(previousCamera) && viewProjection.equals(previousViewProjection);
            if (Boolean.getBoolean("metalfx.testMarker") && time - lastDiagnostic > 900_000_000L) {
                LOGGER.info("MetalFX motion dt={}ms previous={} reset={} distance={} angle={} present={} VulkanWait={}ms FGWait={}ms",
                        elapsed / 1_000_000, previousCamera != null, reset, Math.sqrt(distanceSquared), angle, canPresentGenerated,
                        debugVulkan / 1_000_000, debugMetal / 1_000_000);
                lastDiagnostic = time;
            }
            Vec3 offset = reset ? Vec3.ZERO : position.subtract(previousCamera);
            var prior = reset ? new Matrix4f(viewProjection) : new Matrix4f(previousViewProjection);
            prior.translate((float) offset.x, (float) offset.y, (float) offset.z);
            viewProjection.invert(new Matrix4f()).get(MATRICES, 0);
            prior.get(MATRICES, 16);
            view.get(MATRICES, 32);
            // MetalFX consumes the native render projection with a reversed [0, 1] depth range.
            var reverseDepth = new Matrix4f().m11(-1).m22(-0.5f).m32(0.5f);
            reverseDepth.mul(projection).get(MATRICES, 48);
            snapshotScene(scene, full);
            resetFrameHistory = reset;
            frameDelta = reset ? 1f / 60 : elapsed / 1e9f;
            frameFov = camera.getFov();
            captured = true;
            previousCamera = position;
            previousDirection = direction;
            previousViewProjection.set(viewProjection);
            previousTime = time;
            previousInputWidth = scene.width;
            previousInputHeight = scene.height;
            previousOutputWidth = full.width;
            previousOutputHeight = full.height;
            if (canPresentGenerated && seedDepth != null && scene == full && full == presentationTarget
                    && Boolean.getBoolean("metalfx.liveReuseDepth") && Boolean.getBoolean("metalfx.liveEarlyMotion")) {
                RenderSystem.getDevice().createCommandEncoder().submit();
                earlyMotionForFrame = submitEarlyMotion(renderer, image(frameDepth), MATRICES);
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    public static GpuTextureView beforeBlit(GpuTextureView realFrame, CommandEncoder screenEncoder) {
        pendingReal = null;
        String profile = System.getProperty("metalfx.liveProfile", "");
        boolean buffered = (experimentalFrame || profile.equals("pipeline-pair")) && activeCadence > 0 && !failed;
        var directTarget = presentationTarget;
        lastPresentationTarget = directTarget;
        presentationTarget = null;
        if (directTarget != null) realFrame = directTarget.getColorTextureView();
        GpuTextureView outgoing = realFrame;
        long sequence = -1;
        if (buffered) {
            outgoing = directTarget == null ? bufferRealFrame(realFrame, screenEncoder) : retainRealFrame(realFrame);
            sequence = bufferedCount - 1;
        } else {
            resetBufferedPresentation();
        }
        if (activeCadence > 0 && profile.equals("present-only")) {
            pendingReal = realFrame;
            return realFrame;
        }
        if (!captured || failed) return buffered ? bufferedPresentation(outgoing, sequence) : realFrame;
        captured = false;
        if (deferFrameSeed) {
            seedColor = frameScene.getColorTexture();
            seedDepth = frameDepth;
            return buffered ? bufferedPresentation(outgoing, sequence) : realFrame;
        }
        try {
            int width = realFrame.getWidth(0), height = realFrame.getHeight(0);
            boolean asynchronous = (profile.equals("async-effect") || buffered) && canPresentGenerated;
            if (buffered && asynchronous) bufferedAttempts++;
            boolean writable = experimentalFrame || Boolean.getBoolean("metalfx.liveWritableOutput");
            if (generated != null && writable && !generatedWritable) {
                generated.destroyBuffers();
                generated = null;
            }
            if (generated == null || generated.width != width || generated.height != height) {
                generatedWritable = writable || generatedWritable;
                if (generatedWritable) writableOutput.set(Boolean.TRUE);
                try {
                    if (generated == null) {
                        generated = new TextureTarget("MetalFX interpolated frame", width, height, realFrame.texture().getFormat(), null);
                    } else {
                        generated.resize(width, height);
                    }
                } finally {
                    writableOutput.remove();
                }
            }
            long vulkanStart = System.nanoTime();
            GpuTexture composited = realFrame.texture();
            if (asynchronous) {
                asynchronousInUse = true;
                var device = RenderSystem.getDevice();
                var encoder = device.createCommandEncoder();
                if (directTarget == null) {
                    if (asynchronousGui == null || asynchronousGui.getWidth(0) != width || asynchronousGui.getHeight(0) != height) {
                        if (asynchronousGui != null) asynchronousGui.close();
                        asynchronousGui = device.createTexture("MetalFX asynchronous GUI", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                                composited.getFormat(), width, height, 1, 1);
                    }
                    encoder.copyTextureToTexture(composited, asynchronousGui, 0, 0, 0, 0, 0, width, height);
                    composited = asynchronousGui;
                } else {
                    asyncReader = directTarget;
                    asyncSeedDepth = seedDepth;
                }
                encoder.submit();
            } else if (!drainVulkan()) throw new IllegalStateException("Vulkan GUI fence timed out");
            debugVulkan = System.nanoTime() - vulkanStart;
            long metalStart = System.nanoTime();
            int result = interpolate(renderer, image(frameScene.getColorTexture()), image(frameDepth),
                    image(composited), image(generated.getColorTexture()), seedColor == null ? 0 : image(seedColor),
                    seedDepth == null ? 0 : image(seedDepth), MATRICES,
                    resetFrameHistory || resetInterpolationHistory, frameDelta, frameFov, Boolean.getBoolean("metalfx.testMarker"),
                    canPresentGenerated, profile.equals("split"), Boolean.getBoolean("metalfx.liveHalfAuxiliary"),
                    // On macOS 27.3 rebuilding a Metal 4 FX interpolator retains
                    // its heaps. Keep async presentation with the standard encoder.
                    Boolean.getBoolean("metalfx.liveMetal4"), Boolean.getBoolean("metalfx.liveNativeDepth"),
                    Boolean.getBoolean("metalfx.liveAsyncProfile"), Boolean.getBoolean("metalfx.liveAsyncEncoding"),
                    Math.max(0, Math.min(9000, Integer.getInteger("metalfx.liveGpuOffsetUs", 0))),
                    ENABLE_GPU_LEAD ? Math.max(0, Math.min(2, Integer.getInteger("metalfx.liveGpuLeadFrames", 0))) : 0,
                    earlyMotionForFrame, experimentalFrame ? 2 : directTarget != null ? Integer.getInteger("metalfx.liveRawInputs", 0) : 0,
                    cameraStationary, asynchronous);
            seedColor = seedDepth = null;
            resetInterpolationHistory = false;
            debugMetal = System.nanoTime() - metalStart;
            if (result < 0) throw new IllegalStateException("MetalFX frame interpolation failed");
            if (buffered) {
                if (result > 0 && asynchronous) {
                    asynchronousOutputFrame = sequence;
                    bufferedQueued++;
                }
                return bufferedPresentation(outgoing, sequence);
            }
            if (result == 0 || !canPresentGenerated) return realFrame;
            if (profile.equals("effect-only") || profile.equals("async-effect")) return realFrame;
            String sample = System.getProperty("metalfx.testSample");
            if (sample != null && !sample.equals(capturedSample)) {
                var client = Minecraft.getInstance();
                Screenshot.grab(client.gameDirectory, sample + "-generated.png", generated, 1, ignored -> {});
                Screenshot.grab(client.gameDirectory, sample + "-real.png", client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
                capturedSample = sample;
            }
            pendingReal = realFrame;
            return generated.getColorTextureView();
        } catch (RuntimeException error) {
            fail(error);
            return realFrame;
        }
    }

    private static GpuTextureView retainRealFrame(GpuTextureView frame) {
        var previous = retainedViews[(int) ((bufferedCount + 1) % BUFFERED_REAL_FRAMES)];
        retainedViews[(int) (bufferedCount++ % BUFFERED_REAL_FRAMES)] = frame;
        // A newly enabled queue fills without displaying frames out of order.
        return previous == null ? retainedViews[0] : previous;
    }

    private static void resetBufferedPresentation() {
        bufferedCount = 0;
        asynchronousOutputFrame = -1;
        java.util.Arrays.fill(retainedViews, null);
    }

    private static GpuTextureView bufferRealFrame(GpuTextureView frame, CommandEncoder encoder) {
        int width = frame.getWidth(0), height = frame.getHeight(0);
        var format = frame.texture().getFormat();
        if (bufferedReal[0] == null || bufferedReal[0].getWidth(0) != width || bufferedReal[0].getHeight(0) != height
                || bufferedReal[0].getFormat() != format) {
            freeBufferedFrames();
            var device = RenderSystem.getDevice();
            for (int i = 0; i < BUFFERED_REAL_FRAMES; i++) {
                bufferedReal[i] = device.createTexture("MetalFX buffered real frame",
                        GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        format, width, height, 1, 1);
                bufferedViews[i] = device.createTextureView(bufferedReal[i]);
            }
        }
        long number = bufferedCount++;
        int slot = (int) (number % BUFFERED_REAL_FRAMES);
        encoder.copyTextureToTexture(frame.texture(), bufferedReal[slot], 0, 0, 0, 0, 0, width, height);
        return number < BUFFERED_REAL_FRAMES - 1 ? frame : bufferedViews[(slot + 1) % BUFFERED_REAL_FRAMES];
    }

    private static GpuTextureView bufferedPresentation(GpuTextureView outgoing, long sequence) {
        long outgoingId = sequence - (BUFFERED_REAL_FRAMES - 1);
        if (outgoingId >= 0 && outgoingId == asynchronousOutputFrame) {
            asynchronousOutputFrame = -1;
            if (asyncOutputReady(renderer)) {
                pendingReal = outgoing;
                return generated.getColorTextureView();
            }
            bufferedLate++;
        }
        return outgoing;
    }

    private static void freeBufferedFrames() {
        bufferedCount = 0;
        asynchronousOutputFrame = -1;
        for (int i = 0; i < BUFFERED_REAL_FRAMES; i++) {
            if (bufferedViews[i] != null) bufferedViews[i].close();
            if (bufferedReal[i] != null) bufferedReal[i].close();
            bufferedViews[i] = null;
            bufferedReal[i] = null;
        }
    }

    public static void present(GpuSurface surface) {
        GpuTextureView real = pendingReal;
        pendingReal = null;
        if (real == null) {
            surface.present();
            return;
        }
        boolean vsync = Minecraft.getInstance().options.enableVsync().get();
        long start = System.nanoTime();
        double displayInterval = vsync ? Math.max(1.0 / refreshRate, Math.min(1.0 / 45, frameDelta * 0.25)) : 0.0;
        boolean waitForCompositor = vsync && frameDelta >= Math.max(0.045, 4.0 / refreshRate);
        schedulePresent(renderer, waitForCompositor ? 3 : 2, displayInterval);
        try {
            surface.present();
        } finally {
            schedulePresent(renderer, 0, 0.0);
        }
        try {
            surface.acquireNextTexture();
        } catch (SurfaceException error) {
            schedulePresent(renderer, 5, 0.0);
            previousCamera = null;
            return;
        }
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        surface.blitFromTexture(encoder, real);
        encoder.submit();
        if (vsync) {
            schedulePresent(renderer, waitForCompositor ? 4 : 1, displayInterval);
        } else {
            // Give the generated drawable a separate presentation opportunity.
            // Only the following real drawable receives a deadline.
            int asyncDelayUs = experimentalFrame ? 2400 : Integer.getInteger("metalfx.liveAsyncDelayUs", 0);
            int asyncKind = Boolean.getBoolean("metalfx.liveAbsoluteGap")
                    ? PRESENT_REAL_AFTER_GENERATED_REQUEST : PRESENT_REAL_AFTER_ASYNC_DELAY;
            schedulePresent(renderer, asyncDelayUs > 0 ? asyncKind : PRESENT_REAL_WITH_DEADLINE,
                    asyncDelayUs > 0 ? asyncDelayUs / 1e6 : UNSYNCED_REAL_FRAME_OFFSET_SECONDS);
        }
        try {
            surface.present();
        } finally {
            schedulePresent(renderer, 0, 0.0);
        }
        if (++presented == 1 || presented % 60 == 0) {
            LOGGER.info("MetalFX presented {} generated and real frame pairs, {} display callbacks",
                    presented, displayedFrames());
            if ("split".equals(System.getProperty("metalfx.liveProfile"))) {
                LOGGER.info("METALFX CPU vkFence={}ms fxWait={}ms pairSubmit={}ms", debugVulkan / 1e6,
                        debugMetal / 1e6, (System.nanoTime() - start) / 1e6);
            }
        }
    }

    static void invalidateGenerationStatus() {
        generationStatus = null;
        frameBudget.reset();
        resetInterpolationHistory = true;
    }

    static Component frameGenerationStatus() {
        var settings = Options.current();
        String key = "metalfx.status.";
        if (!settings.frameGeneration()) return Component.translatable(key + "off");
        if (!supported()) return Component.translatable(key + "unavailable");
        if (generationStatus == null || statusMode != settings.generationMode()) {
            return Component.translatable(key + "measuring");
        }
        return switch (generationStatus) {
            case MEASURING, PROBING -> Component.translatable(key + "measuring");
            case DISPLAY_LIMIT -> Component.translatable(key + "display_limit", statusBaselineFps, refreshRate);
            case NO_GAIN -> Component.translatable(key + "no_gain");
            case FORCED -> Component.translatable(key + "forced", statusGeneratedFps);
            case UNSYNCED -> Component.translatable(key + "unsynced", statusGeneratedFps);
            case GENERATING -> statusGeneratedFps > 0
                    ? Component.translatable(key + "active", statusGeneratedFps)
                    : Component.translatable(key + "measuring");
        };
    }

    public static int scaledFrames() { return scaled; }
    public static int realFrames() { return renderer == 0 ? 0 : (int) displayedFrames(renderer, 0); }
    public static boolean spatialApplied() { return spatialApplied; }
    public static int presentedPairs() { return presented; }
    public static long[] bufferedStatistics() { return new long[]{bufferedAttempts, bufferedQueued, bufferedLate, bufferedBusy}; }
    public static int displayedFrames() {
        return renderer == 0 ? 0 : (int) displayedFrames(renderer, 1);
    }

    public static void close() {
        // destroy waits for queued Metal work that can still read these targets.
        if (renderer != 0) {
            destroy(renderer);
            renderer = 0;
        }
        pendingReal = null;
        presentationTarget = lastPresentationTarget = asyncReader = null;
        seedColor = seedDepth = asyncSeedDepth = null;
        captured = canPresentGenerated = experimentalFrame = asynchronousInUse = false;
        earlyMotionForFrame = deferFrameSeed = worldEffectsActive = spatialApplied = false;
        generatedWritable = loggedResize = false;
        retainedWidth = retainedHeight = activeCadence = cadencePhase = snapshotSlot = 0;
        previousCamera = previousDirection = null;
        invalidateGenerationStatus();
        freeBufferedFrames();
        for (var target : renderTargets) {
            if (target != null) target.destroyBuffers();
        }
        java.util.Arrays.fill(renderTargets, null);
        java.util.Arrays.fill(retainedViews, null);
        if (generated != null) {
            generated.destroyBuffers();
            generated = null;
        }
        if (asynchronousGui != null) {
            asynchronousGui.close();
            asynchronousGui = null;
        }
        for (int i = 0; i < sceneSnapshots.length; i++) {
            if (sceneSnapshots[i] != null) {
                sceneSnapshots[i].destroyBuffers();
                sceneSnapshots[i] = null;
            }
        }
        frameScene = null;
        frameDepth = null;
        if (reduced != null) {
            reduced.destroyBuffers();
            reduced = null;
        }
    }
}
