package amberware.modules.impl.render;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.setting.implement.*;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.ColorUtil;
import amberware.util.Instance;
import amberware.util.render.Render2D;

import java.awt.*;

@Getter
@FieldDefaults(level = AccessLevel.PUBLIC)
public class Hud extends ModuleStructure {
    public static Hud getInstance() {
        return Instance.get(Hud.class);
    }

    MultiSelectSetting interfaceSettings = new MultiSelectSetting("Elements", "Which HUD elements are shown")
            .value("Watermark",
                    "HotKeys",
                    "Potions",
                    "Staff",
                    "TargetHud",
                    "CoolDowns",
                    "Inventory",
                    "Info",
                    "Notifications",
                    "SusChunks")
            .selected("Watermark",
                    "HotKeys",
                    "Potions",
                    "Staff",
                    "TargetHud",
                    "CoolDowns",
                    "Info",
                    "Notifications",
                    "SusChunks");

    SelectSetting style = new SelectSetting("Theme", "Clean: solid with a top line. Glass: frosted. Sidebar: accent bar on the left. Outline: coloured border. Tinted: panels take your colour. Classic: vanilla style. Minimal: text only")
            .value("Clean", "Glass", "Sidebar", "Outline", "Tinted", "Classic", "Minimal")
            .selected("Clean");

    SelectSetting colorMode = new SelectSetting("Colour", "Accent colour. Client theme follows your ClickGUI theme")
            .value("Client theme", "Purple", "Violet", "Lavender", "Iris", "Sunset", "Ocean", "Mint", "Rose", "White", "Rainbow", "Custom")
            .selected("Client theme");

    ColorSetting customColor1 = new ColorSetting("Custom colour", "Accent")
            .value(new Color(168, 85, 247).getRGB())
            .visible(() -> colorMode.isSelected("Custom"));

    ColorSetting customColor2 = new ColorSetting("Custom colour 2", "Used by the health bar gradient")
            .value(new Color(217, 70, 239).getRGB())
            .visible(() -> colorMode.isSelected("Custom"));

    SliderSettings roundness = new SliderSettings("Corner radius", "How rounded the panels are")
            .range(0.0f, 1.0f)
            .setValue(0.45f)
            .visible(() -> !style.isSelected("Classic") && !style.isSelected("Minimal"));

    SliderSettings backgroundOpacity = new SliderSettings("Opacity", "Panel background opacity")
            .range(0.2f, 1.0f)
            .setValue(0.86f)
            .visible(() -> !style.isSelected("Minimal"));

    BooleanSetting textShadow = new BooleanSetting("Text shadow", "Drop shadow under text. Always on in Classic and Minimal")
            .setValue(false)
            .visible(() -> !style.isSelected("Classic") && !style.isSelected("Minimal"));

    SelectSetting layout = new SelectSetting("Bar layout", "Keep the watermark and info in one bar each, or split every item into its own box")
            .value("Bar", "Split")
            .selected("Bar")
            .visible(() -> interfaceSettings.isSelected("Watermark") || interfaceSettings.isSelected("Info"));

    MultiSelectSetting watermarkItems = new MultiSelectSetting("Watermark shows", "What appears after the logo")
            .value("Name", "FPS", "Ping", "Time", "TPS")
            .selected("Name", "FPS", "Ping", "Time")
            .visible(() -> interfaceSettings.isSelected("Watermark"));

    MultiSelectSetting infoItems = new MultiSelectSetting("Info shows", "What the info bar shows")
            .value("Coordinates", "Nether coords", "Direction", "Speed")
            .selected("Coordinates", "Direction", "Speed")
            .visible(() -> interfaceSettings.isSelected("Info"));

    public Hud() {
        super("Hud", ModuleCategory.RENDER);
        settings(
                interfaceSettings,
                style,
                colorMode,
                customColor1,
                customColor2,
                roundness,
                backgroundOpacity,
                textShadow,
                layout,
                watermarkItems,
                infoItems
        );
    }

    private int[] pair() {
        return switch (colorMode.getSelected()) {
            case "Purple" -> new int[]{0xA855F7, 0xC084FC};
            case "Violet" -> new int[]{0x8B5CF6, 0xA78BFA};
            case "Lavender" -> new int[]{0xC4B5FD, 0xDDD6FE};
            case "Iris" -> new int[]{0x818CF8, 0xA5B4FC};
            case "Sunset" -> new int[]{0xFB923C, 0xFDBA74};
            case "Ocean" -> new int[]{0x38BDF8, 0x7DD3FC};
            case "Mint" -> new int[]{0x34D399, 0x6EE7B7};
            case "Rose" -> new int[]{0xFB7185, 0xFDA4AF};
            case "White" -> new int[]{0xE7E5EE, 0xFFFFFF};
            case "Rainbow" -> new int[]{ColorUtil.astolfo(3000, 0, 0.6f, 1.0f, 1.0f), ColorUtil.astolfo(3000, 120, 0.6f, 1.0f, 1.0f)};
            case "Custom" -> new int[]{customColor1.getColor(), customColor2.getColor()};
            default -> {
                ColorTheme theme = ColorTheme.getActive();
                yield new int[]{theme.accent.getRGB(), theme.secondaryAccent.getRGB()};
            }
        };
    }

