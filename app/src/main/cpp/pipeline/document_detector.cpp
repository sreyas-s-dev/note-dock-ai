#include "document_detector.h"
#include <chrono>

namespace notedock {

DocumentDetector::DocumentDetector() {
    grayBuf.resize(320 * 240);
    binaryBuf.resize(320 * 240);
}

DetectionResult DocumentDetector::detect(const uint8_t* yPlane,
                                         int srcW, int srcH, int rowStride, int rotationDegrees) {
    auto startTime = std::chrono::high_resolution_clock::now();

    DetectionResult res;
    if (!yPlane || srcW <= 0 || srcH <= 0 || rowStride <= 0) {
        return res;
    }

    // 1. Image Preprocessing (orientation correction, Otsu thresholding, morphological filtering)
    int procW = 0, procH = 0;
    preprocessor.process(yPlane, srcW, srcH, rowStride, rotationDegrees, grayBuf, binaryBuf, procW, procH);

    // 2. Contour extraction and Convex Hull Quad fitting
    Quad2f rawQuad;
    float rawConf = 0.0f;
    bool found = quadExtractor.extract(binaryBuf.data(), procW, procH, rawQuad, rawConf);

    // 3. Sub-pixel gradient line fitting
    Quad2f refinedQuad = rawQuad;
    if (found) {
        lineFitter.refine(grayBuf.data(), procW, procH, rawQuad, refinedQuad);
    }

    // 4. Temporal filter (jitter elimination and confidence decay)
    Quad2f smoothedQuad;
    float smoothedConf = 0.0f;
    temporalFilter.update(found, refinedQuad, rawConf, smoothedQuad, smoothedConf);

    // 5. Corner classification (real vs viewport clipped borders)
    res.quad = smoothedQuad;
    res.boxConfidence = smoothedConf;
    res.clippingState = cornerClassifier.classify(smoothedQuad, smoothedConf, res.confidences);

    auto endTime = std::chrono::high_resolution_clock::now();
    res.latencyMs = std::chrono::duration<float, std::milli>(endTime - startTime).count();

    return res;
}

void DocumentDetector::reset() {
    temporalFilter.reset();
}

} // namespace notedock
