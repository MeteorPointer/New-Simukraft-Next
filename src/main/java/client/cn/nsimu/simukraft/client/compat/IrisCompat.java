package client.cn.nsimu.simukraft.client.compat;

import net.neoforged.fml.ModList;

public final class IrisCompat {
    private static final String IRIS_MOD_ID = "irisshaders";
    private static final String IRIS_API_CLASS = "net.irisshaders.iris.api.v0.IrisApi";
    private static boolean queried;
    private static boolean available;
    private static Object apiInstance;
    private static Boolean shaderInUse;

    private IrisCompat() {
    }

    public static boolean isShaderPackInUse() {
        if (!queried) {
            queried = true;
            available = ModList.get().isLoaded(IRIS_MOD_ID);
            if (available) {
                try {
                    Class<?> apiClass = Class.forName(IRIS_API_CLASS);
                    apiInstance = apiClass.getMethod("getInstance").invoke(null);
                } catch (ReflectiveOperationException ignored) {
                    available = false;
                }
            }
        }
        if (!available || apiInstance == null) {
            return false;
        }
        if (shaderInUse == null) {
            try {
                Class<?> apiClass = apiInstance.getClass();
                shaderInUse = (Boolean) apiClass.getMethod("isShaderPackInUse").invoke(apiInstance);
            } catch (ReflectiveOperationException ignored) {
                shaderInUse = false;
            }
        }
        return shaderInUse;
    }

    public static void invalidateCache() {
        queried = false;
        shaderInUse = null;
    }
}