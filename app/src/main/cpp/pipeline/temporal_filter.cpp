#include "temporal_filter.h"
#include <algorithm>

namespace notedock {

void TemporalFilter::update(bool detected, const Quad2f& inQuad, float inConf,
                            Quad2f& outQuad, float& outConf) {
    if (detected && inConf >= 0.25f) {
        missedFrames = 0;
        if (!hasHistory) {
            historyQuad = inQuad;
            historyConf = inConf;
            hasHistory = true;
            outQuad = inQuad;
            outConf = inConf;
            return;
        }

        // Calculate average vertex displacement
        float totalDist = dist(inQuad.tl, historyQuad.tl) +
                          dist(inQuad.tr, historyQuad.tr) +
                          dist(inQuad.br, historyQuad.br) +
                          dist(inQuad.bl, historyQuad.bl);
        float avgDist = totalDist * 0.25f;

        float alpha;
        if (avgDist > 0.30f) {
            alpha = 0.90f; // Large repositioning: snap quickly
        } else if (avgDist > 0.04f) {
            alpha = 0.55f; // Normal tracking
        } else {
            alpha = 0.22f; // Stationary: heavy smoothing to eliminate jitter
        }

        historyQuad.tl = inQuad.tl * alpha + historyQuad.tl * (1.0f - alpha);
        historyQuad.tr = inQuad.tr * alpha + historyQuad.tr * (1.0f - alpha);
        historyQuad.br = inQuad.br * alpha + historyQuad.br * (1.0f - alpha);
        historyQuad.bl = inQuad.bl * alpha + historyQuad.bl * (1.0f - alpha);
        historyConf = inConf * alpha + historyConf * (1.0f - alpha);

        outQuad = historyQuad;
        outConf = historyConf;
    } else {
        missedFrames++;
        if (hasHistory && missedFrames < 6) {
            // Coast with decaying confidence
            historyConf *= 0.80f;
            outQuad = historyQuad;
            outConf = historyConf;
        } else {
            reset();
            outQuad = inQuad;
            outConf = 0.0f;
        }
    }
}

void TemporalFilter::reset() {
    hasHistory = false;
    historyConf = 0.0f;
    missedFrames = 0;
}

} // namespace notedock
