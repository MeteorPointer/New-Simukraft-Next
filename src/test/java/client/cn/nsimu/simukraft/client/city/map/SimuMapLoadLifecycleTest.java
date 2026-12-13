package client.cn.nsimu.simukraft.client.city.map;

import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SimuMapLoadLifecycleTest {
    @Test
    void partialDiskRegionMergesOnceWithoutReplacingFreshTerrain() throws Exception {
        SimuMapManager manager = newManager();
        var local = manager.getOrCreateRegion(0, 0).getOrCreateData();
        local.setData(1, 1, (short) 80, 0xFF112233, false);
        var disk = new SimuMapRegionData(0, 0);
        disk.setData(1, 1, (short) 40, 0xFF000000, false);
        disk.setData(2, 2, (short) 60, 0xFF445566, true);
        manager.acceptLoadedRegion(0, 0, 0, disk);

        assertEquals(80, local.getHeight(1, 1));
        assertEquals(60, local.getHeight(2, 2));
        assertFalse(local.isFullySampled());
        field("currentWorldId").set(manager, "sp_test");
        field("currentDimension").set(manager, Level.OVERWORLD);
        field("availableRegionKeys").set(manager, Set.of(0L));
        // 若仍重复读盘，此调用会访问未启动的 Minecraft 客户端并失败。
        manager.requestRegionsInView(0, 511, 0, 511);
        assertTrue(keys(manager, "loadingRegionKeys").isEmpty());
    }

    @Test
    void staleDimensionCallbackCannotRemoveCurrentRequestOrMergeOldTerrain() throws Exception {
        SimuMapManager manager = newManager();
        field("loadGeneration").setInt(manager, 2);
        keys(manager, "loadingRegionKeys").add(0L);
        manager.acceptLoadedRegion(1, 0, 0, new SimuMapRegionData(0, 0));

        assertNull(manager.getRegion(0, 0));
        assertTrue(keys(manager, "loadingRegionKeys").contains(0L));
        assertTrue(keys(manager, "resolvedRegionKeys").isEmpty());
        manager.acceptLoadedRegion(2, 0, 0, null);
        assertTrue(keys(manager, "loadingRegionKeys").isEmpty());
        assertTrue(keys(manager, "resolvedRegionKeys").contains(0L));
    }

    private static SimuMapManager newManager() throws Exception {
        var constructor = SimuMapManager.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        SimuMapManager manager = constructor.newInstance();
        field("initialized").setBoolean(manager, true);
        return manager;
    }

    private static Field field(String name) throws Exception {
        Field field = SimuMapManager.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static Set<Long> keys(SimuMapManager manager, String name) throws Exception {
        return (Set<Long>) field(name).get(manager);
    }
}
