#include "corner_classify.h"
#include <algorithm>

namespace notedock {

ClippingState CornerClassifier::classify(const Quad2f& quad, float baseConfidence, float outConfidences[4]) {
    if (baseConfidence < 0.25f) {
        for (int i = 0; i < 4; i++) outConfidences[i] = 0.0f;
        return STATE_NOT_FOUND;
    }

    bool tlClipped = (quad.tl.x <= FRAME_MARGIN || quad.tl.y <= FRAME_MARGIN);
    bool trClipped = (quad.tr.x >= (1.0f - FRAME_MARGIN) || quad.tr.y <= FRAME_MARGIN);
    bool brClipped = (quad.br.x >= (1.0f - FRAME_MARGIN) || quad.br.y >= (1.0f - FRAME_MARGIN));
    bool blClipped = (quad.bl.x <= FRAME_MARGIN || quad.bl.y >= (1.0f - FRAME_MARGIN));

    // Per-corner confidence: real corners get high confidence; clipped corners get low confidence
    outConfidences[0] = tlClipped ? 0.35f : baseConfidence;
    outConfidences[1] = trClipped ? 0.35f : baseConfidence;
    outConfidences[2] = brClipped ? 0.35f : baseConfidence;
    outConfidences[3] = blClipped ? 0.35f : baseConfidence;

    bool rightBorder = (quad.tr.x >= (1.0f - FRAME_MARGIN) && quad.br.x >= (1.0f - FRAME_MARGIN));
    bool leftBorder = (quad.tl.x <= FRAME_MARGIN && quad.bl.x <= FRAME_MARGIN);
    bool topBorder = (quad.tl.y <= FRAME_MARGIN && quad.tr.y <= FRAME_MARGIN);
    bool bottomBorder = (quad.bl.y >= (1.0f - FRAME_MARGIN) && quad.br.y >= (1.0f - FRAME_MARGIN));

    if (rightBorder) return STATE_RIGHT_CLIPPED;
    if (leftBorder) return STATE_LEFT_CLIPPED;
    if (topBorder) return STATE_TOP_CLIPPED;
    if (bottomBorder) return STATE_BOTTOM_CLIPPED;

    if (tlClipped || trClipped || brClipped || blClipped) {
        return STATE_CORNER_CLIPPED;
    }

    return STATE_ALL_IN_FRAME;
}

} // namespace notedock
