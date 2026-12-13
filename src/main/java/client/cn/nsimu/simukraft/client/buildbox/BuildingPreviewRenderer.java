package client.cn.nsimu.simukraft.client.buildbox;

import client.cn.nsimu.simukraft.client.freecamera.FreeCameraManager;
import common.cn.nsimu.simukraft.SimuKraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * 建筑预览按区段提交缓存几何，共享放置预览与 RTS 施工预览的烘焙预算。
 */
@EventBusSubscriber(modid = SimuKraft.MOD_ID, value = Dist.CLIENT)
public final class BuildingPreviewRenderer {
    private static final long BAKE_BUDGET_NANOS = 1_500_000L;
    private static int lastEvent;
    private static long bakeDeadline;

    private BuildingPreviewRenderer() {
    }

    /**
     * 提交当前正在放置的建筑预览。
     */
    @SubscribeEvent
    public static void onSubmitGeometry(SubmitCustomGeometryEvent event) {
        if (BuildingPreviewManager.isPreviewActive()) {
            submitMesh(BuildingPreviewManager.getCachedMesh(), event);
        }
    }

    /**
     * 提交视锥内的缓存面，整栋建筑离开视野时不烘焙也不提交。
     */
    public static void submitMesh(PreviewMesh mesh, SubmitCustomGeometryEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (mesh == null || mesh.isEmpty() || !(minecraft.level instanceof ClientLevel level)) {
            return;
        }
        var cameraState = event.getLevelRenderState().cameraRenderState;
        AABB bounds = mesh.bounds();
        if (bounds == null || !cameraState.cullFrustum.isVisible(bounds.inflate(1))) {
            return;
        }
        PreviewGeometry geometry = mesh.geometry();
        if (geometry == null) {
            geometry = new PreviewGeometry(mesh.baseBlocks(), java.util.Map.of());
            mesh.setGeometry(geometry);
        }
        int eventId = System.identityHashCode(event);
        if (lastEvent != eventId) {
            lastEvent = eventId;
            bakeDeadline = System.nanoTime() + BAKE_BUDGET_NANOS;
        }
        geometry.prepare(minecraft, level, mesh.origin(), bakeDeadline);
        Vec3 focus = FreeCameraManager.isRtsActive() ? FreeCameraManager.rtsFocus() : cameraState.pos;
        double radius = FreeCameraManager.isRtsActive()
                ? Math.max(24, FreeCameraManager.rtsZoom() * 0.7) : 96;
        geometry.submit(event.getPoseStack(), event.getSubmitNodeCollector(), cameraState.pos,
                mesh.offset(), cameraState.cullFrustum, focus, radius * radius);
    }
}
