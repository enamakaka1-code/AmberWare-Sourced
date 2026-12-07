package amberware.modules.impl.combat;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.lb.LbModule;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbPlayerPostTickEvent;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class KeepSprint extends LbModule {
    private static KeepSprint instance;

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Grim re-simulates the vanilla slowdown and sprint stop of every hit, so really keeping the sprint gets you set "
                    + "back or kicked. Safe leaves all of that vanilla and only holds your sprint key for a few ticks after "
                    + "a sprint hit while you hold W, so the sprint starts again by itself (like Toggle Sprint). Off = the "
                    + "real KeepSprint (flagged)").setValue(true);
    private final SliderSettings minMotion = new SliderSettings("Min Motion", "Lowest share of your speed (%) kept after a hit.").range(0f, 100f).setValue(100f);
    private final SliderSettings maxMotion = new SliderSettings("Max Motion", "Highest share of your speed (%) kept after a hit.").range(0f, 100f).setValue(100f);
    private final SliderSettings minMotionWhenHurt = new SliderSettings("Min Hurt Motion", "Lowest share of speed (%) kept while you are hurt.").range(0f, 100f).setValue(100f);
    private final SliderSettings maxMotionWhenHurt = new SliderSettings("Max Hurt Motion", "Highest share of speed (%) kept while you are hurt.").range(0f, 100f).setValue(100f);
    private final SliderSettings minHurtTime = new SliderSettings("Min Hurt Time", "Lowest hurt time that counts as hurt.").range(1, 10).setValue(1);
    private final SliderSettings maxHurtTime = new SliderSettings("Max Hurt Time", "Highest hurt time that counts as hurt.").range(1, 10).setValue(10);
    private final SliderSettings chance = new SliderSettings("Chance", "Chance (%) to keep sprinting on a hit.").range(0f, 100f).setValue(100f);

    public boolean sprinting;

    private int holdSprintTicks;

    public KeepSprint() {
        super("KeepSprint", "Keeps you sprinting when you hit something.", ModuleCategory.COMBAT);
        instance = this;
        settings(safe, minMotion, maxMotion, minMotionWhenHurt, maxMotionWhenHurt, minHurtTime, maxHurtTime, chance);
    }

    public static KeepSprint getInstance() {
        return instance;
    }

    @Override
    public boolean running() {
        return super.running() && !safe.isValue();
    }

    private boolean safeRunning() {
        return super.running() && safe.isValue();
    }

    @EventHandler
    public void onPostTick(LbPlayerPostTickEvent event) {
        if (!running()) return;
        sprinting = mc.player.isSprinting();
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (!safeRunning() || SimInput.botPlaying() || !(event.getEntity() instanceof LivingEntity)) return;
        if (mc.player.isSprinting() && VelocityUtil.chance(chance.getValue())) {
            holdSprintTicks = 4 + ThreadLocalRandom.current().nextInt(3);
        }
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (holdSprintTicks <= 0) return;
        holdSprintTicks--;
        if (!safeRunning() || SimInput.botPlaying()) return;
        PlayerInput input = event.getInput();
        if (input.forward() && !input.backward() && !input.sneak() && mc.player.hurtTime <= 6) {
            event.setSprinting(true);
        }
    }

    public double getMotion() {
        if (!VelocityUtil.chance(chance.getValue())) {
            return 0.6;
        }

        int hurtTime = mc.player.hurtTime;
        if (VelocityUtil.inRange(hurtTime, minHurtTime, maxHurtTime)) {
            return VelocityUtil.randomFloat(minMotionWhenHurt, maxMotionWhenHurt) / 100.0;
        }
        return VelocityUtil.randomFloat(minMotion, maxMotion) / 100.0;
    }
}
