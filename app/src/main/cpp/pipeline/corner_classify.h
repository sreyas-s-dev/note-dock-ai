#ifndef NOTEDOCK_CORNER_CLASSIFY_H
#define NOTEDOCK_CORNER_CLASSIFY_H

#include "geometry_utils.h"

namespace notedock {

enum ClippingState {
    STATE_ALL_IN_FRAME = 0,
    STATE_RIGHT_CLIPPED = 1,
    STATE_LEFT_CLIPPED = 2,
    STATE_TOP_CLIPPED = 3,
    STATE_BOTTOM_CLIPPED = 4,
    STATE_CORNER_CLIPPED = 5,
    STATE_NOT_FOUND = 6
};

class CornerClassifier {
public:
    static constexpr float FRAME_MARGIN = 0.035f; // 3.5% safe border threshold

    CornerClassifier() = default;
    ~CornerClassifier() = default;

    // Evaluates normalized corners and assigns clipping state and corner confidences
    ClippingState classify(const Quad2f& quad, float baseConfidence, float outConfidences[4]);
};

} // namespace notedock

#endif // NOTEDOCK_CORNER_CLASSIFY_H
