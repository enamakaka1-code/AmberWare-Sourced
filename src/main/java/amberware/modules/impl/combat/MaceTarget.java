package amberware.modules.impl.combat;

import antidaunleak.api.annotation.Native;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.entity.LivingEntity;
import amberware.events.api.EventHandler;
import amberware.events.api.types.EventType;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.events.impl.RotationUpdateEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.event.LbClickTickEvent;
import amberware.modules.impl.combat.aura.Angle;
import amberware.modules.impl.combat.aura.AngleConfig;
import amberware.modules.impl.combat.aura.AngleConnection;
import amberware.modules.impl.combat.aura.impl.LinearConstructor;
import amberware.modules.impl.combat.aura.target.TargetFinder;
import amberware.modules.impl.combat.macetarget.armor.ArmorSwapHandler;
import amberware.modules.impl.combat.macetarget.armor.FireworkHandler;
import amberware.modules.impl.combat.macetarget.attack.AttackHandler;
import amberware.modules.impl.combat.macetarget.flight.FlightController;
import amberware.modules.impl.combat.macetarget.prediction.TargetPredictor;
import amberware.modules.impl.combat.macetarget.safe.SafeMacePilot;
import amberware.modules.impl.combat.macetarget.stage.StageHandler;
import amberware.modules.impl.combat.macetarget.state.MaceState.Stage;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.inventory.InventoryUtils;
import amberware.util.inventory.SwapSettings;
import amberware.util.math.TaskPriority;
import amberware.util.timer.StopWatch;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MaceTarget extends ModuleStructure {
    public static MaceTarget getInstance() {
        return Instance.get(MaceTarget.class);
    }

    final SelectSetting serverMode = new SelectSetting("Server", "Server-specific mode")
            .value("Default", "ReallyWorld")
            .selected("Default");

    final SelectSetting modeSetting = new SelectSetting("Mode",
            "Swap mode. Safe only presses your keys and moves your mouse (elytra, chestplate, rockets and mace must be in the hotbar), can't get you kicked; Silent and Legit use packets and silent rotations (kick risk)")
            .value("Safe", "Silent", "Legit")
            .selected("Safe");

    final SliderSettings height = new SliderSettings("Height", "Flight height above target")
            .range(20.0f, 60.0f)
            .setValue(30.0f);

    final MultiSelectSetting targetType = new MultiSelectSetting("Targets", "Target types")
            .value("Players", "Mobs", "Animals")
            .selected("Players");

    final BooleanSetting autoEquipChest = new BooleanSetting("Auto Chestplate", "Equip chestplate on disable (Safe: right-clicks the hotbar chestplate back on once you land with no target)")
            .setValue(true);

    final BooleanSetting predictMovement = new BooleanSetting("Prediction", "Predict fleeing target position")
            .setValue(true);

    final TargetPredictor predictor = new TargetPredictor();
    final FlightController flightController;
    final ArmorSwapHandler armorSwapHandler;
    final FireworkHandler fireworkHandler;
    final AttackHandler attackHandler = new AttackHandler();
    final StageHandler stageHandler;
    final TargetFinder targetFinder = new TargetFinder();
    final StopWatch fireworkTimer = new StopWatch();
    final SafeMacePilot safePilot;

    LivingEntity target;
    boolean wasSafe;

    public MaceTarget() {
        super("MaceTarget", "Elytra dive and mace smash on a target (Safe mode: only your keys and mouse)", ModuleCategory.COMBAT);
        settings(serverMode, modeSetting, height, targetType, autoEquipChest, predictMovement);

        flightController = new FlightController(predictor);
        armorSwapHandler = new ArmorSwapHandler(this::buildSettings);
        fireworkHandler = new FireworkHandler(this::buildSettings);
        stageHandler = new StageHandler(armorSwapHandler, fireworkHandler, attackHandler, fireworkTimer);
        safePilot = new SafeMacePilot(predictor);
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private boolean isSilentMode() {
        return modeSetting.getSelected().equals("Silent");
    }

    private boolean isSafeMode() {
        return modeSetting.isSelected("Safe");
    }

    private boolean safeNow() {
        boolean safe = isSafeMode();
        if (safe != wasSafe) {
            wasSafe = safe;
            armorSwapHandler.forceRestore();
            fireworkHandler.forceRestore();
            armorSwapHandler.reset();
            fireworkHandler.reset();
            attackHandler.reset();
            stageHandler.reset();
            safePilot.reset();
        }
        return safe;
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private boolean isReallyWorldMode() {
        return serverMode.getSelected().equals("ReallyWorld");
    }

    private SwapSettings buildSettings() {
        return isSilentMode() ? SwapSettings.instant() : SwapSettings.legit();
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private void updateHandlers() {
        stageHandler.setSilentMode(isSilentMode());
        stageHandler.setReallyWorldMode(isReallyWorldMode());
        stageHandler.setHeight(height.getValue());
        flightController.setPredictionEnabled(predictMovement.isValue());
        flightController.setHeight(height.getValue());
    }

    @Override
    @Native(type = Native.Type.VMProtectBeginMutation)
    public void activate() {
        stageHandler.reset();
        target = null;
        attackHandler.reset();
        armorSwapHandler.reset();
        fireworkHandler.reset();
        predictor.reset();
        fireworkTimer.reset();
        safePilot.reset();
        wasSafe = isSafeMode();
    }

    @Override
    @Native(type = Native.Type.VMProtectBeginMutation)
    public void deactivate() {
        if (isSafeMode()) {
            armorSwapHandler.forceRestore();
            fireworkHandler.forceRestore();
            armorSwapHandler.reset();
            fireworkHandler.reset();
            safePilot.reset();
            target = null;
            targetFinder.releaseTarget();
            predictor.reset();
            return;
        }
        if (autoEquipChest.isValue() && mc.player != null) {
            equipChestplateOnDisable();
        }

        armorSwapHandler.forceRestore();
        fireworkHandler.forceRestore();
        target = null;
        targetFinder.releaseTarget();
        armorSwapHandler.reset();
        fireworkHandler.reset();
        predictor.reset();
        AngleConnection.INSTANCE.startReturning();
    }

    @Native(type = Native.Type.VMProtectBeginUltra)
    private void equipChestplateOnDisable() {
        if (InventoryUtils.hasElytra()) {
            int slot = InventoryUtils.findChestArmorSlot();
            if (slot != -1) {
                int wrappedSlot = InventoryUtils.wrapSlot(slot);
                InventoryUtils.swap(wrappedSlot, 6);
                InventoryUtils.closeScreen();
            }
        }
    }

    @EventHandler
    @Native(type = Native.Type.VMProtectBeginUltra)
    public void onRotationUpdate(RotationUpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (safeNow()) return;

        if (event.getType() == EventType.PRE) {
            updateHandlers();

            if (target == null || !target.isAlive()) {
                findTarget();
            }

            if (target == null) return;

            predictor.update(target);

            Stage currentStage = stageHandler.getStage();

            switch (currentStage) {
                case FLYING_UP -> {
                    if (InventoryUtils.hasElytra() && mc.player.isGliding()) {
                        Angle targetAngle = flightController.calculateAngle(target, currentStage);
                        rotateTo(targetAngle);
                    }
                }
                case TARGETTING, ATTACKING -> {
                    Angle targetAngle = flightController.calculateAngle(target, currentStage);
                    rotateTo(targetAngle);
                }
            }
        }

        if (event.getType() == EventType.POST) {
            handlePostRotation();
        }
    }

    @Native(type = Native.Type.VMProtectBeginUltra)
    private void handlePostRotation() {
        if (attackHandler.isPendingAttack()) {
            attackHandler.performAttack(target);
            attackHandler.setPendingAttack(false);

            if (attackHandler.isShouldDisableAfterAttack()) {
                attackHandler.setShouldDisableAfterAttack(false);
                setState(false);
            }
        }
    }

    @EventHandler
    @Native(type = Native.Type.VMProtectBeginUltra)
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) {
            resetAllStates();
            return;
        }

        if (safeNow()) return;

        if (!isSilentMode()) {
            armorSwapHandler.processLoop();
            fireworkHandler.processLoop();
        }

        if (armorSwapHandler.isActive() || fireworkHandler.isActive()) {
            return;
        }

        if (target == null || !target.isAlive()) {
            return;
        }

        processStage();
    }

    @Native(type = Native.Type.VMProtectBeginUltra)
    private void processStage() {
        boolean hasElytra = InventoryUtils.hasElytra();
        Stage currentStage = stageHandler.getStage();

        switch (currentStage) {
            case PREPARE -> stageHandler.handlePrepare(hasElytra);
            case FLYING_UP -> stageHandler.handleFlyingUp(target, hasElytra);
            case TARGETTING -> stageHandler.handleTargetting(target);
            case ATTACKING -> stageHandler.handleAttacking(target, hasElytra);
        }
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent event) {
        if (mc.player == null || mc.world == null || !safeNow()) return;

        if (target == null || !target.isAlive()) {
            findTarget();
        }
        predictor.update(target);
        safePilot.configure(height.getValue(), predictMovement.isValue(), autoEquipChest.isValue(), isReallyWorldMode());

        if (safePilot.tick(target)) {
            setState(false);
        }
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        if (mc.player == null || !safeNow()) return;
        safePilot.mouse(event);
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (mc.player == null) return;

        if (safeNow()) {
            safePilot.input(event);
            return;
        }

        if (armorSwapHandler.getMovement().isBlocked() || fireworkHandler.getMovement().isBlocked()) {
            event.setDirectionalLow(false, false, false, false);
            event.setJumping(false);
        }

        if (target != null && InventoryUtils.hasElytra() && stageHandler.getStage() == Stage.FLYING_UP) {
            if (mc.player.isOnGround()) {
                event.setJumping(true);
            } else if (!mc.player.isGliding() && !mc.player.getAbilities().flying) {
                event.setJumping(mc.player.age % 2 == 0);
            }
        }
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private void findTarget() {
        TargetFinder.EntityFilter filter = new TargetFinder.EntityFilter(targetType.getSelected());
        targetFinder.searchTargets(mc.world.getEntities(), 128.0f, 360, true);
        targetFinder.validateTarget(filter::isValid);
        target = targetFinder.getCurrentTarget();
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private void rotateTo(Angle angle) {
        AngleConfig config = new AngleConfig(new LinearConstructor(), true, false);
        Angle.VecRotation rotation = new Angle.VecRotation(angle, angle.toVector());
        AngleConnection.INSTANCE.rotateTo(rotation, target, 1, config, TaskPriority.HIGH_IMPORTANCE_1, this);
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private void resetAllStates() {
        armorSwapHandler.reset();
        fireworkHandler.reset();
        attackHandler.reset();
        predictor.reset();
        target = null;
        stageHandler.reset();
    }
}
