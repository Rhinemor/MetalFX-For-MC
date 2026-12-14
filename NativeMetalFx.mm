#import <AppKit/AppKit.h>
#import <Foundation/Foundation.h>
#import <Metal/Metal.h>
#import <MetalFX/MetalFX.h>
#import <QuartzCore/QuartzCore.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cstring>
#include <cstdlib>
#include <dlfcn.h>
#include <jni.h>
#include <memory>
#include <simd/simd.h>

namespace {
constexpr MTLPixelFormat frameFormat = MTLPixelFormatBGRA8Unorm;
constexpr MTLPixelFormat depthFormat = MTLPixelFormatR32Float;
constexpr MTLPixelFormat motionFormat = MTLPixelFormatRG16Float;

bool isUnormColor(MTLPixelFormat format) {
    return format == MTLPixelFormatRGBA8Unorm || format == MTLPixelFormatBGRA8Unorm;
}

const char *computeSource = R"metal(
#include <metal_stdlib>
using namespace metal;
kernel void convert(texture2d<float, access::sample> input [[texture(0)]],
                    texture2d<float, access::write> output [[texture(1)]],
                    uint2 pixel [[thread_position_in_grid]]) {
    uint2 size(output.get_width(), output.get_height());
    if (any(pixel >= size)) return;
    constexpr sampler linearSampler(coord::normalized, address::clamp_to_edge, filter::linear);
    output.write(input.sample(linearSampler, (float2(pixel) + 0.5) / float2(size)), pixel);
}

kernel void downsample(texture2d<float, access::read> input [[texture(0)]],
                       texture2d<float, access::write> output [[texture(1)]],
                       uint2 pixel [[thread_position_in_grid]]) {
    uint2 outputSize(output.get_width(), output.get_height());
    if (any(pixel >= outputSize)) return;
    uint2 inputSize(input.get_width(), input.get_height());
    float2 ratio = float2(inputSize) / float2(outputSize);
    float2 begin = float2(pixel) * ratio;
    float2 end = min((float2(pixel) + 1.0) * ratio, float2(inputSize));
    uint2 first = uint2(floor(begin));
    uint2 last = uint2(ceil(end));
    float4 color = 0.0;
    for (uint y = first.y; y < last.y; ++y) {
        float vertical = min(end.y, float(y + 1)) - max(begin.y, float(y));
        for (uint x = first.x; x < last.x; ++x) {
            float horizontal = min(end.x, float(x + 1)) - max(begin.x, float(x));
            color += input.read(uint2(x, y)) * (horizontal * vertical);
        }
    }
    output.write(color / ((end.x - begin.x) * (end.y - begin.y)), pixel);
}

inline float4 cameraMotion(float2 uv, uint2 size, float z, constant float4x4 *matrices) {
    // RenderPearl's intermediate Vulkan render targets use a lower-left
    // framebuffer origin. The swapchain blit flips them for display.
    float4 relative = matrices[0] * float4(uv * 2 - 1, 1 - 2*z, 1);
    float4 prior = matrices[1] * relative;
    float2 velocity(0.0);
    if (prior.w > 0.00001) {
        float2 priorUv = (prior.xy / prior.w) * 0.5 + 0.5;
        velocity = (priorUv - uv) * float2(size);
    }
    return float4(clamp(velocity, -2048.0, 2048.0), 0.0, 0.0);
}

kernel void sceneInputs(depth2d<float, access::read> srcDepth [[texture(0)]],
                        texture2d<float, access::write> depth [[texture(1)]],
                        texture2d<float, access::write> motion [[texture(2)]],
                        constant float4x4 *matrices [[buffer(0)]],
                        uint2 pixel [[thread_position_in_grid]]) {
    uint2 size(depth.get_width(), depth.get_height());
    if (any(pixel >= size)) return;
    float2 uv = (float2(pixel) + 0.5) / float2(size);
    uint2 sourceSize(srcDepth.get_width(), srcDepth.get_height());
    float z = srcDepth.read(min(uint2(uv * float2(sourceSize)), sourceSize - 1));
#ifdef VULKANMOD_FORWARD_Z
    z = 1.0 - z;
#endif
    depth.write(float4(z), pixel);
    motion.write(cameraMotion(uv, size, z, matrices), pixel);
}

kernel void motionFromScene(depth2d<float, access::read> srcDepth [[texture(0)]],
                            texture2d<float, access::write> motion [[texture(1)]],
                            constant float4x4 *matrices [[buffer(0)]],
                            uint2 pixel [[thread_position_in_grid]]) {
    uint2 size(motion.get_width(), motion.get_height());
    if (any(pixel >= size)) return;
    float2 uv = (float2(pixel) + 0.5) / float2(size);
    motion.write(cameraMotion(uv, size, srcDepth.read(pixel), matrices), pixel);
}

kernel void sceneDepth(depth2d<float, access::read> source [[texture(0)]],
                       texture2d<float, access::write> output [[texture(1)]],
                       uint2 pixel [[thread_position_in_grid]]) {
    uint2 size(output.get_width(), output.get_height());
    if (any(pixel >= size)) return;
    uint2 sourceSize(source.get_width(), source.get_height());
    float2 uv = (float2(pixel) + 0.5) / float2(size);
    output.write(float4(source.read(min(uint2(uv * float2(sourceSize)), sourceSize - 1))), pixel);
}

inline float readDepth(texture2d<float, access::sample> image, sampler sampling, float2 uv) {
    return image.sample(sampling, uv).r;
}

inline float readDepth(depth2d<float, access::sample> image, sampler sampling, float2 uv) {
    return image.sample(sampling, uv);
}

template<typename DepthImage>
inline void resolveFrame(texture2d<float, access::read> generated,
                         texture2d<float, access::read> real,
                         DepthImage depth, DepthImage previousDepth,
                         texture2d<float, access::sample> motion,
                         texture2d<float, access::write> output,
                         texture2d<float, access::sample> currentScene,
                         texture2d<float, access::sample> previousScene,
                         uint marker, uint2 pixel) {
    uint2 size(output.get_width(), output.get_height());
    if (any(pixel >= size)) return;
    constexpr sampler nearest(coord::normalized, address::clamp_to_edge, filter::nearest);
    float2 uv = (float2(pixel) + 0.5) / float2(size);
    float2 depthSize(depth.get_width(), depth.get_height());
    float2 displacement = motion.sample(nearest, uv).xy;
    float4 realColor = real.read(pixel);
    if (marker && pixel.x >= 12 && pixel.x < 52 && pixel.y >= 12 && pixel.y < 42) {
        output.write(float4(1, 0, 1, 1), pixel);
        return;
    }
    float2 halfMotion = displacement * 0.5 / depthSize;
    float2 safeBorder = min(uv, 1.0 - uv) - abs(halfMotion);
    float edgeConfidence = smoothstep(0.0, 0.014, min(safeBorder.x, safeBorder.y));
    if (edgeConfidence <= 0.0) {
        output.write(realColor, pixel);
        return;
    }
    float2 radius = clamp(abs(displacement) * 0.45 + 6.0, 6.0, 36.0) / depthSize;
    // Keep near-foreground occlusions and the held item from the real frame.
    // Camera-only vectors can't describe their independent motion or cutouts.
    float closest = max(readDepth(depth, nearest, uv), readDepth(previousDepth, nearest, uv));
    if (closest >= 0.017) {
        output.write(realColor, pixel);
        return;
    }
    const float2 neighbors[] = {float2(-1, -1), float2(1, -1), float2(-1, 1), float2(1, 1)};
    for (uint i = 0; i < 4; ++i) {
        float2 point = uv + neighbors[i] * radius;
        closest = max(closest, max(readDepth(depth, nearest, point), readDepth(previousDepth, nearest, point)));
    }
    if (closest >= 0.017) {
        output.write(realColor, pixel);
        return;
    }
    constexpr sampler linearSampler(coord::normalized, address::clamp_to_edge, filter::linear);
    float2 nowUv = uv - halfMotion;
    float2 previousUv = uv + halfMotion;
    float3 nowColor = currentScene.sample(linearSampler, nowUv).rgb;
    float3 previousColor = previousScene.sample(linearSampler, previousUv).rgb;
    float4 generatedColor = generated.read(pixel);
    float3 mismatch = abs(nowColor - previousColor);
    float3 excess = max(generatedColor.rgb - max(nowColor, previousColor),
                        min(nowColor, previousColor) - generatedColor.rgb);
    float difference = max(max(mismatch.r, mismatch.g), mismatch.b);
    float overshoot = max(max(excess.r, excess.g), excess.b);
    float correspondence = 1.0 - smoothstep(0.065, 0.19, difference);
    float colorConfidence = 1.0 - smoothstep(0.020, 0.11, overshoot);
    float depthConfidence = 1.0 - smoothstep(0.010, 0.017, closest);
    float confidence = min(min(edgeConfidence, correspondence), min(colorConfidence, depthConfidence));
    output.write(mix(realColor, generatedColor, confidence), pixel);
}

kernel void resolveInterpolation(texture2d<float, access::read> generated [[texture(0)]],
                                 texture2d<float, access::read> real [[texture(1)]],
                                 texture2d<float, access::sample> depth [[texture(2)]],
                                 texture2d<float, access::sample> previousDepth [[texture(3)]],
                                 texture2d<float, access::sample> motion [[texture(4)]],
                                 texture2d<float, access::write> output [[texture(5)]],
                                 texture2d<float, access::sample> currentScene [[texture(6)]],
                                 texture2d<float, access::sample> previousScene [[texture(7)]],
                                 constant uint &marker [[buffer(0)]],
                                 uint2 pixel [[thread_position_in_grid]]) {
    resolveFrame(generated, real, depth, previousDepth, motion, output, currentScene, previousScene, marker, pixel);
}

kernel void resolveNativeDepth(texture2d<float, access::read> generated [[texture(0)]],
                               texture2d<float, access::read> real [[texture(1)]],
                               depth2d<float, access::sample> depth [[texture(2)]],
                               depth2d<float, access::sample> previousDepth [[texture(3)]],
                               texture2d<float, access::sample> motion [[texture(4)]],
                               texture2d<float, access::write> output [[texture(5)]],
                               texture2d<float, access::sample> currentScene [[texture(6)]],
                               texture2d<float, access::sample> previousScene [[texture(7)]],
                               constant uint &marker [[buffer(0)]],
                               uint2 pixel [[thread_position_in_grid]]) {
    resolveFrame(generated, real, depth, previousDepth, motion, output, currentScene, previousScene, marker, pixel);
}
)metal";

