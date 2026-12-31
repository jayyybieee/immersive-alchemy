package io.github.jayyybieee.immersivealchemy.client;

import java.lang.reflect.Method;

/** Optional Iris/Oculus integration. Vanilla does not load or depend on a shader mod. */
final class ShaderCompatibility {
    private static final ShaderCompatibility INSTANCE = discover();
    private final Object api;
    private final Method renderingShadowPass;

    private ShaderCompatibility(Object api, Method renderingShadowPass) {
        this.api = api;
        this.renderingShadowPass = renderingShadowPass;
    }

    static boolean shadowPass() {
        return INSTANCE != null && INSTANCE.ask(INSTANCE.renderingShadowPass);
    }

    private boolean ask(Method method) {
        try {
            return Boolean.TRUE.equals(method.invoke(api));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static ShaderCompatibility discover() {
        for (String name : new String[]{"net.irisshaders.iris.api.v0.IrisApi", "net.coderbot.iris.api.v0.IrisApi"}) {
            try {
                Class<?> type = Class.forName(name, false, ShaderCompatibility.class.getClassLoader());
                Object api = type.getMethod("getInstance").invoke(null);
                return new ShaderCompatibility(api, type.getMethod("isRenderingShadowPass"));
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Try the older Oculus package, then fall back to the normal vanilla render path.
            }
        }
        return null;
    }
}
