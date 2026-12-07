package amberware.screens.clickgui.window;

import net.minecraft.util.Identifier;

import java.awt.Color;

public final class ThemedLogo {
    private static final ThemedTexture LONG = new ThemedTexture(
            Identifier.of("amberware", "textures/menu/long_logo.png"),
            Identifier.of("amberware", "clickgui/themed_logo"), 0.745f, 0.72f, 2);

    private static final ThemedTexture STAR = new ThemedTexture(
            Identifier.of("amberware", "textures/menu/logo.png"),
            Identifier.of("amberware", "clickgui/themed_star"), 0.745f, 0.67f, 2);

    private static final ThemedTexture HUD_STAR = new ThemedTexture(
            Identifier.of("amberware", "textures/menu/logo.png"),
            Identifier.of("amberware", "hud/themed_star"), 0.745f, 0.67f, 2);

    private ThemedLogo() {
    }

    static Identifier get(Color accent) {
        return LONG.get(accent);
    }

    public static Identifier star(Color accent) {
        return STAR.get(accent);
    }

    public static Identifier hudStar(Color accent) {
        return HUD_STAR.get(accent);
    }

    public static Identifier originalStar() {
        return STAR.source();
    }
}
