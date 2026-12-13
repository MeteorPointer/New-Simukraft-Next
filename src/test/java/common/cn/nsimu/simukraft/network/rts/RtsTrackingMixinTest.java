package common.cn.nsimu.simukraft.network.rts;

import common.cn.nsimu.simukraft.MinecraftTestBootstrap;
import common.cn.nsimu.simukraft.mixin.MixinChunkMapAccessor;
import net.minecraft.server.level.ChunkMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RtsTrackingMixinTest {
    @Test
    void chunkMapLoadsWithRtsInjectionsApplied() {
        MinecraftTestBootstrap.ensure();
        assertTrue(MixinChunkMapAccessor.class.isAssignableFrom(ChunkMap.class));
    }
}
