#include <jni.h>
#include <android/log.h>
#include <memory>
#include "pipeline/document_detector.h"

#define TAG "NoteDockVision"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static std::unique_ptr<notedock::DocumentDetector> g_detector = nullptr;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_notedock_scanner_vision_DocumentDetector_nativeInit(
        JNIEnv* /* env */,
        jobject /* this */) {
    g_detector = std::make_unique<notedock::DocumentDetector>();
    LOGI("NoteDock DocumentDetector native engine initialized successfully");
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_notedock_scanner_vision_DocumentDetector_nativeDetect(
        JNIEnv* env,
        jobject /* this */,
        jobject yPlaneDirectBuf,
        jint srcW,
        jint srcH,
        jint rowStride,
        jint rotationDegrees,
        jfloatArray outResult) {
    if (!g_detector || !yPlaneDirectBuf || !outResult) {
        return JNI_FALSE;
    }

    const uint8_t* yData = static_cast<const uint8_t*>(env->GetDirectBufferAddress(yPlaneDirectBuf));
    if (!yData) {
        return JNI_FALSE;
    }

    notedock::DetectionResult res = g_detector->detect(yData, srcW, srcH, rowStride, rotationDegrees);

    float outBuf[14];
    outBuf[0] = res.boxConfidence;

    // TL
    outBuf[1] = res.quad.tl.x;
    outBuf[2] = res.quad.tl.y;
    outBuf[3] = res.confidences[0];

    // TR
    outBuf[4] = res.quad.tr.x;
    outBuf[5] = res.quad.tr.y;
    outBuf[6] = res.confidences[1];

    // BR
    outBuf[7] = res.quad.br.x;
    outBuf[8] = res.quad.br.y;
    outBuf[9] = res.confidences[2];

    // BL
    outBuf[10] = res.quad.bl.x;
    outBuf[11] = res.quad.bl.y;
    outBuf[12] = res.confidences[3];

    // Clipping State
    outBuf[13] = static_cast<float>(res.clippingState);

    env->SetFloatArrayRegion(outResult, 0, 14, outBuf);

    static int frameCounter = 0;
    if (++frameCounter % 15 == 0) {
        LOGI("Vision CV Latency: %.2f ms | Conf: %.2f | State: %d | TL: (%.2f, %.2f) BR: (%.2f, %.2f) | Rot: %d",
             res.latencyMs, res.boxConfidence, static_cast<int>(res.clippingState),
             res.quad.tl.x, res.quad.tl.y, res.quad.br.x, res.quad.br.y, rotationDegrees);
    }

    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_notedock_scanner_vision_DocumentDetector_nativeReset(
        JNIEnv* /* env */,
        jobject /* this */) {
    if (g_detector) {
        g_detector->reset();
    }
}

JNIEXPORT void JNICALL
Java_com_notedock_scanner_vision_DocumentDetector_nativeRelease(
        JNIEnv* /* env */,
        jobject /* this */) {
    g_detector.reset();
    LOGI("NoteDock DocumentDetector released");
}

} // extern "C"
