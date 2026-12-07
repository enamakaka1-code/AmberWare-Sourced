package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.reflections.GroundFx;
import amberware.modules.impl.render.reflections.GroundFxRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import net.minecraft.util.math.MathHelper;

public class RealisticWater extends ModuleStructure {
    public static RealisticWater getInstance() {
        return Instance.get(RealisticWater.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Waves", "Look");

    private final SliderSettings height = new SliderSettings("Wave height", "How rough the surface is. 0 = glassy calm.")
            .range(0f, 2f).setValue(1f).visible(() -> page.isSelected("Waves"));
    private final SliderSettings size = new SliderSettings("Wave size", "Length of the waves. Higher = long ocean swells.")
            .range(0.4f, 3f).setValue(1f).visible(() -> page.isSelected("Waves"));
    private final SliderSettings speed = new SliderSettings("Wave speed", "How fast the waves travel.")
            .range(0.2f, 3f).setValue(1f).visible(() -> page.isSelected("Waves"));
    private final SliderSettings wind = new SliderSettings("Wind direction", "Compass direction the waves travel towards, in degrees.")
            .range(0f, 360f).setValue(35f).visible(() -> page.isSelected("Waves"));

    private final SliderSettings reflect = new SliderSettings("Reflections", "How mirror-like the surface is.")
            .range(0f, 1f).setValue(0.6f).visible(() -> page.isSelected("Look"));
    private final SliderSettings refraction = new SliderSettings("Refraction", "How much the waves bend what you see below the surface.")
            .range(0f, 1.5f).setValue(1f).visible(() -> page.isSelected("Look"));
    private final SliderSettings deep = new SliderSettings("Depth colour", "Deep water gets darker and bluer.")
            .range(0f, 1f).setValue(0.5f).visible(() -> page.isSelected("Look"));
    private final SliderSettings glints = new SliderSettings("Sun glints", "Sparkles of sun and moon light on the waves.")
            .range(0f, 2f).setValue(1f).visible(() -> page.isSelected("Look"));
    private final SliderSettings foam = new SliderSettings("Shore foam", "Foam lapping where water meets land.")
            .range(0f, 1f).setValue(0.6f).visible(() -> page.isSelected("Look"));

    private final Linger linger = new Linger(0.6, 0.6);
    private boolean leaving;

    public RealisticWater() {
        super("RealisticWater", "Moving waves, refraction, glints and foam on water", ModuleCategory.RENDER);
        settings(page, height, size, speed, wind, reflect, refraction, deep, glints, foam);
        GroundFxRenderer.registerPipelines();
    }

    @Override
    public void activate() {
        leaving = false;
        linger.enter();
    }

    @Override
    public void deactivate() {
        leaving = true;
        linger.leave(GroundFx::render, () -> {
            leaving = false;
            GroundFx.releaseIfIdle();
        });
    }

    @EventHandler(Priority.HIGH)
    public void onWorldRender(WorldRenderEvent e) {
        GroundFx.render(e);
    }

    public boolean contributes() {
        return isState() || leaving;
    }

    public void fill(GroundFxRenderer.Frame f) {
        float k = linger.value();
        f.water = true;
        f.waveHeight = height.getValue() * k;
        f.waveSize = size.getValue();
        f.waveSpeed = speed.getValue();
        f.windAngle = wind.getValue() * MathHelper.RADIANS_PER_DEGREE;
        f.waterReflect = reflect.getValue() * k;
        f.refraction = refraction.getValue();
        f.deepTint = deep.getValue() * k;
        f.glint *= glints.getValue() * k;
        f.foam = foam.getValue() * k;
    }
}
