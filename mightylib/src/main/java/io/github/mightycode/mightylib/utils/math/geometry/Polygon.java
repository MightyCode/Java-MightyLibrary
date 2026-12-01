package io.github.mightycode.mightylib.utils.math.geometry;

import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Objects;

/**
 * A 2D polygon given by its vertices, with its bounding box; built vertex by vertex by a PolygonBuilder.
 */
public final class Polygon {
    /**
     * Builds the vertices of a polygon one by one.
     */
    public static final class PolygonBuilder {
        private final ArrayList<Vector2f> vertices;

        public PolygonBuilder() {
            vertices = new ArrayList<>();
        }

        public PolygonBuilder addVertex(Vector2f vertex) {
            vertices.add(vertex);
            return this;
        }

        public PolygonBuilder removeVertex(int index) {
            vertices.remove(index);
            return this;
        }

        public Vector2f pop() {
            return vertices.remove(vertices.size() - 1);
        }

        public int size() {
            return vertices.size();
        }

        public Vector2f get(int index) {
            return vertices.get(index);
        }

        public Polygon build() {
            float[] verticesArray = new float[vertices.size() * 2];
            for (int i = 0; i < vertices.size(); i++) {
                verticesArray[i * 2] = vertices.get(i).x;
                verticesArray[i * 2 + 1] = vertices.get(i).y;
            }

            return new Polygon(verticesArray);
        }
    }

    private final float[] vertices;

    // x from, y from, x to, y to
    private final Vector4f boundingBox;
    public Polygon(float[] vertices) {
        this.vertices = vertices;
        boundingBox = new Vector4f();

        computeBoundingBox();
    }

    public static PolygonBuilder CreateBuilder() {
        return new PolygonBuilder();
    }

    private void computeBoundingBox(){
        for (int i = 0; i < vertices.length; i += 2){
            if (i == 0) {
                boundingBox.x = vertices[0];
                boundingBox.y = vertices[1];
                boundingBox.z = vertices[0];
                boundingBox.w = vertices[1];
            } else {

                if (vertices[i] < boundingBox.x)
                    boundingBox.x = vertices[i];
                else if (vertices[i] > boundingBox.z)
                    boundingBox.z = vertices[i];

                if (vertices[i + 1] < boundingBox.y)
                    boundingBox.y = vertices[i + 1];
                else if (vertices[i + 1] > boundingBox.w)
                    boundingBox.w = vertices[i + 1];
            }
        }
    }

    public Vector4f getBoundingBox(){
        return new Vector4f(boundingBox);
    }

    public int size() {
        return vertices.length / 2;
    }

    // A copy of the vertex: an index out of the polygon is an IndexOutOfBoundsException, as for a list
    public Vector2f get(int index) {
        Objects.checkIndex(index, size());

        return new Vector2f(vertices[index * 2], vertices[index * 2 + 1]);
    }

    public boolean isConvex(){
        assert vertices.length % 2 == 0;

        boolean got_negative = false;
        boolean got_positive = false;
        int num_points = vertices.length / 2;
        int B, C;

        for (int A = 0; A < num_points; A++) {
            B = (A + 1) % num_points;
            C = (B + 1) % num_points;

            float cross_product = GeometryMath.CrossProductLength(
                vertices[A * 2], vertices[A * 2 + 1],
                vertices[B * 2], vertices[B * 2 + 1],
                vertices[C * 2], vertices[C * 2 + 1]);

            if (cross_product < 0) {
                got_negative = true;
            } else if (cross_product > 0) {
                got_positive = true;
            }
            if (got_negative && got_positive) return false;
        }

        return true;
    }


    public int[] earClipIndices(){
        int[] indices = new int[(vertices.length / 2 - 2) * 3];
        int fill = 0;

        ArrayList<Vector2f> polygonCopy = new ArrayList<>();
        // Index in this polygon of each vertex of the copy (the first polygonCopy.size() are used)
        int[] polygonIndices = new int[vertices.length / 2];

        for (int i = 0; i < vertices.length; i += 2){
            polygonCopy.add(new Vector2f(vertices[i], vertices[i + 1]));
            polygonIndices[i / 2] = i / 2;
        }

        // The ears are found on a counter-clockwise polygon: a clockwise one is walked the other way round
        float signedArea = 0;
        for (int i = 0; i < vertices.length; i += 2){
            int next = (i + 2) % vertices.length;
            signedArea += vertices[i] * vertices[next + 1] - vertices[next] * vertices[i + 1];
        }

        if (signedArea < 0){
            Collections.reverse(polygonCopy);
            for (int i = 0, j = polygonIndices.length - 1; i < j; ++i, --j) {
                int swapped = polygonIndices[i];
                polygonIndices[i] = polygonIndices[j];
                polygonIndices[j] = swapped;
            }
        }

        // The first ear is cut each time, the ears are searched again as the polygon changes
        while (polygonCopy.size() >= 3 && fill < indices.length / 3){
            int earIndex = -1;

            for (int i = 0; i < polygonCopy.size() && earIndex == -1; ++i){
                if (GeometryMath.isEar(i, polygonCopy))
                    earIndex = i;
            }

            if (earIndex == -1)
                break;

            int previous = earIndex > 0 ? earIndex - 1 : polygonCopy.size() - 1;
            int next = (earIndex + 1) % polygonCopy.size();

            indices[fill * 3] = polygonIndices[previous];
            indices[fill * 3 + 1] = polygonIndices[earIndex];
            indices[fill * 3 + 2] = polygonIndices[next];
            ++fill;

            polygonCopy.remove(earIndex);
            System.arraycopy(polygonIndices, earIndex + 1, polygonIndices, earIndex, polygonCopy.size() - earIndex);
        }

        return indices;
    }
}
