#ifndef NOTEDOCK_DOCUMENT_DETECTOR_H
#define NOTEDOCK_DOCUMENT_DETECTOR_H

#include "geometry_utils.h"
#include "image_preprocess.h"
#include "contour_quad.h"
#include "line_fit.h"
#include "corner_classify.h"
#include "temporal_filter.h"
#include <cstdint>
#include <vector>

namespace notedock {

struct DetectionResult {
    Quad2f quad;
    float confidences[4] = {0.0f, 0.0f, 0.0f, 0.0f};
    float boxConfidence = 0.0f;
    ClippingState clippingState = STATE_NOT_FOUND;
    float latencyMs = 0.0f;
};

class DocumentDetector {
public:
    DocumentDetector();
    ~DocumentDetector() = default;

    DetectionResult detect(const uint8_t* yPlane,
                           int srcW, int srcH, int rowStride, int rotationDegrees);

    void reset();

private:
    ImagePreprocess preprocessor;
    ContourQuadExtractor quadExtractor;
    LineFitter lineFitter;
    CornerClassifier cornerClassifier;
    TemporalFilter temporalFilter;

    std::vector<uint8_t> grayBuf;
    std::vector<uint8_t> binaryBuf;
};

} // namespace notedock

#endif // NOTEDOCK_DOCUMENT_DETECTOR_H
