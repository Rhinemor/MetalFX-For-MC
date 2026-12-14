package metalfx;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.vulkan.VRenderSystem;

final class Scene {
    static void capture(GameRenderer game) {
        var camera = game.getMainCamera();
        var state = game.getGameRenderState().levelRenderState.cameraRenderState;
        var projection = VRenderSystem.projection == null ? state.projectionMatrix : VRenderSystem.projection;
        var forward = camera.forwardVector();
        NativeMetalFx.camera(camera.position(), new Vec3(forward.x(), forward.y(), forward.z()).normalize(),
                projection, state.viewRotationMatrix, camera.getFov());
    }
}
