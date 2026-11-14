#include "image_preprocess.h"
#include <algorithm>
#include <cstring>

namespace notedock {

void ImagePreprocess::process(const uint8_t* yPlane,
                              int srcW, int srcH, int rowStride, int rotationDegrees,
                              std::vector<uint8_t>& outGray,
                              std::vector<uint8_t>& outBinary,
                              int& outW, int& outH) {
    if (rotationDegrees == 90 || rotationDegrees == 270) {
        outW = 240;
        outH = 320;
    } else {
        outW = 320;
        outH = 240;
    }

    int totalPixels = outW * outH;
    outGray.resize(totalPixels);
    outBinary.resize(totalPixels);

    // 1. Resample Y-plane with rotation
    for (int y = 0; y < outH; y++) {
        for (int x = 0; x < outW; x++) {
            int srcX = 0;
            int srcY = 0;

            if (rotationDegrees == 90) {
                srcX = (y * srcW) / outH;
                srcY = ((outW - 1 - x) * srcH) / outW;
            } else if (rotationDegrees == 180) {
                srcX = ((outW - 1 - x) * srcW) / outW;
                srcY = ((outH - 1 - y) * srcH) / outH;
            } else if (rotationDegrees == 270) {
                srcX = ((outH - 1 - y) * srcW) / outH;
                srcY = (x * srcH) / outW;
            } else {
                srcX = (x * srcW) / outW;
                srcY = (y * srcH) / outH;
            }

            srcX = std::max(0, std::min(srcW - 1, srcX));
            srcY = std::max(0, std::min(srcH - 1, srcY));

            outGray[y * outW + x] = yPlane[srcY * rowStride + srcX];
        }
    }

    // 2. Otsu thresholding for separating white paper from darker background
    uint8_t otsu = computeOtsuThreshold(outGray.data(), totalPixels);
    // Lower floor to 65 to support varying indoor lighting
    uint8_t thresh = std::max<uint8_t>(65, otsu);

    std::vector<uint8_t> rawMask(totalPixels);
    for (int i = 0; i < totalPixels; i++) {
        rawMask[i] = (outGray[i] >= thresh) ? 255 : 0;
    }

    // 3. Morphological Opening (radius = 2) to eliminate small floral noise patches
    std::vector<uint8_t> opened(totalPixels);
    morphologicalOpen(rawMask.data(), outW, outH, 2, opened.data());

    // 4. Morphological Closing (radius = 3) to bridge handwriting without expanding into background
    morphologicalClose(opened.data(), outW, outH, 3, outBinary.data());
}

uint8_t ImagePreprocess::computeOtsuThreshold(const uint8_t* gray, int count) {
    int hist[256] = {0};
    for (int i = 0; i < count; i++) {
        hist[gray[i]]++;
    }

    float sum = 0.0f;
    for (int t = 0; t < 256; t++) {
        sum += t * hist[t];
    }

    float sumB = 0.0f;
    int wB = 0;
    float maxVariance = 0.0f;
    uint8_t bestThreshold = 128;

    for (int t = 0; t < 256; t++) {
        wB += hist[t];
        if (wB == 0) continue;

        int wF = count - wB;
        if (wF == 0) break;

        sumB += static_cast<float>(t * hist[t]);
        float mB = sumB / wB;
        float mF = (sum - sumB) / wF;

        float variance = static_cast<float>(wB) * static_cast<float>(wF) * (mB - mF) * (mB - mF);
        if (variance > maxVariance) {
            maxVariance = variance;
            bestThreshold = static_cast<uint8_t>(t);
        }
    }

    return bestThreshold;
}

void ImagePreprocess::morphologicalOpen(const uint8_t* src, int w, int h, int radius, uint8_t* dst) {
    // Open = Erode then Dilate
    std::vector<uint8_t> temp(w * h, 0);
    std::vector<uint8_t> eroded(w * h, 0);

    // Erode - H
    for (int y = 0; y < h; y++) {
        int row = y * w;
        for (int x = 0; x < w; x++) {
            int x0 = std::max(0, x - radius);
            int x1 = std::min(w - 1, x + radius);
            uint8_t minVal = 255;
            for (int k = x0; k <= x1; k++) {
                if (src[row + k] == 0) { minVal = 0; break; }
            }
            temp[row + x] = minVal;
        }
    }
    // Erode - V
    for (int x = 0; x < w; x++) {
        for (int y = 0; y < h; y++) {
            int y0 = std::max(0, y - radius);
            int y1 = std::min(h - 1, y + radius);
            uint8_t minVal = 255;
            for (int k = y0; k <= y1; k++) {
                if (temp[k * w + x] == 0) { minVal = 0; break; }
            }
            eroded[y * w + x] = minVal;
        }
    }

    // Dilate - H on eroded
    for (int y = 0; y < h; y++) {
        int row = y * w;
        for (int x = 0; x < w; x++) {
            int x0 = std::max(0, x - radius);
            int x1 = std::min(w - 1, x + radius);
            uint8_t maxVal = 0;
            for (int k = x0; k <= x1; k++) {
                if (eroded[row + k] == 255) { maxVal = 255; break; }
            }
            temp[row + x] = maxVal;
        }
    }
    // Dilate - V
    for (int x = 0; x < w; x++) {
        for (int y = 0; y < h; y++) {
            int y0 = std::max(0, y - radius);
            int y1 = std::min(h - 1, y + radius);
            uint8_t maxVal = 0;
            for (int k = y0; k <= y1; k++) {
                if (temp[k * w + x] == 255) { maxVal = 255; break; }
            }
            dst[y * w + x] = maxVal;
        }
    }
}

void ImagePreprocess::morphologicalClose(const uint8_t* src, int w, int h, int radius, uint8_t* dst) {
    // Close = Dilate then Erode
    std::vector<uint8_t> temp(w * h, 0);
    std::vector<uint8_t> dilated(w * h, 0);

    // Dilate - H
    for (int y = 0; y < h; y++) {
        int row = y * w;
        for (int x = 0; x < w; x++) {
            int x0 = std::max(0, x - radius);
            int x1 = std::min(w - 1, x + radius);
            uint8_t maxVal = 0;
            for (int k = x0; k <= x1; k++) {
                if (src[row + k] == 255) { maxVal = 255; break; }
            }
            temp[row + x] = maxVal;
        }
    }
    // Dilate - V
    for (int x = 0; x < w; x++) {
        for (int y = 0; y < h; y++) {
            int y0 = std::max(0, y - radius);
            int y1 = std::min(h - 1, y + radius);
            uint8_t maxVal = 0;
            for (int k = y0; k <= y1; k++) {
                if (temp[k * w + x] == 255) { maxVal = 255; break; }
            }
            dilated[y * w + x] = maxVal;
        }
    }

    // Erode - H on dilated
    for (int y = 0; y < h; y++) {
        int row = y * w;
        for (int x = 0; x < w; x++) {
            int x0 = std::max(0, x - radius);
            int x1 = std::min(w - 1, x + radius);
            uint8_t minVal = 255;
            for (int k = x0; k <= x1; k++) {
                if (dilated[row + k] == 0) { minVal = 0; break; }
            }
            temp[row + x] = minVal;
        }
    }
    // Erode - V
    for (int x = 0; x < w; x++) {
        for (int y = 0; y < h; y++) {
            int y0 = std::max(0, y - radius);
            int y1 = std::min(h - 1, y + radius);
            uint8_t minVal = 255;
            for (int k = y0; k <= y1; k++) {
                if (temp[k * w + x] == 0) { minVal = 0; break; }
            }
            dst[y * w + x] = minVal;
        }
    }
}

} // namespace notedock
