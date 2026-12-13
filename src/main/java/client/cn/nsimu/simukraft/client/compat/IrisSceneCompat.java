package client.cn.nsimu.simukraft.client.compat;

import java.lang.reflect.Field;

/**
 * LDLib 离屏场景使用原版顶点布局，避免被主世界光影状态扩展。
 */
public final class IrisSceneCompat {
    private static final Access ACCESS = resolveAccess();

    private IrisSceneCompat() {
    }

    /**
     * 在渲染线程隔离离屏场景的光影管线与顶点扩展，异常时也恢复原值。
     */
    public static void renderScene(Runnable render) {
        if (ACCESS == null) {
            render.run();
            return;
        }
        boolean previousBypass = ACCESS.bypass();
        ACCESS.setBypass(true);
        try {
            compileScene(render);
        } finally {
            ACCESS.setBypass(previousBypass);
        }
    }

    /**
     * 后台编译只隔离当前线程的顶点扩展，不修改主世界的全局渲染状态。
     */
    public static void compileScene(Runnable compile) {
        if (ACCESS == null) {
            compile.run();
            return;
        }
        Boolean previous = ACCESS.skipExtension.get();
        ACCESS.skipExtension.set(true);
        try {
            compile.run();
        } finally {
            if (previous == null) {
                ACCESS.skipExtension.remove();
            } else {
                ACCESS.skipExtension.set(previous);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Access resolveAccess() {
        try {
            Class<?> state = Class.forName("net.irisshaders.iris.vertices.ImmediateState");
            return new Access((ThreadLocal<Boolean>) state.getField("skipExtension").get(null),
                    state.getField("bypass"));
        } catch (ClassNotFoundException | NoSuchFieldException | IllegalAccessException | LinkageError ignored) {
            return null;
        }
    }

    private record Access(ThreadLocal<Boolean> skipExtension, Field bypassField) {
        boolean bypass() {
            try {
                return bypassField.getBoolean(null);
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("无法读取 Iris 场景渲染状态", exception);
            }
        }

        void setBypass(boolean value) {
            try {
                bypassField.setBoolean(null, value);
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("无法恢复 Iris 场景渲染状态", exception);
            }
        }
    }
}
