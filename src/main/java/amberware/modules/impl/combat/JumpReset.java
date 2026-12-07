package amberware.modules.impl.combat;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.damage.DamageSource;

import java.util.concurrent.ThreadLocalRandom;

@Getter
public class JumpReset extends ModuleStructure {
    private static final float SAFE_MAX_CHANCE = 30.0f;

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Presses your jump key instead of forcing a jump: at most 30% of hits (less with a lower Jump Chance), 0-2 ticks "
                    + "late (a late one just does nothing, like a person's), only on the ground and only for hits from "
                    + "someone. Matrix can still flag jump resets as Velocity (vel.expect), so keep it off there. Off = the "
                    + "old forced jump (flagged)").setValue(true);
    private final SliderSettings chance = new SliderSettings("Jump Chance (%)", "Jump Chance (%)").range(1.0f, 100.0f).setValue(100.0f);
    private final BooleanSetting onlyOnGround = new BooleanSetting("Only on ground", "Only on ground").setValue(true);
    private boolean WasHurt = false;

    private int lastHurtTime = 0, jumpIn = -1;

    public JumpReset() {
        super("JumpReset", "Jumps on hit to reduce knockback", ModuleCategory.COMBAT);
        settings(safe, chance, onlyOnGround);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (!state || mc.player == null || mc.world == null) return;
        if (safe.isValue()) return;

        if (mc.player.hurtTime > 0 && !WasHurt) {
            WasHurt = true;
            if (onlyOnGround.isValue() && !mc.player.isOnGround()) return;

            double roll = ThreadLocalRandom.current().nextDouble(0, 100);
            if (roll <= chance.getValue()) {
                mc.player.jump();
            }
        } else if (mc.player.hurtTime == 0) {
            WasHurt = false;
        }
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (!state || !safe.isValue() || mc.player == null || mc.world == null) return;
        int hurtTime = mc.player.hurtTime;
        boolean newHit = hurtTime > lastHurtTime;
        lastHurtTime = hurtTime;
        if (SimInput.botPlaying() || mc.currentScreen != null) {
            jumpIn = -1;
            return;
        }
        if (newHit) planJump();
        if (jumpIn < 0) return;
        if (jumpIn > 0) {
            jumpIn--;
            return;
        }
        jumpIn = -1;
        if (canJump(mc.player)) event.setJumping(true);
    }

    private void planJump() {
        jumpIn = -1;
        DamageSource source = mc.player.getRecentDamageSource();
        if (source == null || source.getAttacker() == null) return;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextFloat() * 100.0f >= Math.min(chance.getValue(), SAFE_MAX_CHANCE)) return;
        float roll = random.nextFloat();
        jumpIn = roll < 0.5f ? 0 : roll < 0.85f ? 1 : 2;
    }

    private static boolean canJump(ClientPlayerEntity player) {
        return player.isOnGround() && !player.isTouchingWater() && !player.isInLava() && !player.isClimbing()
                && !player.hasVehicle() && !player.getAbilities().flying;
    }
}
