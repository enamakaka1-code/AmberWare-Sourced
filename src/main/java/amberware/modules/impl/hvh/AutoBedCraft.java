package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.item.Item;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Comparator;
import java.util.List;

public class AutoBedCraft extends ModuleStructure {
    private static final int RESULT_TIMEOUT = 20;
    private static final int OPEN_COOLDOWN = 20;

    private final SliderSettings craftBelow = new SliderSettings("Craft Below", "Starts crafting when you have fewer beds than this").range(1, 9).setValue(1f);
    private final SliderSettings range = new SliderSettings("Range", "How far a crafting table may be to open or place it").range(2f, 5f).setValue(4.5f);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks between crafting steps").range(0, 10).setValue(1f);
    private final BooleanSetting openTable = new BooleanSetting("Open Table", "Opens a crafting table within reach by itself").setValue(true);
    private final BooleanSetting placeTable = new BooleanSetting("Place Table", "Places a crafting table from your hotbar if none is in reach (Open Table then opens it)").setValue(true).visible(openTable::isValue);
    private final BooleanSetting autoClose = new BooleanSetting("Auto Close", "Closes the table it opened once it's done crafting").setValue(true);

    private enum Stage { CLEAR, FILL, TAKE }

    private Stage stage = Stage.CLEAR;
    private boolean crafting;
    private boolean openedByUs;
    private int cooldown, openCooldown, waitTicks;

    public AutoBedCraft() {
        super("AutoBedCraft", "Crafts beds at a crafting table when you run out", ModuleCategory.HVH);
        setSection("Player");
        settings(craftBelow, range, delay, openTable, placeTable, autoClose);
    }

    @Override
    public void activate() {
        crafting = false;
        openedByUs = false;
        stage = Stage.CLEAR;
        cooldown = openCooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (openCooldown > 0) openCooldown--;

        if (mc.player.currentScreenHandler instanceof CraftingScreenHandler handler) {
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            if (!crafting) {
                if (bedCount() >= craftBelow.getInt() || !hasMaterials()) return;
                crafting = true;
                stage = Stage.CLEAR;
            }
            craftStep(handler);
            return;
        }

        crafting = false;
        openedByUs = false;
        if (mc.currentScreen != null || openCooldown > 0) return;
        if (bedCount() >= craftBelow.getInt() || !hasMaterials()) return;
        if (openTable.isValue()) openOrPlaceTable();
    }

    private void craftStep(CraftingScreenHandler handler) {
        if (!handler.getCursorStack().isEmpty()) return;
        List<Slot> grid = handler.getInputSlots().stream().sorted(Comparator.comparingInt(Slot::getIndex)).toList();
        if (grid.size() < 9) return;

        switch (stage) {
            case CLEAR -> {
                boolean cleared = true;
                for (Slot slot : grid) {
                    if (!slot.hasStack()) continue;
                    click(handler, slot.id, 0, SlotActionType.QUICK_MOVE);
                    cleared = false;
                }
                if (!cleared) {
                    cooldown = delay.getInt();
                    return;
                }
                if (!hasMaterials() || mc.player.getInventory().getEmptySlot() == -1) {
                    finish();
                    return;
                }
                stage = Stage.FILL;
            }
            case FILL -> {
                Slot wool = biggestStack(handler, ItemTags.WOOL);
                Slot planks = biggestStack(handler, ItemTags.PLANKS);
                if (wool == null || planks == null) {
                    finish();
                    return;
                }
                spread(handler, wool, grid.subList(0, 3));
                spread(handler, planks, grid.subList(3, 6));
                stage = Stage.TAKE;
                waitTicks = 0;
                cooldown = delay.getInt();
            }
            case TAKE -> {
                Slot output = handler.getOutputSlot();
                if (output.hasStack() && output.getStack().isIn(ItemTags.BEDS)) {
                    click(handler, output.id, 0, SlotActionType.QUICK_MOVE);
                    stage = Stage.CLEAR;
                    cooldown = delay.getInt();
                } else if (++waitTicks > RESULT_TIMEOUT) {
                    stage = Stage.CLEAR;
                }
            }
        }
    }

