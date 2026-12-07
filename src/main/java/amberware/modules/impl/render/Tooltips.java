package amberware.modules.impl.render;

import amberware.modules.impl.render.tooltips.FoodPreview;
import amberware.modules.impl.render.tooltips.PreviewOverlay;
import amberware.modules.impl.render.tooltips.ShulkerPreview;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipData;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class Tooltips extends ModuleStructure {
    public static Tooltips getInstance() {
        return Instance.get(Tooltips.class);
    }

    private static final Text SHIFT_HINT = Text.literal("Hold Shift to preview").formatted(Formatting.DARK_GRAY);
    private static Tooltips instance;
    private static boolean callbackRegistered;

    private final BooleanSetting shulkerPreview = new BooleanSetting("Shulker preview", "Shows what is inside a shulker box when you hover it.")
            .setValue(true);
    private final BooleanSetting compactList = new BooleanSetting("Compact list", "Merges identical items into a list sorted by count instead of the 9x3 grid.")
            .setValue(false)
            .visible(() -> shulkerPreview.isValue());
    private final BooleanSetting onlyShift = new BooleanSetting("Only with Shift", "Only shows the shulker preview while you hold Shift.")
            .setValue(false)
            .visible(() -> shulkerPreview.isValue());
    private final BooleanSetting foodInfo = new BooleanSetting("Food info", "Shows how much hunger and saturation food restores.")
            .setValue(true);
    private final BooleanSetting showEffects = new BooleanSetting("Show effects", "Also lists the effects food gives, like golden apples.")
            .setValue(true)
            .visible(() -> foodInfo.isValue());
    private final SliderSettings backgroundOpacity = new SliderSettings("Background opacity", "How solid the preview panels are.")
            .range(0.2f, 1.0f).setValue(0.85f);

    public Tooltips() {
        super("Tooltips", "Shulker box previews and food stats in item tooltips", ModuleCategory.RENDER);
        settings(shulkerPreview, compactList, onlyShift, foodInfo, showEffects, backgroundOpacity);
        if (!callbackRegistered) {
            TooltipComponentCallback.EVENT.register(PreviewOverlay::component);
            callbackRegistered = true;
        }
        instance = this;
    }

    private static Tooltips active() {
        Tooltips module = instance;
        return module != null && module.isState() ? module : null;
    }

    public static float opacity() {
        Tooltips module = instance;
        return module == null ? 0.85f : module.backgroundOpacity.getValue();
    }

    public static TooltipData previewData(ItemStack stack) {
        Tooltips module = active();
        if (module == null || stack.isEmpty()) return null;
        if (isShulker(stack)) {
            if (!module.shulkerPreview.isValue() || (module.onlyShift.isValue() && !mc.isShiftPressed())) return null;
            ContainerComponent container = stack.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT);
            ShulkerBoxBlock box = (ShulkerBoxBlock) ((BlockItem) stack.getItem()).getBlock();
            return new ShulkerPreview.Data(container, box.getColor(), module.compactList.isValue());
        }
        if (!module.foodInfo.isValue()) return null;
        FoodComponent food = stack.get(DataComponentTypes.FOOD);
        if (food == null) return null;
        return new FoodPreview.Data(food, module.showEffects.isValue() ? stack.get(DataComponentTypes.CONSUMABLE) : null);
    }

    public static boolean replacesContainerLines(ItemStack stack) {
        Tooltips module = active();
        return module != null && module.shulkerPreview.isValue() && isShulker(stack)
                && (!module.onlyShift.isValue() || mc.isShiftPressed());
    }

    public static Text shiftHint(ItemStack stack) {
        Tooltips module = active();
        if (module == null || !module.shulkerPreview.isValue() || !module.onlyShift.isValue() || mc.isShiftPressed()) return null;
        if (!isShulker(stack)) return null;
        ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
        return container != null && container.iterateNonEmpty().iterator().hasNext() ? SHIFT_HINT : null;
    }

    private static boolean isShulker(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
    }
}
