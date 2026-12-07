package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.combat.Aura;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.ambientfx.View;
import amberware.modules.impl.render.companion.CompanionMotion;
import amberware.modules.impl.render.companion.GhostPet;
import amberware.modules.impl.render.companion.PenguinPet;
import amberware.modules.impl.render.companion.Pet;
import amberware.modules.impl.render.companion.SlimePet;
import amberware.modules.impl.render.penguin.PenguinMesh;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.modules.module.setting.implement.TextSetting;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import amberware.util.string.chat.ChatMessage;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

public class Companion extends ModuleStructure {
    public static Companion getInstance() {
        return Instance.get(Companion.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Pet", "Follow", "Extras");

    private final SelectSetting type = new SelectSetting("Pet", "Which pet follows you.")
            .value("Penguin", "Slime", "Ghost").visible(() -> page.isSelected("Pet"));

    private final SelectSetting model = new SelectSetting("Penguin model", "Voxel is the built-in blocky penguin. Mesh uses a textured model if one is installed.")
            .value("Voxel", "Mesh").visible(() -> page.isSelected("Pet") && type.isSelected("Penguin"));

    private final SliderSettings scale = new SliderSettings("Scale", "Size of the pet.")
            .range(0.35f, 4f).setValue(1.2f).visible(() -> page.isSelected("Pet"));

    private final BooleanSetting customBody = new BooleanSetting("Custom body colour", "Recolour the pet's body.")
            .setValue(false).visible(() -> page.isSelected("Pet"));

    private final ColorSetting bodyColor = new ColorSetting("Body colour", "Body colour when custom colour is on.")
            .value(0xFF6EE7A8).visible(() -> page.isSelected("Pet") && customBody.isValue());

    private final SelectSetting accessory = new SelectSetting("Accessory", "Something for the pet to wear.")
            .value("Scarf", "Party hat", "Crown", "Bow", "None").visible(() -> page.isSelected("Pet"));

    private final FxColorMode accent = new FxColorMode("Accessory colour", "Theme", 0xFFE11D48, 0xFFF59E0B,
            () -> page.isSelected("Pet") && !accessory.isSelected("None"));

    private final SelectSetting position = new SelectSetting("Position", "Where the pet stands relative to you.")
            .value("Right", "Left", "Front", "Behind").visible(() -> page.isSelected("Follow"));

    private final SliderSettings distance = new SliderSettings("Follow distance", "How far from you the pet stays.")
            .range(0.6f, 3f).setValue(1.15f).visible(() -> page.isSelected("Follow"));

    private final BooleanSetting guardTarget = new BooleanSetting("Run to Aura target", "While Aura has a target the pet stands next to it.")
            .setValue(true).visible(() -> page.isSelected("Follow"));

    private final BooleanSetting groundSnap = new BooleanSetting("Stick to ground", "Walks on the ground instead of floating at your height.")
            .setValue(true).visible(() -> page.isSelected("Follow"));

    private final BooleanSetting idleBob = new BooleanSetting("Idle breathing", "Gentle breathing motion while standing.")
            .setValue(true).visible(() -> page.isSelected("Follow"));

    private final BooleanSetting nameTag = new BooleanSetting("Name tag", "Shows the pet's name above its head.")
            .setValue(true).visible(() -> page.isSelected("Extras"));

    private final TextSetting petName = new TextSetting("Name", "What your pet is called.")
            .setText("Pingu").setMax(16).visible(() -> page.isSelected("Extras") && nameTag.isValue());

    private final BooleanSetting emotes = new BooleanSetting("Emotes",
            "Hearts when you crouch next to it, angry puffs while it guards your target.")
            .setValue(true).visible(() -> page.isSelected("Extras"));

    private final BooleanSetting halo = new BooleanSetting("Glow", "A soft glow under the pet.")
            .setValue(false).visible(() -> page.isSelected("Extras"));

    private final Pet penguin = new PenguinPet();
    private final Pet slime = new SlimePet();
    private final Pet ghost = new GhostPet();
    private final CompanionMotion motion = new CompanionMotion();
    private final BufferAllocator allocator = new BufferAllocator(1048576);
    private final Linger linger = new Linger(0.35, 0.3);
    private PenguinMesh mesh;
    private boolean meshTried;
    private boolean guarding;

    public Companion() {
        super("Companion", "A penguin, slime or ghost pet follows you around", ModuleCategory.RENDER);
        settings(page, type, model, scale, customBody, bodyColor, accessory, accent.mode, accent.first, accent.second,
                position, distance, guardTarget, groundSnap, idleBob, nameTag, petName, emotes, halo);
    }

    @Override
    public void activate() {
        motion.reset();
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, motion::reset);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        motion.reset();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (!emotes.isValue() || mc.player == null || mc.world == null || motion.pos == null) return;
        Vec3d top = motion.pos.add(0, pet().height() * scale.getValue() + 0.25, 0);
        if (mc.player.isSneaking() && mc.player.getEntityPos().distanceTo(motion.pos) < 2.5 && mc.player.age % 8 == 0) {
            mc.world.addParticleClient(ParticleTypes.HEART, top.x, top.y, top.z, 0, 0.05, 0);
        }
        if (guarding && mc.player.age % 14 == 0) {
            mc.world.addParticleClient(ParticleTypes.ANGRY_VILLAGER, top.x, top.y, top.z, 0, 0, 0);
        }
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private Pet pet() {
        return switch (type.getSelected()) {
            case "Slime" -> slime;
            case "Ghost" -> ghost;
            default -> penguin;
        };
    }

    private LivingEntity followTarget() {
        if (guardTarget.isValue()) {
            Aura aura = Aura.getInstance();
            if (aura != null && aura.isState() && Aura.target != null && Aura.target.isAlive()) return Aura.target;
        }
        return mc.player;
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        float pop = linger.value();
        if (pop <= 0.005f) return;
        float pt = e.getPartialTicks();
        Pet pet = pet();
        LivingEntity target = followTarget();
        guarding = target != mc.player;
        if (!amberware.modules.impl.render.reflections.GroundFx.mirroring()) {
            motion.update(motion.desired(target, pt, position.getSelected(), distance.getValue()), target, groundSnap.isValue(),
                    pet.hover() * scale.getValue(), scale.getValue(), guarding);
        }

        View view = View.current();
        MatrixStack m = e.getStack();
        float s = scale.getValue() * easeBack(pop);
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000f;
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);

        if (halo.isValue()) {
            AmbientDraw.ground(immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW)), m.peek().getPositionMatrix(),
                    view.rx(motion.pos.x), view.ry(motion.pos.y - pet.hover() * scale.getValue() + 0.02), view.rz(motion.pos.z),
                    0.6f * s, 0.6f * s, 0f, AmbientDraw.alpha(accent.get(), 120f * pop));
        }

