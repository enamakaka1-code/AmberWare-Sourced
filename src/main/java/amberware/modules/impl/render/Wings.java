package amberware.modules.impl.render;

import amberware.modules.impl.render.cosmetics.Audience;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.impl.render.cosmetics.PlayerCosmetic;
import amberware.modules.impl.render.wings.WingsRenderer;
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

public class Wings extends ModuleStructure implements PlayerCosmetic {
    public static Wings getInstance() {
        return Instance.get(Wings.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of wing settings is shown below.")
            .value("Style", "Motion", "Look", "Players");

    public final SelectSetting style = new SelectSetting("Style", "Kind of wings.")
            .value("Angel", "Demon", "Butterfly", "Energy").selected("Angel")
            .visible(() -> page.isSelected("Style"));
    public final SliderSettings size = new SliderSettings("Size", "Wingspan.")
            .range(0.4f, 1.6f).setValue(0.85f).visible(() -> page.isSelected("Style"));
    public final SliderSettings opacity = new SliderSettings("Opacity", "How solid the wings are.")
            .range(0.15f, 1f).setValue(0.85f).visible(() -> page.isSelected("Style"));

    public final SliderSettings flapSpeed = new SliderSettings("Flap speed", "Flaps per second while standing.")
            .range(0.1f, 3f).setValue(0.6f).visible(() -> page.isSelected("Motion"));
    public final SliderSettings flapAmount = new SliderSettings("Flap amount", "How far the wings swing (degrees).")
            .range(0f, 60f).setValue(22f).visible(() -> page.isSelected("Motion"));
    public final BooleanSetting react = new BooleanSetting("React to movement", "Flaps faster while sprinting or falling.")
            .setValue(true).visible(() -> page.isSelected("Motion"));
    public final BooleanSetting glide = new BooleanSetting("Glide with elytra", "Spreads the wings flat while elytra flying.")
            .setValue(true).visible(() -> page.isSelected("Motion"));

    public final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFFFFFFFF, 0xFFFFD27A, () -> page.isSelected("Look"));
    public final BooleanSetting glowEdges = new BooleanSetting("Glow edges", "Light along the edges and bones.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final SliderSettings glowStrength = new SliderSettings("Glow strength", "How bright the edges glow.")
            .range(0.1f, 1f).setValue(0.5f).visible(() -> page.isSelected("Look") && glowEdges.isValue());

    private final Audience audience = new Audience("Self,Friends", () -> page.isSelected("Players"));
    private final ModuleFade fade = new ModuleFade(this, 0.45f);
    private final WingsRenderer renderer = new WingsRenderer(this);

    public Wings() {
        super("Wings", "Animated angel, demon, butterfly or energy wings on players", ModuleCategory.RENDER);
        settings(page, style, size, opacity, flapSpeed, flapAmount, react, glide,
                color.mode, color.first, color.second, glowEdges, glowStrength,
                audience.showOn, audience.range, audience.fadeTime);
    }

    @Override
    public float visibility(PlayerEntityRenderState state) {
        return fade.get() * audience.fade(state.id, isState());
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, LivingEntity entity, float alpha) {
        renderer.render(matrices, queue, state, model, entity, alpha);
    }
}
