package amberware.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledScreenPosAccessor {
    @Accessor("x")
    int amberware$getX();

    @Accessor("y")
    int amberware$getY();
}
