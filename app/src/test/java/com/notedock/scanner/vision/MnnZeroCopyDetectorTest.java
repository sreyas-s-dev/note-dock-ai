package com.notedock.scanner.vision;

import android.graphics.Rect;
import android.media.Image;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageInfo;
import androidx.camera.core.ImageProxy;
import java.nio.ByteBuffer;
import org.junit.Assert;
import org.junit.Test;

public class MnnZeroCopyDetectorTest {

    @Test
    public void testHeavyWorkloadPauseGate() {
        MnnZeroCopyDetector detector = new MnnZeroCopyDetector(null, null);

        Assert.assertFalse(detector.isPausedForHeavyWorkload());

        detector.setPausedForHeavyWorkload(true);
        Assert.assertTrue(detector.isPausedForHeavyWorkload());

        final boolean[] wasClosed = new boolean[] { false };
        ImageProxy dummyProxy = createMockImageProxy(640, 480, wasClosed);

        detector.detectFromYuv(dummyProxy);

        Assert.assertTrue("ImageProxy must be closed immediately when paused", wasClosed[0]);
    }

    @Test
    public void testFrameStrideCadence() {
        final int[] detectionCallCount = new int[] { 0 };
        MnnZeroCopyDetector detector = new MnnZeroCopyDetector(null, (corners, confidences, boxConfidence) -> {
            detectionCallCount[0]++;
        });

        // Feed 12 frames
        for (int i = 1; i <= 12; i++) {
            boolean[] wasClosed = new boolean[] { false };
            ImageProxy dummyProxy = createMockImageProxy(640, 480, wasClosed);
            detector.detectFromYuv(dummyProxy);
            Assert.assertTrue("ImageProxy must be closed on frame " + i, wasClosed[0]);
        }
    }

    private ImageProxy createMockImageProxy(int width, int height, boolean[] closedFlag) {
        ByteBuffer yBuf = ByteBuffer.allocateDirect(width * height);
        ImageProxy.PlaneProxy yPlane = new ImageProxy.PlaneProxy() {
            @Override
            public int getRowStride() {
                return width;
            }

            @Override
            public int getPixelStride() {
                return 1;
            }

            @NonNull
            @Override
            public ByteBuffer getBuffer() {
                return yBuf;
            }
        };

        return new ImageProxy() {
            @Override
            public void close() {
                closedFlag[0] = true;
            }

            @NonNull
            @Override
            public Rect getCropRect() {
                return new Rect(0, 0, width, height);
            }

            @Override
            public void setCropRect(@Nullable Rect rect) {}

            @Override
            public int getFormat() {
                return 0x23; // YUV_420_888
            }

            @Override
            public int getHeight() {
                return height;
            }

            @Override
            public int getWidth() {
                return width;
            }

            @NonNull
            @Override
            public PlaneProxy[] getPlanes() {
                return new PlaneProxy[] { yPlane };
            }

            @NonNull
            @Override
            public ImageInfo getImageInfo() {
                return null;
            }

            @ExperimentalGetImage
            @Override
            public Image getImage() {
                return null;
            }
        };
    }
}
