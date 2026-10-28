#include <jni.h>
#include <android/log.h>
#include <string>
#include <memory>
#include <vector>
#include <chrono>

#define TAG "MnnCornerJni"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

#ifdef HAVE_MNN
#include <MNN/Interpreter.hpp>
#include <MNN/Tensor.hpp>
#include <MNN/ImageProcess.hpp>

static std::shared_ptr<MNN::Interpreter> g_net = nullptr;
static MNN::Session* g_session = nullptr;
static MNN::Tensor* g_inputTensor = nullptr;
#endif

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_notedock_scanner_vision_MnnZeroCopyDetector_nativeInit(
        JNIEnv* env,
        jobject /* this */,
        jstring modelPathStr,
        jint numThreads) {
#ifdef HAVE_MNN
    const char* modelPath = env->GetStringUTFChars(modelPathStr, nullptr);
    if (!modelPath) return JNI_FALSE;

    g_net = std::shared_ptr<MNN::Interpreter>(MNN::Interpreter::createFromFile(modelPath));
    env->ReleaseStringUTFChars(modelPathStr, modelPath);

    if (!g_net) {
        LOGE("Failed to create MNN Interpreter from file");
        return JNI_FALSE;
    }

    MNN::ScheduleConfig config;
    config.type = MNN_FORWARD_CPU;
    config.numThread = numThreads > 0 ? numThreads : 2;

    MNN::BackendConfig backendConfig;
    backendConfig.precision = MNN::BackendConfig::Precision_Low; // INT8 / FP16 speedup
    backendConfig.power = MNN::BackendConfig::Power_High;
    config.backendConfig = &backendConfig;

    g_session = g_net->createSession(config);
    if (!g_session) {
        LOGE("Failed to create MNN Session");
        return JNI_FALSE;
    }

    g_inputTensor = g_net->getSessionInput(g_session, nullptr);
    LOGI("MNN Session created successfully on CPU with %d threads", config.numThread);
    return JNI_TRUE;
#else
    LOGI("Stub nativeInit called (MNN library not linked yet)");
    return JNI_TRUE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_notedock_scanner_vision_MnnZeroCopyDetector_nativeInitFromBuffer(
        JNIEnv* env,
        jobject /* this */,
        jbyteArray modelBytes,
        jint numThreads) {
#ifdef HAVE_MNN
    if (!modelBytes) return JNI_FALSE;
    jsize len = env->GetArrayLength(modelBytes);
    if (len <= 0) return JNI_FALSE;

    jbyte* bytes = env->GetByteArrayElements(modelBytes, nullptr);
    if (!bytes) return JNI_FALSE;

    g_net = std::shared_ptr<MNN::Interpreter>(MNN::Interpreter::createFromBuffer(bytes, static_cast<size_t>(len)));
    env->ReleaseByteArrayElements(modelBytes, bytes, JNI_ABORT);

    if (!g_net) {
        LOGE("Failed to create MNN Interpreter from buffer");
        return JNI_FALSE;
    }

    MNN::ScheduleConfig config;
    config.type = MNN_FORWARD_CPU;
    config.numThread = numThreads > 0 ? numThreads : 2;

    MNN::BackendConfig backendConfig;
    backendConfig.precision = MNN::BackendConfig::Precision_Low;
    backendConfig.power = MNN::BackendConfig::Power_High;
    config.backendConfig = &backendConfig;

    g_session = g_net->createSession(config);
    if (!g_session) {
        LOGE("Failed to create MNN Session from buffer");
        return JNI_FALSE;
    }

    g_inputTensor = g_net->getSessionInput(g_session, nullptr);
    LOGI("MNN Session created from buffer successfully on CPU with %d threads", config.numThread);
    return JNI_TRUE;
#else
    return JNI_TRUE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_notedock_scanner_vision_MnnZeroCopyDetector_nativeDetect(
        JNIEnv* env,
        jobject /* this */,
        jobject inputDirectBuf,
        jfloatArray outCorners) {
    if (!inputDirectBuf || !outCorners) return JNI_FALSE;

    void* inputData = env->GetDirectBufferAddress(inputDirectBuf);
    if (!inputData) return JNI_FALSE;

#ifdef HAVE_MNN
    if (!g_net || !g_session || !g_inputTensor) return JNI_FALSE;

    // Copy direct buffer data to host input tensor
    MNN::Tensor inputTensorUser(g_inputTensor, MNN::Tensor::TENSORFLOW);
    memcpy(inputTensorUser.host<float>(), inputData, 256 * 256 * 3 * sizeof(float));
    g_inputTensor->copyFromHostTensor(&inputTensorUser);

    // Run inference session
    auto start = std::chrono::high_resolution_clock::now();
    g_net->runSession(g_session);
    auto end = std::chrono::high_resolution_clock::now();
    double ms = std::chrono::duration<double, std::milli>(end - start).count();

    MNN::Tensor* outputTensor = g_net->getSessionOutput(g_session, nullptr);
    if (!outputTensor) return JNI_FALSE;

    MNN::Tensor outputUser(outputTensor, MNN::Tensor::TENSORFLOW);
    outputTensor->copyToHostTensor(&outputUser);

    float* resultData = outputUser.host<float>();

    static int frameLogCounter = 0;
    if (++frameLogCounter % 30 == 0) {
        LOGI("MNN 2-thread CPU inference latency: %.2f ms | BoxConf: %.2f | TL: (%.2f, %.2f)",
             ms, resultData[0], resultData[1], resultData[2]);
    }

    // Output tensor: [1, 13] -> [box_conf, x0, y0, c0, x1, y1, c1, x2, y2, c2, x3, y3, c3]
    env->SetFloatArrayRegion(outCorners, 0, 13, resultData);
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT void JNICALL
Java_com_notedock_scanner_vision_MnnZeroCopyDetector_nativeRelease(
        JNIEnv* /* env */,
        jobject /* this */) {
#ifdef HAVE_MNN
    if (g_net && g_session) {
        g_net->releaseSession(g_session);
        g_session = nullptr;
    }
    g_net = nullptr;
    g_inputTensor = nullptr;
    LOGI("MNN Session released");
#endif
}

} // extern "C"
