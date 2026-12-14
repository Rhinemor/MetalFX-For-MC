namespace {
bool ensureSurface(Effects *fx, id<MTLTexture> __strong &surface, MTLPixelFormat format,
                   NSUInteger width, NSUInteger height) {
    if (!surface || surface.width != width || surface.height != height || surface.pixelFormat != format) {
        surface = fx->allocate(format, width, height, MTLTextureUsageShaderRead | MTLTextureUsageShaderWrite);
    }
    return surface != nil;
}
}

// The public VulkanMod RGBA8 texture may back a BGRA8 drawable. Never blit
// across unlike formats. Keep a second pre-HUD scene for MetalFX history.
extern "C" JNIEXPORT jint JNICALL Java_metalfx_NativeMetalFx_composite(
        JNIEnv *, jclass, jlong handle, jlong world, jlong display) {
    @autoreleasepool {
        auto fx = reinterpret_cast<Effects *>(handle);
        auto src = fx->texture(world);
        auto dst = fx->texture(display);
        if (!src || !dst || src.device != dst.device || !fx->setDevice(src.device)) return -1;
        if (!isUnormColor(dst.pixelFormat) || !isUnormColor(src.pixelFormat)) return -1;
        const auto w = dst.width, h = dst.height;
        bool resized = src.width != w || src.height != h;
        int result = 0;
        if (resized) {
            if (ensureSurface(fx, fx->legacyScaled, src.pixelFormat, w, h)
                    && fx->scale(src, fx->legacyScaled)) {
                src = fx->legacyScaled;
                result = 1;
            } else {
                // Show the world even if this particular scaler is unavailable.
                result = 2;
            }
        }
        fx->legacyIndex ^= 1;
        auto &scene = fx->legacyScenes[fx->legacyIndex];
        if (!ensureSurface(fx, scene, dst.pixelFormat, w, h)) return -1;
        auto commands = [fx->queue commandBuffer];
        if (src.pixelFormat == dst.pixelFormat && src.width == w && src.height == h)
            copyTexture(commands, src, scene);
        else
            fx->convertTexture(commands, src, scene);
        copyTexture(commands, scene, dst);
        return completed(commands) ? result : -1;
    }
}

extern "C" JNIEXPORT jint JNICALL Java_metalfx_NativeMetalFx_generate(
        JNIEnv *env, jclass, jlong handle, jlong depth, jlong display, jfloatArray matrices,
        jboolean reset, jfloat delta, jfloat fov, jboolean eligible) {
    @autoreleasepool {
        auto fx = reinterpret_cast<Effects *>(handle);
        auto scene = fx->legacyScenes[fx->legacyIndex];
        auto full = fx->texture(display);
        auto z = fx->texture(depth);
        if (!scene || !full || !z || scene.width != full.width || scene.height != full.height)
            return -1;
        if (!ensureSurface(fx, fx->legacyGenerated, full.pixelFormat, full.width, full.height))
            return -1;
        env->GetFloatArrayRegion(matrices, 0, 64, reinterpret_cast<jfloat *>(fx->transforms));
        if (env->ExceptionCheck()) return -1;
        return fx->interpolate(scene, z, full, fx->legacyGenerated, nil, nil, reset, delta, fov,
                               false, eligible, false, false, false, false, false, 0, 0, 0);
    }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_copyGenerated(
        JNIEnv *, jclass, jlong handle, jlong display) {
    @autoreleasepool {
        auto fx = reinterpret_cast<Effects *>(handle);
        auto dst = fx->texture(display);
        auto src = fx->legacyGenerated;
        if (!src || !dst || src.width != dst.width || src.height != dst.height ||
            src.pixelFormat != dst.pixelFormat) return false;
        auto commands = [fx->queue commandBuffer];
        copyTexture(commands, src, dst);
        return completed(commands);
    }
}
