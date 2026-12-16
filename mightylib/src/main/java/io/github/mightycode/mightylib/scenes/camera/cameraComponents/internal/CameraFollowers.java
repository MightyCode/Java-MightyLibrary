package io.github.mightycode.mightylib.scenes.camera.cameraComponents.internal;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// The component that follows each camera, for the command camera and DebugInfoCamera2D: both weakly (a component keeps
// its camera, a strong value would keep the key), the last component made for a camera wins, removed at its unload
public final class CameraFollowers {
    private static final Map<Camera2D, WeakReference<FollowCamera2DComponent>> FOLLOWERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private CameraFollowers() {}

    public static void register(Camera2D camera, FollowCamera2DComponent follower) {
        FOLLOWERS.put(camera, new WeakReference<>(follower));
    }

    // Only if it is still the one registered for its camera
    public static void unregister(Camera2D camera, FollowCamera2DComponent follower) {
        synchronized (FOLLOWERS) {
            WeakReference<FollowCamera2DComponent> registered = FOLLOWERS.get(camera);
            if (registered != null && registered.get() == follower)
                FOLLOWERS.remove(camera);
        }
    }

    // The component that follows this camera, null if none
    public static FollowCamera2DComponent find(Camera2D camera) {
        WeakReference<FollowCamera2DComponent> follower = FOLLOWERS.get(camera);
        return follower == null ? null : follower.get();
    }
}
