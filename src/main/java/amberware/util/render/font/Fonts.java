package amberware.util.render.font;

import java.util.LinkedHashMap;
import java.util.Map;

public class Fonts {
    private static final Map<String, String> FONT_REGISTRY = new LinkedHashMap<>();

    public static final Font BOLD = register("bold", "proximabd");
    public static final Font REGULAR = register("regular", "proxima");
    public static final Font REGULARNEW = register("regularnew", "proxima");
    public static final Font DEFAULT = register("default", "proxima");
    public static final Font TEST = register("test", "proxima");
    public static final Font INTER = register("inter", "inter");
    public static final Font WIDE = register("wide", "syncopate");
    public static final Font TECH = register("tech", "michroma");
    public static final Font ROUND = register("round", "kronaone");

    public static final Font ICONS = register("icons", "icons");
    public static final Font ICONSTYPETHO = register("iconstypetho", "iconstypetho");
    public static final Font GUI_ICONS = register("guiicons", "guiicons");
    public static final Font HUD_ICONS = register("hudicons", "hudicons");
    public static final Font CATEGORY_ICONS = register("categoryicons", "categoryicons");
    public static final Font MAINMENUSCREEN = register("mainmenuicons", "mainmenuicons");

    private static Font register(String name, String path) {
        FONT_REGISTRY.put(name, path);
        return new Font(name);
    }

    public static Map<String, String> getRegistry() {
        return FONT_REGISTRY;
    }

    private Fonts() {}
}
