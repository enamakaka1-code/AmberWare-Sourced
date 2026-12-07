package amberware.modules.impl.render;

import amberware.modules.impl.render.cosmetics.Audience;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.impl.render.cosmetics.PlayerCosmetic;
import amberware.modules.impl.render.soulaura.AuraRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;

public class SoulAura extends ModuleStructure implements PlayerCosmetic {
    public static SoulAura getInstance() {
        return Instance.get(SoulAura.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of aura settings is shown below.")
            .value("Style", "Reactivity", "Look", "Players");

    public final SliderSettings strands = new SliderSettings("Strands", "Number of rising energy strands.")
            .range(2, 8).setValue(4f).visible(() -> page.isSelected("Style"));
    public final SliderSettings height = new SliderSettings("Height", "How high the strands climb.")
            .range(1.2f, 3.2f).setValue(2.2f).visible(() -> page.isSelected("Style"));
    public final SliderSettings radius = new SliderSettings("Radius", "How far the aura reaches from the body.")
            .range(0.3f, 1.1f).setValue(0.55f).visible(() -> page.isSelected("Style"));
    public final SliderSettings twist = new SliderSettings("Twist", "Turns each strand makes on the way up.")
            .range(0f, 3f).setValue(1.2f).visible(() -> page.isSelected("Style"));
    public final SliderSettings width = new SliderSettings("Strand width", "Thickness of the strands.")
            .range(0.02f, 0.14f).setValue(0.06f).visible(() -> page.isSelected("Style"));
    public final SliderSettings speed = new SliderSettings("Speed", "How fast the aura swirls.")
            .range(0.1f, 3f).setValue(1f).visible(() -> page.isSelected("Style"));
    public final BooleanSetting disc = new BooleanSetting("Ground disc", "A glowing disc with a turning rune ring under the feet.")
            .setValue(true).visible(() -> page.isSelected("Style"));
    public final SliderSettings discSize = new SliderSettings("Disc size", "Size of the ground disc.")
            .range(0.5f, 2.5f).setValue(1.4f).visible(() -> page.isSelected("Style") && disc.isValue());
    public final BooleanSetting embers = new BooleanSetting("Embers", "Sparks drifting up through the aura.")
            .setValue(true).visible(() -> page.isSelected("Style"));
    public final SliderSettings emberCount = new SliderSettings("Ember count", "How many sparks.")
            .range(4, 40).setValue(14f).visible(() -> page.isSelected("Style") && embers.isValue());
    public final BooleanSetting flicker = new BooleanSetting("Flicker", "Unsteady, living light.")
            .setValue(true).visible(() -> page.isSelected("Style"));

    public final BooleanSetting healthReactive = new BooleanSetting("Health reactive", "Swirls faster and shifts to the danger colour at low health.")
            .setValue(true).visible(() -> page.isSelected("Reactivity"));
    public final ColorSetting dangerColor = new ColorSetting("Danger colour", "Colour the aura turns at low health.")
            .value(0xFFFF2A3D).visible(() -> page.isSelected("Reactivity") && healthReactive.isValue());
    public final BooleanSetting combatBoost = new BooleanSetting("Combat boost", "Flares up when hit or swinging.")
            .setValue(true).visible(() -> page.isSelected("Reactivity"));

    public final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFF66E0FF, 0xFF7C3AED, () -> page.isSelected("Look"));
    public final SliderSettings intensity = new SliderSettings("Intensity", "Overall brightness.")
            .range(0.1f, 1f).setValue(0.6f).visible(() -> page.isSelected("Look"));
    public final SelectSetting quality = new SelectSetting("Quality", "Strand smoothness. Lower is cheaper with many players.")
            .value("Low", "Medium", "High").selected("Medium").visible(() -> page.isSelected("Look"));

    private final Audience audience = new Audience("Self", () -> page.isSelected("Players"));
    private final ModuleFade fade = new ModuleFade(this, 0.6f);
    private final AuraRenderer renderer = new AuraRenderer(this);

    public SoulAura() {
        super("SoulAura", "Swirling energy aura around players that flares in combat", ModuleCategory.RENDER);
        settings(page, strands, height, radius, twist, width, speed, disc, discSize, embers, emberCount, flicker,
                healthReactive, dangerColor, combatBoost,
                color.mode, color.first, color.second, intensity, quality,
                audience.showOn, audience.range, audience.fadeTime);
    }

    @Override
    public float visibility(PlayerEntityRenderState state) {
        return fade.get() * audience.fade(state.id, isState());
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, LivingEntity entity, float alpha) {
        renderer.render(matrices, queue, state, entity, alpha);
    }

    public int segments() {
        return switch (quality.getSelected()) {
            case "Low" -> 12;
            case "High" -> 40;
            default -> 24;
        };
    }
}