    public int getPrimaryColor(int alpha) {
        return ColorUtil.applyAlpha(0xFF000000 | pair()[0], alpha);
    }

    public int getSecondaryColor(int alpha) {
        return ColorUtil.applyAlpha(0xFF000000 | pair()[1], alpha);
    }

    public Color accent() {
        return new Color(pair()[0] & 0xFFFFFF);
    }

    public int getAccentColor(int offset, float alpha) {
        if (colorMode.isSelected("Rainbow")) {
            return ColorUtil.astolfo(3000, offset, 0.6f, 1.0f, alpha);
        }
        return getPrimaryColor((int) (alpha * 255));
    }

    public int[] getGradientColors(int alpha) {
        int primary = getPrimaryColor(alpha);
        int secondary = getSecondaryColor(alpha);
        return new int[]{primary, secondary, primary, secondary};
    }

    public boolean minimal() {
        return style.isSelected("Minimal");
    }

    public boolean shadowedText() {
        return textShadow.isValue() || style.isSelected("Classic") || style.isSelected("Minimal");
    }

    public boolean splitBars() {
        return layout.isSelected("Split");
    }

    public float panelRadius(float height) {
        if (style.isSelected("Classic")) return 0f;
        return Math.min(height / 2f, 7f * roundness.getValue());
    }

    public float pillRadius(float height) {
        if (style.isSelected("Classic")) return 0f;
        return Math.min(height / 2f, 4f * roundness.getValue());
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    private static int argb(int rgb, float a) {
        return (Math.max(0, Math.min(255, (int) (a * 255))) << 24) | (rgb & 0xFFFFFF);
    }

    public int textColor(float a) {
        return argb(0xEEEBF4, a);
    }

    public int labelColor(float a) {
        return switch (style.getSelected()) {
            case "Tinted" -> argb(mix(0xEEEBF4, pair()[0], 0.45f), 0.85f * a);
            case "Classic" -> argb(0xAAAAAA, a);
            case "Glass" -> argb(0xFFFFFF, 0.6f * a);
            default -> argb(0x928CA0, a);
        };
    }

    public int faintColor(float a) {
        return switch (style.getSelected()) {
            case "Tinted" -> argb(mix(0x928CA0, pair()[0], 0.35f), 0.8f * a);
            case "Glass" -> argb(0xFFFFFF, 0.4f * a);
            default -> argb(0x605A6E, a);
        };
    }

    public int titleColor(float a) {
        return switch (style.getSelected()) {
            case "Sidebar", "Outline", "Minimal" -> getPrimaryColor((int) (255 * a));
            case "Tinted", "Classic" -> textColor(a);
            case "Glass" -> argb(0xFFFFFF, 0.75f * a);
            default -> labelColor(a);
        };
    }

    public boolean headerRule() {
        return !style.isSelected("Minimal") && !style.isSelected("Classic") && !style.isSelected("Sidebar");
    }

    public void renderCard(float x, float y, float width, float height, float alphaFactor, float radius) {
        if (alphaFactor <= 0 || width <= 0 || height <= 0 || minimal()) return;
        float a = Math.min(1f, alphaFactor);
        float op = backgroundOpacity.getValue() * a;
        radius = Math.min(radius, Math.min(width, height) / 2f);
        int accent = pair()[0];

        switch (style.getSelected()) {
            case "Glass" -> {
                Render2D.blur(x, y, width, height, 12f, radius, ColorUtil.rgba(12, 11, 18, (int) (90 * a)));
                Render2D.gradientRect(x, y, width, height, new int[]{
                        argb(0x2A2638, 0.55f * op), argb(0x2A2638, 0.55f * op),
                        argb(0x15131D, 0.55f * op), argb(0x15131D, 0.55f * op)}, radius);
                Render2D.outline(x, y, width, height, 0.5f, argb(0xFFFFFF, 0.16f * a), radius);
            }
            case "Sidebar" -> {
                Render2D.rect(x, y, width, height, argb(0x0D0C11, op), 0f, radius, radius, 0f);
                Render2D.rect(x, y, 2f, height, argb(accent, a), 0f);
            }
            case "Outline" -> {
                Render2D.rect(x, y, width, height, argb(0x08070B, 0.55f * op), radius);
                Render2D.outline(x, y, width, height, 0.75f, argb(accent, 0.85f * a), radius);
            }
            case "Tinted" -> {
                int top = mix(0x100E16, accent, 0.30f);
                int bottom = mix(0x0D0C12, accent, 0.16f);
                Render2D.gradientRect(x, y, width, height, new int[]{argb(top, op), argb(top, op), argb(bottom, op), argb(bottom, op)}, radius);
                Render2D.outline(x, y, width, height, 0.5f, argb(mix(0xFFFFFF, accent, 0.5f), 0.22f * a), radius);
            }
            case "Classic" -> Render2D.rect(x, y, width, height, argb(0x000000, 0.6f * op), 0f);
            default -> {
                Render2D.rect(x, y, width, height, argb(0x0D0C11, op), radius);
                Render2D.outline(x, y, width, height, 0.5f, argb(0xFFFFFF, 0.07f * a), radius);
                float inset = Math.max(radius, 1f);
                Render2D.rect(x + inset, y, width - inset * 2f, 1f, argb(accent, 0.9f * a), 0f);
            }
        }
    }
}
