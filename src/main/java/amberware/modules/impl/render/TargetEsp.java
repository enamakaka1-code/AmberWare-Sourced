package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.combatfx.EntityFilter;
import amberware.modules.impl.render.targetesp.TargetFrame;
import amberware.modules.impl.render.targetesp.TargetRenderer;
import amberware.modules.impl.render.targetesp.TargetTracker;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

public class TargetEsp extends ModuleStructure {
    public static TargetEsp getInstance() {
        return Instance.get(TargetEsp.class);
    }

    private static final String[] STYLES = {"Ghosts", "Image", "Ring", "Donut", "Cubes", "Reticle", "Tether"};

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Style", "Colour", "Target", "Extras");

    private final SelectSetting style = new SelectSetting("Style", "How the target is marked.")
            .value(STYLES).selected("Ghosts")
            .visible(() -> page.isSelected("Style"));
    private final SelectSetting overlay = new SelectSetting("Overlay", "A second style drawn on top of the first. None draws only one.")
            .value("None", "Ghosts", "Image", "Ring", "Donut", "Cubes", "Reticle", "Tether")
            .visible(() -> page.isSelected("Style"));
    private final SliderSettings speed = new SliderSettings("Speed", "Animation speed of every style.")
            .range(0.3f, 3.0f).setValue(1.0f)
            .visible(() -> page.isSelected("Style"));
    private final SelectSetting ghostPath = new SelectSetting("Ghost path", "How the ghosts fly around the target.")
            .value("Orbit", "Wave", "Figure 8", "Spiral", "Helix")
            .visible(() -> page.isSelected("Style") && uses("Ghosts"));
    private final SliderSettings glowStrength = new SliderSettings("Glow strength", "Brightness of the glow around the ghosts.")
            .range(0.0f, 1.0f).setValue(0.4f)
            .visible(() -> page.isSelected("Style") && uses("Ghosts"));
    private final SliderSettings glowSize = new SliderSettings("Glow size", "Size of the glow around the ghosts.")
            .range(0.2f, 2.0f).setValue(0.8f)
            .visible(() -> page.isSelected("Style") && uses("Ghosts"));
    private final SelectSetting image = new SelectSetting("Image", "Marker: brackets. Halo: a ring. Arrow: bobs above the head.")
            .value("Marker", "Halo", "Arrow")
            .visible(() -> page.isSelected("Style") && uses("Image"));
    private final SliderSettings imageSize = new SliderSettings("Image size", "Size of the image.")
            .range(0.25f, 3.0f).setValue(1.0f)
            .visible(() -> page.isSelected("Style") && uses("Image"));
    private final SliderSettings dotSize = new SliderSettings("Dot size", "Size of the donut's lights.")
            .range(0.5f, 2.5f).setValue(1.0f)
            .visible(() -> page.isSelected("Style") && uses("Donut"));
    private final BooleanSetting healthArc = new BooleanSetting("Health arc", "Reticle shows the target's health as an arc.")
            .setValue(true)
            .visible(() -> page.isSelected("Style") && uses("Reticle"));
    private final BooleanSetting scanRing = new BooleanSetting("Scan ring", "Reticle sweeps a ring up and down the target.")
            .setValue(true)
            .visible(() -> page.isSelected("Style") && uses("Reticle"));
    private final SliderSettings arcHeight = new SliderSettings("Arc height", "How much the tether curves upwards.")
            .range(0.0f, 2.0f).setValue(0.8f)
            .visible(() -> page.isSelected("Style") && uses("Tether"));
    private final SliderSettings pulses = new SliderSettings("Pulses", "Lights travelling along the tether.")
            .range(0, 6).setValue(3f)
            .visible(() -> page.isSelected("Style") && uses("Tether"));