bool completed(id<MTLCommandBuffer> commands) {
    if (!commands) return false;
    [commands commit];
    [commands waitUntilCompleted];
    if (commands.status == MTLCommandBufferStatusCompleted) return true;
    NSLog(@"MetalFX command buffer: %@", commands.error);
    return false;
}

void copyTexture(id<MTLCommandBuffer> commands, id<MTLTexture> src, id<MTLTexture> dst) {
    id<MTLBlitCommandEncoder> blit = [commands blitCommandEncoder];
    [blit copyFromTexture:src sourceSlice:0 sourceLevel:0 sourceOrigin:MTLOriginMake(0, 0, 0)
               sourceSize:MTLSizeMake(dst.width, dst.height, 1)
                toTexture:dst destinationSlice:0 destinationLevel:0 destinationOrigin:MTLOriginMake(0, 0, 0)];
    [blit endEncoding];
}

void dispatch(id<MTLComputeCommandEncoder> compute, NSUInteger width, NSUInteger height) {
    [compute dispatchThreads:MTLSizeMake(width, height, 1) threadsPerThreadgroup:MTLSizeMake(16, 8, 1)];
    [compute endEncoding];
}

struct Effects {
    // Minecraft uses reversed depth. VulkanMod supplies conventional depth.
    // Specialize the Metal library for this renderer before compiling its kernels.
    bool forwardDepth = false;
    id<MTLTexture> legacyScenes[2], legacyScaled, legacyGenerated;
    int legacyIndex = 0;
    struct Metal4Timing {
        std::atomic<bool> ready{false};
        std::atomic<CFTimeInterval> submittedAt{0};
        CFTimeInterval start = 0, end = 0;
        int offsetUs = 0;
        bool ok = false;
    };

    using ExportTexture = void *(*)(uint64_t);
    using SignalVulkan = bool (*)(uint64_t, void *, uint64_t);
    void *driver = nullptr;
    ExportTexture exportTexture = nullptr;
    SignalVulkan signalVulkan = nullptr;
    SignalVulkan traceVulkan = nullptr;
    void (*traceVulkanFrame)(bool) = nullptr;
    void (*schedulePresent)(unsigned, double) = nullptr;
    uint64_t (*displayed)(unsigned) = nullptr;
    id<MTLDevice> device;
    id<MTLCommandQueue> queue;
    dispatch_queue_t encodingQueue;
    dispatch_group_t deferredSubmissions = dispatch_group_create();
    std::atomic<bool> encodingInProgress{false};
    id<MTLSharedEvent> asyncInputs;
    id<MTLSharedEvent> asyncStages;
    id<MTLSharedEvent> vulkanLeadEvent;
    uint64_t leadImage = 0, leadValue = 0;
    unsigned leadSubmissions = 0;
    id<MTLCommandBuffer> asyncPending;
    id<MTLCommandBuffer> asyncPreparation, asyncInterpolation;
    id<MTLCommandBuffer> earlyMotion, asyncEarlyMotion;
    id<MTLTexture> earlyMotionSource, earlyMotionDestination;
    id<MTLSharedEvent> earlyMotionEvent;
    uint64_t earlyMotionValue = 0;
    int earlyMotionSlot = -1;
    std::shared_ptr<Metal4Timing> asyncMetal4Timing;
    CFTimeInterval asyncSubmittedAt = 0;
    CFTimeInterval asyncEncodingStartedAt = 0;
    uint64_t asyncTraceJob = 0;
    uint64_t asyncValue = 0;
    bool asyncSucceeded = false;
    bool asyncProducedOutput = false;
    bool asyncProfiling = false;
    double asyncGpuMs = 0;
    unsigned asyncSamples = 0;
    double asyncPrepMs = 0, asyncEffectMs = 0, asyncResolveMs = 0, asyncGapsMs = 0, asyncQueueMs = 0, asyncEncodeMs = 0;
    double asyncSubmitOffsetMs = 0;
    double asyncEarlyMotionMs = 0;
    int asyncStageOffset = 0;
    unsigned asyncStageSamples = 0;
    id<MTLComputePipelineState> convert;
    id<MTLComputePipelineState> downsample;
    id<MTLTexture> downsampled;
    id<MTLComputePipelineState> sceneInputs;
    id<MTLComputePipelineState> motionFromScene;
    id<MTLComputePipelineState> sceneDepth;
    id<MTLComputePipelineState> resolve;
    id<MTLComputePipelineState> resolveDepth;
    id<MTLFXSpatialScaler> spatial;
    id<MTLTexture> upscaled;
    id<MTLFXFrameInterpolatorBase> fg;
    id<MTL4Compiler> fxCompiler;
    id<MTL4CommandQueue> fxQueue4;
    id<MTL4CommandAllocator> fxAllocator4;
    id<MTLResidencySet> fxResidency;
    bool metal4Interpolator = false;
    id<MTLTexture> scene[2];
    id<MTLTexture> depth[2];
    id<MTLTexture> motion, hud, interpolated, presentation;
    id<MTLTexture> stationaryMotion;
    id<MTLTexture> auxiliaryDepth, auxiliaryMotion;
    bool directInputs = false;
    bool directInterpolatorDepth = false;
    MTLPixelFormat preferredDepthFormat = MTLPixelFormatInvalid;
    MTLPixelFormat sceneFormat = MTLPixelFormatInvalid, uiFormat = MTLPixelFormatInvalid;
    simd_float4x4 transforms[4];
    int history = 0, slot = 0;
    float delta = 0, fov = 0;
    unsigned profileCount = 0;
    bool loggedWritableOutput = false;
    bool loggedNativeDepth = false;
    bool loggedInterpolatorDepth = false;
    bool loggedStationaryMotion = false;
    int asyncInputMode = 0, sampledInputMode = -1;
    bool asyncReusedMotion = false;
    unsigned motionReuseSamples = 0;
    double inputProfileMs = 0, interpolateProfileMs = 0, resolveProfileMs = 0;

