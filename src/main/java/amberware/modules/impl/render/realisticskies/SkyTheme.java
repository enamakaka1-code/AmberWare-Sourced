package amberware.modules.impl.render.realisticskies;

public record SkyTheme(String name, int accent1, int accent2, int horizon, Light light, float lightAz, float lightEl,
                       int rayColor, int worldTint, float worldLight) {
    public enum Light { SUN, MOON, FIXED, NONE }

    public static final SkyTheme[] ALL = {
            new SkyTheme("Clear Day", 0xFFFFF1DC, 0xFF7FA6D8, 0, Light.SUN, 0, 0, 0xFFFFE8C0, 0, 1f),
            new SkyTheme("Golden Hour", 0xFFFFC27A, 0xFFFF6B3D, 0xFFE8925A, Light.FIXED, 205f, 4.5f, 0xFFFFC27A, 0xFFFFC890, 0.85f),
            new SkyTheme("Overcast Rain", 0xFFB9C3CD, 0xFF55606C, 0, Light.SUN, 0, 0, 0xFFDDE6F0, 0xFFC0C8D4, 0.75f),
            new SkyTheme("Thunderstorm", 0xFFCFE0FF, 0xFF465266, 0, Light.SUN, 0, 0, 0xFFB8C8E8, 0xFF8E9AB0, 0.55f),
            new SkyTheme("Aurora Night", 0xFF3DFFB4, 0xFFB15CFF, 0xFF07131A, Light.MOON, 0, 0, 0xFF8AFFD0, 0xFF6AC8B0, 0.35f),
            new SkyTheme("Magma", 0xFFFF6A1A, 0xFF7A140A, 0xFF4A1408, Light.FIXED, 35f, 14f, 0xFFFF8A3A, 0xFFFF8A50, 0.6f),
            new SkyTheme("Black Hole", 0xFFFFB878, 0xFF6E8CFF, 0xFF06050C, Light.FIXED, 120f, 30f, 0xFFFFD2A0, 0xFFB0A0C8, 0.4f),
            new SkyTheme("Nebula", 0xFFFF4D8D, 0xFF33D1FF, 0xFF140A22, Light.FIXED, 250f, 38f, 0xFFE0E8FF, 0xFFC8A0E0, 0.45f),
            new SkyTheme("Eclipse", 0xFFFFE2B0, 0xFFFF7A3A, 0xFF3A2430, Light.FIXED, 160f, 35f, 0xFFFFE8C8, 0xFFD8B8B0, 0.4f),
            new SkyTheme("Shattered Glass", 0xFFB35CFF, 0xFF14001F, 0xFF1A0828, Light.FIXED, 15f, 72f, 0xFFC890FF, 0xFFC090FF, 0.5f),
            new SkyTheme("Cyber Grid", 0xFF2AE1FF, 0xFFFF2BD6, 0xFF3A0E4A, Light.FIXED, 90f, 7f, 0xFFFF7AE0, 0xFFC890FF, 0.55f),
            new SkyTheme("Hex Shield", 0xFF38D8FF, 0xFF1B4DFF, 0xFF061830, Light.FIXED, 0f, 86f, 0xFF8AE8FF, 0xFF90D8FF, 0.5f),
            new SkyTheme("Data Stream", 0xFF3DFF7A, 0xFF0AFFD2, 0xFF02160C, Light.FIXED, 0f, 84f, 0xFF6AFFA0, 0xFF80FFA8, 0.45f),
            new SkyTheme("Circuit", 0xFF2AF5C8, 0xFFFFB12A, 0xFF041A1A, Light.FIXED, 0f, 84f, 0xFF80FFE0, 0xFF90F0D8, 0.5f),
            new SkyTheme("Vanilla", 0xFFFFFFFF, 0xFFFFFFFF, 0, Light.SUN, 0, 0, 0xFFFFF0D0, 0, 1f),
    };

    public static final int VANILLA = ALL.length - 1;

    public static String[] names() {
        String[] names = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) names[i] = ALL[i].name();
        return names;
    }

    public static int indexOf(String name) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].name().equals(name)) return i;
        return 0;
    }

    public boolean followsTime() {
        return horizon == 0 || light == Light.MOON;
    }
}
