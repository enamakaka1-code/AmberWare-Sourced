package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.combatfx.EntityFilter;
import amberware.modules.impl.render.combatfx.ScreenPoint;
import amberware.modules.impl.render.deathmarker.DeathRecord;
import amberware.modules.impl.render.deathmarker.DeathRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.font.Fonts;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public class DeathMarker extends ModuleStructure {
    public static DeathMarker getInstance() {
        return Instance.get(DeathMarker.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Marker", "Colour", "Who");

    private final SelectSetting style = new SelectSetting("Style", "Skull: a floating skull. Pillar: a column of light. Tombstone: a small gravestone.")
            .value("Skull", "Pillar", "Tombstone").selected("Skull")
            .visible(() -> page.isSelected("Marker"));
    private final SliderSettings pillarHeight = new SliderSettings("Pillar height", "Height of the light pillar, in blocks.")
            .range(2.0f, 40.0f).setValue(12.0f)
            .visible(() -> page.isSelected("Marker") && style.isSelected("Pillar"));
    private final SliderSettings lifetime = new SliderSettings("Lifetime", "Minutes a marker stays before fading away.")
            .range(0.5f, 30.0f).setValue(5.0f)
            .visible(() -> page.isSelected("Marker"));
    private final BooleanSetting labels = new BooleanSetting("Labels", "Name and how long ago, above the marker.")
            .setValue(true)
            .visible(() -> page.isSelected("Marker"));
    private final BooleanSetting distance = new BooleanSetting("Distance", "Add the distance to the label.")
            .setValue(true)
            .visible(() -> page.isSelected("Marker") && labels.isValue());
    private final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Draw markers on top of blocks.")
            .setValue(false)
            .visible(() -> page.isSelected("Marker"));
    private final BooleanSetting clearOnWorld = new BooleanSetting("Clear on world change", "Forget markers when you switch world or server.")
            .setValue(true)
            .visible(() -> page.isSelected("Marker"));
    private final SliderSettings maxMarkers = new SliderSettings("Max markers", "Oldest markers are dropped beyond this many.")
            .range(1, 50).setValue(15f)
            .visible(() -> page.isSelected("Marker"));

    private final FxColorMode colour = new FxColorMode("Colour", "Theme", 0xFFE5E7EB, 0xFF9CA3AF, () -> page.isSelected("Colour"));
    private final ColorSetting selfColour = new ColorSetting("Your colour", "Colour of your own death marker.")
            .value(0xFFFF4D4D)
            .visible(() -> page.isSelected("Colour"));
    private final ColorSetting friendColour = new ColorSetting("Friend colour", "Colour of friends' death markers.")
            .value(0xFF4ADE80)
            .visible(() -> page.isSelected("Colour"));

    private final EntityFilter filter = new EntityFilter("Show for", () -> page.isSelected("Who"), 128.0f,
            EntityFilter.SELF, EntityFilter.FRIENDS, EntityFilter.PLAYERS);

    private final List<DeathRecord> records = new ArrayList<>();
    private final BufferAllocator allocator = new BufferAllocator(32768);
    private boolean wasDead;
    private float time;
    private long lastFrame;

    public DeathMarker() {
        super("DeathMarker", "Skull, pillar or tombstone where players died, with name and time", ModuleCategory.RENDER);
        settings(page, style, pillarHeight, lifetime, labels, distance, throughWalls, clearOnWorld, maxMarkers,
                colour.mode, colour.first, colour.second, selfColour, friendColour,
                filter.showOn, filter.range);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        if (clearOnWorld.isValue()) records.clear();
        wasDead = false;
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend() || mc.world == null) return;
        if (e.getPacket() instanceof EntityStatusS2CPacket packet && packet.getStatus() == 3) {
            mc.execute(() -> {
                if (mc.world == null) return;
                Entity entity = packet.getEntity(mc.world);
                if (entity instanceof LivingEntity living && living != mc.player) record(living);
            });
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) return;
        boolean dead = mc.player.isDead() || mc.player.getHealth() <= 0.0f;
        if (dead && !wasDead) record(mc.player);
        wasDead = dead;
    }

    private void record(LivingEntity entity) {
        if (!filter.kindAllowed(entity)) return;
        boolean self = entity == mc.player;
        boolean friend = !self && FriendUtils.isFriend(entity);
        records.add(new DeathRecord(entity.getEntityPos(), entity.getName().getString(), self, friend,
                ThreadLocalRandom.current().nextInt(360)));
        while (records.size() > maxMarkers.getInt()) records.remove(0);
    }

    private int colourOf(DeathRecord r) {
        if (r.self) return selfColour.getColor();
        if (r.friend) return friendColour.getColor();
        return colour.get(r.colourIndex);
    }

    private void advance() {
        long now = System.currentTimeMillis();
        float lifeMs = lifetime.getValue() * 60000.0f;
        double range = filter.range.getValue();
        Iterator<DeathRecord> it = records.iterator();
        while (it.hasNext()) {
            DeathRecord r = it.next();
            float p = (now - r.time) / lifeMs;
            if (p >= 1.0f) {
                it.remove();
                continue;
            }
            float fadeIn = MathHelper.clamp((now - r.time) / 400.0f, 0.0f, 1.0f);
            float fadeOut = p > 0.9f ? 1.0f - (p - 0.9f) / 0.1f : 1.0f;
            boolean near = mc.player != null && mc.player.getEntityPos().squaredDistanceTo(r.pos) <= range * range;
            r.alpha = near ? fadeIn * fadeOut : 0.0f;
        }
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (records.isEmpty() || mc.player == null) return;
        long now = System.currentTimeMillis();
        time += lastFrame == 0 ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        advance();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        VertexConsumerProvider.Immediate buffers = FxBuffers.of(allocator);
        for (DeathRecord r : records) {
            DeathRenderer.render(buffers, e.getStack(), style.getSelected(), r, cam.x, cam.y, cam.z, colourOf(r),
                    pillarHeight.getValue(), throughWalls.isValue(), time);
        }
        buffers.draw();
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!labels.isValue() || records.isEmpty() || mc.player == null) return;
        for (DeathRecord r : records) {
            if (r.alpha <= 0.01f) continue;
            double top = switch (style.getSelected()) {
                case "Pillar" -> 2.2;
                case "Tombstone" -> 1.25;
                default -> 1.85;
            };
            Vec3d at = r.pos.add(0.0, top, 0.0);
            float[] screen = ScreenPoint.project(at);
            if (screen == null) continue;
            float size = MathHelper.clamp(ScreenPoint.pixelsPerBlock(at) * 0.2f, 6.0f, 11.0f);
            int c = FxColor.multAlpha(colourOf(r), r.alpha);
            int shade = FxColor.getColor(0, 0.6f * r.alpha);
            String name = r.self ? "You" : r.name;
            float nw = Fonts.BOLD.getWidth(name, size);
            Fonts.BOLD.drawWithOutline(name, screen[0] - nw / 2.0f, screen[1] - size, size, c, 0.6f, shade);
            String sub = r.ago();
            if (distance.isValue()) {
                double d = Math.sqrt(mc.player.getEntityPos().squaredDistanceTo(r.pos));
                sub += String.format(Locale.ROOT, "  ·  %.0fm", d);
            }
            float subSize = size * 0.75f;
            float sw = Fonts.REGULAR.getWidth(sub, subSize);
            Fonts.REGULAR.drawWithOutline(sub, screen[0] - sw / 2.0f, screen[1] + 1.0f, subSize,
                    FxColor.multAlpha(0xFFFFFFFF, 0.8f * r.alpha), 0.5f, shade);
        }
    }
}
