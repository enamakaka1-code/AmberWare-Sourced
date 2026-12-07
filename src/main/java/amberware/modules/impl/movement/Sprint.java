package amberware.modules.impl.movement;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InputEvent;
import amberware.lb.LbModule;
import amberware.lb.LbMove;
import amberware.lb.LbRotations;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.lb.event.LbPlayerPostTickEvent;
import amberware.lb.event.LbSprintEvent;
import amberware.modules.impl.combat.aura.Angle;
import amberware.modules.impl.combat.aura.AngleConnection;
import amberware.modules.impl.combat.aura.AngleConstructor;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.util.input.SimInput;
import amberware.util.math.TaskPriority;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.UseEffectsComponent;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class Sprint extends LbModule {
    private static Sprint instance;

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Only holds the sprint key while you walk forward (not sideways or backwards, not while using an item, "
                    + "sneaking, blind or hungry) and lets vanilla do the rest, like Toggle Sprint. No sprint changes "
                    + "Grim could catch. Turn off to use Mode, Ignore and Stop On.").setValue(true);

    private final SelectSetting mode = new SelectSetting("Mode", "Legit sprints forward only, Omnidirectional in every direction, Omnirotational turns your server rotation to your walking direction")
            .value("Legit", "Omnidirectional", "Omnirotational").selected("Legit").visible(() -> !safe.isValue());

    private final MultiSelectSetting ignore = new MultiSelectSetting("Ignore", "Keeps sprinting despite these")
            .value("Blindness", "Hunger", "Collision").selected().visible(() -> !safe.isValue());

    private final MultiSelectSetting stopOn = new MultiSelectSetting("Stop On", "Stops sprinting in these cases when a rotation without move fix makes you not walk forward")
            .value("Ground", "Air", "Sneaking", "Using Item").selected("Ground", "Air", "Sneaking", "Using Item")
            .visible(() -> !safe.isValue());

    private int forwardTicks;
    private int sprintDelay;

    private static boolean stopCheckPending;

    public Sprint() {
        super("Sprint", "Sprints automatically (Safe: holds the sprint key while walking forward)", ModuleCategory.MOVEMENT);
        settings(safe, mode, ignore, stopOn);
        instance = this;
    }

    public static Sprint getInstance() {
        return instance;
    }

    private boolean unsafeRunning() {
        return running() && !safe.isValue();
    }

    public static boolean shouldSprintOmnidirectional() {
        Sprint sprint = instance;
        return sprint != null && sprint.unsafeRunning() && sprint.mode.isSelected("Omnidirectional");
    }

    public static boolean shouldIgnoreBlindness() {
        Sprint sprint = instance;
        return sprint != null && sprint.unsafeRunning() && sprint.ignore.isSelected("Blindness");
    }

    public static boolean shouldIgnoreHunger() {
        Sprint sprint = instance;
        return sprint != null && sprint.unsafeRunning() && sprint.ignore.isSelected("Hunger");
    }

    public static boolean shouldIgnoreCollision() {
        Sprint sprint = instance;
        return sprint != null && sprint.unsafeRunning() && sprint.ignore.isSelected("Collision");
    }

    public static void onVanillaStopCheck() {
        Sprint sprint = instance;
        stopCheckPending = sprint != null && sprint.unsafeRunning();
    }

    @Override
    public void onEnabled() {
        stopCheckPending = false;
        forwardTicks = 0;
    }

    @Override
    public void onDisabled() {
        stopCheckPending = false;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (!running() || !safe.isValue() || mc.player == null || SimInput.botPlaying()) return;

        PlayerInput input = event.getInput();
        if (!input.forward() || input.backward()) {
            forwardTicks = 0;
            return;
        }
        if (forwardTicks++ == 0) {
            sprintDelay = ThreadLocalRandom.current().nextInt(3);
        }
        if (input.sprint() || forwardTicks <= sprintDelay || !safeToHoldSprint(input)) return;

        event.setSprinting(true);
    }

    private boolean safeToHoldSprint(PlayerInput input) {
        ClientPlayerEntity player = mc.player;
        return !input.sneak()
                && !player.isSneaking()
                && !isSlowDueToUsingItem(player)
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && (player.getHungerManager().canSprint() || player.getAbilities().allowFlying)
                && !player.hasVehicle();
    }

    @EventHandler(Priority.HIGH)
    public void onSprint(LbSprintEvent event) {
        if (!unsafeRunning()) return;

        if (event.getSource() == LbSprintEvent.Source.MOVEMENT_TICK && stopCheckPending) {
            stopCheckPending = false;
            return;
        }

        if (!event.getDirectionalInput().isMoving()) {
            return;
        }

        if (event.getSource() == LbSprintEvent.Source.MOVEMENT_TICK || event.getSource() == LbSprintEvent.Source.INPUT) {
            event.setSprint(true);
        }
    }

    @EventHandler
    public void onSprintPrevention(LbSprintEvent event) {
        if (!unsafeRunning()) return;

        if (event.getSource() == LbSprintEvent.Source.MOVEMENT_TICK && shouldPreventSprint()) {
            event.setSprint(false);
        }
    }

    @EventHandler
    public void onPostTick(LbPlayerPostTickEvent event) {
        stopCheckPending = false;
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        if (!unsafeRunning()) return;

        if (mode.isSelected("Omnidirectional") && shouldSprintOmnidirectional()) {
            event.setYaw(LbMove.movementDirection());
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (!unsafeRunning()) return;

        if (!mode.isSelected("Omnirotational")) {
            return;
        }

        float yaw = LbMove.movementDirection();

        LbRotations.aim(this, yaw, mc.player.getPitch(), true, TaskPriority.LOW_PRIORITY);
    }

    private boolean shouldPreventSprint() {
        ClientPlayerEntity player = mc.player;

        if (stopOn.isSelected("Using Item") && isSlowDueToUsingItem(player)
                || stopOn.isSelected("Sneaking") && player.isSneaking()) {
            return true;
        }

        Angle currentRotation = AngleConnection.INSTANCE.currentAngle;
        if (currentRotation == null) {
            return false;
        }

        double deltaYawRad = Math.toRadians(player.getYaw() - currentRotation.getYaw());
        float forward = LbMove.movementForward();
        float sideways = LbMove.movementSideways();

        boolean hasForwardMovement = forward * Math.cos(deltaYawRad) + sideways * Math.sin(deltaYawRad) > 1.0E-5;

        AngleConstructor plan = AngleConnection.INSTANCE.getCurrentRotationPlan();
        boolean moveCorrectionOff = plan != null && !plan.isMoveCorrection();

        return (player.isOnGround() ? stopOn.isSelected("Ground") : stopOn.isSelected("Air"))
                && !shouldSprintOmnidirectional()
                && moveCorrectionOff
                && !hasForwardMovement;
    }

    private static boolean isSlowDueToUsingItem(ClientPlayerEntity player) {
        return player.isUsingItem()
                && !player.getActiveItem().getOrDefault(DataComponentTypes.USE_EFFECTS, UseEffectsComponent.DEFAULT).canSprint();
    }
}
