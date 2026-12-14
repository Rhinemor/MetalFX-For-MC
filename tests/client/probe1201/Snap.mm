#import <Metal/Metal.h>
#import <AppKit/AppKit.h>
#include <jni.h>
#include <dlfcn.h>

extern "C" JNIEXPORT jboolean JNICALL Java_check_Snap_capture(
        JNIEnv *env, jclass, jstring path, jlong image, jstring file) {
    @autoreleasepool {
        auto library = env->GetStringUTFChars(path, nullptr);
        if (!library) return false;
        auto driver = dlopen(library, RTLD_LOCAL | RTLD_NOLOAD);
        env->ReleaseStringUTFChars(path, library);
        if (!driver) return false;
        auto find = reinterpret_cast<void *(*)(uint64_t)>(dlsym(driver, "kk_iterationrp_metal_texture"));
        id<MTLTexture> texture = find ? (__bridge id<MTLTexture>)find(image) : nil;
        dlclose(driver);
        if (!texture) return false;
        auto format = texture.pixelFormat;
        bool bgra = format == MTLPixelFormatBGRA8Unorm || format == MTLPixelFormatBGRA8Unorm_sRGB;
        if (!bgra && format != MTLPixelFormatRGBA8Unorm && format != MTLPixelFormatRGBA8Unorm_sRGB) return false;
        NSUInteger width = texture.width, height = texture.height, stride = (width * 4 + 255) & ~255UL;
        auto queue = [texture.device newCommandQueue];
        auto commands = [queue commandBuffer];
        auto buffer = [texture.device newBufferWithLength:stride * height options:MTLResourceStorageModeShared];
        if (!commands || !buffer) return false;
        auto blit = [commands blitCommandEncoder];
        [blit copyFromTexture:texture sourceSlice:0 sourceLevel:0 sourceOrigin:MTLOriginMake(0, 0, 0)
                   sourceSize:MTLSizeMake(width, height, 1) toBuffer:buffer destinationOffset:0
       destinationBytesPerRow:stride destinationBytesPerImage:stride * height];
        [blit endEncoding];
        [commands commit];
        [commands waitUntilCompleted];
        if (commands.status != MTLCommandBufferStatusCompleted) return false;
        NSBitmapImageRep *bitmap = [[NSBitmapImageRep alloc] initWithBitmapDataPlanes:nil pixelsWide:width
                pixelsHigh:height bitsPerSample:8 samplesPerPixel:3 hasAlpha:NO isPlanar:NO
                colorSpaceName:NSDeviceRGBColorSpace bytesPerRow:width * 3 bitsPerPixel:24];
        if (!bitmap) return false;
        auto dest = bitmap.bitmapData;
        for (NSUInteger y = 0; y < height; y++) {
            for (NSUInteger x = 0; x < width; x++) {
                auto src = static_cast<unsigned char *>(buffer.contents) + y * stride + x * 4;
                *dest++ = src[bgra ? 2 : 0];
                *dest++ = src[1];
                *dest++ = src[bgra ? 0 : 2];
            }
        }
        auto name = env->GetStringUTFChars(file, nullptr);
        if (!name) return false;
        auto data = [bitmap representationUsingType:NSBitmapImageFileTypePNG properties:@{}];
        bool ok = [data writeToFile:[NSString stringWithUTF8String:name] atomically:YES];
        env->ReleaseStringUTFChars(file, name);
        return ok;
    }
}
