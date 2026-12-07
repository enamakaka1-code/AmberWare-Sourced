package amberware.modules.impl.combat;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.InputEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.util.input.SimInput;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

@Getter
public class WTap extends ModuleStructure {
    private final SelectSetting mode = new SelectSetting("Tap Mode",
            "Safe = lets go of W (and sprint) for a tick or two after a sprint hit, then presses them again: vanilla restarts "
                    + "the sprint, so your next hit is a sprint hit too, and anticheats only see your keys. Packet/Legit = "
                    + "the old instant sprint reset (Grim sees a sprint change no key can make)")
            .value("Safe", "Packet", "Legit").selected("Safe");

    private int releaseIn = -1, releaseTicks, repressTicks;

    public WTap() {
        super("WTap", "Resets sprint on attack to increase knockback", ModuleCategory.COMBAT);
        settings(mode);
    }

    @Override
    public void deactivate() {
        resetTap();
    }

    private void resetTap() {
        releaseIn = -1;
        releaseTicks = 0;
        repressTicks = 0;
    }

    @EventHandler
    public void onAttack(AttackEvent event) {
        if (mc.player == null) return;
        if (mode.isSelected("Safe")) {
            planTap(event);
            return;
        }
        if (mc.player.isSprinting()) {
            mc.player.setSprinting(false);
            mc.player.setSprinting(true);
        }
    }

    private void planTap(AttackEvent event) {
        if (SimInput.botPlaying() || releaseIn >= 0 || !(event.getTarget() instanceof LivingEntity)) return;
        if (!mc.player.isSprinting() || mc.player.getAttackCooldownProgress(0.5f) <= 0.9f) return;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextFloat() < 0.1f) return;
        releaseIn = random.nextFloat() < 0.7f ? 0 : 1;
        releaseTicks = random.nextFloat() < 0.65f ? 1 : 2;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (!mode.isSelected("Safe") || mc.player == null) return;
        if (SimInput.botPlaying()) {
            resetTap();
            return;
        }
        PlayerInput input = event.getInput();
        if (releaseIn > 0) {
            releaseIn--;
            return;
        }
        if (releaseIn == 0) {
            event.setDirectional(false, input.backward(), input.left(), input.right(), input.sneak(), false, input.jump());
            if (--releaseTicks <= 0) {
                releaseIn = -1;
                repressTicks = 2;
            }
            return;
        }
        if (repressTicks > 0) {
            repressTicks--;
            if (input.forward() && !input.backward() && !input.sneak() && mc.player.hurtTime <= 6) {
                event.setSprinting(true);
            }
        }
    }
}
