package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.JumpEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.scanworld.ScanWave;
import amberware.modules.impl.render.scanworld.ScanWorldRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.repository.friend.FriendUtils;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public class ScanWorld extends ModuleStructure {
    public static ScanWorld getInstance() {
        return Instance.get(ScanWorld.class);
    }

    private static final byte DEATH_STATUS = 3;
    private static final byte TOTEM_STATUS = 35;
    private static final long KILL_WINDOW_MS = 6500L;

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Triggers", "Look", "Wave");

    private final MultiSelectSetting triggers = new MultiSelectSetting("Triggers", "What sends out a wave.")
            .value("Periodic", "Totem pop", "Kill", "Hit", "Damage taken", "Jump", "Enable")
            .selected("Periodic", "Totem pop", "Kill", "Enable")
            .visible(() -> page.isSelected("Triggers"));
    private final SliderSettings interval = new SliderSettings("Interval", "Seconds between periodic waves.")
            .range(1f, 15f).setValue(4f)
            .visible(() -> page.isSelected("Triggers") && triggers.isSelected("Periodic"));
    private final MultiSelectSetting totemFrom = new MultiSelectSetting("Totem pops from", "Whose totem pops send a wave.")
            .value("Self", "Friends", "Others").selected("Self", "Friends", "Others")
            .visible(() -> page.isSelected("Triggers") && triggers.isSelected("Totem pop"));
    private final MultiSelectSetting killTargets = new MultiSelectSetting("Kills of", "Which of your kills send a wave.")
            .value("Players", "Mobs").selected("Players", "Mobs")
            .visible(() -> page.isSelected("Triggers") && triggers.isSelected("Kill"));
    private final SliderSettings triggerRange = new SliderSettings("Trigger range", "Ignore events further away than this, in blocks.")
            .range(8, 256).setValue(96f)
            .visible(() -> page.isSelected("Triggers"));

    private final SelectSetting style = new SelectSetting("Style",
            "Scanlines = classic sweep, Grid = block grid, Solid = clean ring, Hex = honeycomb floor, "
                    + "Sonar = trailing echo rings, Contour = terrain height lines.")
            .value("Sonar", "Scanlines", "Grid", "Solid", "Hex", "Contour")
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings cellSize = new SliderSettings("Cell size", "Size of the grid or hex cells in blocks.")
            .range(0.5f, 4f).setValue(1.25f)
            .visible(() -> page.isSelected("Look") && (style.isSelected("Grid") || style.isSelected("Hex")));
    private final SliderSettings spacing = new SliderSettings("Line spacing", "Blocks between echo rings or contour lines.")
            .range(0.5f, 6f).setValue(1.5f)
            .visible(() -> page.isSelected("Look") && (style.isSelected("Sonar") || style.isSelected("Contour")));
    private final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFF4FA3FF, 0xFFB46BFF, () -> page.isSelected("Look"));
    private final SliderSettings brightness = new SliderSettings("Brightness", "Overall strength of the glow.")
            .range(0.2f, 2f).setValue(1f)
            .visible(() -> page.isSelected("Look"));

    private final SelectSetting shape = new SelectSetting("Shape",
            "Sphere grows in every direction. Cylinder is a wall of light that reaches every height.")
            .value("Sphere", "Cylinder")
            .visible(() -> page.isSelected("Wave"));
    private final BooleanSetting follow = new BooleanSetting("Follow you", "Waves you send out stay centred on you as you move.")
            .setValue(false)
            .visible(() -> page.isSelected("Wave"));
    private final SliderSettings burst = new SliderSettings("Burst", "Waves sent per trigger, one after another.")
            .range(1, 4).setValue(1f)
            .visible(() -> page.isSelected("Wave"));
    private final SliderSettings burstGap = new SliderSettings("Burst gap", "Seconds between the waves of one burst.")
            .range(0.1f, 1.5f).setValue(0.35f)
            .visible(() -> page.isSelected("Wave") && burst.getInt() > 1);
    private final SliderSettings duration = new SliderSettings("Duration", "How long one wave travels, in seconds.")
            .range(0.5f, 8f).setValue(2.5f)
            .visible(() -> page.isSelected("Wave"));
    private final SliderSettings width = new SliderSettings("Width", "Thickness of the wave in blocks.")
            .range(1f, 32f).setValue(9f)
            .visible(() -> page.isSelected("Wave"));
    private final SliderSettings radius = new SliderSettings("Radius", "How far the wave travels in blocks.")
            .range(10f, 256f).setValue(72f)
            .visible(() -> page.isSelected("Wave"));
    private final SliderSettings tail = new SliderSettings("Fade tail", "Part of the travel spent fading out.")
            .range(0.05f, 0.9f).setValue(0.35f)
            .visible(() -> page.isSelected("Wave"));
    private final SliderSettings maxWaves = new SliderSettings("Max waves", "Waves drawn at once. Lower is lighter on the GPU.")
            .range(1, 16).setValue(6f)
            .visible(() -> page.isSelected("Wave"));

    private final ScanWorldRenderer.Look look = new ScanWorldRenderer.Look();
    private final Matrix4f view = new Matrix4f();
    private long nextPeriodic;
    private int lastHitId = -1;
    private long lastHitTime;
    private int lastHurtTime;

    public ScanWorld() {
        super("ScanWorld", "Sends scanner waves across the world", ModuleCategory.RENDER);
        settings(page, triggers, interval, totemFrom, killTargets, triggerRange,
                style, cellSize, spacing, color.mode, color.first, color.second, brightness,
                shape, follow, burst, burstGap, duration, width, radius, tail, maxWaves);
    }

    @Override
    public void activate() {
        lastHitId = -1;
        nextPeriodic = System.currentTimeMillis() + (long) (interval.getValue() * 1000f);
        if (mc.player != null && triggers.isSelected("Enable")) fromSelf();
    }

    @Override
    public void deactivate() {
        ScanWorldRenderer.getInstance().clear();
    }

    private void fromSelf() {
        if (mc.player != null) send(mc.player.getEntityPos(), follow.isValue());
    }

    private void fromWorld(Vec3d at) {
        if (mc.player == null || at.squaredDistanceTo(mc.player.getEntityPos()) > triggerRange.getValue() * triggerRange.getValue()) return;
        send(at, false);
    }

    private void send(Vec3d center, boolean followPlayer) {
        ScanWorldRenderer renderer = ScanWorldRenderer.getInstance();
        long now = System.currentTimeMillis();
        long gap = (long) (burstGap.getValue() * 1000f);
        for (int i = 0; i < Math.max(1, burst.getInt()); i++) {
            renderer.add(new ScanWave(center, now + i * gap, followPlayer), maxWaves.getInt());
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        lastHitId = -1;
        ScanWorldRenderer.getInstance().clear();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        lastHitId = -1;
        ScanWorldRenderer.getInstance().clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        if (triggers.isSelected("Periodic") && now >= nextPeriodic) {
            fromSelf();
            nextPeriodic = now + (long) (interval.getValue() * 1000f);
        }
        int hurt = mc.player.hurtTime;
        if (triggers.isSelected("Damage taken") && hurt > lastHurtTime && hurt > 0) fromSelf();
        lastHurtTime = hurt;
    }

    @EventHandler
    public void onJump(JumpEvent e) {
        if (triggers.isSelected("Jump") && mc.player != null && e.getPlayer() == mc.player) fromSelf();
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        if (!(e.getTarget() instanceof LivingEntity living) || living == mc.player) return;
        lastHitId = living.getId();
        lastHitTime = System.currentTimeMillis();
        if (triggers.isSelected("Hit")) fromWorld(living.getEntityPos());
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend() || !(e.getPacket() instanceof EntityStatusS2CPacket packet) || mc.world == null) return;
        Entity entity = packet.getEntity(mc.world);
        if (entity == null) return;
        if (packet.getStatus() == TOTEM_STATUS && triggers.isSelected("Totem pop") && totemSourceAllowed(entity)) {
            Vec3d at = entity.getEntityPos();
            mc.execute(() -> fromWorld(at));
        } else if (packet.getStatus() == DEATH_STATUS && triggers.isSelected("Kill") && isOurKill(entity)) {
            lastHitId = -1;
            Vec3d at = entity.getEntityPos();
            mc.execute(() -> fromWorld(at));
        }
    }

    private boolean totemSourceAllowed(Entity entity) {
        if (entity == mc.player) return totemFrom.isSelected("Self");
        if (entity instanceof PlayerEntity && FriendUtils.isFriend(entity)) return totemFrom.isSelected("Friends");
        return totemFrom.isSelected("Others");
    }

    private boolean isOurKill(Entity entity) {
        if (!(entity instanceof LivingEntity) || entity.getId() != lastHitId) return false;
        if (System.currentTimeMillis() - lastHitTime > KILL_WINDOW_MS) return false;
        return entity instanceof PlayerEntity ? killTargets.isSelected("Players") : killTargets.isSelected("Mobs");
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        ScanWorldRenderer renderer = ScanWorldRenderer.getInstance();
        if (renderer.isIdle()) return;

        float k = brightness.getValue();
        int front = color.get(0);
        int back = color.mode.isSelected("Custom") ? color.second.getColor() : color.get(120);
        look.duration = duration.getValue();
        look.bandWidth = width.getValue();
        look.maxRadius = radius.getValue();
        look.tail = tail.getValue();
        look.maxWaves = maxWaves.getInt();
        look.cylinder = shape.isSelected("Cylinder");
        look.gridSize = cellSize.getValue();
        look.spacing = spacing.getValue();
        look.style = switch (style.getSelected()) {
            case "Grid" -> 1;
            case "Solid" -> 2;
            case "Hex" -> 3;
            case "Sonar" -> 4;
            case "Contour" -> 5;
            default -> 0;
        };
        look.sharpness = look.style == 2 ? 4f : 10f;
        look.innerColor = FxColor.replAlpha(back, Math.min(1f, 0.6f * k));
        look.edgeColor = FxColor.replAlpha(front, Math.min(1f, 0.45f * k));
        look.lineColor = FxColor.replAlpha(FxColor.overCol(front, 0xFFFFFFFF, 0.3f), Math.min(1f, 0.35f * k));

        view.set(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        float delta = e.getPartialTicks();
        renderer.render(view, look, () -> mc.player == null ? null : mc.player.getLerpedPos(delta));
    }
}
