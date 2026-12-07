package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.LbChat;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import org.lwjgl.glfw.GLFW;

public class ChorusControl extends ModuleStructure {
    private final BindSetting acceptKey = new BindSetting("Accept Key",
            "Key or mouse button that accepts the held teleport");
    private final SliderSettings window = new SliderSettings("Catch Window",
            "Ticks after eating during which a teleport gets held").range(5, 60).setValue(20);
    private final SliderSettings timeout = new SliderSettings("Timeout",
            "Accepts the teleport by itself after this many seconds (0 = never)").range(0, 60).setValue(10);

    private volatile PlayerPositionLookS2CPacket held;
    private volatile int armedTicks;
    private boolean wasEating;
    private boolean wasPressed;
    private int heldTicks;

    public ChorusControl() {
        super("ChorusControl", "Holds the chorus fruit teleport until you press a key", ModuleCategory.HVH);
        setSection("Movement");
        settings(acceptKey, window, timeout);
    }

    @Override
    public void activate() {
        held = null;
        armedTicks = 0;
        wasEating = false;
        wasPressed = true;
        heldTicks = 0;
    }

    @Override
    public void deactivate() {
        accept();
        armedTicks = 0;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getType() != PacketEvent.Type.RECEIVE) return;
        if (!(event.getPacket() instanceof PlayerPositionLookS2CPacket packet)) return;
        if (armedTicks <= 0 && held == null) return;

        boolean first = held == null;
        held = packet;
        event.cancel();
        if (first) mc.execute(() -> LbChat.chat("ChorusControl: teleport held, press your Accept key."));
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        boolean eating = player.isUsingItem() && player.getActiveItem().isOf(Items.CHORUS_FRUIT);
        if (wasEating && !eating) armedTicks = window.getInt();
        wasEating = eating;

        boolean pressed = mc.currentScreen == null && keyHeld();
        boolean fresh = pressed && !wasPressed;
        wasPressed = pressed;

        if (held == null) {
            heldTicks = 0;
            if (armedTicks > 0) armedTicks--;
            return;
        }

        heldTicks++;
        int limit = timeout.getInt() * 20;
        if (fresh || (limit > 0 && heldTicks >= limit)) accept();
    }

    private void accept() {
        PlayerPositionLookS2CPacket packet = held;
        held = null;
        armedTicks = 0;
        heldTicks = 0;
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (packet == null || handler == null || mc.player == null) return;
        packet.apply(handler);
    }

    private boolean keyHeld() {
        int key = acceptKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN || key == -1) return false;
        long handle = mc.getWindow().getHandle();
        if (acceptKey.getType() == 0) return GLFW.glfwGetMouseButton(handle, key) == GLFW.GLFW_PRESS;
        if (key >= 1000) return GLFW.glfwGetMouseButton(handle, key - 1000) == GLFW.GLFW_PRESS;
        return GLFW.glfwGetKey(handle, key) == GLFW.GLFW_PRESS;
    }
}
