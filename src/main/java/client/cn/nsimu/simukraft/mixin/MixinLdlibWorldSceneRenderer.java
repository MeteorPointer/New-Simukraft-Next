package client.cn.nsimu.simukraft.mixin;

import client.cn.nsimu.simukraft.client.compat.IrisSceneCompat;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 隔离 LDLib 场景从同步编译到离屏绘制的 Iris 状态。
 */
@Mixin(value = WorldSceneRenderer.class, remap = false)
public abstract class MixinLdlibWorldSceneRenderer {
    /**
     * 使用声明的原版顶点格式和离屏目标，结束后恢复主世界状态。
     */
    @WrapMethod(method = "renderDirect(Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuTextureView;IILnet/minecraft/client/renderer/RenderBuffers;)V")
    private void simukraft$isolateScene(GpuTextureView color, GpuTextureView depth, int mouseX, int mouseY,
                                        RenderBuffers buffers, Operation<Void> original) {
        IrisSceneCompat.renderScene(() -> original.call(color, depth, mouseX, mouseY, buffers));
    }
}