        m.push();
        m.translate(view.rx(motion.pos.x), view.ry(motion.pos.y), view.rz(motion.pos.z));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - motion.yaw));
        m.scale(s, s, s);
        float breath = idleBob.isValue() ? 1f + 0.025f * MathHelper.sin(System.currentTimeMillis() / 450f) * (1f - motion.walkAmount) : 1f;
        PenguinMesh meshModel = type.isSelected("Penguin") && model.isSelected("Mesh") ? mesh() : null;
        if (meshModel != null) {
            meshModel.draw(immediate, m.peek().getPositionMatrix(), motion.walkCycle, motion.walkAmount);
        } else {
            pet.draw(immediate, m, new Pet.Pose(motion.walkAmount, motion.walkCycle, breath, motion.light(), time,
                    accessory.getSelected(), accent.get(), customBody.isValue() ? bodyColor.getColor() | 0xFF000000 : 0));
        }
        m.pop();
        immediate.draw();

        if (nameTag.isValue() && petName.getText() != null && !petName.getText().isBlank()) drawName(e, view, pet, s, pop);
    }

    private void drawName(WorldRenderEvent e, View view, Pet pet, float s, float pop) {
        MatrixStack m = e.getStack();
        String name = petName.getText();
        m.push();
        m.translate(view.rx(motion.pos.x), view.ry(motion.pos.y + pet.height() * s + 0.3), view.rz(motion.pos.z));
        m.multiply(mc.gameRenderer.getCamera().getRotation());
        float k = 0.022f * Math.max(0.6f, Math.min(1.4f, s));
        m.scale(k, -k, k);
        TextRenderer font = mc.textRenderer;
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        int alpha = Math.round(255 * pop);
        int text = (alpha << 24) | (accent.get() & 0xFFFFFF);
        font.draw(name, -font.getWidth(name) / 2f, 0f, text, false, m.peek().getPositionMatrix(), immediate,
                TextRenderer.TextLayerType.NORMAL, Math.round(0x40 * pop) << 24, 0xF000F0);
        immediate.draw();
        m.pop();
    }

    private static float easeBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private PenguinMesh mesh() {
        if (!meshTried) {
            meshTried = true;
            try {
                mesh = PenguinMesh.load();
                if (mesh == null) ChatMessage.brandmessage("Penguin mesh not installed, using the voxel penguin.");
            } catch (Exception ex) {
                ChatMessage.brandmessage("Couldn't load the penguin mesh, using the voxel penguin.");
            }
        }
        return mesh;
    }
}
