package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.lb.ModeGroup;
import amberware.modules.impl.combat.velocity.FallDamageTracker;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class VelocitySafe extends VelocityMode {
    private final BooleanSetting jumpReset = setting(new BooleanSetting("Human Jump Reset (kick risk)",
            "Now and then presses jump the moment you get hit, like players do. Matrix flags this as vel.expect, keep it off there")
            .setValue(false));
    private final SliderSettings jumpChance = setting(new SliderSettings("Human Jump Chance",
            "How often (%) it tries a jump reset when you get hit")
            .range(0f, 100f).setValue(30f).visible(jumpReset::isValue));

    private int tick, lastHurtTime, jumpAt = -1;

    public VelocitySafe(ModeGroup group) {
        super(group, "Safe");
    }

    @Override
    public void disable() {
        jumpAt = -1;
        lastHurtTime = 0;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        tick++;
        boolean newHit = player.hurtTime > lastHurtTime;
        lastHurtTime = player.hurtTime;

        if (!jumpReset.isValue() || paused() || SimInput.botPlaying() || mc.currentScreen != null) {
            jumpAt = -1;
            return;
        }
        if (newHit && !FallDamageTracker.isCurrentFallDamage()) planJump();
        if (jumpAt < 0 || tick < jumpAt) return;
        jumpAt = -1;
        if (!player.isOnGround()) return;
        PlayerInput in = event.getInput();
        event.setDirectional(in.forward(), in.backward(), in.left(), in.right(), in.sneak(), in.sprint(), true);
    }

    private void planJump() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        jumpAt = -1;
        if (random.nextFloat() * 100f >= jumpChance.getValue()) return;
        float roll = random.nextFloat();
        jumpAt = tick + (roll < 0.55f ? 0 : roll < 0.85f ? 1 : 2);
    }
}
