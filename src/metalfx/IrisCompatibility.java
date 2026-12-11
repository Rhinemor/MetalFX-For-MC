package metalfx;

import java.util.Locale;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.neoforged.fml.ModList;
import org.joml.Matrix4fc;

final class IrisCompatibility {
    record CameraMatrices(Matrix4fc projection, Matrix4fc view) {}

    private IrisCompatibility() {}

    static boolean iterationRpActive() {
        return ModList.get().isLoaded("iris") && Adapter.iterationRpActive();
    }

    static boolean shaderPackActive() {
        return ModList.get().isLoaded("iris") && Adapter.shaderPackActive();
    }

    static CameraMatrices cameraMatrices() {
        return ModList.get().isLoaded("iris") ? Adapter.cameraMatrices() : null;
    }

    private static class Adapter {
        private static boolean shaderPackActive() {
            return IrisApi.getInstance().isShaderPackInUse();
        }

        private static boolean iterationRpActive() {
            String name = Iris.getCurrentPackName();
            return name != null && name.toLowerCase(Locale.ROOT).startsWith("iterationrp")
                    && IrisApi.getInstance().isShaderPackInUse();
        }

        private static CameraMatrices cameraMatrices() {
            if (!IrisApi.getInstance().isShaderPackInUse()) return null;
            var state = CapturedRenderingState.INSTANCE;
            return new CameraMatrices(state.getGbufferProjection(), state.getGbufferModelView());
        }
    }
}
