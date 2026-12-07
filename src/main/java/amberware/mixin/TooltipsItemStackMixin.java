package amberware.mixin;

import amberware.modules.impl.render.Tooltips;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipData;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(ItemStack.class)
public abstract class TooltipsItemStackMixin {
    @Inject(method = "getTooltipData", at = @At("RETURN"), cancellable = true)
    private void amberware$previewTooltipData(CallbackInfoReturnable<Optional<TooltipData>> cir) {
        Optional<TooltipData> current = cir.getReturnValue();
        if (current != null && current.isPresent()) return;
        TooltipData data = Tooltips.previewData((ItemStack) (Object) this);
        if (data != null) cir.setReturnValue(Optional.of(data));
    }

    @Inject(method = "appendComponentTooltip", at = @At("HEAD"), cancellable = true)
    private void amberware$hideContainerLines(ComponentType<?> componentType, Item.TooltipContext context, TooltipDisplayComponent displayComponent,
                                              Consumer<Text> textConsumer, TooltipType type, CallbackInfo ci) {
        if (componentType == DataComponentTypes.CONTAINER && Tooltips.replacesContainerLines((ItemStack) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "appendComponentTooltip", at = @At("TAIL"))
    private void amberware$shiftHint(ComponentType<?> componentType, Item.TooltipContext context, TooltipDisplayComponent displayComponent,
                                     Consumer<Text> textConsumer, TooltipType type, CallbackInfo ci) {
        if (componentType != DataComponentTypes.CONTAINER) return;
        Text hint = Tooltips.shiftHint((ItemStack) (Object) this);
        if (hint != null) textConsumer.accept(hint);
    }
}
