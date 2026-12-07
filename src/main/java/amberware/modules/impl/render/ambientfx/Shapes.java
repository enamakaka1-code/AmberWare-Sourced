package amberware.modules.impl.render.ambientfx;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

public final class Shapes {
    public record Shape(float[][] verts, int[][] faces, int[][] edges) {
        public void fill(VertexConsumer b, Matrix4f m, float s, int c) {
            for (int[] f : faces) {
                for (int idx : f) {
                    float[] p = verts[idx];
                    AmbientDraw.vertex(b, m, p[0] * s, p[1] * s, p[2] * s, c);
                }
            }
        }

        public void edges(VertexConsumer b, Matrix4f m, float s, int c) {
            for (int[] e : edges) {
                float[] p = verts[e[0]], q = verts[e[1]];
                AmbientDraw.vertex(b, m, p[0] * s, p[1] * s, p[2] * s, c);
                AmbientDraw.vertex(b, m, q[0] * s, q[1] * s, q[2] * s, c);
            }
        }
    }

    public static final Shape CUBE = new Shape(
            new float[][]{{-1, -1, -1}, {1, -1, -1}, {1, -1, 1}, {-1, -1, 1}, {-1, 1, -1}, {1, 1, -1}, {1, 1, 1}, {-1, 1, 1}},
            new int[][]{{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {2, 3, 7, 6}, {1, 2, 6, 5}, {3, 0, 4, 7}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}});

    public static final Shape OCTAHEDRON = new Shape(
            new float[][]{{1.2f, 0, 0}, {-1.2f, 0, 0}, {0, 1.5f, 0}, {0, -1.5f, 0}, {0, 0, 1.2f}, {0, 0, -1.2f}},
            new int[][]{{0, 2, 4, 4}, {4, 2, 1, 1}, {1, 2, 5, 5}, {5, 2, 0, 0}, {0, 3, 4, 4}, {4, 3, 1, 1}, {1, 3, 5, 5}, {5, 3, 0, 0}},
            new int[][]{{0, 2}, {1, 2}, {4, 2}, {5, 2}, {0, 3}, {1, 3}, {4, 3}, {5, 3}, {0, 4}, {4, 1}, {1, 5}, {5, 0}});

    public static final Shape TETRAHEDRON = new Shape(
            new float[][]{{1, 1, 1}, {-1, -1, 1}, {-1, 1, -1}, {1, -1, -1}},
            new int[][]{{0, 1, 2, 2}, {0, 3, 1, 1}, {0, 2, 3, 3}, {1, 3, 2, 2}},
            new int[][]{{0, 1}, {0, 2}, {0, 3}, {1, 2}, {1, 3}, {2, 3}});

    public static final Shape PYRAMID = new Shape(
            new float[][]{{-1, -1, -1}, {1, -1, -1}, {1, -1, 1}, {-1, -1, 1}, {0, 1.2f, 0}},
            new int[][]{{0, 1, 2, 3}, {0, 1, 4, 4}, {1, 2, 4, 4}, {2, 3, 4, 4}, {3, 0, 4, 4}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {0, 4}, {1, 4}, {2, 4}, {3, 4}});

    private Shapes() {}

    public static Shape byName(String name) {
        return switch (name) {
            case "Diamond", "Gem" -> OCTAHEDRON;
            case "Tetra", "Shard" -> TETRAHEDRON;
            case "Pyramid" -> PYRAMID;
            default -> CUBE;
        };
    }
}