    ~Effects() { if (driver) dlclose(driver); }

    bool initialize(const char *driverPath) {
        driver = dlopen(driverPath, RTLD_NOLOAD | RTLD_LOCAL);
        if (!driver) return false;
        exportTexture = reinterpret_cast<ExportTexture>(dlsym(driver, "kk_iterationrp_metal_texture"));
        signalVulkan = reinterpret_cast<SignalVulkan>(dlsym(driver, "kk_metalfx_signal_vulkan_queue"));
        traceVulkan = reinterpret_cast<SignalVulkan>(dlsym(driver, "kk_metalfx_trace_vulkan_queue"));
        traceVulkanFrame = reinterpret_cast<decltype(traceVulkanFrame)>(dlsym(driver, "kk_metalfx_trace_vulkan_frame"));
        schedulePresent = reinterpret_cast<decltype(schedulePresent)>(dlsym(driver, "kk_iterationrp_schedule_present"));
        displayed = reinterpret_cast<decltype(displayed)>(dlsym(driver, "kk_iterationrp_displayed"));
        return exportTexture && schedulePresent && displayed;
    }

    bool asyncReady() {
        if (encodingInProgress.load(std::memory_order_acquire)) return false;
        if (!asyncPending) return true;
        if (asyncPending.status < MTLCommandBufferStatusCompleted) return false;
        if (asyncMetal4Timing && !asyncMetal4Timing->ready.load(std::memory_order_acquire)) return false;
        asyncSucceeded = asyncPending.status == MTLCommandBufferStatusCompleted;
        if (asyncPreparation) asyncSucceeded &= asyncPreparation.status == MTLCommandBufferStatusCompleted;
        if (asyncEarlyMotion) asyncSucceeded &= asyncEarlyMotion.status == MTLCommandBufferStatusCompleted;
        if (asyncInterpolation) asyncSucceeded &= asyncInterpolation.status == MTLCommandBufferStatusCompleted;
        if (asyncMetal4Timing) asyncSucceeded &= asyncMetal4Timing->ok;
        if (!asyncSucceeded) {
            NSLog(@"MetalFX asynchronous diagnostic: %@", asyncPending.error);
        } else if (asyncProfiling || getenv("METALFX_PRESENT_TRACE")) {
            CFTimeInterval start = asyncPreparation ? asyncPreparation.GPUStartTime : asyncPending.GPUStartTime;
            CFTimeInterval end = asyncPending.GPUEndTime;
            asyncGpuMs += (end - start) * 1000;
            if (asyncPreparation && (asyncInterpolation || asyncMetal4Timing)) {
                CFTimeInterval fxStart = asyncInterpolation ? asyncInterpolation.GPUStartTime : asyncMetal4Timing->start;
                CFTimeInterval fxEnd = asyncInterpolation ? asyncInterpolation.GPUEndTime : asyncMetal4Timing->end;
                double prep = (asyncPreparation.GPUEndTime - start) * 1000;
                double fx = (fxEnd - fxStart) * 1000;
                double resolve = (end - asyncPending.GPUStartTime) * 1000;
                const int offset = asyncMetal4Timing ? asyncMetal4Timing->offsetUs : 0;
                const double submitOffset = asyncMetal4Timing
                    ? (asyncMetal4Timing->submittedAt.load(std::memory_order_relaxed) - asyncPreparation.GPUEndTime) * 1000
                    : 0;
                if (offset != asyncStageOffset || asyncInputMode != sampledInputMode) {
                    asyncStageOffset = offset;
                    sampledInputMode = asyncInputMode;
                    asyncStageSamples = 0;
                    motionReuseSamples = 0;
                    asyncPrepMs = asyncEffectMs = asyncResolveMs = asyncGapsMs = asyncQueueMs = asyncEncodeMs = asyncSubmitOffsetMs = 0;
                    asyncEarlyMotionMs = 0;
                }
                asyncPrepMs += prep;
                asyncEffectMs += fx;
                asyncResolveMs += resolve;
                asyncGapsMs += (end - start) * 1000 - prep - fx - resolve;
                asyncQueueMs += (start - asyncSubmittedAt) * 1000;
                asyncEncodeMs += (asyncSubmittedAt - asyncEncodingStartedAt) * 1000;
                asyncSubmitOffsetMs += submitOffset;
                motionReuseSamples += asyncReusedMotion;
                if (asyncEarlyMotion) asyncEarlyMotionMs += (asyncEarlyMotion.GPUEndTime - asyncEarlyMotion.GPUStartTime) * 1000;
                if (asyncTraceJob) {
                    fprintf(stderr, "METALFX TIMELINE FX api=%s job=%llu cpu=%.9f prep=%.9f:%.9f fx=%.9f:%.9f out=%.9f:%.9f\n",
                            asyncMetal4Timing ? "Metal4" : "Metal3", (unsigned long long)asyncTraceJob, asyncSubmittedAt,
                            start, asyncPreparation.GPUEndTime, fxStart, fxEnd, asyncPending.GPUStartTime, end);
                    fprintf(stderr, "METALFX TIMELINE OFFSET job=%llu requestedUs=%d actualMs=%.3f\n",
                            (unsigned long long)asyncTraceJob, offset, submitOffset);
                }
                if (++asyncStageSamples == 48) {
                    NSLog(@"METALFX STAGES api=%s offsetUs=%d preparation=%.3fms interpolation=%.3fms resolve=%.3fms between=%.3fms submitToPrep=%.3fms hostEncode=%.3fms fxCommitOffset=%.3fms earlyMotion=%.3fms inputMode=%d reusedMotion=%u/48",
                          asyncMetal4Timing ? "Metal4" : "Metal3", offset, asyncPrepMs / asyncStageSamples, asyncEffectMs / asyncStageSamples,
                          asyncResolveMs / asyncStageSamples, asyncGapsMs / asyncStageSamples, asyncQueueMs / asyncStageSamples,
                          asyncEncodeMs / asyncStageSamples, asyncSubmitOffsetMs / asyncStageSamples,
                          asyncEarlyMotionMs / asyncStageSamples, asyncInputMode, motionReuseSamples);
                    asyncStageSamples = 0;
                    asyncPrepMs = asyncEffectMs = asyncResolveMs = asyncGapsMs = asyncQueueMs = asyncEncodeMs = asyncSubmitOffsetMs = 0;
                    asyncEarlyMotionMs = 0;
                    motionReuseSamples = 0;
                }
            }
            if (++asyncSamples == 60) {
                NSLog(@"METALFX ASYNC GPU pipeline=%.3fms", asyncGpuMs / asyncSamples);
                asyncSamples = 0;
                asyncGpuMs = 0;
            }
        }
        asyncPending = nil;
        asyncPreparation = nil;
        asyncInterpolation = nil;
        asyncEarlyMotion = nil;
        asyncMetal4Timing.reset();
        asyncTraceJob = 0;
        return true;
    }

