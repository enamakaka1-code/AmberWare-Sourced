package amberware.modules.impl.render;

import amberware.modules.impl.render.cosmetics.Audience;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.impl.render.cosmetics.PlayerCosmetic;
import amberware.modules.impl.render.halo.HaloRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;

public class Halo extends ModuleStructure implements PlayerCosmetic {
    public static Halo getInstance() {
        return Instance.get(Halo.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of halo settings is shown below.")
            .value("Style", "Motion", "Look", "Players");

    public final SelectSetting style = new SelectSetting("Style", "What floats above the head.")
            .value("Ring", "Thorn crown", "Star crown", "Horns").selected("Ring")
            .visible(() -> page.isSelected("Style"));
    public final SliderSettings size = new SliderSettings("Size", "Radius of the halo.")
            .range(0.15f, 0.6f).setValue(0.3f).visible(() -> page.isSelected("Style"));
    public final SliderSettings thickness = new SliderSettings("Thickness", "How thick the ring is.")
            .range(0.01f, 0.08f).setValue(0.03f).visible(() -> page.isSelected("Style"));
    public final SliderSettings lift = new SliderSettings("Height", "How high above the head it floats.")
            .range(0.05f, 0.6f).setValue(0.22f)
            .visible(() -> page.isSelected("Style") && !style.isSelected("Horns"));
    public final SliderSettings tilt = new SliderSettings("Tilt", "Leans the halo backwards (degrees).")
            .range(0f, 45f).setValue(12f)
            .visible(() -> page.isSelected("Style") && !style.isSelected("Horns"));
    public final SliderSettings points = new SliderSettings("Points", "Number of spikes on the star crown.")
            .range(3, 12).setValue(7f).visible(() -> page.isSelected("Style") && style.isSelected("Star crown"));
    public final SliderSettings hornLength = new SliderSettings("Horn length", "How long the horns are.")
            .range(0.2f, 1f).setValue(0.55f).visible(() -> page.isSelected("Style") && style.isSelected("Horns"));

    public final SliderSettings spinSpeed = new SliderSettings("Spin", "Degrees per second the halo turns.")
            .range(0f, 180f).setValue(35f).visible(() -> page.isSelected("Motion") && !style.isSelected("Horns"));
    public final SliderSettings bob = new SliderSettings("Bob", "How far it floats up and down.")
            .range(0f, 0.12f).setValue(0.03f).visible(() -> page.isSelected("Motion") && !style.isSelected("Horns"));
    public final SliderSettings bobSpeed = new SliderSettings("Bob speed", "How fast it floats up and down.")
            .range(0.2f, 4f).setValue(1.2f).visible(() -> page.isSelected("Motion") && !style.isSelected("Horns"));
    public final BooleanSetting pulse = new BooleanSetting("Pulse", "Breathes brighter and dimmer.")
            .setValue(true).visible(() -> page.isSelected("Motion"));

    public final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFFFFE08A, 0xFFFFFFFF, () -> page.isSelected("Look"));
    public final SliderSettings opacity = new SliderSettings("Opacity", "How solid the halo is.")
            .range(0.15f, 1f).setValue(0.85f).visible(() -> page.isSelected("Look"));
    public final BooleanSetting glow = new BooleanSetting("Glow", "Soft light around the halo.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final SliderSettings glowSize = new SliderSettings("Glow size", "How far the light spreads.")
            .range(0.02f, 0.25f).setValue(0.09f).visible(() -> page.isSelected("Look") && glow.isValue());
    public final SelectSetting quality = new SelectSetting("Quality", "Smoothness. Lower is cheaper with many players.")
            .value("Low", "Medium", "High").selected("Medium").visible(() -> page.isSelected("Look"));

    private final Audience audience = new Audience("Self,Friends", () -> page.isSelected("Players"));
    private final ModuleFade fade = new ModuleFade(this, 0.4f);
    private final HaloRenderer renderer = new HaloRenderer(this);

    public Halo() {
        super("Halo", "Floating halo, thorn crown, star crown or horns above heads", ModuleCategory.RENDER);
        settings(page, style, size, thickness, lift, tilt, points, hornLength,
                spinSpeed, bob, bobSpeed, pulse,
                color.mode, color.first, color.second, opacity, glow, glowSize, quality,
                audience.showOn, audience.range, audience.fadeTime);
    }

    @Override
    public float visibility(PlayerEntityRenderState state) {
        return fade.get() * audience.fade(state.id, isState());
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, LivingEntity entity, float alpha) {
        renderer.render(matrices, queue, state, model, alpha);
    }

    public int segments() {
        return switch (quality.getSelected()) {
            case "Low" -> 32;
            case "High" -> 96;
            default -> 56;
        };
    }
}
