package io.github.mightycode.mightylib.scenes.camera.internal;

import io.github.mightycode.mightylib.scenes.camera.Camera;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// The cameras of a view (Scene, WindowView) reachable by the command camera, by id or name
public final class CameraRegistry {
    // Read by the commands from another thread than the one that registers
    private final List<Camera> cameras = new CopyOnWriteArrayList<>();
    private final List<Camera> view = Collections.unmodifiableList(cameras);

    public void register(Camera camera, String name) {
        camera.setName(name);
        if (!cameras.contains(camera))
            cameras.add(camera);
    }

    public void unregister(Camera camera) {
        cameras.remove(camera);
    }

    public void clear() {
        cameras.clear();
    }

    public List<Camera> list() {
        return view;
    }

    // Registered camera with this id or name, null if none
    public Camera find(String idOrName) {
        for (Camera camera : cameras) {
            if (camera.getName().equals(idOrName) || String.valueOf(camera.getCameraId()).equals(idOrName))
                return camera;
        }

        return null;
    }
}
