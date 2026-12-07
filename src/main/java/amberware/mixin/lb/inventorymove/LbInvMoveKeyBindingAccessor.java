package amberware.mixin.lb.inventorymove;

import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

@Mixin(KeyBinding.class)
public interface LbInvMoveKeyBindingAccessor {
    @Accessor("KEYS_BY_ID")
    static Map<String, KeyBinding> amberware$getKeysById() {
        throw new AssertionError();
    }

    @Invoker("reset")
    void amberware$reset();
}
