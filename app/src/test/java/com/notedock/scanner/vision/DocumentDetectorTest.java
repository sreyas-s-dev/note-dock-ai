package com.notedock.scanner.vision;

import android.graphics.Rect;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.ImageInfo;
import androidx.camera.core.ImageProxy;
import java.nio.ByteBuffer;
import org.junit.Assert;
import org.junit.Test;

public class DocumentDetectorTest {

    @Test
    public void testPauseGate() {
        DocumentDetector detector = new DocumentDetector(null);

        Assert.assertFalse(detector.isPaused());

        detector.setPaused(true);
        Assert.assertTrue(detector.isPaused());

        final boolean[] wasClosed = new boolean[] { false };
        ImageProxy dummyProxy = createMockImageProxy(640, 480, wasClosed);

        detector.detectFromYuv(dummyProxy);

        Assert.assertTrue("ImageProxy must be closed immediately when paused", wasClosed[0]);
    }

    @Test
    public void testFrameStrideCadence() {
        DocumentDetector detector = new DocumentDetector((corners, confidences, boxConfidence, clippingState) -> {});

        // Feed 10 frames
        for (int i = 1; i <= 10; i++) {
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
            public ImageProxy.PlaneProxy[] getPlanes() {
                return new ImageProxy.PlaneProxy[] { yPlane };
            }

            @Nullable
            @Override
            public ImageInfo getImageInfo() {
                return null;
            }

            @Override
            public android.media.Image getImage() {
                return null;
            }
        };
    }
}
