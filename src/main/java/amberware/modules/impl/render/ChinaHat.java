package amberware.modules.impl.render;

import amberware.modules.impl.render.chinahat.HatRenderer;
import amberware.modules.impl.render.cosmetics.Audience;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.impl.render.cosmetics.PlayerCosmetic;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;

public class ChinaHat extends ModuleStructure implements PlayerCosmetic {
    public static ChinaHat getInstance() {
        return Instance.get(ChinaHat.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of hat settings is shown below.")
            .value("Shape", "Look", "Players");

    public final SelectSetting shape = new SelectSetting("Shape", "Silhouette of the hat.")
            .value("Cone", "Pagoda", "Wizard", "Sombrero").selected("Cone")
            .visible(() -> page.isSelected("Shape"));
    public final SliderSettings width = new SliderSettings("Width", "Radius of the brim.")
            .range(0.3f, 0.9f).setValue(0.55f).visible(() -> page.isSelected("Shape"));
    public final SliderSettings height = new SliderSettings("Height", "How tall the hat is. 0 is a flat disc.")
            .range(0f, 0.7f).setValue(0.3f).visible(() -> page.isSelected("Shape"));
    public final SliderSettings lift = new SliderSettings("Lift", "Raises the hat above the head.")
            .range(0f, 0.3f).setValue(0.02f).visible(() -> page.isSelected("Shape"));
    public final BooleanSetting followHead = new BooleanSetting("Follow head tilt", "Tilts with the head instead of staying level.")
            .setValue(true).visible(() -> page.isSelected("Shape"));
    public final SliderSettings spin = new SliderSettings("Spin", "Degrees per second the hat turns. 0 keeps it still.")
            .range(0f, 180f).setValue(0f).visible(() -> page.isSelected("Shape"));
    public final SliderSettings wobble = new SliderSettings("Wobble", "Bounces the hat while walking.")
            .range(0f, 1f).setValue(0.35f).visible(() -> page.isSelected("Shape"));

    public final SelectSetting fill = new SelectSetting("Fill", "How the hat surface is coloured.")
            .value("Gradient", "Stripes", "Hologram").selected("Gradient")
            .visible(() -> page.isSelected("Look"));
    public final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFFF59E0B, 0xFF7C3AED, () -> page.isSelected("Look"));
    private final SliderSettings colourSpin = new SliderSettings("Colour spin", "How fast colours run around the brim. 0 stops them.")
            .range(0f, 10f).setValue(4f).visible(() -> page.isSelected("Look"));
    public final SliderSettings opacity = new SliderSettings("Opacity", "How see-through the hat is.")
            .range(0.15f, 1f).setValue(0.7f).visible(() -> page.isSelected("Look"));
    public final BooleanSetting rim = new BooleanSetting("Rim", "Solid line around the brim.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final BooleanSetting rimGlow = new BooleanSetting("Rim glow", "Soft light spilling off the brim.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final SelectSetting quality = new SelectSetting("Quality", "Smoothness of the hat. Lower is cheaper with many players.")
            .value("Low", "Medium", "High").selected("Medium").visible(() -> page.isSelected("Look"));

    private final Audience audience = new Audience("Self,Friends", () -> page.isSelected("Players"));
    private final ModuleFade fade = new ModuleFade(this, 0.35f);
    private final HatRenderer renderer = new HatRenderer(this);

    public ChinaHat() {
        super("ChinaHat", "Glowing hats on players: cone, pagoda, wizard or sombrero", ModuleCategory.RENDER);
        settings(page, shape, width, height, lift, followHead, spin, wobble,
                fill, color.mode, color.first, color.second, colourSpin, opacity, rim, rimGlow, quality,
                audience.showOn, audience.range, audience.fadeTime);
    }

    @Override
    public float visibility(PlayerEntityRenderState state) {
        float module = fade.get();
        float player = audience.fade(state.id, isState());
        return module * player;
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, LivingEntity entity, float alpha) {
        renderer.render(matrices, queue, state, model, alpha);
    }

    public int colorAt(int index, int segments, float alpha) {
        float shift = (System.currentTimeMillis() / 1000f * colourSpin.getValue() * 36f) % 360f;
        int phase = (int) (index * (360f / segments) + shift);
        return FxColor.replAlpha(color.get(phase), alpha);
    }

    public int segments() {
        return switch (quality.getSelected()) {
            case "Low" -> 24;
            case "High" -> 96;
            default -> 48;
        };
    }
}
