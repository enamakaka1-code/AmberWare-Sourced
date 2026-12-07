package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.hiteffect.HitEffects;
import amberware.modules.impl.render.hiteffect.fx.FxEffects;
import amberware.modules.impl.render.hiteffect.fx.FxMesh;
import amberware.modules.impl.render.hiteffect.fx.FxRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.Instance;
import amberware.util.render.Render3D;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class HitEffect extends ModuleStructure {
    public static HitEffect getInstance() {
        return Instance.get(HitEffect.class);
    }

    private static final String[] PRESETS = {"Slash", "Sparks", "Shockwave", "Sparkle", "Lightning", "Blood", "Ripple"};
    private static final int MAX_EFFECTS = 40;

    public SelectSetting preset = new SelectSetting("Preset",
            "Slash = a glowing blade cut sweeps through them and burns away, with a crossing second cut. "
                    + "Sparks = molten sparks spray out, fall and skitter across the floor. "
                    + "Shockwave = energy rings tear across the ground. Sparkle = twinkling magic sparkles. "
                    + "Lightning = a forked bolt strikes them (silent, only you see it). "
                    + "Blood = droplets spray and splat on the ground. Ripple = a wave runs over the blocks. "
                    + "Random = a different one every hit.")
            .value("Slash", "Sparks", "Shockwave", "Sparkle", "Lightning", "Blood", "Ripple", "Random")
            .selected("Slash");

    public SelectSetting colorMode = new SelectSetting("Colour",
            "Theme = your ClickGUI theme colour. Custom = the colour below. Rainbow = cycles through colours. "
                    + "Blood is always red.")
            .value("Theme", "Custom", "Rainbow")
            .selected("Theme");

    public ColorSetting colorSetting = new ColorSetting("Custom colour", "Colour used when Colour is set to Custom.")
            .value(0xFFB389FF)
            .visible(() -> colorMode.isSelected("Custom"));

    public SliderSettings size = new SliderSettings("Size", "How big the effect is.")
            .range(0.5f, 2.0f)
            .setValue(1.0f);

    public SliderSettings speed = new SliderSettings("Speed", "How fast the effect plays. 1 = normal.")
            .range(0.5f, 2.0f)
            .setValue(1.0f);

    public BooleanSetting damageNumbers = new BooleanSetting("Damage numbers",
            "Shows how much damage each hit did, floating up from the target. Bigger and gold on critical hits.")
            .setValue(true);

    public BooleanSetting onlyPlayers = new BooleanSetting("Only players",
            "Only play effects when you hit players, not mobs.")
            .setValue(false);

    private record Running(FxEffects.Effect effect, long startNanos, float speed) {
        float age(long now) {
            return (now - startNanos) / 1e9f * speed;
        }
    }

    private final FxRenderer renderer = new FxRenderer();
    private final FxMesh glowMesh = new FxMesh();
    private final FxMesh solidMesh = new FxMesh();
    private final List<Running> running = new ArrayList<>();
    private final List<HitEffects.Fx> overlays = new ArrayList<>();
    private final List<PendingHit> pending = new ArrayList<>();
    private final Random random = new Random();
    private final HitEffects.Palette overlayPalette = this::colour;
    private final FxEffects.Palette palette = this::colour;
    private final Vector3f right = new Vector3f(1, 0, 0);
    private final Vector3f up = new Vector3f(0, 1, 0);
    private final Vector3f forward = new Vector3f(0, 0, 1);
    private long lastFrameNanos;

    private static final class PendingHit {
        final LivingEntity target;
        final float before;
        final boolean crit;
        int ticksLeft = 12;

        PendingHit(LivingEntity target, boolean crit) {
            this.target = target;
            this.before = target.getHealth() + target.getAbsorptionAmount();
            this.crit = crit;
        }
    }

    public HitEffect() {
        super("HitEffect", "Effects when you hit something", ModuleCategory.RENDER);
        settings(preset, colorMode, colorSetting, size, speed, damageNumbers, onlyPlayers);
    }

    @Override
    public void deactivate() {
        running.clear();
        overlays.clear();
        pending.clear();
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        Entity target = e.getTarget();
        if (target == null || mc.world == null || mc.player == null) return;
        if (onlyPlayers.isValue() && !(target instanceof PlayerEntity)) return;

        spawn(target);
        if (damageNumbers.isValue() && target instanceof LivingEntity living) {
            pending.add(new PendingHit(living, isCrit()));
        }
    }

    private void spawn(Entity target) {
        Box box = target.getBoundingBox();
        Vec3d centre = new Vec3d((box.minX + box.maxX) / 2, box.minY + box.getLengthY() * 0.6, (box.minZ + box.maxZ) / 2);
        Vec3d camera = Render3D.lastCameraPos;
        Vec3d towardCamera = camera.subtract(centre);
        double length = towardCamera.length();
        Vec3d front = length > 1e-4
                ? centre.add(towardCamera.multiply((box.getLengthX() / 2 + 0.12) / length))
                : centre;
        Vector3d hit = new Vector3d(front.x, front.y, front.z);
        double ground = HitEffects.groundY(centre);
        float s = size.getValue(), sp = speed.getValue();

        String chosen = preset.isSelected("Random") ? PRESETS[random.nextInt(PRESETS.length)] : preset.getSelected();
        FxEffects.Effect effect = switch (chosen) {
            case "Sparks" -> new FxEffects.Sparks(hit, ground, s, palette, random);
            case "Shockwave" -> new FxEffects.Shockwave(hit, ground, s, palette, random);
            case "Sparkle" -> new FxEffects.Sparkle(hit, s, palette, random);
            case "Lightning" -> new FxEffects.Lightning(hit, ground, s, palette, random);
            case "Blood" -> new FxEffects.Blood(hit, ground, s, random);
            case "Ripple" -> null;
            default -> new FxEffects.Slash(hit, ground, right, up, forward, s, palette, random);
        };
        if (effect == null) {
            addOverlay(new HitEffects.Ripple(centre, sp, s, overlayPalette));
            return;
        }
        if (running.size() >= MAX_EFFECTS) running.remove(0);
        running.add(new Running(effect, System.nanoTime(), sp));
    }

    private void addOverlay(HitEffects.Fx fx) {
        if (overlays.size() >= MAX_EFFECTS) overlays.remove(0);
        overlays.add(fx);
    }

    private boolean isCrit() {
        PlayerEntity p = mc.player;
        return p.fallDistance > 0 && !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater()
                && !p.hasStatusEffect(StatusEffects.BLINDNESS) && !p.hasVehicle() && !p.isSprinting()
                && p.getAttackCooldownProgress(0.5f) > 0.9f;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        Iterator<PendingHit> it = pending.iterator();
        while (it.hasNext()) {
            PendingHit hit = it.next();
            LivingEntity target = hit.target;
            float now = target.isAlive() ? target.getHealth() + target.getAbsorptionAmount() : 0f;
            if (now < hit.before - 0.01f) {
                Box box = target.getBoundingBox();
                Vec3d top = new Vec3d((box.minX + box.maxX) / 2, box.maxY + 0.25, (box.minZ + box.maxZ) / 2);
                addOverlay(new HitEffects.DamageNumber(top, hit.before - now, hit.crit, speed.getValue(), overlayPalette, random));
                it.remove();
            } else if (--hit.ticksLeft <= 0 || target.isRemoved()) {
                it.remove();
            }
        }
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.world == null) {
            running.clear();
            overlays.clear();
            return;
        }
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        right.set(modelView.m00(), modelView.m10(), modelView.m20()).normalize();
        up.set(modelView.m01(), modelView.m11(), modelView.m21()).normalize();
        forward.set(-modelView.m02(), -modelView.m12(), -modelView.m22()).normalize();

        long now = System.nanoTime();
        float frame = lastFrameNanos == 0L ? 1f / 60f : Math.min(0.05f, (now - lastFrameNanos) / 1e9f);
        lastFrameNanos = now;

        overlays.removeIf(HitEffects.Fx::finished);
        for (HitEffects.Fx fx : overlays) fx.renderWorld();

        if (running.isEmpty()) return;
        Vec3d camera = Render3D.lastCameraPos;
        glowMesh.begin(camera.x, camera.y, camera.z, right, up, forward);
        solidMesh.begin(camera.x, camera.y, camera.z, right, up, forward);
        Iterator<Running> it = running.iterator();
        while (it.hasNext()) {
            Running r = it.next();
            float age = r.age(now);
            if (age > r.effect().duration()) {
                it.remove();
                continue;
            }
            r.effect().emit(glowMesh, solidMesh, age, frame * r.speed());
        }
        renderer.draw(glowMesh, solidMesh, modelView);
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.world == null) return;
        for (HitEffects.Fx fx : overlays) fx.renderScreen();
    }

    private int colour(float shift) {
        return switch (colorMode.getSelected()) {
            case "Custom" -> colorSetting.getColor() & 0xFFFFFF;
            case "Rainbow" -> Color.HSBtoRGB(((System.currentTimeMillis() % 3000L) / 3000f + shift) % 1f, 0.65f, 1f) & 0xFFFFFF;
            default -> ColorTheme.getActive().accent.getRGB() & 0xFFFFFF;
        };
    }
}
