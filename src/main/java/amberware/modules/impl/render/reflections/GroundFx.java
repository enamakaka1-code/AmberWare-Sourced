package amberware.modules.impl.render.reflections;

import amberware.IMinecraft;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.Companion;
import amberware.modules.impl.render.DeathMarker;
import amberware.modules.impl.render.DropBeacons;
import amberware.modules.impl.render.FireFlies;
import amberware.modules.impl.render.Footsteps;
import amberware.modules.impl.render.GlowCubes;
import amberware.modules.impl.render.JumpCircle;
import amberware.modules.impl.render.JumpCube;
import amberware.modules.impl.render.KillEffect;
import amberware.modules.impl.render.LandingImpact;
import amberware.modules.impl.render.Orbiters;
import amberware.modules.impl.render.Particles;
import amberware.modules.impl.render.ProjectileTrails;
import amberware.modules.impl.render.Rain;
import amberware.modules.impl.render.RealisticSkies;
import amberware.modules.impl.render.RealisticWater;
import amberware.modules.impl.render.Reflections;
import amberware.modules.impl.render.TargetEsp;
import amberware.modules.impl.render.TotemGhost;
import amberware.modules.impl.render.Trails;
import amberware.modules.impl.render.WorldGrid;
import amberware.modules.impl.render.WorldParticles;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Matrix4f;

import java.util.Set;

public final class GroundFx implements IMinecraft {
    private static final GroundFxRenderer RENDERER = new GroundFxRenderer();
    private static final GroundFxRenderer.Frame FRAME = new GroundFxRenderer.Frame();
    private static final Matrix4f VIEW = new Matrix4f();
    private static WorldRenderEvent lastEvent;

    private static final Set<Class<?>> MIRRORED = Set.of(
            Trails.class, FireFlies.class, Orbiters.class, JumpCircle.class, JumpCube.class, LandingImpact.class,
            Footsteps.class, Particles.class, WorldParticles.class, GlowCubes.class, TargetEsp.class, TotemGhost.class,
            KillEffect.class, Companion.class, DeathMarker.class, ProjectileTrails.class, DropBeacons.class,
            WorldGrid.class, Rain.class);

    private GroundFx() {}

    public static boolean mirroring() {
        return RENDERER.isMirroring();
    }

    public static void render(WorldRenderEvent e) {
        if (mc.world == null || mc.player == null || RENDERER.isMirroring()) return;
        if (e == lastEvent) return;
        lastEvent = e;
        Reflections reflections = Reflections.getInstance();
        Rain rain = Rain.getInstance();
        RealisticWater water = RealisticWater.getInstance();
        boolean reflect = reflections != null && reflections.contributes();
        boolean wet = rain != null && rain.contributes();
        boolean waves = water != null && water.contributes();
        if (!reflect && !wet && !waves) return;

        ShelterMap.get().tick();
        float pt = e.getPartialTicks();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        GroundFxRenderer.Frame f = FRAME;
        f.reset();
        skyColours(f, pt);
        light(f, pt);
        if (reflect) reflections.fill(f, pt, cam);
        if (waves) water.fill(f);
        if (wet) rain.fillGround(f);
        if (f.strength <= 0.001f && f.wetness <= 0.001f && f.mirror <= 0.001f && !f.water) return;

        VIEW.set(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        if (f.mirror > 0.001f) {
            RENDERER.renderMirror(e, f.planeY, source -> MIRRORED.contains(source.getClass()));
        }
        RENDERER.render(f, VIEW, cam);
    }

    public static void releaseIfIdle() {
        Reflections reflections = Reflections.getInstance();
        Rain rain = Rain.getInstance();
        RealisticWater water = RealisticWater.getInstance();
        if ((reflections == null || !reflections.contributes()) && (rain == null || !rain.contributes())
                && (water == null || !water.contributes())) {
            RENDERER.close();
        }
    }

    private static void skyColours(GroundFxRenderer.Frame f, float pt) {
        RealisticSkies skies = RealisticSkies.getInstance();
        if (skies != null && skies.replacesSky()) {
            f.sky = skies.horizonColour();
            f.zenith = skies.zenithColour();
            return;
        }
        f.sky = attribute(EnvironmentAttributes.FOG_COLOR_VISUAL, pt, 0xB8CCE0);
        f.zenith = attribute(EnvironmentAttributes.SKY_COLOR_VISUAL, pt, 0x5A86C8);
    }

    private static int attribute(net.minecraft.world.attribute.EnvironmentAttribute<Integer> attribute, float pt, int fallback) {
        try {
            Integer c = mc.gameRenderer.getCamera().getEnvironmentAttributeInterpolator().get(attribute, pt);
            if (c != null) return c & 0xFFFFFF;
        } catch (RuntimeException ignored) {
        }
        return fallback;
    }

    private static void light(GroundFxRenderer.Frame f, float pt) {
        RealisticSkies skies = RealisticSkies.getInstance();
        if (skies != null && skies.replacesSky()) {
            float[] l = skies.glintLight();
            f.sunX = l[0];
            f.sunY = l[1];
            f.sunZ = l[2];
            f.glint = l[3];
            return;
        }
        float degrees = 0f;
        try {
            Float value = mc.gameRenderer.getCamera().getEnvironmentAttributeInterpolator()
                    .get(EnvironmentAttributes.SUN_ANGLE_VISUAL, pt);
            if (value != null) degrees = value;
        } catch (RuntimeException ignored) {
        }
        float a = degrees * MathHelper.RADIANS_PER_DEGREE;
        float x = -MathHelper.sin(a), y = MathHelper.cos(a), z = 0.18f;
        float len = MathHelper.sqrt(x * x + y * y + z * z);
        boolean moon = y < -0.04f;
        float s = moon ? -1f / len : 1f / len;
        f.sunX = x * s;
        f.sunY = y * s;
        f.sunZ = z * s;
        float up = MathHelper.clamp((f.sunY + 0.05f) / 0.15f, 0f, 1f);
        f.glint = up * (moon ? 0.25f : 1f);
    }
}