    id<MTLTexture> texture(jlong image) {
        return (__bridge id<MTLTexture>)exportTexture(static_cast<uint64_t>(image));
    }

    bool setDevice(id<MTLDevice> actual) {
        if (queue) return device == actual;
        device = actual;
        if (!device) return false;
        NSError *error = nil;
        NSString *source = [NSString stringWithUTF8String:computeSource];
        if (forwardDepth) source = [@"#define VULKANMOD_FORWARD_Z 1\n" stringByAppendingString:source];
        auto lib = [device newLibraryWithSource:source options:nil error:&error];
        if (!lib) {
            NSLog(@"MetalFX shader: %@", error);
            return false;
        }
        convert = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"convert"] error:&error];
        downsample = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"downsample"] error:&error];
        sceneInputs = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"sceneInputs"] error:&error];
        motionFromScene = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"motionFromScene"] error:&error];
        sceneDepth = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"sceneDepth"] error:&error];
        resolve = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"resolveInterpolation"] error:&error];
        resolveDepth = [device newComputePipelineStateWithFunction:[lib newFunctionWithName:@"resolveNativeDepth"] error:&error];
        queue = [device newCommandQueue];
        if (!convert || !downsample || !sceneInputs || !motionFromScene || !sceneDepth || !resolve || !resolveDepth || !queue) {
            NSLog(@"MetalFX pipeline: %@", error);
            return false;
        }
        return true;
    }

    id<MTLTexture> allocate(MTLPixelFormat format, NSUInteger width, NSUInteger height, MTLTextureUsage usage) {
        auto desc = [MTLTextureDescriptor texture2DDescriptorWithPixelFormat:format width:width height:height mipmapped:NO];
        desc.storageMode = MTLStorageModePrivate;
        desc.usage = usage;
        return [device newTextureWithDescriptor:desc];
    }

    void convertTexture(id<MTLCommandBuffer> commands, id<MTLTexture> src, id<MTLTexture> dst) {
        auto enc = [commands computeCommandEncoder];
        [enc setComputePipelineState:convert];
        [enc setTexture:src atIndex:0];
        [enc setTexture:dst atIndex:1];
        dispatch(enc, dst.width, dst.height);
    }

    bool scale(id<MTLTexture> src, id<MTLTexture> dst) {
        if (!src || !dst || src.pixelFormat != dst.pixelFormat || !setDevice(src.device)) return false;
        if (src.width > dst.width || src.height > dst.height) {
            if (!downsampled || downsampled.width != dst.width || downsampled.height != dst.height ||
                downsampled.pixelFormat != dst.pixelFormat)
                downsampled = allocate(dst.pixelFormat, dst.width, dst.height, MTLTextureUsageShaderWrite);
            if (!downsampled) return false;
            auto commands = [queue commandBuffer];
            auto enc = [commands computeCommandEncoder];
            [enc setComputePipelineState:downsample];
            [enc setTexture:src atIndex:0];
            [enc setTexture:downsampled atIndex:1];
            dispatch(enc, dst.width, dst.height);
            copyTexture(commands, downsampled, dst);
            return completed(commands);
        }
        if (!spatial || spatial.inputWidth != src.width || spatial.inputHeight != src.height ||
            spatial.outputWidth != dst.width || spatial.outputHeight != dst.height ||
            spatial.colorTextureFormat != src.pixelFormat) {
            auto desc = [MTLFXSpatialScalerDescriptor new];
            desc.inputWidth = src.width;
            desc.inputHeight = src.height;
            desc.outputWidth = dst.width;
            desc.outputHeight = dst.height;
            desc.colorTextureFormat = desc.outputTextureFormat = src.pixelFormat;
            desc.colorProcessingMode = MTLFXSpatialScalerColorProcessingModePerceptual;
            spatial = [desc newSpatialScalerWithDevice:device];
            if (!spatial) return false;
            upscaled = allocate(desc.outputTextureFormat, dst.width, dst.height, spatial.outputTextureUsage);
            if (!upscaled) return false;
        }
        spatial.inputContentWidth = src.width;
        spatial.inputContentHeight = src.height;
        spatial.colorTexture = src;
        spatial.outputTexture = upscaled;
        auto commands = [queue commandBuffer];
        [spatial encodeToCommandBuffer:commands];
        copyTexture(commands, upscaled, dst);
        bool success = completed(commands);
        spatial.colorTexture = nil;
        return success;
    }

    bool fallback(id<MTLTexture> src, id<MTLTexture> dst) {
        if (!src || !dst || !setDevice(src.device)) return false;
        auto temporary = allocate(dst.pixelFormat, dst.width, dst.height, MTLTextureUsageShaderWrite);
        if (!temporary) return false;
        auto commands = [queue commandBuffer];
        convertTexture(commands, src, temporary);
        copyTexture(commands, temporary, dst);
        return completed(commands);
    }

    id<MTLFXFrameInterpolatorBase> makeInterpolator(MTLFXFrameInterpolatorDescriptor *desc, bool useMetal4) {
        if (!useMetal4) return [desc newFrameInterpolatorWithDevice:device];
        if (@available(macOS 26.0, *)) {
            if (![MTLFXFrameInterpolatorDescriptor supportsMetal4FX:device]) return nil;
            if (!fxCompiler) {
                NSError *error = nil;
                fxCompiler = [device newCompilerWithDescriptor:[MTL4CompilerDescriptor new] error:&error];
                fxQueue4 = [device newMTL4CommandQueue];
                fxAllocator4 = [device newCommandAllocator];
                fxResidency = [device newResidencySetWithDescriptor:[MTLResidencySetDescriptor new] error:&error];
            }
            if (fxCompiler && fxQueue4 && fxAllocator4 && fxResidency)
                return [desc newFrameInterpolatorWithDevice:device compiler:fxCompiler];
        }
        return nil;
    }

    bool resizeFrameGeneration(id<MTLTexture> color, id<MTLTexture> z, id<MTLTexture> full,
                               bool halfAuxiliary, bool useMetal4, bool rawDepthRequested) {
        // Keep the frame generator within a 2:1 input-to-output range.
        // The reprojection pass samples the original depth at the matching UV.
        auto resolveWidth = std::clamp(z.width, (color.width + 1) / 2, color.width);
        auto resolveHeight = std::clamp(z.height, (color.height + 1) / 2, color.height);
        auto inputWidth = halfAuxiliary ? (color.width + 1) / 2 : resolveWidth;
        auto inputHeight = halfAuxiliary ? (color.height + 1) / 2 : resolveHeight;
        const auto preferredDepth = rawDepthRequested && !halfAuxiliary
            && z.pixelFormat == MTLPixelFormatDepth32Float && z.width == inputWidth && z.height == inputHeight
            ? z.pixelFormat : depthFormat;
        if (fg && fg.inputWidth == inputWidth && fg.inputHeight == inputHeight &&
            fg.outputWidth == color.width && fg.outputHeight == color.height &&
            depth[0].width == resolveWidth && depth[0].height == resolveHeight &&
            sceneFormat == color.pixelFormat && uiFormat == full.pixelFormat && metal4Interpolator == useMetal4
            && preferredDepthFormat == preferredDepth) return true;
        if (![MTLFXFrameInterpolatorDescriptor supportsDevice:device]) return false;
        auto desc = [MTLFXFrameInterpolatorDescriptor new];
        desc.inputWidth = inputWidth;
        desc.inputHeight = inputHeight;
        desc.outputWidth = color.width;
        desc.outputHeight = color.height;
        sceneFormat = color.pixelFormat;
        uiFormat = full.pixelFormat;
        metal4Interpolator = useMetal4;
        preferredDepthFormat = preferredDepth;
        asyncStageSamples = 0;
        asyncPrepMs = asyncEffectMs = asyncResolveMs = asyncGapsMs = asyncQueueMs = asyncEncodeMs = asyncSubmitOffsetMs = 0;
        desc.outputTextureFormat = frameFormat;
        desc.depthTextureFormat = preferredDepth;
        desc.motionTextureFormat = motionFormat;
        // RGBA/BGRA UNorm differ only in channel packing. If MetalFX can
        // read the original textures, keep their exact values without a copy.
        auto configureColor = [&] {
            directInputs = false;
            if (isUnormColor(sceneFormat) && isUnormColor(uiFormat)) {
                desc.colorTextureFormat = sceneFormat;
                desc.uiTextureFormat = uiFormat;
                fg = makeInterpolator(desc, useMetal4);
                directInputs = fg && (color.usage & fg.colorTextureUsage) == fg.colorTextureUsage &&
                        (full.usage & fg.uiTextureUsage) == fg.uiTextureUsage;
            }
            if (!directInputs) {
                desc.colorTextureFormat = desc.uiTextureFormat = frameFormat;
                fg = makeInterpolator(desc, useMetal4);
            }
        };
        configureColor();
        directInterpolatorDepth = preferredDepth != depthFormat && fg && (z.usage & fg.depthTextureUsage) == fg.depthTextureUsage;
        if (preferredDepth != depthFormat && !directInterpolatorDepth) {
            desc.depthTextureFormat = depthFormat;
            configureColor();
        }
        if (!fg) return false;
        stationaryMotion = nil;
        for (auto &frame : scene) {
            frame = directInputs ? nil : allocate(frameFormat, color.width, color.height,
                                                  fg.colorTextureUsage | MTLTextureUsageShaderWrite);
        }
        hud = directInputs ? nil : allocate(frameFormat, color.width, color.height,
                                            fg.uiTextureUsage | MTLTextureUsageShaderWrite);
        for (auto &frameDepth : depth)
            frameDepth = allocate(depthFormat, resolveWidth, resolveHeight,
                                  fg.depthTextureUsage | MTLTextureUsageShaderRead | MTLTextureUsageShaderWrite);
        motion = allocate(motionFormat, resolveWidth, resolveHeight, fg.motionTextureUsage | MTLTextureUsageShaderRead | MTLTextureUsageShaderWrite);
        const bool separateAuxiliary = inputWidth != resolveWidth || inputHeight != resolveHeight;
        auxiliaryDepth = separateAuxiliary ? allocate(depthFormat, inputWidth, inputHeight,
                fg.depthTextureUsage | MTLTextureUsageShaderWrite) : nil;
        auxiliaryMotion = separateAuxiliary ? allocate(motionFormat, inputWidth, inputHeight,
                fg.motionTextureUsage | MTLTextureUsageShaderWrite) : nil;
        interpolated = allocate(frameFormat, color.width, color.height, fg.outputTextureUsage | MTLTextureUsageShaderRead);
        fg.uiTextureComposited = YES;
        fg.depthReversed = YES;
        fg.motionVectorScaleX = fg.motionVectorScaleY = 1;
        fg.aspectRatio = float(color.width) / color.height;
        history = 0;
        slot = 0;
        return (directInputs || (scene[0] && scene[1] && hud)) && depth[0] && depth[1] && motion && interpolated &&
                (!separateAuxiliary || (auxiliaryDepth && auxiliaryMotion));
    }

    id<MTL4CommandBuffer> encodeMetal4Interpolator() {
        if (@available(macOS 26.0, *)) {
            id<MTL4CommandBuffer> commands = [device newCommandBuffer];
            if (!commands) return nil;
            [fxAllocator4 reset];
            [fxResidency removeAllAllocations];
            id<MTLAllocation> resources[] = {fg.colorTexture, fg.prevColorTexture, fg.depthTexture, fg.motionTexture,
                                             fg.uiTexture, fg.outputTexture};
            [fxResidency addAllocations:resources count:sizeof(resources) / sizeof(*resources)];
            [fxResidency commit];
            [commands beginCommandBufferWithAllocator:fxAllocator4];
            [commands useResidencySet:fxResidency];
            [(id<MTL4FXFrameInterpolator>)fg encodeToCommandBuffer:commands];
            [commands endCommandBuffer];
            return commands;
        }
        return nil;
    }

    bool executeMetal4Interpolator(double &milliseconds) {
        if (@available(macOS 26.0, *)) {
            id<MTL4CommandBuffer> commands = encodeMetal4Interpolator();
            if (!commands) return false;
            dispatch_semaphore_t done = dispatch_semaphore_create(0);
            __block double elapsed = 0;
            __block BOOL succeeded = NO;
            auto options = [MTL4CommitOptions new];
            [options addFeedbackHandler:^(id<MTL4CommitFeedback> feedback) {
                elapsed = (feedback.GPUEndTime - feedback.GPUStartTime) * 1000;
                succeeded = feedback.error == nil;
                if (!succeeded) NSLog(@"MetalFX Metal 4 interpolation: %@", feedback.error);
                dispatch_semaphore_signal(done);
            }];
            [fxQueue4 commit:&commands count:1 options:options];
            if (dispatch_semaphore_wait(done, dispatch_time(DISPATCH_TIME_NOW, 5 * NSEC_PER_SEC))) return false;
            milliseconds = elapsed;
            return succeeded;
        }
        return false;
    }

    void encodeDepthAndMotion(id<MTLCommandBuffer> commands, id<MTLTexture> z,
                              id<MTLTexture> outputDepth, id<MTLTexture> outputMotion) {
        auto enc = [commands computeCommandEncoder];
        [enc setComputePipelineState:sceneInputs];
        [enc setTexture:z atIndex:0];
        [enc setTexture:outputDepth atIndex:1];
        [enc setTexture:outputMotion atIndex:2];
        [enc setBytes:transforms length:sizeof(transforms) atIndex:0];
        dispatch(enc, outputDepth.width, outputDepth.height);
    }

    id<MTLTexture> getStationaryMotion(id<MTLCommandBuffer> commands) {
        if (stationaryMotion) return stationaryMotion;
        auto zero = allocate(motionFormat, motion.width, motion.height, fg.motionTextureUsage |
                             MTLTextureUsageShaderRead | MTLTextureUsageRenderTarget);
        if (!zero) return nil;
        auto pass = [MTLRenderPassDescriptor renderPassDescriptor];
        pass.colorAttachments[0].texture = zero;
        pass.colorAttachments[0].loadAction = MTLLoadActionClear;
        pass.colorAttachments[0].storeAction = MTLStoreActionStore;
        pass.colorAttachments[0].clearColor = MTLClearColorMake(0, 0, 0, 0);
        auto encoder = [commands renderCommandEncoderWithDescriptor:pass];
        if (!encoder) return nil;
        [encoder endEncoding];
        stationaryMotion = zero;
        return zero;
    }

    bool submitEarlyMotion(uint64_t image, const std::array<simd_float4x4, 4> &matrices) {
        if (!asyncReady() || !metal4Interpolator || !fg || !motion || auxiliaryDepth) return false;
        if (earlyMotion && earlyMotion.status < MTLCommandBufferStatusCompleted) return false;
        auto source = texture(image);
        if (!source || source.width != motion.width || source.height != motion.height) return false;
        if (!earlyMotionEvent) earlyMotionEvent = [device newSharedEvent];
        auto commands = [queue commandBuffer];
        if (!earlyMotionEvent || !commands || !signalVulkan ||
            !signalVulkan(image, (__bridge void *)earlyMotionEvent, ++earlyMotionValue)) return false;
        std::memcpy(transforms, matrices.data(), sizeof(transforms));
        [commands encodeWaitForEvent:earlyMotionEvent value:earlyMotionValue];
        encodeDepthAndMotion(commands, source, depth[slot], motion);
        earlyMotion = commands;
        earlyMotionSource = source;
        earlyMotionDestination = motion;
        earlyMotionSlot = slot;
        [commands commit];
        return true;
    }

    bool signalInput(uint64_t image, bool profile) {
        if (!asyncInputs) asyncInputs = [device newSharedEvent];
        ++asyncValue;
        bool trace = profile && traceVulkan && getenv("METALFX_GPU_OVERLAP") && asyncValue % 24 == 0;
        auto signal = trace ? traceVulkan : signalVulkan;
        if (!asyncInputs || !signal || !signal(image, (__bridge void *)asyncInputs, asyncValue)) return false;
        asyncTraceJob = trace ? asyncValue : 0;
        asyncSucceeded = false;
        asyncProducedOutput = false;
        return true;
    }

    void vulkanFrameSubmitted() {
        if (!leadSubmissions || --leadSubmissions) return;
        if (!signalVulkan(leadImage, (__bridge void *)vulkanLeadEvent, leadValue)) {
            vulkanLeadEvent.signaledValue = leadValue;
            NSLog(@"MetalFX could not attach the submission handoff to Vulkan");
        }
        leadImage = 0;
    }

    int enqueueInterpolation(id<MTLTexture> color, id<MTLTexture> z, id<MTLTexture> full, id<MTLTexture> dst,
                             id<MTLTexture> seedColor, id<MTLTexture> seedDepth,
                             const std::array<simd_float4x4, 4> &matrices,
                             bool reset, float dt, float fov, bool marker, bool eligible,
                             bool halfAuxiliary, bool useMetal4, bool reuseDepth, bool asyncProfile, int offsetUs, uint64_t asyncImage) {
        if (!asyncReady()) return 0;
        if (!color || !z || !full || !dst || !setDevice(color.device)) return -1;
        if (!encodingQueue) encodingQueue = dispatch_queue_create("mc.metalfx.encoding", DISPATCH_QUEUE_SERIAL);
        if (!encodingQueue || !signalInput(asyncImage, eligible && history >= 2 && asyncProfile)) return -1;
        encodingInProgress.store(true, std::memory_order_release);
        const auto copy = matrices;
        dispatch_async(encodingQueue, ^{
            @autoreleasepool {
                std::memcpy(transforms, copy.data(), sizeof(transforms));
                int result = interpolate(color, z, full, dst, seedColor, seedDepth, reset, dt, fov, marker, eligible,
                                         false, halfAuxiliary, useMetal4, reuseDepth, asyncProfile, offsetUs, 0, asyncImage, false, 0, false, true);
                if (result < 0) NSLog(@"MetalFX asynchronous encoding failed");
                encodingInProgress.store(false, std::memory_order_release);
            }
        });
        return 1;
    }

    void submitMetal4Frame(id<MTLCommandBuffer> inputs, id<MTL4CommandBuffer> encoded,
                           id<MTLCommandBuffer> output, int offsetUs, bool waitForVulkan) API_AVAILABLE(macos(26.0)) {
        auto timing = std::make_shared<Metal4Timing>();
        timing->offsetUs = waitForVulkan ? -static_cast<int>(leadSubmissions - 1) : offsetUs;
        auto options = [MTL4CommitOptions new];
        [options addFeedbackHandler:^(id<MTL4CommitFeedback> feedback) {
            timing->start = feedback.GPUStartTime;
            timing->end = feedback.GPUEndTime;
            timing->ok = feedback.error == nil;
            if (!timing->ok) NSLog(@"MetalFX Metal 4 asynchronous interpolation: %@", feedback.error);
            timing->ready.store(true, std::memory_order_release);
        }];
        const uint64_t finished = 2 * asyncValue;
        auto events = asyncStages;
        auto lead = waitForVulkan ? vulkanLeadEvent : nil;
        const uint64_t handoff = leadValue;
        auto fxQueue = fxQueue4;
        void (^submit)(void) = ^{
            @autoreleasepool {
                id<MTL4CommandBuffer> commands = encoded;
                [fxQueue waitForEvent:events value:finished - 1];
                if (lead) [fxQueue waitForEvent:lead value:handoff];
                timing->submittedAt.store(CACurrentMediaTime(), std::memory_order_relaxed);
                [fxQueue commit:&commands count:1 options:options];
                [fxQueue signalEvent:events value:finished];
                [output commit];
            }
        };
        asyncMetal4Timing = timing;
        if (offsetUs > 0) {
            auto group = deferredSubmissions;
            dispatch_group_enter(group);
            [inputs addCompletedHandler:^(id<MTLCommandBuffer> prepared) {
                if (prepared.status != MTLCommandBufferStatusCompleted) {
                    timing->ready.store(true, std::memory_order_release);
                    events.signaledValue = finished;
                    [output commit];
                    dispatch_group_leave(group);
                    return;
                }
                const CFTimeInterval target = prepared.GPUEndTime + offsetUs / 1e6;
                const auto remaining = static_cast<int64_t>(std::max(0.0, target - CACurrentMediaTime()) * NSEC_PER_SEC);
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, remaining),
                               dispatch_get_global_queue(QOS_CLASS_USER_INTERACTIVE, 0), ^{
                    submit();
                    dispatch_group_leave(group);
                });
            }];
        }
        [inputs commit];
        if (!offsetUs) submit();
    }

    int interpolate(id<MTLTexture> color, id<MTLTexture> z, id<MTLTexture> full, id<MTLTexture> dst,
                    id<MTLTexture> seedColor, id<MTLTexture> seedDepth, bool reset, float dt, float fieldOfView,
                    bool marker, bool eligible, bool profile, bool halfAuxiliary, bool useMetal4,
                    bool reuseDepth, bool asyncProfile, int offsetUs, unsigned vulkanLead, uint64_t asyncImage,
                    bool useEarlyMotion = false, int inputMode = 0, bool cameraStationary = false,
                    bool alreadySignaled = false) {
        CFTimeInterval encodingStartedAt = CACurrentMediaTime();
        if (!color || !z || !full || !dst || !setDevice(color.device) ||
                !resizeFrameGeneration(color, z, full, halfAuxiliary, useMetal4, inputMode > 0)) return -1;
        if (reset) history = 0;
        delta = dt;
        fov = fieldOfView;
        auto commands = [queue commandBuffer];
        if (!commands) return -1;
        if (asyncImage) {
            if (!alreadySignaled) {
                if (!asyncReady()) return 0;
                if (!signalInput(asyncImage, eligible && history >= 2 && asyncProfile)) return -1;
            }
            [commands encodeWaitForEvent:asyncInputs value:asyncValue];
        }
        const bool directDepth = (reuseDepth || directInterpolatorDepth) && seedColor && seedDepth && !reset &&
            (z.pixelFormat == MTLPixelFormatDepth32Float || z.pixelFormat == MTLPixelFormatDepth32Float_Stencil8) &&
            seedDepth.pixelFormat == z.pixelFormat && z.width == depth[slot].width && z.height == depth[slot].height &&
            z.width == seedDepth.width && z.height == seedDepth.height;
        if (seedColor && seedDepth && !reset) {
            if (directInputs) scene[slot ^ 1] = seedColor;
            else convertTexture(commands, seedColor, scene[slot ^ 1]);
            if (!directDepth) {
                auto seedEncoder = [commands computeCommandEncoder];
                auto seedOutput = depth[slot ^ 1];
                [seedEncoder setComputePipelineState:sceneDepth];
                [seedEncoder setTexture:seedDepth atIndex:0];
                [seedEncoder setTexture:seedOutput atIndex:1];
                dispatch(seedEncoder, seedOutput.width, seedOutput.height);
            }
        }
        if (directInputs) scene[slot] = color;
        else convertTexture(commands, color, scene[slot]);
        auto early = useEarlyMotion && useMetal4 && asyncImage && earlyMotionSource == z && earlyMotionDestination == motion && earlyMotionSlot == slot
            ? earlyMotion : nil;
        id<MTLTexture> motionForFrame = cameraStationary && inputMode >= 2 && directInterpolatorDepth && directDepth
            ? getStationaryMotion(commands) : nil;
        const bool cachedMotion = motionForFrame != nil;
        if (!motionForFrame) motionForFrame = motion;
        if (!early && !cachedMotion) {
            if (directInterpolatorDepth && directDepth) {
                auto enc = [commands computeCommandEncoder];
                [enc setComputePipelineState:motionFromScene];
                [enc setTexture:z atIndex:0];
                [enc setTexture:motion atIndex:1];
                [enc setBytes:transforms length:sizeof(transforms) atIndex:0];
                dispatch(enc, motion.width, motion.height);
            } else {
                encodeDepthAndMotion(commands, z, depth[slot], motion);
            }
        }
        earlyMotionSource = nil;
        earlyMotionDestination = nil;
        earlyMotionSlot = -1;
        if (!eligible && history >= 2) {
            // Keep the latest pair of real colors, but don't spend GPU time
            // synthesizing a frame that won't be displayed.
            slot ^= 1;
            return completed(commands) ? 0 : -1;
        }
        if (!directInputs) convertTexture(commands, full, hud);
        if (auxiliaryDepth) encodeDepthAndMotion(commands, z, auxiliaryDepth, auxiliaryMotion);
        const bool outputReady = history >= 2;
        profile &= outputReady && !asyncImage;
        asyncProfile &= outputReady && asyncImage;
        id<MTLCommandBuffer> inputs = commands;
        id<MTLCommandBuffer> effect = (profile || asyncProfile) && !useMetal4 ? [queue commandBuffer] : commands;
        id<MTLCommandBuffer> output = profile || asyncProfile || useMetal4 ? [queue commandBuffer] : commands;
        if (!effect || !output) return -1;
        fg.colorTexture = scene[slot];
        fg.prevColorTexture = scene[history ? slot ^ 1 : slot];
        fg.depthTexture = directInterpolatorDepth ? z : (auxiliaryDepth ?: depth[slot]);
        fg.motionTexture = auxiliaryMotion ?: motionForFrame;
        if (directInterpolatorDepth && !loggedInterpolatorDepth) {
            NSLog(@"MetalFX reads the Vulkan depth attachment directly (%lux%lu format=%lu usage=%lu)",
                  (unsigned long)z.width, (unsigned long)z.height, (unsigned long)z.pixelFormat, (unsigned long)z.usage);
            loggedInterpolatorDepth = true;
        }
        if (cachedMotion && !loggedStationaryMotion) {
            NSLog(@"MetalFX reuses the full-size zero-motion field for identical view-projection and camera position");
            loggedStationaryMotion = true;
        }
        fg.uiTexture = directInputs ? full : hud;
        fg.outputTexture = interpolated;
        fg.shouldResetHistory = history == 0;
        fg.deltaTime = delta;
        fg.fieldOfView = fov;
        fg.nearPlane = 0.05;
        fg.farPlane = 512;
        if (@available(macOS 27.0, *)) {
            fg.worldToViewMatrix = transforms[2];
            fg.viewToClipMatrix = transforms[3];
        }
        double metal4Ms = 0;
        id<MTL4CommandBuffer> encoded4 = nil;
        if (useMetal4) {
            if (asyncImage) {
                if (!asyncStages) asyncStages = [device newSharedEvent];
                encoded4 = encodeMetal4Interpolator();
                if (!asyncStages || !encoded4) return -1;
                [inputs encodeSignalEvent:asyncStages value:2 * asyncValue - 1];
                [output encodeWaitForEvent:asyncStages value:2 * asyncValue];
            } else if (!completed(inputs) || !executeMetal4Interpolator(metal4Ms)) {
                return -1;
            }
        } else {
            [(id<MTLFXFrameInterpolator>)fg encodeToCommandBuffer:effect];
        }
        if (outputReady) {
            id<MTLTexture> outputTexture = dst;
            if (!(dst.usage & MTLTextureUsageShaderWrite)) {
                if (!presentation || presentation.pixelFormat != dst.pixelFormat ||
                    presentation.width != dst.width || presentation.height != dst.height)
                    presentation = allocate(dst.pixelFormat, dst.width, dst.height, MTLTextureUsageShaderWrite);
                if (!presentation) return -1;
                outputTexture = presentation;
            } else if (!loggedWritableOutput) {
                NSLog(@"MetalFX resolving directly into Vulkan storage image (%lux%lu)",
                      (unsigned long)dst.width, (unsigned long)dst.height);
                loggedWritableOutput = true;
            }
            auto enc = [output computeCommandEncoder];
            uint32_t mark = marker;
            if (directDepth && !loggedNativeDepth) {
                NSLog(@"MetalFX anti-ghosting samples Vulkan depth directly");
                loggedNativeDepth = true;
            }
            [enc setComputePipelineState:directDepth ? resolveDepth : resolve];
            [enc setTexture:interpolated atIndex:0];
            [enc setTexture:full atIndex:1];
            [enc setTexture:directDepth ? z : depth[slot] atIndex:2];
            [enc setTexture:directDepth ? seedDepth : depth[slot ^ 1] atIndex:3];
            [enc setTexture:motionForFrame atIndex:4];
            [enc setTexture:outputTexture atIndex:5];
            [enc setTexture:scene[slot] atIndex:6];
            [enc setTexture:scene[slot ^ 1] atIndex:7];
            [enc setBytes:&mark length:sizeof(mark) atIndex:0];
            dispatch(enc, dst.width, dst.height);
            if (outputTexture != dst) copyTexture(output, outputTexture, dst);
        }
        if (profile) {
            if (!useMetal4) {
                [inputs commit];
                [effect commit];
            }
            if (!completed(output) || inputs.status != MTLCommandBufferStatusCompleted ||
                    effect.status != MTLCommandBufferStatusCompleted) return -1;
            if (++profileCount > 0) {
                inputProfileMs += (inputs.GPUEndTime - inputs.GPUStartTime) * 1000;
                interpolateProfileMs += useMetal4 ? metal4Ms : (effect.GPUEndTime - effect.GPUStartTime) * 1000;
                resolveProfileMs += (output.GPUEndTime - output.GPUStartTime) * 1000;
            }
            if (profileCount == 60) {
                NSLog(@"METALFX GPU input=%lux%lu output=%lux%lu preparation=%.3fms interpolation=%.3fms resolve=%.3fms directInputs=%d outputUsage=%lu",
                      (unsigned long)fg.inputWidth, (unsigned long)fg.inputHeight, (unsigned long)fg.outputWidth, (unsigned long)fg.outputHeight,
                      inputProfileMs / profileCount, interpolateProfileMs / profileCount, resolveProfileMs / profileCount, directInputs, (unsigned long)dst.usage);
                profileCount = 0;
                inputProfileMs = interpolateProfileMs = resolveProfileMs = 0;
            }
        } else if (asyncImage) {
            asyncSubmittedAt = CACurrentMediaTime();
            asyncEncodingStartedAt = encodingStartedAt;
            if (encoded4) {
                if (@available(macOS 26.0, *)) {
                    if (outputReady && vulkanLead && !vulkanLeadEvent) vulkanLeadEvent = [device newSharedEvent];
                    const bool waitForVulkan = outputReady && vulkanLead && vulkanLeadEvent;
                    if (waitForVulkan) {
                        leadImage = asyncImage;
                        leadValue = asyncValue;
                        // The first upcoming submission finishes the current frame.
                        leadSubmissions = vulkanLead + 1;
                    }
                    submitMetal4Frame(inputs, encoded4, output, outputReady ? offsetUs : 0, waitForVulkan);
                }
            } else if (asyncProfile) {
                [inputs commit];
                [effect commit];
                asyncInterpolation = effect;
            }
            if (encoded4 || asyncProfile) asyncPreparation = inputs;
            asyncEarlyMotion = early;
            asyncInputMode = inputMode;
            asyncReusedMotion = cachedMotion;
            asyncProfiling = asyncProfile;
            if (!encoded4) [output commit];
            asyncProducedOutput = outputReady;
            asyncPending = output;
        } else if (!completed(output)) return -1;
        ++history;
        slot ^= 1;
        return outputReady ? 1 : 0;
    }
};
}

