package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.EntityFilter;
import amberware.modules.impl.render.killeffect.KillDetector;
import amberware.modules.impl.render.killeffect.KillMoment;
import amberware.modules.impl.render.killeffect.KillRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class KillEffect extends ModuleStructure {
    public static KillEffect getInstance() {
        return Instance.get(KillEffect.class);
    }

    private static final String[] STYLES = {"Beam", "Pillar", "Shockwave", "Soul", "Lightning", "Shatter"};

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Effect", "Colour", "Trigger");

    private final SelectSetting style = new SelectSetting("Style", "Beam: petals of light. Pillar: a tight column. Shockwave: rings. "
            + "Soul: a wisp rises out. Lightning: a bolt strikes the body. Shatter: the body bursts into shards. Random: any of them.")
            .value("Beam", "Pillar", "Shockwave", "Soul", "Lightning", "Shatter", "Random").selected("Soul")
            .visible(() -> page.isSelected("Effect"));
    private final SliderSettings duration = new SliderSettings("Duration", "How long the effect lasts, in seconds.")
            .range(1.0f, 5.0f).setValue(2.4f)
            .visible(() -> page.isSelected("Effect"));
    private final SliderSettings height = new SliderSettings("Height", "How tall beams, souls and bolts get, in blocks.")
            .range(1.5f, 12.0f).setValue(5.0f)
            .visible(() -> page.isSelected("Effect") && !style.isSelected("Shockwave") && !style.isSelected("Shatter"));
    private final SliderSettings width = new SliderSettings("Width", "Size relative to the victim.")
            .range(0.1f, 1.5f).setValue(0.5f)
            .visible(() -> page.isSelected("Effect"));
    private final BooleanSetting burst = new BooleanSetting("Particle burst", "Sprays particles that match the style when it appears.")
            .setValue(true)
            .visible(() -> page.isSelected("Effect"));
    private final SelectSetting sound = new SelectSetting("Sound", "Played at the kill. Match picks one that fits the style.")
            .value("Off", "Match", "Bell", "Chime", "Thunder", "Experience").selected("Off")
            .visible(() -> page.isSelected("Effect"));
    private final SliderSettings volume = new SliderSettings("Volume", "Sound volume.")
            .range(0.1f, 1.0f).setValue(0.6f)
            .visible(() -> page.isSelected("Effect") && !sound.isSelected("Off"));
    private final SelectSetting quality = new SelectSetting("Quality", "Fewer shards and tail lights on Low.")
            .value("Low", "Medium", "High").selected("Medium")
            .visible(() -> page.isSelected("Effect"));

    private final FxColorMode colour = new FxColorMode("Colour", "Gradient", 0xFFF59E0B, 0xFF7C3AED, () -> page.isSelected("Colour"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "Overall opacity.")
            .range(0.1f, 1.0f).setValue(1.0f)
            .visible(() -> page.isSelected("Colour"));

    private final SelectSetting killsBy = new SelectSetting("Kills by", "You: only things you hit recently. Anyone: every death in range.")
            .value("You", "Anyone").selected("You")
            .visible(() -> page.isSelected("Trigger"));
    private final EntityFilter filter = new EntityFilter("Show on", () -> page.isSelected("Trigger"), 48.0f,
            EntityFilter.FRIENDS, EntityFilter.PLAYERS, EntityFilter.HOSTILES, EntityFilter.MOBS);
    private final SliderSettings maxEffects = new SliderSettings("Max at once", "Older effects are dropped beyond this many.")
            .range(1, 16).setValue(6f)
            .visible(() -> page.isSelected("Trigger"));

    private final KillDetector detector = new KillDetector();
    private final List<KillMoment> moments = new ArrayList<>();
    private final BufferAllocator allocator = new BufferAllocator(65536);

    public KillEffect() {
        super("KillEffect", "Beams, souls, lightning or shards where your kills die", ModuleCategory.RENDER);
        settings(page, style, duration, height, width, burst, sound, volume, quality,
                colour.mode, colour.first, colour.second, opacity,
                killsBy, filter.showOn, filter.range, maxEffects);
    }

    @Override
    public void deactivate() {
        moments.clear();
        detector.reset();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        moments.clear();
        detector.reset();
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        detector.onHit(e.getTarget());
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend() || mc.world == null) return;
        if (e.getPacket() instanceof EntityStatusS2CPacket packet && packet.getStatus() == 3) {
            mc.execute(() -> {
                if (mc.world != null && packet.getEntity(mc.world) instanceof LivingEntity living) {
                    detector.onDeath(living, killsBy.isSelected("Anyone"), this::spawn);
                }
            });
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        detector.tick(this::spawn);
    }

    private void spawn(LivingEntity entity) {
        if (entity == mc.player || !filter.accepts(entity)) return;
        String chosen = style.isSelected("Random")
                ? STYLES[ThreadLocalRandom.current().nextInt(STYLES.length)] : style.getSelected();
        KillMoment k = new KillMoment(entity.getEntityPos(), Math.max(0.65f, entity.getWidth()), entity.getHeight(), chosen);
        k.duration = duration.getValue();
        moments.add(k);
        while (moments.size() > maxEffects.getInt()) moments.remove(0);
        if (burst.isValue()) burst(k);
        playSound(k);
    }

    private void burst(KillMoment k) {
        if (mc.world == null) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int count = k.style.equals("Shatter") ? 16 : 24;
        for (int i = 0; i < count; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double speed = 0.06 + r.nextDouble() * 0.16;
            double y = k.y + 0.2 + r.nextDouble() * k.height;
            ParticleEffect effect = switch (k.style) {
                case "Lightning" -> ParticleTypes.ELECTRIC_SPARK;
                case "Soul" -> i % 3 == 0 ? ParticleTypes.SOUL : new DustParticleEffect(colour.get(i * 15) & 0xFFFFFF, 0.8f);
                default -> new DustParticleEffect(colour.get(i * 15) & 0xFFFFFF, 0.9f);
            };
            mc.world.addParticleClient(effect, k.x, y, k.z, Math.cos(a) * speed, 0.04 + r.nextDouble() * 0.1, Math.sin(a) * speed);
        }
        if (k.style.equals("Beam") || k.style.equals("Pillar")) {
            for (int i = 0; i < 8; i++) {
                mc.world.addParticleClient(ParticleTypes.END_ROD, k.x, k.y + 0.3 + i * 0.25, k.z,
                        (r.nextDouble() - 0.5) * 0.06, 0.04, (r.nextDouble() - 0.5) * 0.06);
            }
        }
    }

    private void playSound(KillMoment k) {
        if (mc.world == null || sound.isSelected("Off")) return;
        String pick = sound.getSelected();
        if (pick.equals("Match")) {
            pick = switch (k.style) {
                case "Lightning" -> "Thunder";
                case "Shatter", "Soul" -> "Chime";
                default -> "Bell";
            };
        }
        SoundEvent event = switch (pick) {
            case "Chime" -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case "Thunder" -> SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER;
            case "Experience" -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            default -> SoundEvents.BLOCK_BELL_USE;
        };
        float vol = volume.getValue() * (pick.equals("Thunder") ? 0.5f : 1.0f);
        mc.world.playSoundClient(k.x, k.y, k.z, event, SoundCategory.PLAYERS, vol, 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f, false);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (moments.isEmpty() || mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        Iterator<KillMoment> it = moments.iterator();
        while (it.hasNext()) {
            KillMoment k = it.next();
            k.seconds = (now - k.start) / 1000.0f;
            k.progress = k.seconds / k.duration;
            if (k.progress >= 1.0f) {
                it.remove();
                continue;
            }
            k.alpha = CombatDraw.envelope(k.progress, 0.12f, 0.55f) * opacity.getValue();
        }
        if (moments.isEmpty()) return;

        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        float q = switch (quality.getSelected()) {
            case "Low" -> 0.5f;
            case "High" -> 1.6f;
            default -> 1.0f;
        };
        VertexConsumerProvider.Immediate buffers = FxBuffers.of(allocator);
        KillRenderer.Frame frame = new KillRenderer.Frame(buffers, e.getStack(), cam.x, cam.y, cam.z,
                height.getValue(), width.getValue(), q, index -> colour.get(index) | 0xFF000000);
        for (KillMoment k : moments) KillRenderer.render(frame, k);
        buffers.draw();
    }
}
