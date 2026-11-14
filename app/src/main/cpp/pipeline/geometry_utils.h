#ifndef NOTEDOCK_GEOMETRY_UTILS_H
#define NOTEDOCK_GEOMETRY_UTILS_H

#include <cmath>
#include <vector>
#include <algorithm>

namespace notedock {

struct Point2f {
    float x = 0.0f;
    float y = 0.0f;

    Point2f() = default;
    Point2f(float x_, float y_) : x(x_), y(y_) {}

    Point2f operator+(const Point2f& o) const { return {x + o.x, y + o.y}; }
    Point2f operator-(const Point2f& o) const { return {x - o.x, y - o.y}; }
    Point2f operator*(float s) const { return {x * s, y * s}; }
    Point2f operator/(float s) const { return {x / s, y / s}; }
};

struct Line2f {
    Point2f p1;
    Point2f p2;
};

struct Quad2f {
    Point2f tl;
    Point2f tr;
    Point2f br;
    Point2f bl;

    Point2f& operator[](int i) {
        switch (i) {
            case 0: return tl;
            case 1: return tr;
            case 2: return br;
            case 3: default: return bl;
        }
    }

    const Point2f& operator[](int i) const {
        switch (i) {
            case 0: return tl;
            case 1: return tr;
            case 2: return br;
            case 3: default: return bl;
        }
    }
};

inline float distSq(const Point2f& a, const Point2f& b) {
    float dx = a.x - b.x;
    float dy = a.y - b.y;
    return dx * dx + dy * dy;
}

inline float dist(const Point2f& a, const Point2f& b) {
    return std::sqrt(distSq(a, b));
}

// 2D cross product of OA and OB vectors: (A.x - O.x)*(B.y - O.y) - (A.y - O.y)*(B.x - O.x)
inline float cross2d(const Point2f& o, const Point2f& a, const Point2f& b) {
    return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x);
}

inline float dot2d(const Point2f& a, const Point2f& b) {
    return a.x * b.x + a.y * b.y;
}

// Intersect two infinite lines passing through (p1, p2) and (p3, p4)
inline bool intersectLines(const Point2f& p1, const Point2f& p2,
                           const Point2f& p3, const Point2f& p4,
                           Point2f& outIntersection) {
    float denom = (p1.x - p2.x) * (p3.y - p4.y) - (p1.y - p2.y) * (p3.x - p4.x);
    if (std::abs(denom) < 1e-6f) {
        return false; // Parallel or coincident
    }

    float t1 = p1.x * p2.y - p1.y * p2.x;
    float t2 = p3.x * p4.y - p3.y * p4.x;

    outIntersection.x = (t1 * (p3.x - p4.x) - (p1.x - p2.x) * t2) / denom;
    outIntersection.y = (t1 * (p3.y - p4.y) - (p1.y - p2.y) * t2) / denom;
    return true;
}

// Shoelace formula for quadrilateral area
inline float quadArea(const Quad2f& q) {
    float a = (q.tl.x * q.tr.y - q.tr.x * q.tl.y) +
              (q.tr.x * q.br.y - q.br.x * q.tr.y) +
              (q.br.x * q.bl.y - q.bl.x * q.br.y) +
              (q.bl.x * q.tl.y - q.tl.x * q.bl.y);
    return std::abs(a) * 0.5f;
}

// Check if quadrilateral is strictly convex
inline bool isConvex(const Quad2f& q) {
    float c0 = cross2d(q.tl, q.tr, q.br);
    float c1 = cross2d(q.tr, q.br, q.bl);
    float c2 = cross2d(q.br, q.bl, q.tl);
    float c3 = cross2d(q.bl, q.tl, q.tr);

    bool allPositive = (c0 > 0.0f && c1 > 0.0f && c2 > 0.0f && c3 > 0.0f);
    bool allNegative = (c0 < 0.0f && c1 < 0.0f && c2 < 0.0f && c3 < 0.0f);
    return allPositive || allNegative;
}

// Canonical corner ordering: sorts 4 arbitrary vertices into [TL, TR, BR, BL]
inline bool orderCorners(const std::vector<Point2f>& pts, Quad2f& outQuad) {
    if (pts.size() != 4) return false;

    // Centroid
    Point2f center(0, 0);
    for (const auto& p : pts) {
        center.x += p.x;
        center.y += p.y;
    }
    center.x *= 0.25f;
    center.y *= 0.25f;

    // Sort points by polar angle around centroid
    struct PolarPt {
        Point2f pt;
        float angle;
    };
    std::vector<PolarPt> polar(4);
    for (int i = 0; i < 4; i++) {
        polar[i].pt = pts[i];
        polar[i].angle = std::atan2(pts[i].y - center.y, pts[i].x - center.x);
    }
    std::sort(polar.begin(), polar.end(), [](const PolarPt& a, const PolarPt& b) {
        return a.angle < b.angle;
    });

    // Find the vertex closest to top-left (min x + y) to establish TL
    int tlIdx = 0;
    float minSum = 1e9f;
    for (int i = 0; i < 4; i++) {
        float s = polar[i].pt.x + polar[i].pt.y;
        if (s < minSum) {
            minSum = s;
            tlIdx = i;
        }
    }

    // Ensure clockwise ordering
    // Check orientation: if cross product of (polar[1]-polar[0]) and (polar[2]-polar[0]) is negative,
    // points are ordered clockwise in screen coordinates (where Y points down).
    float cross = cross2d(polar[0].pt, polar[1].pt, polar[2].pt);
    bool isCw = (cross > 0); // With screen Y pointing down, positive cross is clockwise

    if (isCw) {
        outQuad.tl = polar[tlIdx].pt;
        outQuad.tr = polar[(tlIdx + 1) % 4].pt;
        outQuad.br = polar[(tlIdx + 2) % 4].pt;
        outQuad.bl = polar[(tlIdx + 3) % 4].pt;
    } else {
        outQuad.tl = polar[tlIdx].pt;
        outQuad.tr = polar[(tlIdx + 3) % 4].pt;
        outQuad.br = polar[(tlIdx + 2) % 4].pt;
        outQuad.bl = polar[(tlIdx + 1) % 4].pt;
    }

    return true;
}

} // namespace notedock

#endif // NOTEDOCK_GEOMETRY_UTILS_H
