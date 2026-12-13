package client.cn.nsimu.simukraft.mixin;

import client.cn.nsimu.simukraft.client.compat.IrisSceneCompat;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 后台预览网格也固定为原版顶点布局，与离屏绘制保持一致。
 */
@Mixin(targets = "com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer$CompileThread", remap = false)
public abstract class MixinLdlibSceneCompileThread {
    /**
     * 只修改编译线程本身的 Iris ThreadLocal，避免干扰正在绘制的世界。
     */
    @WrapMethod(method = "run")
    private void simukraft$isolateCompile(Operation<Void> original) {
        IrisSceneCompat.compileScene(() -> original.call());
    }
}
