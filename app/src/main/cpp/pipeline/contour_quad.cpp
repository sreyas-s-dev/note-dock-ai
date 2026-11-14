#include "contour_quad.h"
#include <algorithm>
#include <cmath>
#include <queue>
#include <android/log.h>

#define TAG "ContourQuad"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)

namespace notedock {

bool ContourQuadExtractor::extract(const uint8_t* binary, int w, int h, Quad2f& outQuad, float& outConfidence) {
    auto boundaryPts = extractBoundaryPoints(binary, w, h);
    static int logCnt = 0;
    if (++logCnt % 30 == 0) {
        LOGI("Extract: boundaryPts=%zu", boundaryPts.size());
    }
    if (boundaryPts.size() < 20) {
        outConfidence = 0.0f;
        return false;
    }

    auto hull = computeConvexHull(boundaryPts);
    if (hull.size() < 4) {
        outConfidence = 0.0f;
        return false;
    }

    Quad2f pixelQuad;
    if (!fitBestQuad(hull, pixelQuad)) {
        outConfidence = 0.0f;
        return false;
    }

    // Validate area
    float area = quadArea(pixelQuad);
    float frameArea = static_cast<float>(w * h);
    float areaRatio = area / frameArea;

    if (areaRatio < 0.06f || areaRatio > 0.98f) {
        outConfidence = 0.0f;
        return false;
    }

    // Normalize coordinates to [0, 1] range
    outQuad.tl.x = pixelQuad.tl.x / static_cast<float>(w);
    outQuad.tl.y = pixelQuad.tl.y / static_cast<float>(h);

    outQuad.tr.x = pixelQuad.tr.x / static_cast<float>(w);
    outQuad.tr.y = pixelQuad.tr.y / static_cast<float>(h);

    outQuad.br.x = pixelQuad.br.x / static_cast<float>(w);
    outQuad.br.y = pixelQuad.br.y / static_cast<float>(h);

    outQuad.bl.x = pixelQuad.bl.x / static_cast<float>(w);
    outQuad.bl.y = pixelQuad.bl.y / static_cast<float>(h);

    // Confidence scored based on area ratio and convexity
    outConfidence = std::min(1.0f, areaRatio * 2.5f);
    if (isConvex(outQuad)) {
        outConfidence = std::max(0.75f, outConfidence);
    } else {
        outConfidence *= 0.5f;
    }

    return true;
}

std::vector<Point2f> ContourQuadExtractor::extractBoundaryPoints(const uint8_t* binary, int w, int h) {
    // Find the largest connected component of 255 pixels
    std::vector<int32_t> labels(w * h, 0);
    int currentLabel = 0;
    int maxLabel = 0;
    int maxComponentSize = 0;

    const int dx[4] = {1, -1, 0, 0};
    const int dy[4] = {0, 0, 1, -1};

    for (int y = 2; y < h - 2; y += 2) {
        for (int x = 2; x < w - 2; x += 2) {
            int idx = y * w + x;
            if (binary[idx] == 255 && labels[idx] == 0) {
                currentLabel++;
                int compSize = 0;
                std::queue<int> q;
                q.push(idx);
                labels[idx] = currentLabel;

                while (!q.empty()) {
                    int curr = q.front();
                    q.pop();
                    compSize++;

                    int cy = curr / w;
                    int cx = curr % w;

                    for (int d = 0; d < 4; d++) {
                        int nx = cx + dx[d] * 2;
                        int ny = cy + dy[d] * 2;
                        if (nx >= 0 && nx < w && ny >= 0 && ny < h) {
                            int nidx = ny * w + nx;
                            if (binary[nidx] == 255 && labels[nidx] == 0) {
                                labels[nidx] = currentLabel;
                                q.push(nidx);
                            }
                        }
                    }
                }

                if (compSize > maxComponentSize) {
                    maxComponentSize = compSize;
                    maxLabel = currentLabel;
                }
            }
        }
    }

    // Require at least 80 subsampled pixels (e.g. ~320 pixels total)
    if (maxComponentSize < 80 || maxLabel == 0) {
        return {};
    }

    // 2. Extract boundary points belonging exclusively to maxLabel
    std::vector<Point2f> boundary;
    boundary.reserve(1000);

    for (int y = 2; y < h - 2; y += 2) {
        for (int x = 2; x < w - 2; x += 2) {
            int idx = y * w + x;
            if (labels[idx] == maxLabel) {
                bool isBnd = (labels[(y - 2) * w + x] != maxLabel ||
                              labels[(y + 2) * w + x] != maxLabel ||
                              labels[y * w + (x - 2)] != maxLabel ||
                              labels[y * w + (x + 2)] != maxLabel);
                if (isBnd) {
                    boundary.emplace_back(static_cast<float>(x), static_cast<float>(y));
                }
            }
        }
    }

    return boundary;
}

std::vector<Point2f> ContourQuadExtractor::computeConvexHull(std::vector<Point2f>& points) {
    size_t n = points.size();
    if (n < 3) return points;

    std::sort(points.begin(), points.end(), [](const Point2f& a, const Point2f& b) {
        if (std::abs(a.x - b.x) > 1e-4f) return a.x < b.x;
        return a.y < b.y;
    });

    std::vector<Point2f> hull;
    hull.reserve(2 * n);

    // Lower hull
    for (size_t i = 0; i < n; i++) {
        while (hull.size() >= 2 && cross2d(hull[hull.size() - 2], hull.back(), points[i]) <= 0.0f) {
            hull.pop_back();
        }
        hull.push_back(points[i]);
    }

    // Upper hull
    size_t lowerSize = hull.size();
    for (int i = static_cast<int>(n) - 2; i >= 0; i--) {
        while (hull.size() > lowerSize && cross2d(hull[hull.size() - 2], hull.back(), points[i]) <= 0.0f) {
            hull.pop_back();
        }
        hull.push_back(points[i]);
    }

    hull.pop_back();
    return hull;
}

bool ContourQuadExtractor::fitBestQuad(const std::vector<Point2f>& hull, Quad2f& outQuad) {
    size_t n = hull.size();
    if (n < 4) return false;

    // Production diagonal projection algorithm:
    // Finds the 4 extreme corners of the convex hull:
    // TL: minimizes (x + y)
    // TR: maximizes (x - y)
    // BR: maximizes (x + y)
    // BL: minimizes (x - y)
    float minSum = 1e9f;  Point2f tl = hull[0];
    float maxDiff = -1e9f; Point2f tr = hull[0];
    float maxSum = -1e9f; Point2f br = hull[0];
    float minDiff = 1e9f;  Point2f bl = hull[0];

    for (const auto& p : hull) {
        float sum = p.x + p.y;
        float diff = p.x - p.y;

        if (sum < minSum) {
            minSum = sum;
            tl = p;
        }
        if (diff > maxDiff) {
            maxDiff = diff;
            tr = p;
        }
        if (sum > maxSum) {
            maxSum = sum;
            br = p;
        }
        if (diff < minDiff) {
            minDiff = diff;
            bl = p;
        }
    }

    // Ensure all 4 vertices are distinct
    float minCornerDist = 15.0f; // At least 15 pixels apart
    if (dist(tl, tr) < minCornerDist || dist(tr, br) < minCornerDist ||
        dist(br, bl) < minCornerDist || dist(bl, tl) < minCornerDist) {
        return false;
    }

    std::vector<Point2f> pts = {tl, tr, br, bl};
    return orderCorners(pts, outQuad);
}

} // namespace notedock
