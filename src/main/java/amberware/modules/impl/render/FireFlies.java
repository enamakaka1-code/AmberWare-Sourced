package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.fireflies.FireFly;
import amberware.modules.impl.render.fireflies.FireFlyRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class FireFlies extends ModuleStructure {
    public static FireFlies getInstance() {
        return Instance.get(FireFlies.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Motion", "Spawn");

    private final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFFFFD166, 0xFFFF7A59, () -> page.isSelected("Look"));

    private final BooleanSetting randomHue = new BooleanSetting("Random colours", "Every firefly gets its own random hue.")
            .setValue(false).visible(() -> page.isSelected("Look"));

    private final SelectSetting body = new SelectSetting("Body", "What each firefly looks like.")
            .value("Orb", "Star", "Pixel").visible(() -> page.isSelected("Look"));

    private final SelectSetting trail = new SelectSetting("Trail", "Light: a bright streak. Smoke: a dark wisp. Off: no trail.")
            .value("Light", "Smoke", "Off").visible(() -> page.isSelected("Look"));

    private final SliderSettings flySize = new SliderSettings("Size", "Size of each firefly.")
            .range(0.5f, 3f).setValue(1f).visible(() -> page.isSelected("Look"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft halo around every firefly.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final BooleanSetting flicker = new BooleanSetting("Flicker", "Fireflies pulse and twinkle instead of glowing steadily.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final BooleanSetting sparks = new BooleanSetting("Sparks", "Tiny sparks fall off every firefly. Turn off for more FPS.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final SelectSetting behaviour = new SelectSetting("Behaviour",
            "Wander: drift around. Rise: float upwards like lanterns. Embers: shoot up and burn out. Swarm: circle around you.")
            .value("Wander", "Rise", "Embers", "Swarm").visible(() -> page.isSelected("Motion"));

    private final SliderSettings speed = new SliderSettings("Speed", "How fast fireflies move.")
            .range(0.3f, 2.5f).setValue(1f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings lifetime = new SliderSettings("Lifetime", "Seconds a firefly lives before fading out.")
            .range(2f, 12f).setValue(5.5f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings interval = new SliderSettings("Spawn interval", "Ticks between new fireflies. Lower = more.")
            .range(1, 10).setValue(3f).visible(() -> page.isSelected("Spawn"));

    private final SliderSettings maxFlies = new SliderSettings("Max fireflies", "Upper limit alive at once. Lower it for more FPS.")
            .range(10, 250).setValue(80f).visible(() -> page.isSelected("Spawn"));

    private final SliderSettings range = new SliderSettings("Range", "How far from you fireflies appear.")
            .range(4f, 20f).setValue(10f).visible(() -> page.isSelected("Spawn"));

    private final BooleanSetting nightOnly = new BooleanSetting("Only at night", "Fireflies fade in at dusk and disappear at dawn.")
            .setValue(false).visible(() -> page.isSelected("Spawn"));

    private final List<FireFly> flies = new ArrayList<>();
    private final FireFlyRenderer renderer = new FireFlyRenderer();
    private final Linger linger = new Linger();
    private int spawned;

    public FireFlies() {
        super("FireFlies", "Glowing fireflies, wisps, embers or a swarm around you", ModuleCategory.RENDER);
        settings(page, color.mode, color.first, color.second, randomHue, body, trail, flySize, glow, flicker, sparks,
                behaviour, speed, lifetime, interval, maxFlies, range, nightOnly);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, flies::clear);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        flies.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        float spd = speed.getValue();
        Vec3d owner = mc.player.getEntityPos();
        for (FireFly fly : flies) fly.update(mc.world, owner, spd);
        flies.removeIf(FireFly::isDead);

        if (nightOnly.isValue() && night() < 0.05f) return;
        if (mc.player.age % (interval.getInt() + 1) != 0) return;
        FireFly.Behaviour mode = switch (behaviour.getSelected()) {
            case "Rise" -> FireFly.Behaviour.RISE;
            case "Embers" -> FireFly.Behaviour.EMBERS;
            case "Swarm" -> FireFly.Behaviour.SWARM;
            default -> FireFly.Behaviour.WANDER;
        };
        int burst = mode == FireFly.Behaviour.EMBERS ? 3 : 2;
        long life = (long) (lifetime.getValue() * 1000f);
        float r = range.getValue();
        for (int i = 0; i < burst && flies.size() < maxFlies.getInt(); i++) {
            int c = randomHue.isValue() ? FxColor.hsb(ThreadLocalRandom.current().nextFloat(), 0.8f, 1f) : color.get(spawned++ * 11);
            Vec3d at = switch (mode) {
                case EMBERS -> spawnPos(r * 0.7, -1.0, 1.0);
                case SWARM -> owner.add(0, 1, 0);
                default -> spawnPos(i == 0 ? r : r * 0.6, -1.4, i == 0 ? 4.0 : 5.0);
            };
            flies.add(new FireFly(at, life, c, spd, mode));
        }
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || flies.isEmpty()) return;
        float opacity = linger.value() * (nightOnly.isValue() ? night() : 1f);
        renderer.render(e.getStack(), e.getPartialTicks(), flies, new FireFlyRenderer.Look(body.getSelected(), trail.getSelected(),
                sparks.isValue(), glow.isValue(), flicker.isValue(), flySize.getValue(), opacity));
    }

    private float night() {
        long time = mc.world.getTimeOfDay() % 24000L;
        if (time < 12000L) return 0f;
        if (time < 13500L) return (time - 12000L) / 1500f;
        if (time < 22500L) return 1f;
        return MathHelper.clamp((24000L - time) / 1500f, 0f, 1f);
    }

    private Vec3d spawnPos(double rangeXZ, double minY, double maxY) {
        Vec3d pos = randomAround(rangeXZ, minY, maxY);
        for (int i = 0; i < 30; i++) {
            double dx = pos.x - mc.player.getX(), dz = pos.z - mc.player.getZ();
            if (!solid(pos) && Math.sqrt(dx * dx + dz * dz) >= rangeXZ / 3.0) break;
            pos = randomAround(rangeXZ, minY, maxY);
        }
        return pos;
    }

    private Vec3d randomAround(double rangeXZ, double minY, double maxY) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return mc.player.getEntityPos().add(r.nextDouble(-rangeXZ, rangeXZ), r.nextDouble(minY, maxY), r.nextDouble(-rangeXZ, rangeXZ));
    }

    private boolean solid(Vec3d pos) {
        BlockState state = mc.world.getBlockState(BlockPos.ofFloored(pos));
        return !state.isAir() && state.getFluidState().isEmpty() && !state.isReplaceable();
    }
}
