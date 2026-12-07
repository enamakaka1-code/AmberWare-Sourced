package amberware.util.input;

import amberware.mixin.KeyBindingClickAccessor;
import amberware.mixin.MinecraftClientClickAccessor;
import amberware.modules.impl.combat.pvpbot.MaceBot;
import amberware.modules.impl.combat.pvpbot.PvPBot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

public final class SimInput {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private SimInput() {
    }

    public static int pending(KeyBinding key) {
        return ((KeyBindingClickAccessor) key).amberware$getTimesPressed();
    }

    public static boolean busy() {
        if (pending(mc.options.attackKey) > 0 || pending(mc.options.useKey) > 0 || pending(mc.options.swapHandsKey) > 0) {
            return true;
        }
        for (KeyBinding key : mc.options.hotbarKeys) if (pending(key) > 0) return true;
        return false;
    }

    public static boolean botPlaying() {
        return PvPBot.isPlaying() || MaceBot.isPlaying();
    }

    public static boolean click(KeyBinding key) {
        if (busy()) return false;
        KeyBindingClickAccessor accessor = (KeyBindingClickAccessor) key;
        accessor.amberware$setTimesPressed(accessor.amberware$getTimesPressed() + 1);
        return true;
    }

    public static boolean attack() {
        return click(mc.options.attackKey);
    }

    public static boolean use() {
        return click(mc.options.useKey);
    }

    public static boolean select(int slot) {
        if (mc.player == null || slot < 0 || slot > 8) return false;
        if (mc.player.getInventory().getSelectedSlot() == slot) return true;
        click(mc.options.hotbarKeys[slot]);
        return false;
    }

    public static boolean attackReady() {
        return ((MinecraftClientClickAccessor) mc).amberware$getAttackCooldown() <= 0 && !mc.options.useKey.isPressed();
    }

    public static boolean useReady() {
        return ((MinecraftClientClickAccessor) mc).amberware$getItemUseCooldown() <= 0;
    }
}
