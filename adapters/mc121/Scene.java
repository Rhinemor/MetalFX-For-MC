package metalfx;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// The older GameRenderer hands the final matrices to LevelRenderer directly.
// Preserve both arguments, including view bob and the actual zoom/FOV.
public final class Scene {
    public static final Matrix4f view = new Matrix4f();
    public static final Matrix4f projection = new Matrix4f();

    static void capture(GameRenderer game) {
        var camera = game.getMainCamera();
        var forward = view.positiveZ(new Vector3f()).negate();
        float fov = (float)Math.toDegrees(2 * Math.atan(1.0 / Math.abs(projection.m11())));
        NativeMetalFx.camera(camera.position(), new Vec3(forward.x(), forward.y(), forward.z()).normalize(),
                projection, view, fov);
    }
}
