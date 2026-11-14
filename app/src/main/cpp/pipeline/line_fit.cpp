#include "line_fit.h"
#include <cmath>
#include <algorithm>

namespace notedock {

void LineFitter::refine(const uint8_t* gray, int w, int h, const Quad2f& inQuad, Quad2f& outQuad) {
    outQuad = inQuad; // Default fallback

    // Scale normalized inQuad to pixel space
    Quad2f pix;
    pix.tl = Point2f(inQuad.tl.x * w, inQuad.tl.y * h);
    pix.tr = Point2f(inQuad.tr.x * w, inQuad.tr.y * h);
    pix.br = Point2f(inQuad.br.x * w, inQuad.br.y * h);
    pix.bl = Point2f(inQuad.bl.x * w, inQuad.bl.y * h);

    const int SAMPLES = 12;
    const int SEARCH_R = 14;

    // Helper to sample refined edge points along an edge pA -> pB
    auto sampleEdge = [&](const Point2f& pA, const Point2f& pB) -> std::vector<Point2f> {
        std::vector<Point2f> pts;
        Point2f d = pB - pA;
        float len = dist(pA, pB);
        if (len < 10.0f) return pts;

        // Unit normal vector (pointing outwards)
        Point2f normal(-d.y / len, d.x / len);

        for (int i = 1; i <= SAMPLES; i++) {
            float t = static_cast<float>(i) / (SAMPLES + 1);
            Point2f base = pA + d * t;
            Point2f peak = findEdgePeak(gray, w, h, base, normal, SEARCH_R);
            pts.push_back(peak);
        }
        return pts;
    };

    auto topPts = sampleEdge(pix.tl, pix.tr);
    auto rightPts = sampleEdge(pix.tr, pix.br);
    auto bottomPts = sampleEdge(pix.bl, pix.br);
    auto leftPts = sampleEdge(pix.tl, pix.bl);

    if (topPts.size() < 4 || rightPts.size() < 4 || bottomPts.size() < 4 || leftPts.size() < 4) {
        return; // Retain fallback
    }

    LineEq topL = fitLine(topPts);
    LineEq rightL = fitLine(rightPts);
    LineEq bottomL = fitLine(bottomPts);
    LineEq leftL = fitLine(leftPts);

    Point2f refinedTL, refinedTR, refinedBR, refinedBL;
    bool okTL = intersectLineEq(topL, leftL, refinedTL);
    bool okTR = intersectLineEq(topL, rightL, refinedTR);
    bool okBR = intersectLineEq(bottomL, rightL, refinedBR);
    bool okBL = intersectLineEq(bottomL, leftL, refinedBL);

    if (okTL && okTR && okBR && okBL) {
        // Sanity check: each refined point shouldn't deviate more than 55 pixels from initial
        float maxDev = 55.0f;
        if (dist(refinedTL, pix.tl) < maxDev &&
            dist(refinedTR, pix.tr) < maxDev &&
            dist(refinedBR, pix.br) < maxDev &&
            dist(refinedBL, pix.bl) < maxDev) {

            outQuad.tl = Point2f(refinedTL.x / w, refinedTL.y / h);
            outQuad.tr = Point2f(refinedTR.x / w, refinedTR.y / h);
            outQuad.br = Point2f(refinedBR.x / w, refinedBR.y / h);
            outQuad.bl = Point2f(refinedBL.x / w, refinedBL.y / h);
        }
    }
}

Point2f LineFitter::findEdgePeak(const uint8_t* gray, int w, int h,
                                 const Point2f& base, const Point2f& normal, int searchRadius) {
    float maxGrad = -1.0f;
    Point2f bestPt = base;

    for (int r = -searchRadius; r <= searchRadius; r++) {
        float px0 = base.x + normal.x * (r - 1);
        float py0 = base.y + normal.y * (r - 1);
        float px1 = base.x + normal.x * (r + 1);
        float py1 = base.y + normal.y * (r + 1);

        int ix0 = static_cast<int>(px0);
        int iy0 = static_cast<int>(py0);
        int ix1 = static_cast<int>(px1);
        int iy1 = static_cast<int>(py1);

        if (ix0 >= 0 && ix0 < w && iy0 >= 0 && iy0 < h &&
            ix1 >= 0 && ix1 < w && iy1 >= 0 && iy1 < h) {
            float v0 = gray[iy0 * w + ix0];
            float v1 = gray[iy1 * w + ix1];
            float grad = std::abs(v1 - v0);
            if (grad > maxGrad) {
                maxGrad = grad;
                bestPt.x = base.x + normal.x * r;
                bestPt.y = base.y + normal.y * r;
            }
        }
    }

    return bestPt;
}

LineFitter::LineEq LineFitter::fitLine(const std::vector<Point2f>& pts) {
    // Fits ax + by + c = 0 via linear regression
    // Determines whether line is more horizontal or vertical
    float xMin = pts[0].x, xMax = pts[0].x;
    float yMin = pts[0].y, yMax = pts[0].y;
    for (const auto& p : pts) {
        xMin = std::min(xMin, p.x);
        xMax = std::max(xMax, p.x);
        yMin = std::min(yMin, p.y);
        yMax = std::max(yMax, p.y);
    }

    LineEq eq;
    size_t n = pts.size();

    if ((xMax - xMin) >= (yMax - yMin)) {
        // More horizontal: y = mx + d -> mx - y + d = 0
        float sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;
        for (const auto& p : pts) {
            sumX += p.x;
            sumY += p.y;
            sumXY += p.x * p.y;
            sumX2 += p.x * p.x;
        }
        float denom = n * sumX2 - sumX * sumX;
        if (std::abs(denom) > 1e-5f) {
            float m = (n * sumXY - sumX * sumY) / denom;
            float d = (sumY - m * sumX) / n;
            eq.a = m;
            eq.b = -1.0f;
            eq.c = d;
        }
    } else {
        // More vertical: x = my + d -> x - my - d = 0
        float sumX = 0, sumY = 0, sumXY = 0, sumY2 = 0;
        for (const auto& p : pts) {
            sumX += p.x;
            sumY += p.y;
            sumXY += p.x * p.y;
            sumY2 += p.y * p.y;
        }
        float denom = n * sumY2 - sumY * sumY;
        if (std::abs(denom) > 1e-5f) {
            float m = (n * sumXY - sumX * sumY) / denom;
            float d = (sumX - m * sumY) / n;
            eq.a = 1.0f;
            eq.b = -m;
            eq.c = -d;
        }
    }

    return eq;
}

bool LineFitter::intersectLineEq(const LineEq& l1, const LineEq& l2, Point2f& outPt) {
    float det = l1.a * l2.b - l2.a * l1.b;
    if (std::abs(det) < 1e-6f) return false;

    outPt.x = (l1.b * l2.c - l2.b * l1.c) / det;
    outPt.y = (l2.a * l1.c - l1.a * l2.c) / det;
    return true;
}

} // namespace notedock
