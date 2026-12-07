package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.colorgrade.ColorGradePipeline;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import amberware.util.render.fx.FxMath;

public class ColorGrade extends ModuleStructure {
    public static ColorGrade getInstance() {
        return Instance.get(ColorGrade.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Look", "Custom", "Effects");

    private final SelectSetting preset = new SelectSetting("Look",
            "Theme follows your ClickGUI colours. Custom uses the Custom page.")
            .value("Theme", "Cinematic", "Sunset", "Night", "Forest", "Amethyst", "Vapor", "Retro", "Noir", "Sepia",
                    "Bleach", "Comic", "Thermal", "Custom")
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings strength = new SliderSettings("Strength", "How much of the grade is applied.")
            .range(0.05f, 1f).setValue(0.75f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings blendTime = new SliderSettings("Blend time", "Seconds to fade in, and to blend between looks.")
            .range(0f, 3f).setValue(0.8f)
            .visible(() -> page.isSelected("Look"));

    private final SliderSettings exposure = new SliderSettings("Exposure", "Overall brightness.")
            .range(0.5f, 1.6f).setValue(1f).visible(this::custom);
    private final SliderSettings contrast = new SliderSettings("Contrast", "Difference between darks and lights.")
            .range(0.5f, 1.8f).setValue(1.1f).visible(this::custom);
    private final SliderSettings saturation = new SliderSettings("Saturation", "0 = black and white, above 1 = vivid.")
            .range(0f, 2f).setValue(1.1f).visible(this::custom);
    private final SliderSettings temperature = new SliderSettings("Temperature", "Cool (negative) or warm (positive).")
            .range(-1f, 1f).setValue(0f).visible(this::custom);
    private final FxColorMode tint = new FxColorMode("Tint", "Theme", 0xFF5082FF, 0xFFFF6E28, this::custom);
    private final SliderSettings tintAmount = new SliderSettings("Tint amount", "How strongly the tint colours the world.")
            .range(0f, 1f).setValue(0.2f).visible(this::custom);
    private final ColorSetting shadowColor = new ColorSetting("Shadows", "Colour pushed into the dark parts of the image.")
            .value(0xFF2A8C9C).visible(this::custom);
    private final ColorSetting highlightColor = new ColorSetting("Highlights", "Colour pushed into the bright parts.")
            .value(0xFFF2A65A).visible(this::custom);
    private final SliderSettings split = new SliderSettings("Split toning", "Strength of the shadow / highlight colours.")
            .range(0f, 1f).setValue(0.3f).visible(this::custom);
    private final SliderSettings balance = new SliderSettings("Balance", "Moves the split towards shadows or highlights.")
            .range(-1f, 1f).setValue(0f).visible(this::custom);

    private final SliderSettings vignette = new SliderSettings("Vignette", "Darkens the screen edges.")
            .range(0f, 1f).setValue(0.35f).visible(() -> page.isSelected("Effects"));
    private final SliderSettings vignetteSoftness = new SliderSettings("Vignette softness", "How gradually the edges darken.")
            .range(0.1f, 1f).setValue(0.6f).visible(() -> page.isSelected("Effects") && vignette.getValue() > 0f);
    private final SliderSettings grain = new SliderSettings("Film grain", "Animated noise like real film.")
            .range(0f, 0.25f).setValue(0f).visible(() -> page.isSelected("Effects"));
    private final SliderSettings aberration = new SliderSettings("Aberration", "Splits red and blue towards the edges.")
            .range(0f, 0.03f).setValue(0f).visible(() -> page.isSelected("Effects"));
    private final BooleanSetting hurtFlash = new BooleanSetting("Hurt flash", "Briefly washes the world red when you take damage.")
            .setValue(true).visible(() -> page.isSelected("Effects"));

    private final ColorGradePipeline.Grade target = new ColorGradePipeline.Grade();
    private final ColorGradePipeline.Grade shown = new ColorGradePipeline.Grade();
    private final FxAnimation appear = new FxAnimation();
    private long lastFrame;
    private boolean fresh;

    public ColorGrade() {
        super("ColorGrade", "Cinematic colour grading for the world, hands untouched", ModuleCategory.RENDER);
        settings(page, preset, strength, blendTime,
                exposure, contrast, saturation, temperature, tint.mode, tint.first, tint.second, tintAmount,
                shadowColor, highlightColor, split, balance,
                vignette, vignetteSoftness, grain, aberration, hurtFlash);
    }

    private boolean custom() {
        return page.isSelected("Custom") && preset.isSelected("Custom");
    }

    @Override
    public void activate() {
        appear.set(0);
        appear.run(1, Math.max(0.001f, blendTime.getValue()), FxEasing.SINE_OUT);
        fresh = true;
    }

    @Override
    public void deactivate() {
        ColorGradePipeline.release();
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.25f, (now - lastFrame) / 1000f);
        lastFrame = now;

        buildTarget();
        if (fresh) {
            copy(target, shown, 1f);
            fresh = false;
        } else {
            float speed = blendTime.getValue() <= 0.01f ? 1f : FxMath.smoothing(4f / blendTime.getValue(), dt);
            copy(target, shown, speed);
        }

        appear.update();
        shown.strength = strength.getValue() * appear.get();
        shown.vignette = vignette.getValue();
        shown.vignetteSoftness = vignetteSoftness.getValue();
        shown.grain = Math.max(grain.getValue(), target.grain);
        shown.aberration = aberration.getValue();
        shown.hurt = hurtFlash.isValue() && mc.player.hurtTime > 0 ? mc.player.hurtTime / 10f * 0.35f : 0f;
        ColorGradePipeline.draw(shown);
    }

    private void buildTarget() {
        ColorGradePipeline.Grade g = target;
        g.exposure = 1f;
        g.contrast = 1f;
        g.saturation = 1f;
        g.temperature = 0f;
        g.tintColor = 0xFF808080;
        g.tintAmount = 0f;
        g.shadowColor = 0xFF808080;
        g.highlightColor = 0xFF808080;
        g.split = 0f;
        g.balance = 0f;
        g.monoColor = 0xFFFFFFFF;
        g.mono = 0f;
        g.thermal = 0f;
        g.posterize = 0;
        g.grain = 0f;

        switch (preset.getSelected()) {
            case "Theme" -> {
                g.contrast = 1.08f;
                g.saturation = 1.08f;
                g.tintColor = FxColor.theme();
                g.tintAmount = 0.22f;
                g.shadowColor = FxColor.multDark(FxColor.theme2(), 0.8f);
                g.highlightColor = FxColor.overCol(FxColor.theme(), 0xFFFFFFFF, 0.35f);
                g.split = 0.25f;
            }
            case "Cinematic" -> {
                g.contrast = 1.14f;
                g.saturation = 1.05f;
                g.shadowColor = 0xFF3F8C99;
                g.highlightColor = 0xFFF29B59;
                g.split = 0.38f;
            }
            case "Sunset" -> {
                g.exposure = 1.03f;
                g.contrast = 1.06f;
                g.saturation = 1.15f;
                g.temperature = 0.8f;
                g.tintColor = 0xFFFF8A3D;
                g.tintAmount = 0.18f;
                g.shadowColor = 0xFF73509A;
                g.highlightColor = 0xFFF2BF66;
                g.split = 0.25f;
            }
            case "Night" -> {
                g.exposure = 0.85f;
                g.contrast = 1.1f;
                g.saturation = 0.75f;
                g.temperature = -0.8f;
                g.tintColor = 0xFF3C5AC8;
                g.tintAmount = 0.22f;
            }
            case "Forest" -> {
                g.saturation = 1.15f;
                g.temperature = -0.15f;
                g.tintColor = 0xFF3FA855;
                g.tintAmount = 0.15f;
                g.shadowColor = 0xFF4C8066;
                g.highlightColor = 0xFFD9E68C;
                g.split = 0.2f;
            }
            case "Amethyst" -> {
                g.contrast = 1.05f;
                g.tintColor = 0xFF8C3CDC;
                g.tintAmount = 0.2f;
                g.shadowColor = 0xFF6640A6;
                g.highlightColor = 0xFFD9A6F2;
                g.split = 0.25f;
            }
            case "Vapor" -> {
                g.contrast = 1.05f;
                g.saturation = 1.3f;
                g.shadowColor = 0xFF33CCF2;
                g.highlightColor = 0xFFFF73D9;
                g.split = 0.45f;
            }
            case "Retro" -> {
                g.exposure = 1.05f;
                g.contrast = 0.85f;
                g.saturation = 0.8f;
                g.temperature = 0.45f;
                g.tintColor = 0xFFD9A673;
                g.tintAmount = 0.2f;
                g.grain = 0.05f;
            }
            case "Noir" -> {
                g.contrast = 1.3f;
                g.mono = 1f;
                g.grain = 0.04f;
            }
            case "Sepia" -> {
                g.contrast = 1.05f;
                g.mono = 0.85f;
                g.monoColor = 0xFFFFD199;
            }
            case "Bleach" -> {
                g.exposure = 1.05f;
                g.contrast = 1.35f;
                g.saturation = 0.45f;
            }
            case "Comic" -> {
                g.contrast = 1.15f;
                g.saturation = 1.35f;
                g.posterize = 6;
            }
            case "Thermal" -> {
                g.contrast = 1.1f;
                g.thermal = 1f;
            }
            default -> {
                g.exposure = exposure.getValue();
                g.contrast = contrast.getValue();
                g.saturation = saturation.getValue();
                g.temperature = temperature.getValue();
                g.tintColor = tint.get(0);
                g.tintAmount = tintAmount.getValue();
                g.shadowColor = shadowColor.getColor();
                g.highlightColor = highlightColor.getColor();
                g.split = split.getValue();
                g.balance = balance.getValue();
            }
        }
    }

    private static void copy(ColorGradePipeline.Grade from, ColorGradePipeline.Grade to, float k) {
        to.exposure = FxMath.lerp(to.exposure, from.exposure, k);
        to.contrast = FxMath.lerp(to.contrast, from.contrast, k);
        to.saturation = FxMath.lerp(to.saturation, from.saturation, k);
        to.temperature = FxMath.lerp(to.temperature, from.temperature, k);
        to.tintColor = FxColor.overCol(to.tintColor, from.tintColor, k);
        to.tintAmount = FxMath.lerp(to.tintAmount, from.tintAmount, k);
        to.shadowColor = FxColor.overCol(to.shadowColor, from.shadowColor, k);
        to.highlightColor = FxColor.overCol(to.highlightColor, from.highlightColor, k);
        to.split = FxMath.lerp(to.split, from.split, k);
        to.balance = FxMath.lerp(to.balance, from.balance, k);
        to.monoColor = FxColor.overCol(to.monoColor, from.monoColor, k);
        to.mono = FxMath.lerp(to.mono, from.mono, k);
        to.thermal = FxMath.lerp(to.thermal, from.thermal, k);
        to.posterize = from.posterize;
    }
}
