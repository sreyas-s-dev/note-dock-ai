#ifndef NOTEDOCK_TEMPORAL_FILTER_H
#define NOTEDOCK_TEMPORAL_FILTER_H

#include "geometry_utils.h"

namespace notedock {

class TemporalFilter {
public:
    TemporalFilter() = default;
    ~TemporalFilter() = default;

    void update(bool detected, const Quad2f& inQuad, float inConf,
                Quad2f& outQuad, float& outConf);
    void reset();

private:
    bool hasHistory = false;
    Quad2f historyQuad;
    float historyConf = 0.0f;
    int missedFrames = 0;
};

} // namespace notedock

#endif // NOTEDOCK_TEMPORAL_FILTER_H
