package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.EntityFilter;
import amberware.modules.impl.render.combatfx.ScreenPoint;
import amberware.modules.impl.render.totemghost.Ghost;
import amberware.modules.impl.render.totemghost.GhostPose;
import amberware.modules.impl.render.totemghost.GhostRenderer;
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
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TotemGhost extends ModuleStructure {
    public static TotemGhost getInstance() {
        return Instance.get(TotemGhost.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Ghost", "Colour", "Players");

    private final SelectSetting style = new SelectSetting("Style", "Ghost: see-through with an outline. Outline: edges only. Solid: brighter fill. "
            + "Echo: a trail of afterimages. Shatter: the body bursts apart.")
            .value("Ghost", "Outline", "Solid", "Echo", "Shatter").selected("Echo")
            .visible(() -> page.isSelected("Ghost"));
    private final SliderSettings rise = new SliderSettings("Rise", "How high the ghost floats, in blocks.")
            .range(0.5f, 4.0f).setValue(2.0f)
            .visible(() -> page.isSelected("Ghost"));
    private final SliderSettings spin = new SliderSettings("Spin", "Degrees the ghost turns while rising.")
            .range(0f, 360f).setValue(40f)
            .visible(() -> page.isSelected("Ghost"));
    private final SliderSettings duration = new SliderSettings("Duration", "How long the ghost lasts, in seconds.")
            .range(1.0f, 4.0f).setValue(2.0f)
            .visible(() -> page.isSelected("Ghost"));
    private final BooleanSetting halo = new BooleanSetting("Halo", "Soft glow around the ghost.")
            .setValue(true)
            .visible(() -> page.isSelected("Ghost"));
    private final BooleanSetting rings = new BooleanSetting("Totem rings", "Two rings spin around the ghost's waist.")
            .setValue(true)
            .visible(() -> page.isSelected("Ghost"));
    private final BooleanSetting popLabel = new BooleanSetting("Pop counter", "Shows the player's name and how many totems they popped.")
            .setValue(true)
            .visible(() -> page.isSelected("Ghost"));

    private final FxColorMode colour = new FxColorMode("Colour", "Custom", 0xFFFACC15, 0xFFF97316, () -> page.isSelected("Colour"));
    private final BooleanSetting friendColour = new BooleanSetting("Friend colour", "Friends' ghosts use their own colour.")
            .setValue(true)
            .visible(() -> page.isSelected("Colour"));
    private final ColorSetting friendTint = new ColorSetting("Friend tint", "Colour of friends' ghosts.")
            .value(0xFF4ADE80)
            .visible(() -> page.isSelected("Colour") && friendColour.isValue());
    private final SliderSettings opacity = new SliderSettings("Opacity", "Overall opacity.")
            .range(0.1f, 1.0f).setValue(1.0f)
            .visible(() -> page.isSelected("Colour"));

    private final EntityFilter filter = new EntityFilter("Show on", () -> page.isSelected("Players"), 64.0f,
            EntityFilter.SELF, EntityFilter.FRIENDS, EntityFilter.PLAYERS);
    private final SliderSettings maxGhosts = new SliderSettings("Max at once", "Older ghosts are dropped beyond this many.")
            .range(1, 12).setValue(6f)
            .visible(() -> page.isSelected("Players"));

    private final List<Ghost> ghosts = new ArrayList<>();
    private final Map<UUID, Integer> popCounts = new HashMap<>();
    private final BufferAllocator allocator = new BufferAllocator(32768);

    public TotemGhost() {
        super("TotemGhost", "A glowing ghost rises when someone's totem pops", ModuleCategory.RENDER);
        settings(page, style, rise, spin, duration, halo, rings, popLabel,
                colour.mode, colour.first, colour.second, friendColour, friendTint, opacity,
                filter.showOn, filter.range, maxGhosts);
    }

    @Override
    public void deactivate() {
        ghosts.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        ghosts.clear();
        popCounts.clear();
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend() || mc.world == null) return;
        if (e.getPacket() instanceof EntityStatusS2CPacket packet && packet.getStatus() == 35) {
            mc.execute(() -> {
                if (mc.world != null) spawnGhost(packet.getEntity(mc.world));
            });
        }
    }

    public void spawnGhost(Entity entity) {
        if (!isState() || entity == null || !filter.accepts(entity)) return;
        int pops = popCounts.merge(entity.getUuid(), 1, Integer::sum);
        boolean friend = entity != mc.player && FriendUtils.isFriend(entity);
        ghosts.add(new Ghost(entity.getEntityPos(), GhostPose.of(entity), friend, entity.getName().getString(), pops));
        while (ghosts.size() > maxGhosts.getInt()) ghosts.remove(0);
    }

    private int colourOf(Ghost g) {
        return g.friend && friendColour.isValue() ? friendTint.getColor() : colour.get(g.colourIndex);
    }

    private void advance() {
        long now = System.currentTimeMillis();
        float durMs = duration.getValue() * 1000.0f;
        Iterator<Ghost> it = ghosts.iterator();
        while (it.hasNext()) {
            Ghost g = it.next();
            g.progress = (now - g.start) / durMs;
            if (g.progress >= 1.0f) {
                it.remove();
                continue;
            }
            g.alpha = CombatDraw.envelope(g.progress, 0.12f, 0.55f) * opacity.getValue();
        }
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (ghosts.isEmpty() || mc.player == null || mc.world == null) return;
        advance();
        if (ghosts.isEmpty()) return;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        VertexConsumerProvider.Immediate buffers = FxBuffers.of(allocator);
        GhostRenderer.Frame frame = new GhostRenderer.Frame(buffers, e.getStack(), cam.x, cam.y, cam.z,
                style.getSelected(), rise.getValue(), spin.getValue(), halo.isValue(), rings.isValue(), this::colourOf);
        for (Ghost g : ghosts) GhostRenderer.render(frame, g);
        buffers.draw();
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!popLabel.isValue() || ghosts.isEmpty() || mc.player == null) return;
        for (Ghost g : ghosts) {
            float ease = 1.0f - (1.0f - g.progress) * (1.0f - g.progress) * (1.0f - g.progress);
            float lift = ease * rise.getValue() * (style.isSelected("Shatter") ? 0.4f : 1.0f);
            Vec3d top = new Vec3d(g.x, g.y + 2.35 + lift, g.z);
            float[] screen = ScreenPoint.project(top);
            if (screen == null) continue;
            float size = Math.max(6.0f, Math.min(12.0f, ScreenPoint.pixelsPerBlock(top) * 0.22f));
            int c = FxColor.multAlpha(colourOf(g), g.alpha);
            String text = g.pops > 1 ? g.name + "  x" + g.pops : g.name;
            float w = Fonts.BOLD.getWidth(text, size);
            Fonts.BOLD.drawWithOutline(text, screen[0] - w / 2.0f, screen[1] - size / 2.0f, size, c, 0.6f,
                    FxColor.getColor(0, 0.55f * g.alpha));
        }
    }
}