extern "C" JNIEXPORT jlong JNICALL Java_metalfx_NativeMetalFx_create(JNIEnv *env, jclass, jstring path, jboolean forwardDepth) {
    if (!path) return 0;
    auto cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return 0;
    auto effects = new Effects;
    effects->forwardDepth = forwardDepth;
    bool available = effects->initialize(cpath);
    env->ReleaseStringUTFChars(path, cpath);
    if (available) return reinterpret_cast<jlong>(effects);
    delete effects;
    return 0;
}

extern "C" JNIEXPORT void JNICALL Java_metalfx_NativeMetalFx_destroy(JNIEnv *, jclass, jlong handle) {
    @autoreleasepool {
        auto effects = reinterpret_cast<Effects *>(handle);
        if (effects->leadSubmissions) effects->vulkanLeadEvent.signaledValue = effects->leadValue;
        if (effects->encodingQueue) dispatch_sync(effects->encodingQueue, ^{});
        dispatch_group_wait(effects->deferredSubmissions, DISPATCH_TIME_FOREVER);
        [effects->earlyMotion waitUntilCompleted];
        [effects->asyncPending waitUntilCompleted];
        delete effects;
    }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_asyncReady(JNIEnv *, jclass, jlong handle) {
    @autoreleasepool { return reinterpret_cast<Effects *>(handle)->asyncReady(); }
}

extern "C" JNIEXPORT void JNICALL Java_metalfx_NativeMetalFx_traceVulkanFrame(
        JNIEnv *, jclass, jlong handle, jboolean frame) {
    auto effects = reinterpret_cast<Effects *>(handle);
    if (effects->traceVulkanFrame) effects->traceVulkanFrame(frame);
}

extern "C" JNIEXPORT void JNICALL Java_metalfx_NativeMetalFx_vulkanFrameSubmitted(JNIEnv *, jclass, jlong handle) {
    @autoreleasepool { reinterpret_cast<Effects *>(handle)->vulkanFrameSubmitted(); }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_submitEarlyMotion(
        JNIEnv *env, jclass, jlong handle, jlong image, jfloatArray matrices) {
    @autoreleasepool {
        std::array<simd_float4x4, 4> input;
        env->GetFloatArrayRegion(matrices, 0, 64, reinterpret_cast<jfloat *>(input.data()));
        return !env->ExceptionCheck() && reinterpret_cast<Effects *>(handle)->submitEarlyMotion(image, input);
    }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_asyncOutputReady(JNIEnv *, jclass, jlong handle) {
    @autoreleasepool {
        auto effects = reinterpret_cast<Effects *>(handle);
        return effects->asyncReady() && effects->asyncSucceeded && effects->asyncProducedOutput;
    }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_rescale(
        JNIEnv *, jclass, jlong handle, jlong source, jlong output) {
    @autoreleasepool {
        auto effects = reinterpret_cast<Effects *>(handle);
        return effects->scale(effects->texture(source), effects->texture(output));
    }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_fallbackScale(
        JNIEnv *, jclass, jlong handle, jlong source, jlong output) {
    @autoreleasepool {
        auto effects = reinterpret_cast<Effects *>(handle);
        return effects->fallback(effects->texture(source), effects->texture(output));
    }
}

extern "C" JNIEXPORT jint JNICALL Java_metalfx_NativeMetalFx_interpolate(
        JNIEnv *env, jclass, jlong handle, jlong color, jlong depth, jlong composited, jlong output,
        jlong seedColor, jlong seedDepth, jfloatArray matrices, jboolean reset, jfloat delta, jfloat fov,
        jboolean marker, jboolean eligible, jboolean profile,
        jboolean halfAuxiliary, jboolean useMetal4, jboolean reuseDepth, jboolean asyncProfile, jboolean asyncEncoding,
        jint offsetUs, jint vulkanLead, jboolean earlyMotion, jint inputMode, jboolean cameraStationary, jboolean asynchronous) {
    @autoreleasepool {
        auto effects = reinterpret_cast<Effects *>(handle);
        std::array<simd_float4x4, 4> input;
        env->GetFloatArrayRegion(matrices, 0, 64, reinterpret_cast<jfloat *>(input.data()));
        if (env->ExceptionCheck()) return -1;
        if (asyncEncoding && asynchronous)
            return effects->enqueueInterpolation(effects->texture(color), effects->texture(depth), effects->texture(composited),
                    effects->texture(output), seedColor ? effects->texture(seedColor) : nil, seedDepth ? effects->texture(seedDepth) : nil,
                    input, reset, delta, fov, marker, eligible, halfAuxiliary, useMetal4, reuseDepth, asyncProfile, offsetUs, composited);
        if (!effects->asyncReady()) return 0;
        std::memcpy(effects->transforms, input.data(), sizeof(effects->transforms));
        return effects->interpolate(effects->texture(color), effects->texture(depth),
                effects->texture(composited), effects->texture(output), seedColor ? effects->texture(seedColor) : nil,
                seedDepth ? effects->texture(seedDepth) : nil, reset, delta, fov, marker, eligible, profile, halfAuxiliary,
                useMetal4, reuseDepth, asyncProfile, offsetUs, vulkanLead, asynchronous ? static_cast<uint64_t>(composited) : 0,
                earlyMotion, inputMode, cameraStationary);
    }
}

extern "C" JNIEXPORT void JNICALL Java_metalfx_NativeMetalFx_schedulePresent(
        JNIEnv *, jclass, jlong handle, jint kind, jdouble seconds) {
    reinterpret_cast<Effects *>(handle)->schedulePresent(static_cast<unsigned>(kind), seconds);
}

extern "C" JNIEXPORT jlong JNICALL Java_metalfx_NativeMetalFx_displayedFrames(
        JNIEnv *, jclass, jlong handle, jint index) {
    return static_cast<jlong>(reinterpret_cast<Effects *>(handle)->displayed(static_cast<unsigned>(index)));
}

extern "C" JNIEXPORT jint JNICALL Java_metalfx_NativeMetalFx_displayRefreshRate(
        JNIEnv *, jclass, jlong window) {
    @autoreleasepool {
        if (!window) return 0;
        NSWindow *nativeWindow = (__bridge NSWindow *)reinterpret_cast<void *>(window);
        return static_cast<jint>(nativeWindow.screen.maximumFramesPerSecond);
    }
}

extern "C" JNIEXPORT jboolean JNICALL Java_metalfx_NativeMetalFx_setVulkanEnvironment(
        JNIEnv *env, jclass, jstring icd) {
    auto path = env->GetStringUTFChars(icd, nullptr);
    if (!path) return false;
    bool ok = setenv("MTL_HUD_ENABLED", "1", 1) == 0 && setenv("VK_DRIVER_FILES", path, 1) == 0;
    env->ReleaseStringUTFChars(icd, path);
    return ok;
}

// Additional world composition entry points used only by VulkanMod clients.
#include "adapters/Interop.inc"
