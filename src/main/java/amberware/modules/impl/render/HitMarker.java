package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.EntityFilter;
import amberware.modules.impl.render.hitmarker.MarkerPainter;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.Render2D;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.sounds.SoundManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

public class HitMarker extends ModuleStructure {
    public static HitMarker getInstance() {
        return Instance.get(HitMarker.class);
    }

    private static final long CONFIRM_WINDOW_MS = 500L;
    private static final long KILL_WINDOW_MS = 1200L;

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Marker", "Colour", "Sound");

    private final SelectSetting style = new SelectSetting("Style", "X: four diagonal strokes. Brackets: corner brackets. Ring: an expanding circle. Pixel: a chunky pixel X.")
            .value("X", "Brackets", "Ring", "Pixel").selected("X")
            .visible(() -> page.isSelected("Marker"));
    private final SliderSettings size = new SliderSettings("Size", "Length of the marker strokes.")
            .range(2.0f, 16.0f).setValue(6.0f)
            .visible(() -> page.isSelected("Marker"));
    private final SliderSettings gap = new SliderSettings("Gap", "Empty space around the crosshair.")
            .range(0.0f, 12.0f).setValue(4.0f)
            .visible(() -> page.isSelected("Marker"));
    private final SliderSettings thickness = new SliderSettings("Thickness", "Stroke width.")
            .range(0.5f, 4.0f).setValue(1.5f)
            .visible(() -> page.isSelected("Marker"));
    private final SliderSettings duration = new SliderSettings("Duration", "How long the marker stays, in seconds.")
            .range(0.1f, 1.5f).setValue(0.35f)
            .visible(() -> page.isSelected("Marker"));
    private final BooleanSetting confirm = new BooleanSetting("Confirm hits", "Only show once the server reports damage, so misses and blocked hits don't count.")
            .setValue(true)
            .visible(() -> page.isSelected("Marker"));
    private final BooleanSetting killMarker = new BooleanSetting("Kill marker", "A bigger spinning marker when the hit kills.")
            .setValue(true)
            .visible(() -> page.isSelected("Marker"));
    private final EntityFilter filter = new EntityFilter("Show on", () -> page.isSelected("Marker"), 16.0f,
            EntityFilter.FRIENDS, EntityFilter.PLAYERS, EntityFilter.HOSTILES, EntityFilter.MOBS);

    private final FxColorMode colour = new FxColorMode("Colour", "Custom", 0xFFFFFFFF, 0xFFE5E5E5, () -> page.isSelected("Colour"));
    private final BooleanSetting critTint = new BooleanSetting("Crit colour", "Critical hits use their own colour.")
            .setValue(true)
            .visible(() -> page.isSelected("Colour"));
    private final ColorSetting critColour = new ColorSetting("Crit tint", "Colour of critical hit markers.")
            .value(0xFFFFC93C)
            .visible(() -> page.isSelected("Colour") && critTint.isValue());
    private final ColorSetting killColour = new ColorSetting("Kill colour", "Colour of the kill marker.")
            .value(0xFFFF3B3B)
            .visible(() -> page.isSelected("Colour") && killMarker.isValue());
    private final BooleanSetting shadow = new BooleanSetting("Shadow", "Dark backing so the marker reads on bright skies.")
            .setValue(true)
            .visible(() -> page.isSelected("Colour"));

    private final SelectSetting hitSound = new SelectSetting("Hit sound", "Played on every confirmed hit.")
            .value("Off", "Click", "Ding", "Crit", "Orb", "Metallic").selected("Off")
            .visible(() -> page.isSelected("Sound"));
    private final SelectSetting killSound = new SelectSetting("Kill sound", "Played when the hit kills.")
            .value("Off", "Bell", "Chime", "Ding", "Kolokolnia").selected("Off")
            .visible(() -> page.isSelected("Sound"));
    private final SliderSettings volume = new SliderSettings("Volume", "Sound volume.")
            .range(0.1f, 1.0f).setValue(0.6f)
            .visible(() -> page.isSelected("Sound"));

    private int pendingId = -1;
    private long pendingAt;
    private LivingEntity pendingEntity;
    private long shownAt;
    private int shownId = -1;
    private LivingEntity shownEntity;
    private boolean crit;
    private boolean kill;
    private long killAt;
    private long critAt;
    private int critId = -1;

    public HitMarker() {
        super("HitMarker", "Crosshair hit marker with crit and kill variants and sounds", ModuleCategory.RENDER);
        settings(page, style, size, gap, thickness, duration, confirm, killMarker, filter.showOn, filter.range,
                colour.mode, colour.first, colour.second, critTint, critColour, killColour, shadow,
                hitSound, killSound, volume);
    }

    @Override
    public void deactivate() {
        clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        clear();
    }

