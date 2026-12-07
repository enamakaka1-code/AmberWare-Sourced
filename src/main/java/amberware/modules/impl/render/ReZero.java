package amberware.modules.impl.render;

import com.mojang.blaze3d.systems.RenderSystem;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.rezero.ReZeroRenderer;
import amberware.modules.impl.render.rezero.TimedSound;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.sounds.SoundManager;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class ReZero extends ModuleStructure {
    public static ReZero getInstance() {
        return Instance.get(ReZero.class);
    }

    public SelectSetting character = new SelectSetting("Character",
            "Which palette everything uses. Satella = black-violet miasma. Emilia = silver and ice blue. "
                    + "Rem = deep blue. Ram = pink. Beatrice = pink and gold.")
            .value("Satella", "Emilia", "Rem", "Ram", "Beatrice")
            .selected("Satella");

    public SliderSettings intensity = new SliderSettings("Intensity",
            "Overall strength of every effect below. 0.4 is a subtle tint, 1 is full anime.")
            .range(0.0f, 1.0f)
            .setValue(0.8f);

    public BooleanSetting miasma = new BooleanSetting("Witch's miasma",
            "Black-violet shadow creeps in from the edges of the screen with reaching tendrils. "
                    + "It grows much stronger the lower your health is, and pulses with your heartbeat.")
            .setValue(true);

    public BooleanSetting frost = new BooleanSetting("Frost",
            "Ice crystals grow in from the corners and bend the picture slightly, with glinting sparkles. "
                    + "Emilia's magic.")
            .setValue(true);

    public BooleanSetting seal = new BooleanSetting("Magic seal",
            "A glowing rune circle on the ground that follows you: rotating rings, runes and a hexagram.")
            .setValue(true);

    public SliderSettings sealSize = new SliderSettings("Seal size",
            "Radius of the magic seal in blocks.")
            .range(1.5f, 8.0f)
            .setValue(2.6f)
            .visible(() -> seal.isValue());

    public SliderSettings sealSpin = new SliderSettings("Seal spin",
            "How fast the rings of the seal rotate. 0 = standing still.")
            .range(0.0f, 3.0f)
            .setValue(1.0f)
            .visible(() -> seal.isValue());

    public BooleanSetting returnByDeath = new BooleanSetting("Return by Death",
            "When you die the world drains to grey, cracks spread across the screen, a clock runs backwards "
                    + "and a white flash snaps you back. Purely visual - it does not change respawning.")
            .setValue(true);

    public SliderSettings deathLength = new SliderSettings("Death length",
            "How many seconds the Return by Death sequence takes.")
            .range(1.0f, 8.0f)
            .setValue(3.0f)
            .visible(() -> returnByDeath.isValue());

    public BooleanSetting deathSound = new BooleanSetting("Death sound",
            "Plays assets/amberware/sounds/return_by_death.ogg when the Return by Death sequence starts. "
                    + "Silent if that file is missing.")
            .setValue(true)
            .visible(() -> returnByDeath.isValue());

    public SliderSettings soundVolume = new SliderSettings("Sound volume",
            "Volume of the Return by Death sound. 1 = normal, 2 = twice as loud.")
            .range(0.0f, 2.0f)
            .setValue(1.0f)
            .visible(() -> returnByDeath.isValue() && deathSound.isValue());

    public SliderSettings soundLength = new SliderSettings("Sound length",
            "How many seconds of the sound to play. It fades out over the last half second instead of being cut "
                    + "off. Set it longer than your file to always play the whole thing.")
            .range(0.5f, 30.0f)
            .setValue(6.0f)
            .visible(() -> returnByDeath.isValue() && deathSound.isValue());

    public SliderSettings soundPitch = new SliderSettings("Sound pitch",
            "Playback pitch. Below 1 is deeper and slower, above 1 is higher and faster.")
            .range(0.5f, 2.0f)
            .setValue(1.0f)
            .visible(() -> returnByDeath.isValue() && deathSound.isValue());

    public BooleanSetting grading = new BooleanSetting("Colour grading",
            "Cool silver highlights, violet shadows and a soft vignette over the whole world.")
            .setValue(true);

    final ReZeroRenderer renderer = new ReZeroRenderer();
    final ReZeroRenderer.FrameData frame = new ReZeroRenderer.FrameData();

    float time;
    float heartbeat;
    float deathTimer = -1f;
    boolean wasDead;
    TimedSound activeSound;
    long lastFrameNanos = -1;
    ClientWorld lastWorld;

    public ReZero() {
        super("Re:Zero", "Re:Zero themed world: witch's miasma, frost, a magic seal and Return by Death",
                ModuleCategory.RENDER);
        settings(character, intensity, miasma, frost, seal, sealSize, sealSpin, returnByDeath, deathLength,
                deathSound, soundVolume, soundLength, soundPitch, grading);
    }

    @Override
    public void activate() {
        time = 0f;
        heartbeat = 0f;
        deathTimer = -1f;
        wasDead = false;
        lastFrameNanos = -1;
    }

    @Override
    public void deactivate() {
        stopDeathSound();
        deathTimer = -1f;
        lastFrameNanos = -1;
        lastWorld = null;
        renderer.close();
    }

    private record Palette(int miasma, int seal, int frost) {
    }

    private static final Palette SATELLA = new Palette(0x6B18A8, 0xB389FF, 0xC6B4FF);
    private static final Palette EMILIA = new Palette(0x4A3B8C, 0xB7E4FF, 0xDCF2FF);
    private static final Palette REM = new Palette(0x16418C, 0x7FC4FF, 0xCBE8FF);
    private static final Palette RAM = new Palette(0x8C1E52, 0xFF9CC8, 0xFFD6E8);
    private static final Palette BEATRICE = new Palette(0x7A2A5E, 0xFFC978, 0xFFE9C4);

    private Palette palette() {
        return switch (character.getSelected()) {
            case "Emilia" -> EMILIA;
            case "Rem" -> REM;
            case "Ram" -> RAM;
            case "Beatrice" -> BEATRICE;
            default -> SATELLA;
        };
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) return;
        boolean dead = mc.player.isDead() || mc.player.getHealth() <= 0f;
        if (dead && !wasDead && returnByDeath.isValue()) {
            deathTimer = 0f;
            playDeathSound();
        }
        wasDead = dead;
    }

    private void playDeathSound() {
        if (!deathSound.isValue() || soundVolume.getValue() <= 0f) return;
        stopDeathSound();
        activeSound = new TimedSound(SoundManager.RETURN_BY_DEATH, soundVolume.getValue(), soundPitch.getValue(),
                soundLength.getValue());
        mc.getSoundManager().play(activeSound);
    }

    private void stopDeathSound() {
        if (activeSound != null) {
            mc.getSoundManager().stop(activeSound);
            activeSound = null;
        }
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        ClientWorld world = mc.world;
        if (world == null || mc.player == null) return;
        if (world != lastWorld) {
            lastWorld = world;
            stopDeathSound();
            deathTimer = -1f;
            wasDead = false;
        }

        long now = System.nanoTime();
        float frameSeconds = lastFrameNanos < 0 ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1.0e9f);
        lastFrameNanos = now;
        float dt = mc.isPaused() ? 0f : frameSeconds;
        time = (time + dt) % 10000f;

        float health = MathHelper.clamp(mc.player.getHealth() / Math.max(1f, mc.player.getMaxHealth()), 0f, 1f);
        heartbeat = (heartbeat + dt * MathHelper.lerp(health, 7.5f, 2.2f)) % MathHelper.TAU;

        float deathProgress = 0f;
        if (deathTimer >= 0f) {
            deathTimer += dt;
            float length = Math.max(0.5f, deathLength.getValue());
            deathProgress = MathHelper.clamp(deathTimer / length, 0f, 1f);
            if (deathTimer >= length) deathTimer = -1f;
        }

        float master = intensity.getValue();
        if (master <= 0.001f && deathProgress <= 0f) return;

        ReZeroRenderer.FrameData f = frame;
        Palette p = palette();
        f.time = time;
        f.heartbeat = heartbeat;
        f.health = health;
        f.death = deathProgress;

        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
        Vec3d feet = mc.player.getLerpedPos(e.getPartialTicks());
        f.anchorX = (float) (feet.x - camera.x);
        f.anchorY = (float) (feet.y - camera.y);
        f.anchorZ = (float) (feet.z - camera.z);

        f.miasma = miasma.isValue() ? master : 0f;
        f.frost = frost.isValue() ? master * 0.8f : 0f;
        f.seal = seal.isValue() ? master : 0f;
        f.grading = grading.isValue() ? master : 0f;
        f.sealRadius = sealSize.getValue();
        f.sealSpin = sealSpin.getValue();
        setColor(p.miasma(), 0);
        setColor(p.seal(), 1);
        setColor(p.frost(), 2);

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        renderer.render(f, modelView);
    }

    private void setColor(int rgb, int slot) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        switch (slot) {
            case 0 -> {
                frame.miasmaR = r;
                frame.miasmaG = g;
                frame.miasmaB = b;
            }
            case 1 -> {
                frame.sealR = r;
                frame.sealG = g;
                frame.sealB = b;
            }
            default -> {
                frame.frostR = r;
                frame.frostG = g;
                frame.frostB = b;
            }
        }
    }
}
