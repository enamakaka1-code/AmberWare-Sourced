package amberware.modules.impl.render.chinahat;

public final class HatProfile {
    final float[] radius;
    final float[] height;
    final float[] lean;

    private HatProfile(float[] radius, float[] height, float[] lean) {
        this.radius = radius;
        this.height = height;
        this.lean = lean;
    }

    public int rings() {
        return radius.length;
    }

    public int brim() {
        int best = 0;
        for (int i = 1; i < radius.length; i++) if (radius[i] > radius[best]) best = i;
        return best;
    }

    public static HatProfile of(String shape) {
        return switch (shape) {
            case "Pagoda" -> pagoda();
            case "Wizard" -> wizard();
            case "Sombrero" -> sombrero();
            default -> cone();
        };
    }

    private static HatProfile cone() {
        int n = 6;
        float[] r = new float[n], h = new float[n], l = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            r[i] = 1f - t;
            h[i] = (float) Math.pow(t, 0.8);
        }
        return new HatProfile(r, h, l);
    }

    private static HatProfile pagoda() {
        return new HatProfile(
                new float[]{1.05f, 1.0f, 0.62f, 0.44f, 0.6f, 0.56f, 0.3f, 0.08f, 0f},
                new float[]{0.08f, 0f, 0.28f, 0.42f, 0.46f, 0.5f, 0.82f, 1.02f, 1.1f},
                new float[9]);
    }

    private static HatProfile wizard() {
        int n = 12;
        float[] r = new float[n], h = new float[n], l = new float[n];
        r[0] = 1.1f;
        h[0] = 0.02f;
        r[1] = 0.55f;
        h[1] = 0f;
        for (int i = 2; i < n; i++) {
            float t = (i - 2) / (float) (n - 3);
            r[i] = 0.55f * (1f - t);
            h[i] = t * 2.6f;
            l[i] = t * t * 0.55f;
        }
        return new HatProfile(r, h, l);
    }

    private static HatProfile sombrero() {
        return new HatProfile(
                new float[]{1.7f, 1.6f, 1.15f, 0.5f, 0.48f, 0.42f, 0.25f, 0f},
                new float[]{0.18f, 0.06f, 0f, 0.02f, 0.55f, 0.8f, 0.95f, 1f},
                new float[8]);
    }
}