    private final FxColorMode colour = new FxColorMode("Colour", "Gradient", 0xFFF59E0B, 0xFF7C3AED, () -> page.isSelected("Colour"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "Overall opacity of the effect.")
            .range(0.1f, 1.0f).setValue(1.0f)
            .visible(() -> page.isSelected("Colour"));
    private final BooleanSetting healthTint = new BooleanSetting("Health tint", "Shifts towards red as the target loses health.")
            .setValue(false)
            .visible(() -> page.isSelected("Colour"));
    private final BooleanSetting hitFlash = new BooleanSetting("Hit flash", "Flashes and squashes the effect when the target takes damage.")
            .setValue(true)
            .visible(() -> page.isSelected("Colour"));
    private final ColorSetting hitColour = new ColorSetting("Hit colour", "Colour of the hit flash.")
            .value(0xFFFF6464)
            .visible(() -> page.isSelected("Colour") && hitFlash.isValue());

    private final MultiSelectSetting sources = new MultiSelectSetting("Sources", "What counts as your target, checked in this order.")
            .value("Aura", "Last hit", "Looking at")
            .selected("Aura", "Last hit")
            .visible(() -> page.isSelected("Target"));
    private final SliderSettings hitMemory = new SliderSettings("Hit memory", "Seconds the last thing you hit stays marked.")
            .range(0.5f, 10.0f).setValue(3.0f)
            .visible(() -> page.isSelected("Target") && sources.isSelected("Last hit"));
    private final EntityFilter filter = new EntityFilter("Show on", () -> page.isSelected("Target"), 48.0f,
            EntityFilter.FRIENDS, EntityFilter.PLAYERS, EntityFilter.HOSTILES, EntityFilter.MOBS);
    private final BooleanSetting glide = new BooleanSetting("Glide", "The marker slides over to a new target instead of jumping.")
            .setValue(true)
            .visible(() -> page.isSelected("Target"));

    private final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Draw on top of blocks instead of hiding behind them.")
            .setValue(true)
            .visible(() -> page.isSelected("Extras"));
    private final BooleanSetting lockOn = new BooleanSetting("Lock-on snap", "Styles snap in from wide when a new target is picked.")
            .setValue(true)
            .visible(() -> page.isSelected("Extras"));
    private final SelectSetting quality = new SelectSetting("Quality", "Fewer particles and segments on Low.")
            .value("Low", "Medium", "High").selected("Medium")
            .visible(() -> page.isSelected("Extras"));
    private final SliderSettings fadeTime = new SliderSettings("Fade time", "Seconds to fade in and out.")
            .range(0.05f, 1.0f).setValue(0.2f)
            .visible(() -> page.isSelected("Extras"));

    private final TargetTracker tracker = new TargetTracker();
    private final BufferAllocator allocator = new BufferAllocator(262144);
    private final TargetFrame frame = new TargetFrame();
    private final FxAnimation visible = new FxAnimation();
    private final FxAnimation hurt = new FxAnimation();
    private final FxAnimation lock = new FxAnimation();
    private LivingEntity lastShown;
    private float time;
    private long lastFrame;

    public TargetEsp() {
        super("TargetEsp", "Animated marker around the entity you are fighting", ModuleCategory.RENDER);
        settings(page,
                style, overlay, speed, ghostPath, glowStrength, glowSize, image, imageSize, dotSize, healthArc, scanRing, arcHeight, pulses,
                colour.mode, colour.first, colour.second, opacity, healthTint, hitFlash, hitColour,
                sources, hitMemory, filter.showOn, filter.range, glide,
                throughWalls, lockOn, quality, fadeTime);
    }

    private boolean uses(String s) {
        return style.isSelected(s) || overlay.isSelected(s);
    }

    @Override
    public void deactivate() {
        tracker.reset();
        visible.set(0);
        lastShown = null;
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        tracker.reset();
        allocator.clear();
        lastShown = null;
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        tracker.onHit(e.getTarget());
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.world == null || mc.player == null) return;
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;

        LivingEntity target = tracker.pick(sources.isSelected("Aura"), sources.isSelected("Last hit"),
                sources.isSelected("Looking at"), hitMemory.getValue(), filter);
        visible.update();
        visible.run(target != null ? 1.0 : 0.0, fadeTime.getValue(), FxEasing.SINE_OUT, true);
        LivingEntity shown = tracker.shown();
        if (target != null && target != lastShown) {
            lastShown = target;
            if (lockOn.isValue()) {
                lock.set(1.0);
                lock.run(0.0, 0.45, FxEasing.CUBIC_OUT);
            }
        }
        lock.update();
        float alpha = visible.get() * opacity.getValue();
        if (alpha <= 0.002f || shown == null) return;
        time += dt;

        Vec3d anchor = tracker.updateAnchor(e.getPartialTicks(), glide.isValue());
        if (anchor == null) return;
        hurt.update();
        hurt.run(hitFlash.isValue() && shown.hurtTime > 0 ? shown.hurtTime / 10.0 : 0.0, 0.08, FxEasing.SINE_OUT, true);

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumerProvider.Immediate buffers = FxBuffers.of(allocator);
        TargetFrame f = frame;
        f.buffers = buffers;
        f.matrices = e.getStack();
        f.x = anchor.x - cam.x;
        f.y = anchor.y - cam.y;
        f.z = anchor.z - cam.z;
        f.width = tracker.width();
        f.height = tracker.height();
        f.alpha = alpha;
        f.hurt = hurt.get();
        f.lock = lockOn.isValue() ? lock.get() : 0.0f;
        f.health = tracker.health();
        f.walls = throughWalls.isValue();
        f.quality = switch (quality.getSelected()) {
            case "Low" -> 0.5f;
            case "High" -> 1.6f;
            default -> 1.0f;
        };
        f.time = time;
        f.dt = dt;
        selfPoint(f, camera, cam, e.getPartialTicks());
        float danger = tracker.danger();
        boolean tintHealth = healthTint.isValue();
        int flash = hitColour.getColor();
        float hit = f.hurt;
        f.palette = index -> {
            int c = colour.get(index);
            if (tintHealth) c = FxColor.overCol(c, 0xFFFF3B3B, danger * 0.85f);
            return hit > 0.001f ? FxColor.overCol(c, flash, hit) : c;
        };

        TargetRenderer.Settings s = new TargetRenderer.Settings(speed.getValue(), ghostPath.getSelected(), glowStrength.getValue(),
                glowSize.getValue(), image.getSelected(), imageSize.getValue(), dotSize.getValue(), healthArc.isValue(),
                scanRing.isValue(), arcHeight.getValue(), pulses.getInt());
        TargetRenderer.draw(f, style.getSelected(), s);
        if (!overlay.isSelected("None") && !overlay.isSelected(style.getSelected())) {
            TargetRenderer.draw(f, overlay.getSelected(), s);
        }
        buffers.draw();
    }

    private void selfPoint(TargetFrame f, Camera camera, Vec3d cam, float partialTicks) {
        if (mc.options.getPerspective().isFirstPerson()) {
            Vector3f hand = new Vector3f(0.28f, -0.32f, -0.75f).rotate(camera.getRotation());
            f.selfX = hand.x;
            f.selfY = hand.y;
            f.selfZ = hand.z;
        } else {
            Vec3d pos = mc.player.getLerpedPos(partialTicks);
            f.selfX = pos.x - cam.x;
            f.selfY = pos.y + mc.player.getHeight() * 0.62 - cam.y;
            f.selfZ = pos.z - cam.z;
        }
    }
}
