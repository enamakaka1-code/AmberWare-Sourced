package amberware.modules.impl.render.wings;

import amberware.modules.impl.render.cosmetics.Mesh;

import java.util.Arrays;

final class TriBatch {
    private float[] pos = new float[3 * 96];
    private int[] col = new int[96];
    private int vertices;

    void add(float x, float y, float z, int color) {
        if (vertices == col.length) {
            pos = Arrays.copyOf(pos, pos.length * 2);
            col = Arrays.copyOf(col, col.length * 2);
        }
        pos[vertices * 3] = x;
        pos[vertices * 3 + 1] = y;
        pos[vertices * 3 + 2] = z;
        col[vertices++] = color;
    }

    boolean isEmpty() {
        return vertices == 0;
    }

    void emit(Mesh mesh) {
        for (int i = 0; i < vertices; i++) mesh.vertex(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2], col[i]);
    }
}
