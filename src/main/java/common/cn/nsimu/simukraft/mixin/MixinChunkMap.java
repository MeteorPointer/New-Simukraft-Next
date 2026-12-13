package common.cn.nsimu.simukraft.mixin;

import common.cn.nsimu.simukraft.network.rts.RtsChunkViewService;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RTS 区块追踪兼容：仅将客户端订阅中心替换为摄像机焦点。
 */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {
    /**
     * 相机焦点同时参与原版短路判断，视野不变时跳过区块订阅差集计算。
     */
    @Redirect(method = "updateChunkTracking", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private ChunkPos simukraft$trackingOrigin(ServerPlayer player) {
        return player.level() instanceof ServerLevel level
                ? RtsChunkViewService.viewCenter(level, player) : player.chunkPosition();
    }

    /**
     * simukraft$enterRtsTracking: 为本次原版追踪刷新记录玩家上下文。
     */
    @Inject(method = "updateChunkTracking", at = @At("HEAD"))
    private void simukraft$enterRtsTracking(ServerPlayer player, CallbackInfo callback) {
        RtsChunkViewService.enterTrackingUpdate(player);
    }

    /**
     * simukraft$leaveRtsTracking: 原版追踪刷新完成后清除玩家上下文。
     */
    @Inject(method = "updateChunkTracking", at = @At("RETURN"))
    private void simukraft$leaveRtsTracking(ServerPlayer player, CallbackInfo callback) {
        RtsChunkViewService.leaveTrackingUpdate();
    }

    /**
     * simukraft$useRtsTrackingCenter: RTS 激活期间使用焦点生成原版区块和实体追踪视窗。
     */
    @Redirect(method = "updateChunkTracking", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkTrackingView;of(Lnet/minecraft/world/level/ChunkPos;I)Lnet/minecraft/server/level/ChunkTrackingView;"))
    private ChunkTrackingView simukraft$useRtsTrackingCenter(ChunkPos center, int viewDistance) {
        return RtsChunkViewService.trackingView(center, viewDistance);
    }

}
