package client.cn.nsimu.simukraft.client.city.map;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SimuMapTextureBudgetTest {
    @Test
    void firstTextureCreationWaitsForUploadPermit() {
        SimuMapRegion region = new SimuMapRegion(0, 0);
        try {
            region.getOrCreateImage();
            AtomicInteger requests = new AtomicInteger();
            assertNull(region.getTextureLocation(() -> {
                requests.incrementAndGet();
                return false;
            }));
            assertEquals(1, requests.get());
            assertFalse(region.isImageLoaded());
        } finally {
            region.release();
        }
    }

    @Test
    void regionWithoutPixelsDoesNotConsumeUploadPermit() {
        SimuMapRegion region = new SimuMapRegion(0, 0);
        assertNull(region.getTextureLocation(() -> {
            fail("未烘焙的区域不应抢占上传名额");
            return false;
        }));
    }
}
