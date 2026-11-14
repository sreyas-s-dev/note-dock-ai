#ifndef NOTEDOCK_IMAGE_PREPROCESS_H
#define NOTEDOCK_IMAGE_PREPROCESS_H

#include <cstdint>
#include <vector>

namespace notedock {

class ImagePreprocess {
public:
    ImagePreprocess() = default;
    ~ImagePreprocess() = default;

    // Resamples Y-plane with display rotation applied.
    // Generates downscaled grayscale and binary paper mask.
    // Sets outW and outH (320x240 for 0/180, 240x320 for 90/270).
    void process(const uint8_t* yPlane,
                 int srcW, int srcH, int rowStride, int rotationDegrees,
                 std::vector<uint8_t>& outGray,
                 std::vector<uint8_t>& outBinary,
                 int& outW, int& outH);

private:
    uint8_t computeOtsuThreshold(const uint8_t* gray, int count);
    void morphologicalOpen(const uint8_t* src, int w, int h, int radius, uint8_t* dst);
    void morphologicalClose(const uint8_t* src, int w, int h, int radius, uint8_t* dst);
};

} // namespace notedock

#endif // NOTEDOCK_IMAGE_PREPROCESS_H
