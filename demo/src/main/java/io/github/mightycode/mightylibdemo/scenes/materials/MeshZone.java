package io.github.mightycode.mightylibdemo.scenes.materials;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector3f;

/**
 * Two renderers on one Mesh: the vertices are uploaded once, each renderer has its own position, scale and color.
 */
public final class MeshZone {
    private final DemoZoneArea area;

    private MeshRenderer left;
    private MeshRenderer right;

    // rect = {left, top, width, height} in units of the world
    public MeshZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("One mesh, two renderers");

        float x = area.x() + DemoZoneArea.MARGIN;
        float y = area.y() + 70;
        // Retained by each renderer, freed with the last one
        Mesh mesh = new Mesh(true);
        mesh.addVboFloat(Mesh.COMMON_VERTEX_POSITION_CHANNEL, new float[]{0, 0, 1, 0, 1, 1, 0, 1}, 2,
                Mesh.STATIC_STORE);
        mesh.setEbo(new int[]{0, 1, 2, 0, 2, 3});
        left = new MeshRenderer(mesh, "colorShape2D");
        left.setColorMode(new Color4f(0.9f, 0.5f, 0.9f, 1f));
        left.setPosition(new Vector3f(x, y, 0));
        left.setScale(new Vector3f(80, 50, 1));
        right = new MeshRenderer(mesh, "colorShape2D");
        right.setColorMode(new Color4f(0.4f, 0.9f, 0.9f, 1f));
        right.setPosition(new Vector3f(x + 95, y, 0));
        right.setScale(new Vector3f(40, 80, 1));

        area.text(DemoZoneArea.MARGIN, 165, 20).setText("The mesh has " + mesh.references() + " references");
    }

    public void display() {
        area.display();
        left.display();
        right.display();
    }

    // The mesh is freed with its last renderer
    public void unload() {
        area.unload();
        if (left != null)
            left.unload();
        if (right != null)
            right.unload();
    }
}
