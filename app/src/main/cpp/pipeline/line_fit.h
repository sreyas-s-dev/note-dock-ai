#ifndef NOTEDOCK_LINE_FIT_H
#define NOTEDOCK_LINE_FIT_H

#include "geometry_utils.h"
#include <cstdint>
#include <vector>

namespace notedock {

class LineFitter {
public:
    LineFitter() = default;
    ~LineFitter() = default;

    // Refines quad corners using gradient line fitting on the grayscale image.
    // Inputs and outputs are normalized [0, 1].
    void refine(const uint8_t* gray, int w, int h, const Quad2f& inQuad, Quad2f& outQuad);

private:
    struct LineEq {
        float a = 0.0f; // ax + by + c = 0
        float b = 0.0f;
        float c = 0.0f;
    };

    LineEq fitLine(const std::vector<Point2f>& pts);
    Point2f findEdgePeak(const uint8_t* gray, int w, int h,
                         const Point2f& base, const Point2f& normal, int searchRadius);
    bool intersectLineEq(const LineEq& l1, const LineEq& l2, Point2f& outPt);
};

} // namespace notedock

#endif // NOTEDOCK_LINE_FIT_H
