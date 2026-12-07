package amberware.modules.impl.movement.inventorymove;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.ClickSlotEvent;
import amberware.events.impl.InputEvent;
import amberware.events.impl.KeyEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbModule;
import amberware.lb.LbNet;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.inventorymove.features.InventoryMoveBlinkFeature;
import amberware.modules.impl.movement.inventorymove.features.InventoryMoveSneakControlFeature;
import amberware.modules.impl.movement.inventorymove.features.InventoryMoveSprintControlFeature;
import amberware.modules.impl.movement.inventorymove.features.InventoryMoveTimerFeature;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.screens.clickgui.ClickGui;
import amberware.util.input.SimInput;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ButtonClickC2SPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.CraftRequestC2SPacket;
import net.minecraft.network.packet.c2s.play.CreativeInventoryActionC2SPacket;
import net.minecraft.network.packet.c2s.play.SlotChangedStateC2SPacket;
import net.minecraft.network.packet.s2c.play.CloseScreenS2CPacket;
import net.minecraft.network.packet.s2c.play.OpenScreenS2CPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class InventoryMove extends LbModule {
    private static InventoryMove instance;

    private static final int STILL_TICKS_MAX = 10;

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Walk in your own inventory until you click: a click waits until you stand still (your keys are let go "
                    + "and clicks while moving are blocked), then you stay still until you close it. No walking in "
                    + "chests and other containers (the server knows they are open), no packets of its own. "
                    + "Turn off to use Behavior and the features below.").setValue(true);

    private final SelectSetting behavior = new SelectSetting("Behavior",
            "Normal: walk in every screen. Safe: no clicks while moving and closes the inventory when you move. "
                    + "Undetectable: never in containers. Stop On Action: stops moving while a click is sent.")
            .value("Normal", "Safe", "Undetectable", "Stop On Action").selected("Normal")
            .visible(() -> !safe.isValue());

    private final BooleanSetting passthroughSneak = new BooleanSetting("Passthrough Sneak",
            "Lets the sneak key work while a screen is open.").setValue(false)
            .visible(() -> !safe.isValue());

    private long holdStillUntil;
    private volatile boolean serverSawClick;
    private int stillTicks;
    private int stillNeeded = 3;

    public final InventoryMoveSprintControlFeature sprintControl;
    public final InventoryMoveSneakControlFeature sneakControl;
    public final InventoryMoveTimerFeature timer;
    public final InventoryMoveBlinkFeature blink;

    private Map<KeyBinding, Boolean> movementKeys;

    private final List<Packet<?>> delayedContainerPackets = new ArrayList<>();

    private volatile boolean inventoryOpenServerSide;

    public InventoryMove() {
        super("InventoryMove", "Allows you to walk while an inventory is opened (Safe: only where the server can't tell, clicks wait until you stand still).",
                ModuleCategory.MOVEMENT);
        instance = this;
        settings(safe, behavior, passthroughSneak);

        sprintControl = new InventoryMoveSprintControlFeature(this);
        sneakControl = new InventoryMoveSneakControlFeature(this);
        timer = new InventoryMoveTimerFeature(this);
        blink = new InventoryMoveBlinkFeature(this);
    }

    public static InventoryMove getInstance() {
        return instance;
    }

    public boolean isSafe() {
        return safe.isValue();
    }

    public static boolean isRunning() {
        return instance != null && instance.running();
    }

    private Map<KeyBinding, Boolean> movementKeys() {
        if (movementKeys == null) {
            GameOptions o = mc.options;
            Map<KeyBinding, Boolean> map = new LinkedHashMap<>();
            map.put(o.forwardKey, false);
            map.put(o.leftKey, false);
            map.put(o.backKey, false);
            map.put(o.rightKey, false);
            map.put(o.jumpKey, false);
            map.put(o.sneakKey, false);
            movementKeys = map;
        }
        return movementKeys;
    }

    public boolean isHandledScreenOpen() {
        return mc.currentScreen instanceof HandledScreen<?> || inventoryOpenServerSide;
    }

    public static boolean shouldHandleInputs(KeyBinding key) {
        return shouldHandleInputs(key, mc.currentScreen);
    }

    public static boolean shouldHandleInputs(KeyBinding key, Screen screen) {
        InventoryMove module = instance;
        if (module == null || !module.running()) return false;
        if (screen == null) return true;

        GameOptions o = mc.options;
        boolean handled;
        if (key == o.sneakKey) {
            handled = !module.safe.isValue() && module.passthroughSneak.isValue();
        } else {
            handled = key == o.jumpKey || key == o.forwardKey || key == o.backKey || key == o.leftKey
                    || key == o.rightKey || key == o.sprintKey;
        }
        if (!handled) return false;

        return module.handleScreens(screen);
    }

    public static boolean shouldHandleInputs(KeyInput input) {
        GameOptions o = mc.options;
        if (o == null) return false;
        for (KeyBinding key : new KeyBinding[]{o.forwardKey, o.leftKey, o.backKey, o.rightKey, o.jumpKey, o.sneakKey, o.sprintKey}) {
            if (key.matchesKey(input) && shouldHandleInputs(key)) return true;
        }
        return false;
    }

    private boolean handleScreens(Screen screen) {
        boolean normal = !isInEditBox(screen) && !isInClickGuiSearchBar(screen);
        if (safe.isValue()) {
            return normal && (!(screen instanceof HandledScreen<?>) || screen instanceof InventoryScreen
                    || screen instanceof CreativeInventoryScreen);
        } else if (behavior.isSelected("Safe")) {
            return normal && (!(screen instanceof HandledScreen<?>) || screen instanceof InventoryScreen);
        } else if (behavior.isSelected("Undetectable")) {
            return normal && !(screen instanceof HandledScreen<?>);
        }
        return normal;
    }

    private static boolean isInEditBox(Screen screen) {
        return screen.getFocused() instanceof TextFieldWidget || screen.getFocused() instanceof EditBoxWidget;
    }

    private static boolean isInClickGuiSearchBar(Screen screen) {
        if (!(screen instanceof ClickGui)) return false;
        try {
            Field field = screen.getClass().getDeclaredField("searchFocused");
            field.setAccessible(true);
            return field.getBoolean(screen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public void onDisabled() {
        synchronized (delayedContainerPackets) {
            delayedContainerPackets.clear();
        }
    }

    @EventHandler
    public void onKey(KeyEvent event) {
        if (!running() || safe.isValue() || !behavior.isSelected("Safe")) return;

        KeyInput input = new KeyInput(event.key(), 0, 0);
        KeyBinding key = null;
        for (KeyBinding k : movementKeys().keySet()) {
            if (k.matchesKey(input)) {
                key = k;
                break;
            }
        }
        if (key == null) return;

        boolean pressed = shouldHandleInputs(key) && event.action() != 0;
        movementKeys().put(key, pressed);

        if (mc.currentScreen instanceof InventoryScreen && inventoryOpenServerSide && pressed) {
            LbNet.send(new CloseHandledScreenC2SPacket(0));
        }
    }

    @EventHandler(Priority.LOWEST)
    public void onMovementInput(LbMovementInputEvent event) {
        if (!running()) return;

        Packet<?>[] packetsSnapshot;
        synchronized (delayedContainerPackets) {
            if (delayedContainerPackets.isEmpty()) return;
            packetsSnapshot = delayedContainerPackets.toArray(new Packet<?>[0]);
            delayedContainerPackets.clear();
        }

        event.setSneak(false);
        event.setJump(false);
        event.setDirectionalInput(DirectionalInput.NONE);
        mc.send(() -> {
            for (Packet<?> packet : packetsSnapshot) LbNet.sendSilently(packet);
        });
    }

    @EventHandler
    public void onClickSlot(ClickSlotEvent event) {
        if (!running()) return;
        if (safe.isValue()) {
            safeClick(event);
            return;
        }
        if (!behavior.isSelected("Safe")) return;

        if (event.getWindowId() != 0) return;
        for (Map.Entry<KeyBinding, Boolean> entry : movementKeys().entrySet()) {
            if (entry.getValue() && shouldHandleInputs(entry.getKey())) {
                event.cancel();
                return;
            }
        }
    }

    private void safeClick(ClickSlotEvent event) {
        if (!(mc.currentScreen instanceof HandledScreen<?>) || mc.player == null || SimInput.botPlaying()) return;

        holdStillUntil = System.currentTimeMillis() + 500 + ThreadLocalRandom.current().nextInt(400);
        if (!standingStill()) event.cancel();
    }

    private boolean standingStill() {
        if (stillTicks < stillNeeded) return false;
        Vec3d velocity = mc.player.getVelocity();
        return velocity.x * velocity.x + velocity.z * velocity.z < 1.0E-4 || stillTicks >= STILL_TICKS_MAX;
    }

    @EventHandler
    public void onSafeTick(LbGameTickEvent event) {
        if (!running() || !safe.isValue()) return;

        if (!(mc.currentScreen instanceof HandledScreen<?>)) {
            serverSawClick = false;
            holdStillUntil = 0;
        }

        PlayerInput input = mc.player.input.playerInput;
        boolean keys = input.forward() || input.backward() || input.left() || input.right() || input.jump();
        if (keys) {
            stillTicks = 0;
        } else {
            if (stillTicks == 0) stillNeeded = 2 + ThreadLocalRandom.current().nextInt(3);
            if (stillTicks < STILL_TICKS_MAX) stillTicks++;
        }
    }

    @EventHandler(Priority.LOWEST)
    public void onSafeInput(InputEvent event) {
        if (!running() || !safe.isValue() || SimInput.botPlaying()) return;
        if (!(mc.currentScreen instanceof HandledScreen<?>)) return;

        if (serverSawClick || System.currentTimeMillis() < holdStillUntil) {
            event.setDirectional(false, false, false, false, event.getInput().sneak(), false, false);
        }
    }

    @EventHandler(Priority.HIGHEST)
    public void onPacket(PacketEvent event) {
        if (!running() || safe.isValue() || !behavior.isSelected("Stop On Action") || !event.isSend()) return;

        Packet<?> packet = event.getPacket();
        if (isC2SContainerPacket(packet) && !mc.player.input.playerInput.equals(PlayerInput.DEFAULT)) {
            event.cancel();
            synchronized (delayedContainerPackets) {
                delayedContainerPackets.add(packet);
            }
        }
    }

    @EventHandler(Priority.LOWEST)
    public void onPacketTrack(PacketEvent event) {
        if (event.isCancelled()) return;
        Packet<?> packet = event.getPacket();

        if (packet instanceof ClickSlotC2SPacket click && click.syncId() == 0) {
            inventoryOpenServerSide = true;
        }

        if (packet instanceof CloseHandledScreenC2SPacket || packet instanceof CloseScreenS2CPacket
                || packet instanceof OpenScreenS2CPacket) {
            inventoryOpenServerSide = false;
        }

        if (event.isSend() && mc.currentScreen instanceof HandledScreen<?>
                && (isC2SContainerPacket(packet) && !(packet instanceof CloseHandledScreenC2SPacket)
                || packet instanceof CraftRequestC2SPacket)) {
            serverSawClick = true;
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        inventoryOpenServerSide = false;
        serverSawClick = false;
        holdStillUntil = 0;
    }

    public static boolean isC2SContainerPacket(Packet<?> packet) {
        return packet instanceof ClickSlotC2SPacket
                || packet instanceof ButtonClickC2SPacket
                || packet instanceof CreativeInventoryActionC2SPacket
                || packet instanceof SlotChangedStateC2SPacket
                || packet instanceof CloseHandledScreenC2SPacket;
    }
}
