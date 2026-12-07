package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.JumpEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.ambientfx.Shapes;
import amberware.modules.impl.render.ambientfx.ShowOn;
import amberware.modules.impl.render.jumpcube.JumpCubeRenderer;
import amberware.modules.impl.render.jumpcube.PixelCube;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class JumpCube extends ModuleStructure {
    public static JumpCube getInstance() {
        return Instance.get(JumpCube.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Motion", "Targets");

    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFF34D399, 0xFF22D3EE, () -> page.isSelected("Look"));

    private final SelectSetting shape = new SelectSetting("Shape", "Shape of every piece. Mixed uses all of them.")
            .value("Cube", "Pyramid", "Gem", "Mixed").visible(() -> page.isSelected("Look"));

    private final SliderSettings size = new SliderSettings("Size", "Size in blocks.")
            .range(0.05f, 0.45f).setValue(0.18f).visible(() -> page.isSelected("Look"));

    private final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Stay visible behind blocks.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft halo around every piece.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final SelectSetting pattern = new SelectSetting("Pattern",
            "Scatter: pieces pop up on blocks around you. Ring: a circle that turns around your feet. Ripple: scattered pieces hop outward from you.")
            .value("Scatter", "Ring", "Ripple").visible(() -> page.isSelected("Motion"));

    private final SelectSetting hop = new SelectSetting("Hop on", "When pieces jump: when their owner jumps, or on their own all the time.")
            .value("Jump", "Always").visible(() -> page.isSelected("Motion"));

    private final SliderSettings jumpHeight = new SliderSettings("Hop height", "How high pieces hop.")
            .range(0.5f, 2.5f).setValue(1f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings spinSpeed = new SliderSettings("Flip speed", "How fast a hop (and its flip) plays.")
            .range(0.5f, 2.5f).setValue(1f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings rate = new SliderSettings("Spawn rate", "New pieces per tick (Scatter and Ripple).")
            .range(1, 10).setValue(3f).visible(() -> page.isSelected("Motion") && !pattern.isSelected("Ring"));

    private final SliderSettings lifetime = new SliderSettings("Lifetime", "Seconds a scattered piece stays before fading.")
            .range(1f, 6f).setValue(2f).visible(() -> page.isSelected("Motion") && !pattern.isSelected("Ring"));

    private final SliderSettings ringCount = new SliderSettings("Ring pieces", "How many pieces form the ring.")
            .range(4, 24).setValue(12f).visible(() -> page.isSelected("Motion") && pattern.isSelected("Ring"));

    private final SliderSettings ringRadius = new SliderSettings("Ring radius", "Distance of the ring from your feet.")
            .range(0.5f, 3f).setValue(1.2f).visible(() -> page.isSelected("Motion") && pattern.isSelected("Ring"));

    private final SliderSettings ringSpin = new SliderSettings("Ring spin", "How fast the ring turns.")
            .range(0f, 3f).setValue(0.6f).visible(() -> page.isSelected("Motion") && pattern.isSelected("Ring"));

    private final ShowOn showOn = new ShowOn(new String[]{"Self", "Friends", "Players"}, new String[]{"Self"}, 24f, 64f,
            () -> page.isSelected("Targets"));

    private final SliderSettings maxCubes = new SliderSettings("Max pieces", "Cap on pieces alive at once. Lower it for more FPS.")
            .range(30, 600).setValue(250f).visible(() -> page.isSelected("Targets"));

    private final Random random = new Random();
    private final List<PixelCube> cubes = new ArrayList<>();
    private final Map<Integer, Boolean> wasOnGround = new HashMap<>();
    private final JumpCubeRenderer renderer = new JumpCubeRenderer();
    private final Linger linger = new Linger();
    private String lastPattern = "";

    public JumpCube() {
        super("JumpCube", "Glowing shapes hop around you when you jump: scatter, ring or ripple", ModuleCategory.RENDER);
        settings(page, color.mode, color.first, color.second, shape, size, throughWalls, glow,
                pattern, hop, jumpHeight, spinSpeed, rate, lifetime, ringCount, ringRadius, ringSpin,
                showOn.who, showOn.range, maxCubes);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, this::reset);
    }

    private void reset() {
        cubes.clear();
        wasOnGround.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        reset();
    }

    @EventHandler
    public void onJump(JumpEvent e) {
        if (e.getPlayer() == mc.player && hop.isSelected("Jump") && showOn.accepts(mc.player)) hopFor(mc.player);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        if (!pattern.getSelected().equals(lastPattern)) {
            cubes.forEach(PixelCube::leave);
            lastPattern = pattern.getSelected();
        }

        Set<Integer> owners = new HashSet<>();
        for (PlayerEntity player : showOn.wantsOthers() ? mc.world.getPlayers() : List.of(mc.player)) {
            if (!showOn.accepts(player)) continue;
            owners.add(player.getId());
            detectJump(player);
            if (pattern.isSelected("Ring")) keepRing(player);
            else spawnScatter(player);
        }

        boolean always = hop.isSelected("Always");
        for (PixelCube c : cubes) {
            PlayerEntity owner = mc.world.getEntityById(c.ownerId) instanceof PlayerEntity p ? p : null;
            if (!owners.contains(c.ownerId)) c.leave();
            c.tick(owner == null ? null : owner.getEntityPos());
            if (always && random.nextInt(40) == 0) c.tryHop(random, jumpHeight.getValue(), spinSpeed.getValue(), 0);
        }
        cubes.removeIf(PixelCube::dead);
        wasOnGround.keySet().retainAll(owners);
    }

    private void detectJump(PlayerEntity player) {
        if (player == mc.player) return;
        Boolean was = wasOnGround.put(player.getId(), player.isOnGround());
        if (Boolean.TRUE.equals(was) && !player.isOnGround() && player.getVelocity().y > 0.2 && hop.isSelected("Jump")) hopFor(player);
    }

    private void hopFor(PlayerEntity owner) {
        boolean ripple = pattern.isSelected("Ripple"), ring = pattern.isSelected("Ring");
        int slot = 0;
        for (PixelCube c : cubes) {
            if (c.ownerId != owner.getId()) continue;
            int delay = 0;
            if (ripple && c.pos != null) delay = (int) Math.round(c.pos.distanceTo(owner.getEntityPos()) * 2.2);
            if (ring) delay = slot++;
            c.tryHop(random, jumpHeight.getValue(), spinSpeed.getValue(), delay);
        }
    }

    private void keepRing(PlayerEntity owner) {
        int want = ringCount.getInt(), have = 0;
        for (PixelCube c : cubes) if (c.ownerId == owner.getId() && c.isRing() && !c.dead()) have++;
        for (int i = have; i < want && cubes.size() < maxCubes.getInt(); i++) {
            cubes.add(new PixelCube(null, owner.getId(), -1, random.nextInt(1000), pickShape()));
        }
        if (have > want) {
            for (PixelCube c : cubes) {
                if (have <= want) break;
                if (c.ownerId == owner.getId() && c.isRing()) {
                    c.leave();
                    have--;
                }
            }
        }
    }

    private void spawnScatter(PlayerEntity owner) {
        Vec3d at = owner.getEntityPos();
        List<BlockPos> spots = placeableAround(at);
        long life = (long) (lifetime.getValue() * 1000f);
        for (int i = 0; i < rate.getInt() && !spots.isEmpty() && cubes.size() < maxCubes.getInt(); i++) {
            Vec3d p = spawnPoint(spots.get(random.nextInt(spots.size())), at);
            if (p != null) cubes.add(new PixelCube(p, owner.getId(), life, random.nextInt(1000), pickShape()));
        }
    }

    private Shapes.Shape pickShape() {
        String s = shape.getSelected();
        if (s.equals("Mixed")) s = new String[]{"Cube", "Pyramid", "Gem"}[random.nextInt(3)];
        return Shapes.byName(s);
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || cubes.isEmpty()) return;
        renderer.render(e.getStack(), e.getPartialTicks(), cubes, new JumpCubeRenderer.Look(color, size.getValue(),
                throughWalls.isValue(), glow.isValue(), ringRadius.getValue(), ringSpin.getValue(), linger.value()));
    }

    private List<BlockPos> placeableAround(Vec3d center) {
        List<BlockPos> result = new ArrayList<>();
        double max = 2.6;
        for (double x = center.x - max; x < center.x + max; x++) {
            for (double z = center.z - max; z < center.z + max; z++) {
                for (double y = center.y - 2.0; y < center.y + 1.0; y++) {
                    BlockPos pos = BlockPos.ofFloored(x, y, z);
                    if (mc.world.isAir(pos) && !mc.world.isAir(pos.down()) && !result.contains(pos)
                            && mc.world.getOtherEntities(null, new Box(pos)).isEmpty()) {
                        result.add(pos);
                    }
                }
            }
        }
        return result;
    }

    private Vec3d spawnPoint(BlockPos pos, Vec3d center) {
        double px = 0.0625, half = px / 2.0;
        for (int attempt = 0; attempt < 64; attempt++) {
            Vec3d v = new Vec3d(pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble());
            double dst = v.distanceTo(center);
            if (dst >= 0.6 && dst <= 2.6) {
                return new Vec3d(Math.floor(v.x * 16.0) / 16.0 + half, Math.floor(v.y) + size.getValue() * 0.25,
                        Math.floor(v.z * 16.0) / 16.0 + half);
            }
        }
        return null;
    }
}
