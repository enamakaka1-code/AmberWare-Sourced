package amberware.modules.impl.combat;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.event.LbClickTickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import amberware.util.inventory.InventoryUtils;
import amberware.util.string.PlayerInteractionHelper;

import java.util.concurrent.ThreadLocalRandom;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AutoAnchor extends ModuleStructure {
    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Plays it with real input: number keys for the anchor, glowstone and totem, right clicks on the block your "
                    + "crosshair is on, one action per tick with short pauses like a person. Aim at the spot yourself. "
                    + "Off = the old instant mode (slot switch and click in one tick, flagged)").setValue(true);
    private final BindSetting bindSetting = new BindSetting("Bind", "Key or mouse button to trigger AutoAnchor");
    private final BooleanSetting holdable = new BooleanSetting("Holdable", "Only activate while key/mouse button is held down").setValue(false);

    private final SliderSettings placeDelay = new SliderSettings("Place Delay", "Delay before charging").range(0f, 1000f).setValue(0f);
    private final SliderSettings glowstoneDelay = new SliderSettings("Charge Delay", "Delay before detonate").range(0f, 1000f).setValue(0f);
    private final SliderSettings detonateDelay = new SliderSettings("Detonate Delay", "Delay after detonate").range(0f, 1000f).setValue(0f);

    private int state = 0;
    private long stateTimer = 0;
    private BlockPos anchorPos = null;

    private boolean prevPressed = false;
    private boolean triggered = false;

    private boolean safeRunning = false;
    private int safeTick = 0, safeNextAction = 0, safeLastProgress = 0, safePlaceTries = 0;
    private BlockPos safeAnchor = null;

    public AutoAnchor() {
        super("AutoAnchor", "Auto Anchor", ModuleCategory.COMBAT);
        settings(safe, bindSetting, holdable, placeDelay, glowstoneDelay, detonateDelay);
    }

    @Override
    public void activate() {
        resetState();
        stopSafe();
    }

    @Override
    public void deactivate() {
        resetState();
        stopSafe();
    }

    private void resetState() {
        state = 0;
        stateTimer = 0;
        anchorPos = null;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (safe.isValue()) {
            if (state != 0) resetState();
            return;
        }

        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            resetState();
            return;
        }

        if (!isValidDimension()) {
            resetState();
            return;
        }

        if (state == 0 && !shouldRun()) return;

        if (state > 0) {
            if (System.currentTimeMillis() - stateTimer > 1500) {
                resetState();
                return;
            }

            if (anchorPos != null) {
                BlockState anchorState = mc.world.getBlockState(anchorPos);
                if (!anchorState.isOf(Blocks.RESPAWN_ANCHOR)) {
                    resetState();
                    return;
                }
            }
        }

        switch (state) {
            case 0 -> handleIdle();
            case 1 -> handlePlaced();
            case 2 -> handleCharged();
            default -> resetState();
        }
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent event) {
        if (!safe.isValue()) return;
        safeTick++;
        if (mc.player == null || mc.world == null || mc.interactionManager == null || !isValidDimension()) {
            stopSafe();
            return;
        }

        boolean run = shouldRun();
        if (!safeRunning) {
            if (!run) return;
            safeRunning = true;
            safeLastProgress = safeTick;
            safePlaceTries = 0;
            safeAnchor = null;
        } else if (holdable.isValue() && !run) {
            stopSafe();
            return;
        }

        if (safeTick - safeLastProgress > 30) {
            stopSafe();
            return;
        }
        if (safeTick < safeNextAction || !canActNow()) return;
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        BlockPos lookPos = hit.getBlockPos();
        BlockState look = mc.world.getBlockState(lookPos);
        if (look.isOf(Blocks.RESPAWN_ANCHOR)) {
            if (look.get(RespawnAnchorBlock.CHARGES) == 0) safeCharge();
            else safeDetonate();
        } else {
            safePlace(hit, lookPos, look);
        }
    }

    private void safePlace(BlockHitResult hit, BlockPos lookPos, BlockState look) {
        if (safeAnchor != null && mc.world.getBlockState(safeAnchor).isOf(Blocks.RESPAWN_ANCHOR)) return;
        if (safePlaceTries >= 2) return;

        BlockPos placePos = look.isReplaceable() ? lookPos : lookPos.offset(hit.getSide());
        BlockState at = mc.world.getBlockState(placePos);
        if (!at.isAir() && !at.isReplaceable()) return;

        if (!mc.player.getMainHandStack().isOf(Items.RESPAWN_ANCHOR)) {
            int slot = findItemSlot(Items.RESPAWN_ANCHOR);
            if (slot == -1) {
                stopSafe();
                return;
            }
            safeSelect(slot);
            return;
        }
        if (safeUse(placeDelay.getValue())) {
            safeAnchor = placePos;
            safePlaceTries++;
        }
    }

    private void safeCharge() {
        if (!mc.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            int slot = findItemSlot(Items.GLOWSTONE);
            if (slot == -1) {
                stopSafe();
                return;
            }
            safeSelect(slot);
            return;
        }
        safeUse(glowstoneDelay.getValue());
    }

    private void safeDetonate() {
        int totemSlot = findItemSlot(Items.TOTEM_OF_UNDYING);
        if (totemSlot != -1 && !mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            safeSelect(totemSlot);
            return;
        }
        if (!detonatesWith(mc.player.getMainHandStack())) {
            int slot = findDetonateSlot();
            if (slot == -1) {
                stopSafe();
                return;
            }
            safeSelect(slot);
            return;
        }
        if (safeUse(detonateDelay.getValue())) {
            if (holdable.isValue()) {
                safeAnchor = null;
                safePlaceTries = 0;
            } else {
                stopSafe();
            }
        }
    }

    private boolean canActNow() {
        return mc.currentScreen == null && !SimInput.botPlaying() && !SimInput.busy()
                && !mc.player.isUsingItem() && !mc.player.isSneaking() && !mc.interactionManager.isBreakingBlock();
    }

    private void safeSelect(int slot) {
        if (mc.options.useKey.isPressed() && SimInput.useReady()) return;
        if (SimInput.select(slot)) return;
        safeActed(ThreadLocalRandom.current().nextFloat() < 0.6f ? 1 : 2);
    }

    private boolean safeUse(float delayMs) {
        if (!SimInput.useReady() || !SimInput.use()) return false;
        int gap = 2 + ThreadLocalRandom.current().nextInt(2);
        safeActed(Math.max(gap, (int) Math.ceil(delayMs / 50f)));
        return true;
    }

    private void safeActed(int gapTicks) {
        safeNextAction = safeTick + gapTicks;
        safeLastProgress = safeTick;
    }

    private void stopSafe() {
        safeRunning = false;
        safeAnchor = null;
        safePlaceTries = 0;
    }

    private boolean detonatesWith(ItemStack stack) {
        if (stack.isOf(Items.GLOWSTONE)) return false;
        return !mc.player.getOffHandStack().isOf(Items.GLOWSTONE) || !(stack.getItem() instanceof BlockItem);
    }

    private int findDetonateSlot() {
        int anchorSlot = findItemSlot(Items.RESPAWN_ANCHOR);
        if (anchorSlot != -1 && detonatesWith(mc.player.getInventory().getStack(anchorSlot))) return anchorSlot;
        for (int i = 0; i < 9; i++) {
            if (detonatesWith(mc.player.getInventory().getStack(i))) return i;
        }
        return -1;
    }

    private void handleIdle() {
        int anchorSlot = findItemSlot(Items.RESPAWN_ANCHOR);
        if (anchorSlot == -1) {
            triggered = false;
            return;
        }

        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) {
            triggered = false;
            return;
        }

        BlockHitResult hitResult = (BlockHitResult) mc.crosshairTarget;
        BlockPos lookPos = hitResult.getBlockPos();
        BlockState lookState = mc.world.getBlockState(lookPos);

        if (lookState.isOf(Blocks.RESPAWN_ANCHOR)) {
            anchorPos = lookPos;
            state = 1;
            stateTimer = System.currentTimeMillis();
            return;
        }

        BlockPos placePos = lookState.isReplaceable() ? lookPos : lookPos.offset(hitResult.getSide());

        if (mc.world.getBlockState(placePos).isOf(Blocks.RESPAWN_ANCHOR)) {
            anchorPos = placePos;
            state = 1;
            stateTimer = System.currentTimeMillis();
            return;
        }

        if (!mc.world.getBlockState(placePos).isAir() && !mc.world.getBlockState(placePos).isReplaceable()) {
            triggered = false;
            return;
        }

        setSlot(anchorSlot);
        mc.doItemUse();

        anchorPos = placePos;
        state = 1;
        stateTimer = System.currentTimeMillis();
    }

    private void handlePlaced() {
        if (System.currentTimeMillis() - stateTimer < (long) placeDelay.getValue()) return;

        int glowSlot = findItemSlot(Items.GLOWSTONE);
        if (glowSlot == -1) {
            resetState();
            return;
        }

        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) {
            if (System.currentTimeMillis() - stateTimer > (long) placeDelay.getValue() + 300) {
                resetState();
            }
            return;
        }

        BlockHitResult hitResult = (BlockHitResult) mc.crosshairTarget;
        BlockPos lookPos = hitResult.getBlockPos();

        if (lookPos.equals(anchorPos)) {
            setSlot(glowSlot);
            mc.doItemUse();

            state = 2;
            stateTimer = System.currentTimeMillis();
            return;
        }

        if (mc.world.getBlockState(lookPos).isOf(Blocks.RESPAWN_ANCHOR)) {
            anchorPos = lookPos;
            setSlot(glowSlot);
            mc.doItemUse();

            state = 2;
            stateTimer = System.currentTimeMillis();
            return;
        }

        resetState();
        if (shouldRun()) {
            handleIdle();
        }
    }

    private void handleCharged() {
        if (System.currentTimeMillis() - stateTimer < (long) glowstoneDelay.getValue()) return;
        if (System.currentTimeMillis() - stateTimer < (long) detonateDelay.getValue()) return;

        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) {
            if (System.currentTimeMillis() - stateTimer > (long) Math.max(glowstoneDelay.getValue(), detonateDelay.getValue()) + 300) {
                resetState();
            }
            return;
        }

        BlockHitResult hitResult = (BlockHitResult) mc.crosshairTarget;
        BlockPos lookPos = hitResult.getBlockPos();

        if (lookPos.equals(anchorPos)) {
            int safeSlot = findSafeSlot();
            if (safeSlot != -1) {
                setSlot(safeSlot);
            }

            mc.doItemUse();

            resetState();
            return;
        }

        if (mc.world.getBlockState(lookPos).isOf(Blocks.RESPAWN_ANCHOR)) {
            anchorPos = lookPos;
            int safeSlot = findSafeSlot();
            if (safeSlot != -1) {
                setSlot(safeSlot);
            }

            mc.doItemUse();

            resetState();
            return;
        }

        resetState();
        if (shouldRun()) {
            handleIdle();
        }
    }

    private void setSlot(int slot) {
        if (slot < 0 || slot > 8) return;
        InventoryUtils.selectSlot(slot);
    }

    private int findItemSlot(net.minecraft.item.Item item) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) {
                return i;
            }
        }
        return -1;
    }

    private int findSafeSlot() {
        int totemSlot = findItemSlot(Items.TOTEM_OF_UNDYING);
        if (totemSlot != -1) return totemSlot;

        for (int i = 0; i < 9; i++) {
            net.minecraft.item.ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isOf(Items.GLOWSTONE) && !stack.isOf(Items.RESPAWN_ANCHOR)) {
                return i;
            }
        }
        return -1;
    }

    private boolean isValidDimension() {
        if (mc.world == null) return false;
        String path = mc.world.getRegistryKey().getValue().getPath().toLowerCase();
        return !path.contains("nether") && !path.contains("dim-1");
    }

    private boolean shouldRun() {
        boolean isBoundPressed = isBindPressed();

        if (holdable.isValue()) {
            prevPressed = isBoundPressed;
            return isBoundPressed;
        }

        if (isBoundPressed && !prevPressed) {
            triggered = true;
        }
        prevPressed = isBoundPressed;

        if (triggered) {
            triggered = false;
            return true;
        }

        return false;
    }

    private boolean isBindPressed() {
        if (bindSetting.getKey() == GLFW.GLFW_KEY_UNKNOWN || bindSetting.getKey() == -1) return false;

        long handle = mc.getWindow().getHandle();
        int key = bindSetting.getKey();
        int type = bindSetting.getType();

        if (type == 0) {
            return GLFW.glfwGetMouseButton(handle, key) == GLFW.GLFW_PRESS;
        } else if (type == 1) {
            return GLFW.glfwGetKey(handle, key) == GLFW.GLFW_PRESS;
        }
        return PlayerInteractionHelper.isKey(bindSetting);
    }
}
