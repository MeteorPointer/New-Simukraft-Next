package client.cn.nsimu.simukraft.client.compat;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class IrisSceneCompatTest {
    @Test
    void nestedSceneRestoresIrisStateEvenWhenRenderingFails() throws Exception {
        ThreadLocal<Boolean> skip = skipExtension();
        Field bypass = stateClass().getField("bypass");
        Boolean oldSkip = skip.get();
        boolean oldBypass = bypass.getBoolean(null);
        try {
            skip.set(false);
            bypass.setBoolean(null, false);
            assertThrows(IllegalArgumentException.class, () -> IrisSceneCompat.renderScene(() -> {
                assertTrue(skip.get());
                assertTrue(getBoolean(bypass));
                IrisSceneCompat.renderScene(() -> assertTrue(skip.get()));
                assertTrue(skip.get());
                assertTrue(getBoolean(bypass));
                throw new IllegalArgumentException("测试渲染失败后的恢复");
            }));
            assertFalse(skip.get());
            assertFalse(bypass.getBoolean(null));
        } finally {
            if (oldSkip == null) skip.remove();
            else skip.set(oldSkip);
            bypass.setBoolean(null, oldBypass);
        }
    }

    @Test
    void backgroundCompileDoesNotChangeMainThreadVertexLayoutOrGlobalBypass() throws Exception {
        ThreadLocal<Boolean> skip = skipExtension();
        Field bypass = stateClass().getField("bypass");
        Boolean oldSkip = skip.get();
        boolean oldBypass = bypass.getBoolean(null);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        try {
            skip.set(false);
            Thread worker = new Thread(() -> {
                try {
                    Boolean before = skip.get();
                    IrisSceneCompat.compileScene(() -> {
                        assertTrue(skip.get());
                        assertEquals(oldBypass, getBoolean(bypass));
                    });
                    assertEquals(before, skip.get());
                } catch (Throwable exception) {
                    failure.set(exception);
                }
            });
            worker.start();
            worker.join(5000);
            assertFalse(worker.isAlive());
            assertNull(failure.get());
            assertFalse(skip.get());
            assertEquals(oldBypass, bypass.getBoolean(null));
        } finally {
            if (oldSkip == null) skip.remove();
            else skip.set(oldSkip);
        }
    }

    @Test
    void failedCompileRestoresExistingExtensionGuard() throws Exception {
        ThreadLocal<Boolean> skip = skipExtension();
        Boolean oldSkip = skip.get();
        try {
            skip.set(true);
            assertThrows(IllegalArgumentException.class, () -> IrisSceneCompat.compileScene(() -> {
                assertTrue(skip.get());
                throw new IllegalArgumentException("测试编译失败后的恢复");
            }));
            assertTrue(skip.get());
            skip.set(false);
            assertThrows(IllegalArgumentException.class, () -> IrisSceneCompat.compileScene(() -> {
                throw new IllegalArgumentException("测试编译失败后的恢复");
            }));
            assertFalse(skip.get());
        } finally {
            if (oldSkip == null) skip.remove();
            else skip.set(oldSkip);
        }
    }

    private static Class<?> stateClass() throws Exception {
        return Class.forName("net.irisshaders.iris.vertices.ImmediateState");
    }

    @SuppressWarnings("unchecked")
    private static ThreadLocal<Boolean> skipExtension() throws Exception {
        return (ThreadLocal<Boolean>) stateClass().getField("skipExtension").get(null);
    }

    private static boolean getBoolean(Field field) {
        try {
            return field.getBoolean(null);
        } catch (IllegalAccessException exception) {
            throw new AssertionError(exception);
        }
    }
}