    private void clear() {
        pendingId = shownId = critId = -1;
        pendingEntity = shownEntity = null;
        shownAt = 0;
        kill = false;
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        if (!(e.getTarget() instanceof LivingEntity living) || living == mc.player || !filter.accepts(living)) return;
        if (confirm.isValue()) {
            pendingId = living.getId();
            pendingEntity = living;
            pendingAt = System.currentTimeMillis();
        } else {
            show(living);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend() || mc.world == null) return;
        if (e.getPacket() instanceof EntityDamageS2CPacket packet) {
            int id = packet.entityId();
            mc.execute(() -> {
                if (id == pendingId && System.currentTimeMillis() - pendingAt <= CONFIRM_WINDOW_MS) show(pendingEntity);
            });
        } else if (e.getPacket() instanceof EntityAnimationS2CPacket packet
                && (packet.getAnimationId() == 4 || packet.getAnimationId() == 5)) {
            int id = packet.getEntityId();
            mc.execute(() -> {
                critId = id;
                critAt = System.currentTimeMillis();
                if (id == shownId && System.currentTimeMillis() - shownAt < 300L) crit = true;
            });
        } else if (e.getPacket() instanceof EntityStatusS2CPacket packet && packet.getStatus() == 3) {
            mc.execute(() -> {
                if (mc.world != null && packet.getEntity(mc.world) != null && packet.getEntity(mc.world).getId() == shownId) markKill();
            });
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        long now = System.currentTimeMillis();
        if (pendingEntity != null) {
            if (pendingEntity.hurtTime >= 8 && now - pendingAt <= CONFIRM_WINDOW_MS) show(pendingEntity);
            else if (now - pendingAt > CONFIRM_WINDOW_MS) pendingEntity = null;
        }
        if (shownEntity != null && !kill && now - shownAt <= KILL_WINDOW_MS
                && (!shownEntity.isAlive() || shownEntity.getHealth() <= 0.0f)) {
            markKill();
        }
    }

    private void show(LivingEntity entity) {
        if (entity == null) return;
        long now = System.currentTimeMillis();
        pendingEntity = null;
        pendingId = -1;
        shownEntity = entity;
        shownId = entity.getId();
        shownAt = now;
        kill = false;
        crit = critId == shownId && now - critAt < 300L;
        playHitSound();
    }

    private void markKill() {
        if (!killMarker.isValue() || kill) return;
        kill = true;
        killAt = System.currentTimeMillis();
        playKillSound();
    }

    private void playHitSound() {
        if (mc.world == null) return;
        float v = volume.getValue();
        switch (hitSound.getSelected()) {
            case "Click" -> mc.world.playSoundClient(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), SoundCategory.MASTER, v, 1.6f);
            case "Ding" -> mc.world.playSoundClient(SoundEvents.ENTITY_ARROW_HIT_PLAYER, SoundCategory.MASTER, v * 0.7f, 1.0f);
            case "Crit" -> mc.world.playSoundClient(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.MASTER, v, 1.1f);
            case "Orb" -> mc.world.playSoundClient(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, v * 0.6f, 1.4f);
            case "Metallic" -> SoundManager.playSound(SoundManager.METALLIC, v, 1.0f);
            default -> {
            }
        }
    }

    private void playKillSound() {
        if (mc.world == null) return;
        float v = volume.getValue();
        SoundEvent event = switch (killSound.getSelected()) {
            case "Bell" -> SoundEvents.BLOCK_BELL_USE;
            case "Chime" -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case "Ding" -> SoundEvents.ENTITY_ARROW_HIT_PLAYER;
            case "Kolokolnia" -> SoundManager.KOLOKOLNIA_KILL;
            default -> null;
        };
        if (event == null) return;
        if (event == SoundManager.KOLOKOLNIA_KILL) SoundManager.playSound(event, v, 1.0f);
        else mc.world.playSoundClient(event, SoundCategory.MASTER, v, 1.0f);
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (shownAt == 0 || mc.player == null) return;
        long now = System.currentTimeMillis();
        float life = duration.getValue() * (kill ? 2.0f : 1.0f);
        long from = kill ? killAt : shownAt;
        float t = (now - from) / 1000.0f;
        float p = t / life;
        if (p >= 1.0f) {
            shownAt = 0;
            shownEntity = null;
            return;
        }
        float alpha = CombatDraw.envelope(p, 0.0f, 0.45f);
        float pop = t < 0.12f ? 1.0f + 0.35f * (1.0f - t / 0.12f) : 1.0f;
        float k = kill ? 1.4f : 1.0f;
        int c = kill ? killColour.getColor() : crit && critTint.isValue() ? critColour.getColor() : colour.get(0);
        int fill = FxColor.multAlpha(c, alpha);
        int back = shadow.isValue() ? FxColor.getColor(0, 0.45f * alpha) : 0;

        float cx = Render2D.getFixedScaledWidth() / 2.0f, cy = Render2D.getFixedScaledHeight() / 2.0f;
        float len = size.getValue() * k * pop, g = gap.getValue() * (kill ? 1.0f + p * 0.6f : 1.0f), th = thickness.getValue();
        float spin = kill ? (1.0f - CombatDraw.smooth(Math.min(1.0f, t / 0.3f))) * 90.0f : 0.0f;
        switch (style.getSelected()) {
            case "Brackets" -> {
                if (back != 0) MarkerPainter.brackets(cx, cy, g + len * 0.5f, len, th + 1.2f, back);
                MarkerPainter.brackets(cx, cy, g + len * 0.5f, len, th, fill);
            }
            case "Ring" -> {
                float r = g + len * (0.6f + 0.6f * p);
                if (back != 0) MarkerPainter.ring(cx, cy, r, th + 1.2f, back);
                MarkerPainter.ring(cx, cy, r, th, fill);
            }
            case "Pixel" -> MarkerPainter.pixel(cx, cy, Math.max(1.0f, th) * k * pop, Math.max(1.0f, g / Math.max(1.0f, th)), fill,
                    shadow.isValue() ? back : 0);
            default -> {
                if (back != 0) MarkerPainter.cross(cx, cy, g, len, th + 1.2f, spin, back);
                MarkerPainter.cross(cx, cy, g, len, th, spin, fill);
            }
        }
        if (kill) {
            float r = g + len + p * 14.0f;
            MarkerPainter.ring(cx, cy, r, 1.2f, FxColor.multAlpha(c, alpha * (1.0f - p)));
        }
    }
}
