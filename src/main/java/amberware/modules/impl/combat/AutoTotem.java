package amberware.modules.impl.combat;

import amberware.events.api.EventHandler;
import amberware.events.impl.HandledScreenEvent;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.mixin.HandledScreenPosAccessor;
import amberware.mixin.KeyBindingClickAccessor;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.inventory.SwapExecutor;
import amberware.util.inventory.SwapSettings;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.ThreadLocalRandom;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AutoTotem extends ModuleStructure {
    private static AutoTotem instance;

    private enum Step { IDLE, HOVER, AFTER }

    final SelectSetting swapType = new SelectSetting("Method",
            "Legit = like a player: open the inventory, press F on a totem, close it again. Packet F / 3-Click = old "
                    + "and instant, anti-cheats kick for them")
            .value("Legit", "Packet F", "3-Click")
            .selected("Legit");

    final SliderSettings reaction = new SliderSettings("Reaction", "How long after the pop it reacts (ms), a bit different every time")
            .range(50, 500).setValue(150)
            .visible(() -> swapType.isSelected("Legit"));

    final BooleanSetting openInventory = new BooleanSetting("Open Inventory",
            "Really opens your inventory and moves the cursor to the totem, so it also looks legit on a recording or "
                    + "screenshare. Off = the same clicks without showing the screen")
            .setValue(true)
            .visible(() -> swapType.isSelected("Legit"));

    final SelectSetting swapMode = new SelectSetting("Swap Mode", "How fast the old methods swap")
            .value("Instant", "Legit")
            .selected("Legit")
            .visible(() -> !swapType.isSelected("Legit"));

    final SwapExecutor executor = new SwapExecutor();

    Step step = Step.IDLE;
    int tick, stepTick, waitTicks, slotId;
    long reactAt = -1, lastFrame;

    public AutoTotem() {
        super("AutoTotem", "Puts a new totem in your offhand from your inventory when one pops, like a player", ModuleCategory.COMBAT);
        instance = this;
        settings(swapType, reaction, openInventory, swapMode);
    }

    public static boolean blocksScreenInput() {
        return instance != null && instance.isState() && instance.step != Step.IDLE;
    }

    @Override
    public void activate() {
        reactAt = -1;
        step = Step.IDLE;
    }

    @Override
    public void deactivate() {
        executor.cancel();
        if (step != Step.IDLE && mc.player != null && mc.currentScreen instanceof InventoryScreen) close();
        step = Step.IDLE;
        reactAt = -1;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        tick++;
        executor.tick();
        if (step != Step.IDLE) {
            visitTick();
            return;
        }
        if (executor.isRunning() || mc.player.isCreative() || mc.player.isSpectator()) return;

        if (!mc.player.getOffHandStack().isEmpty()) {
            reactAt = -1;
            return;
        }
        Slot totem = findTotem();
        if (totem == null) return;

        if (!swapType.isSelected("Legit")) {
            oldSwap(totem.id);
            return;
        }
        if (!reacted()) return;
        if (mc.currentScreen instanceof InventoryScreen) {
            swapIntoOffhand(totem.id);
        } else if (mc.currentScreen == null) {
            if (openInventory.isValue()) startVisit(totem.id);
            else executor.execute(() -> swapIntoOffhand(totem.id), hiddenVisit());
        }
    }

    private boolean reacted() {
        long now = System.currentTimeMillis();
        if (reactAt < 0) {
            reactAt = now + (long) (reaction.getInt() * (0.75 + ThreadLocalRandom.current().nextDouble() * 0.5));
        }
        if (now < reactAt) return false;
        reactAt = -1;
        return true;
    }

    private void startVisit(int slot) {
        mc.setScreen(new InventoryScreen(mc.player));
        slotId = slot;
        step = Step.HOVER;
        stepTick = tick;
        waitTicks = 2 + ThreadLocalRandom.current().nextInt(3);
        lastFrame = 0;
    }

    private void visitTick() {
        if (!(mc.currentScreen instanceof InventoryScreen)) {
            step = Step.IDLE;
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (step == Step.HOVER) {
            if (tick - stepTick < waitTicks) return;
            if (!isTotem(mc.player.playerScreenHandler.getSlot(slotId).getStack())) {
                Slot other = findTotem();
                if (other != null) slotId = other.id;
            }
            if (mc.player.getOffHandStack().isEmpty() && isTotem(mc.player.playerScreenHandler.getSlot(slotId).getStack())) {
                swapIntoOffhand(slotId);
            }
            step = Step.AFTER;
            stepTick = tick;
            waitTicks = 2 + random.nextInt(2);
        } else if (tick - stepTick >= waitTicks) {
            close();
            step = Step.IDLE;
        }
    }

    private void close() {
        mc.player.closeHandledScreen();
        KeyBinding.updatePressedStates();
    }

    @EventHandler
    public void onScreenRender(HandledScreenEvent e) {
        if (step != Step.HOVER || !(mc.currentScreen instanceof InventoryScreen screen)) return;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Math.min(0.05f, (now - lastFrame) / 1.0E9f);
        lastFrame = now;
        if (dt <= 0f) return;
        Slot slot = mc.player.playerScreenHandler.getSlot(slotId);
        HandledScreenPosAccessor pos = (HandledScreenPosAccessor) screen;
        double scale = mc.getWindow().getScaleFactor();
        double targetX = (pos.amberware$getX() + slot.x + 8) * scale;
        double targetY = (pos.amberware$getY() + slot.y + 8) * scale;
        double x = mc.mouse.getX(), y = mc.mouse.getY();
        double blend = Math.min(1.0, dt * 14.0);
        GLFW.glfwSetCursorPos(mc.getWindow().getHandle(), x + (targetX - x) * blend, y + (targetY - y) * blend);
    }

    private SwapSettings hiddenVisit() {
        return SwapSettings.legit()
                .velocityThreshold(0.02)
                .waitStopDelay(120, 260)
                .preSwapDelay(60, 160)
                .postSwapDelay(70, 160)
                .resumeDelay(60, 140)
                .closeInventory(true);
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent e) {
        if (executor.isBlocking()) e.cancel();
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent e) {
        if (executor.isBlocking()) {
            ((KeyBindingClickAccessor) mc.options.attackKey).amberware$setTimesPressed(0);
            ((KeyBindingClickAccessor) mc.options.useKey).amberware$setTimesPressed(0);
        }
    }

    @EventHandler
    public void onInput(InputEvent e) {
        if (mc.player == null || !executor.isBlocking()) return;
        e.setDirectionalLow(false, false, false, false);
        e.setJumping(false);
    }

    private void swapIntoOffhand(int slot) {
        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot, 40, SlotActionType.SWAP, mc.player);
    }

    private void oldSwap(int slot) {
        if (isScreenOpen()) {
            if (mc.player.currentScreenHandler == mc.player.playerScreenHandler) swapSlots(slot);
        } else if (swapMode.isSelected("Instant")) {
            executor.execute(() -> swapSlots(slot), SwapSettings.instantWithStop());
        } else {
            executor.execute(() -> swapSlots(slot), SwapSettings.legit());
        }
    }

    private void swapSlots(int slot) {
        if (mc.player == null || mc.interactionManager == null) return;
        int syncId = mc.player.playerScreenHandler.syncId;
        if (swapType.isSelected("3-Click")) {
            boolean wasScreenClosed = !isScreenOpen();
            if (wasScreenClosed) {
                if (mc.player.isSprinting()) {
                    mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
                }
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.OPEN_INVENTORY));
            }
            mc.interactionManager.clickSlot(syncId, slot, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(syncId, 45, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(syncId, slot, 0, SlotActionType.PICKUP, mc.player);
            if (wasScreenClosed) {
                mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(syncId));
            }
        } else {
            mc.interactionManager.clickSlot(syncId, slot, 40, SlotActionType.SWAP, mc.player);
        }
    }

    private boolean isScreenOpen() {
        return mc.currentScreen != null && !(mc.currentScreen instanceof ChatScreen);
    }

    private Slot findTotem() {
        Slot enchanted = null;
        for (int i = 9; i <= 44; i++) {
            Slot slot = mc.player.playerScreenHandler.getSlot(i);
            if (slot == null || !isTotem(slot.getStack())) continue;
            if (!slot.getStack().hasEnchantments()) return slot;
            if (enchanted == null) enchanted = slot;
        }
        return enchanted;
    }

    private static boolean isTotem(ItemStack stack) {
        return !stack.isEmpty() && stack.isOf(Items.TOTEM_OF_UNDYING);
    }
}
