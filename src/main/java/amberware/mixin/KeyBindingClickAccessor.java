package amberware.mixin;

import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyBinding.class)
public interface KeyBindingClickAccessor {
    @Accessor("timesPressed")
    int amberware$getTimesPressed();

    @Accessor("timesPressed")
    void amberware$setTimesPressed(int timesPressed);
}
