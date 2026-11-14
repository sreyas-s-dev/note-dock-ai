#ifndef NOTEDOCK_CONTOUR_QUAD_H
#define NOTEDOCK_CONTOUR_QUAD_H

#include "geometry_utils.h"
#include <cstdint>
#include <vector>

namespace notedock {

class ContourQuadExtractor {
public:
    ContourQuadExtractor() = default;
    ~ContourQuadExtractor() = default;

    // Extracts the most prominent document quadrilateral from the binary mask.
    // Normalized coordinates [0, 1] returned in outQuad.
    bool extract(const uint8_t* binary, int w, int h, Quad2f& outQuad, float& outConfidence);

private:
    std::vector<Point2f> extractBoundaryPoints(const uint8_t* binary, int w, int h);
    std::vector<Point2f> computeConvexHull(std::vector<Point2f>& points);
    std::vector<Point2f> simplifyRdp(const std::vector<Point2f>& points, float epsilon);
    bool fitBestQuad(const std::vector<Point2f>& hull, Quad2f& outQuad);
};

} // namespace notedock

#endif // NOTEDOCK_CONTOUR_QUAD_H
