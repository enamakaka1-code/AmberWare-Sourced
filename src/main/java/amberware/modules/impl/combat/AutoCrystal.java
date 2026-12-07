package amberware.modules.impl.combat;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import amberware.mixin.KeyBindingClickAccessor;
import amberware.mixin.MinecraftClientClickAccessor;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AutoCrystal extends ModuleStructure {
    private static AutoCrystal instance;

    private final SelectSetting mode = new SelectSetting("Mode", "AutoCrystal Mode")
            .value("Both", "Break", "Place")
            .selected("Both");
    private final SliderSettings speedSetting = new SliderSettings("Speed (ticks)", "Ticks between clicks (0 = a click every tick, the fastest a player can click)").range(0.0f, 20.0f).setValue(1.0f);

    private final BooleanSetting randomizeDelay = new BooleanSetting("Randomize Delay", "Randomize action delay in milliseconds").setValue(false);
    private final SliderSettings minRandomDelay = new SliderSettings("Min Delay (ms)", "Minimum randomized delay in ms").range(0.0f, 500.0f).setValue(20.0f);
    private final SliderSettings maxRandomDelay = new SliderSettings("Max Delay (ms)", "Maximum randomized delay in ms").range(0.0f, 500.0f).setValue(100.0f);

    private final SelectSetting triggerMode = new SelectSetting("Trigger Mode", "Trigger condition")
            .value("Always", "Hold Bind", "Hold RMB", "Hold LMB", "Hold MMB", "Hold MB4", "Hold MB5")
            .selected("Always");
    private final BooleanSetting autoSwap = new BooleanSetting("Auto Swap", "Presses the hotbar key of your crystals when you aren't holding them").setValue(false);

    private long lastActionTime = 0;
    private long nextDelayMs = 0;

    public AutoCrystal() {
        super("AutoCrystal", "Auto uses End Crystals.", ModuleCategory.COMBAT);
        instance = this;
        settings(mode, speedSetting, randomizeDelay, minRandomDelay, maxRandomDelay, triggerMode, autoSwap);
    }

    public static AutoCrystal getInstance() {
        return instance;
    }

    @Override
    public void activate() {
        resetTimer();
    }

    @Override
    public void deactivate() {
        resetTimer();
    }

    private void resetTimer() {
        lastActionTime = 0;
        nextDelayMs = 0;
    }

    public void queueClicks() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (mc.currentScreen != null || mc.getOverlay() != null || mc.player.isUsingItem()) return;
        if (!shouldRun() || amberware.modules.impl.combat.pvpbot.PvPBot.isPlaying()
                || amberware.modules.impl.combat.pvpbot.MaceBot.isPlaying()) return;

        long now = System.currentTimeMillis();
        if (now - lastActionTime < nextDelayMs) return;

        if (pending(mc.options.attackKey) > 0 || pending(mc.options.useKey) > 0) return;
        for (KeyBinding hotbarKey : mc.options.hotbarKeys) if (pending(hotbarKey) > 0) return;

        HitResult hit = mc.crosshairTarget;
        if (hit == null) return;
        String modeValue = mode.getSelected();

        if (hit.getType() == HitResult.Type.ENTITY && !modeValue.equalsIgnoreCase("Place")) {
            if (((EntityHitResult) hit).getEntity() instanceof EndCrystalEntity crystal && crystal.isAlive()
                    && !vanillaUsesThisTick() && ((MinecraftClientClickAccessor) mc).amberware$getAttackCooldown() <= 0) {
                click(mc.options.attackKey);
                updateDelay();
            }
        } else if (hit.getType() == HitResult.Type.BLOCK && !modeValue.equalsIgnoreCase("Break")) {
            BlockPos pos = ((BlockHitResult) hit).getBlockPos();
            if (isValidCrystalBase(pos) && !vanillaBreaksThisTick()) {
                if (holdsCrystal()) {
                    click(mc.options.useKey);
                    updateDelay();
                } else if (autoSwap.isValue() && swapToCrystal()) {
                    updateDelay();
                }
            }
        }
    }

    private boolean vanillaUsesThisTick() {
        return mc.options.useKey.isPressed() && ((MinecraftClientClickAccessor) mc).amberware$getItemUseCooldown() == 0;
    }

    private boolean vanillaBreaksThisTick() {
        return mc.interactionManager.isBreakingBlock() || mc.options.attackKey.isPressed();
    }

    private static int pending(KeyBinding key) {
        return ((KeyBindingClickAccessor) key).amberware$getTimesPressed();
    }

    private static void click(KeyBinding key) {
        KeyBindingClickAccessor accessor = (KeyBindingClickAccessor) key;
        accessor.amberware$setTimesPressed(accessor.amberware$getTimesPressed() + 1);
    }

    private void updateDelay() {
        lastActionTime = System.currentTimeMillis();
        if (randomizeDelay.isValue()) {
            double minD = minRandomDelay.getValue();
            double maxD = Math.max(minD, maxRandomDelay.getValue());
            nextDelayMs = (long) (minD + Math.random() * (maxD - minD));
        } else {
            nextDelayMs = (long) (speedSetting.getValue() * 50.0f);
        }
    }

    private boolean shouldRun() {
        String trigger = triggerMode.getSelected();
        if (trigger.equalsIgnoreCase("Always")) return true;

        long handle = mc.getWindow().getHandle();
        if (trigger.equalsIgnoreCase("Hold Bind") && getKey() != -1) {
            if (getKey() >= 1000) return GLFW.glfwGetMouseButton(handle, getKey() - 1000) == GLFW.GLFW_PRESS;
            return GLFW.glfwGetKey(handle, getKey()) == GLFW.GLFW_PRESS;
        }
        if (trigger.equalsIgnoreCase("Hold RMB")) return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_2) == GLFW.GLFW_PRESS;
        if (trigger.equalsIgnoreCase("Hold LMB")) return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_1) == GLFW.GLFW_PRESS;
        if (trigger.equalsIgnoreCase("Hold MMB")) return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_3) == GLFW.GLFW_PRESS;
        if (trigger.equalsIgnoreCase("Hold MB4")) return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_4) == GLFW.GLFW_PRESS;
        if (trigger.equalsIgnoreCase("Hold MB5")) return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_5) == GLFW.GLFW_PRESS;
        return false;
    }

    private boolean holdsCrystal() {
        return mc.player.getMainHandStack().isOf(Items.END_CRYSTAL) || mc.player.getOffHandStack().isOf(Items.END_CRYSTAL);
    }

    private boolean swapToCrystal() {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(Items.END_CRYSTAL)) {
                click(mc.options.hotbarKeys[slot]);
                return true;
            }
        }
        return false;
    }

    private boolean isValidCrystalBase(BlockPos pos) {
        BlockState base = mc.world.getBlockState(pos);
        if (!base.isOf(Blocks.OBSIDIAN) && !base.isOf(Blocks.BEDROCK)) {
            return false;
        }

        return canPlaceCrystalIn(pos.up()) && canPlaceCrystalIn(pos.up(2));
    }

    private boolean canPlaceCrystalIn(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isAir() || state.isReplaceable() || state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE);
    }
}
