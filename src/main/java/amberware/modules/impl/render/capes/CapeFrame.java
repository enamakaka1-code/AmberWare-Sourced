package amberware.modules.impl.render.capes;

final class CapeFrame {
    float t;
    float scale = 1f;
    float chromaSaturation = 0.85f;
    final CapePalette pal = new CapePalette();

    int[] image;
    int imageWidth;
    int imageHeight;

    final float[] boltX = new float[18];
    final float[] boltY = new float[18];
    int boltN;
    float boltI;

    final float[] tmp = new float[3];
}
