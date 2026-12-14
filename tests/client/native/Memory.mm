#import <Metal/Metal.h>
#include <jni.h>
#include <mach/mach.h>

extern "C" JNIEXPORT jlongArray JNICALL Java_check_Memory_bytes(JNIEnv *env, jclass) {
    @autoreleasepool {
        task_vm_info_data_t vm = {};
        mach_msg_type_number_t count = TASK_VM_INFO_COUNT;
        static id<MTLDevice> device = MTLCreateSystemDefaultDevice();
        if (!device || task_info(mach_task_self(), TASK_VM_INFO,
                                reinterpret_cast<task_info_t>(&vm), &count) != KERN_SUCCESS) {
            env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "Cannot sample game memory");
            return nullptr;
        }
        jlong values[] = {static_cast<jlong>(vm.phys_footprint), static_cast<jlong>(device.currentAllocatedSize)};
        jlongArray result = env->NewLongArray(2);
        if (result) env->SetLongArrayRegion(result, 0, 2, values);
        return result;
    }
}