    private void spread(ScreenHandler handler, Slot source, List<Slot> targets) {
        click(handler, source.id, 0, SlotActionType.PICKUP);
        click(handler, ScreenHandler.EMPTY_SPACE_SLOT_INDEX, ScreenHandler.packQuickCraftData(0, 0), SlotActionType.QUICK_CRAFT);
        for (Slot target : targets) {
            click(handler, target.id, ScreenHandler.packQuickCraftData(1, 0), SlotActionType.QUICK_CRAFT);
        }
        click(handler, ScreenHandler.EMPTY_SPACE_SLOT_INDEX, ScreenHandler.packQuickCraftData(2, 0), SlotActionType.QUICK_CRAFT);
        if (!handler.getCursorStack().isEmpty()) click(handler, source.id, 0, SlotActionType.PICKUP);
    }

    private Slot biggestStack(ScreenHandler handler, TagKey<Item> tag) {
        Slot best = null;
        for (Slot slot : handler.slots) {
            if (slot.inventory != mc.player.getInventory() || !slot.hasStack()) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isIn(tag) || stack.getCount() < 3) continue;
            if (best == null || stack.getCount() > best.getStack().getCount()) best = slot;
        }
        return best;
    }

    private void finish() {
        crafting = false;
        stage = Stage.CLEAR;
        if (openedByUs && autoClose.isValue()) mc.player.closeHandledScreen();
        openedByUs = false;
        openCooldown = OPEN_COOLDOWN * 3;
    }

    private void click(ScreenHandler handler, int slotId, int button, SlotActionType type) {
        mc.interactionManager.clickSlot(handler.syncId, slotId, button, type, mc.player);
    }

    private void openOrPlaceTable() {
        openCooldown = OPEN_COOLDOWN;
        BlockPos table = nearestTable();
        if (table != null) {
            Direction face = HvhBlockMiner.faceTowardsPlayer(table);
            Vec3d hit = Vec3d.ofCenter(table).add(Vec3d.of(face.getVector()).multiply(0.5));
            HvhUtil.lookAt(hit);
            if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(hit, face, table, false)).isAccepted()) {
                mc.player.swingHand(Hand.MAIN_HAND);
                openedByUs = true;
            }
            return;
        }
        if (!placeTable.isValue() || mc.player.isSneaking()) return;

        int slot = HvhUtil.findHotbar(Items.CRAFTING_TABLE);
        if (slot == -1) return;
        for (BlockPos pos : HvhUtil.ringAround(HvhUtil.feetBlocks(mc.player))) {
            if (!HvhUtil.inReach(pos, range.getValue()) || !HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;
            int previous = HvhUtil.selectedSlot();
            HvhUtil.select(slot);
            boolean placed = HvhUtil.place(pos, Hand.MAIN_HAND, true);
            HvhUtil.select(previous);
            if (placed) {
                openCooldown = 2;
                return;
            }
        }
    }

    private BlockPos nearestTable() {
        Vec3d eye = mc.player.getEyePos();
        double r = range.getValue();
        int ri = MathHelper.ceil(r);
        BlockPos origin = BlockPos.ofFloored(eye);
        BlockPos best = null;
        double bestDist = r * r;
        for (BlockPos pos : BlockPos.iterate(origin.add(-ri, -ri, -ri), origin.add(ri, ri, ri))) {
            if (!mc.world.getBlockState(pos).isOf(Blocks.CRAFTING_TABLE)) continue;
            double d = eye.squaredDistanceTo(Vec3d.ofCenter(pos));
            if (d <= bestDist) {
                bestDist = d;
                best = pos.toImmutable();
            }
        }
        return best;
    }

    private int bedCount() {
        PlayerInventory inventory = mc.player.getInventory();
        int count = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isIn(ItemTags.BEDS)) count += stack.getCount();
        }
        return count;
    }

    private boolean hasMaterials() {
        PlayerInventory inventory = mc.player.getInventory();
        boolean wool = false, planks = false;
        for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getCount() < 3) continue;
            if (stack.isIn(ItemTags.WOOL)) wool = true;
            if (stack.isIn(ItemTags.PLANKS)) planks = true;
        }
        return wool && planks;
    }
}
