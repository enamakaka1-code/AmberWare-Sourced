package amberware.modules.impl.movement.longjump.event;

import amberware.events.api.events.Event;
import net.minecraft.client.option.KeyBinding;

public class LbKeybindIsPressedEvent implements Event {
    private final KeyBinding keyBinding;
    private boolean pressed;

    public LbKeybindIsPressedEvent(KeyBinding keyBinding, boolean pressed) {
        this.keyBinding = keyBinding;
        this.pressed = pressed;
    }

    public KeyBinding getKeyBinding() {
        return keyBinding;
    }

    public boolean isPressed() {
        return pressed;
    }

    public void setPressed(boolean pressed) {
        this.pressed = pressed;
    }
}
