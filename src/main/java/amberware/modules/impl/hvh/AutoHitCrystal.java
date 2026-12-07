package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.string.PlayerInteractionHelper;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.List;

public class AutoHitCrystal extends ModuleStructure {
    private final BindSetting bind = new BindSetting("Key", "Hold this key to run the combo on the block you look at");
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait between each step of the combo").range(0, 5).setValue(1f);
    private final BooleanSetting placeObsidian = new BooleanSetting("Place Obsidian", "Puts obsidian down first when you aren't looking at obsidian or bedrock").setValue(true);
    private final BooleanSetting hitCrystal = new BooleanSetting("Hit Crystal", "Hits the crystal after placing it").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had when you let go of the key").setValue(false);

    private int cooldown;
    private int previousSlot = -1;

    public AutoHitCrystal() {
        super("AutoHitCrystal", "One key places obsidian, a crystal, and hits it", ModuleCategory.HVH);
        setSection("Crystal");
        settings(bind, delay, placeObsidian, hitCrystal, switchBack);
    }

    @Override
    public void activate() {
        cooldown = 0;
        previousSlot = -1;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

        if (!keyHeld()) {
            if (previousSlot != -1 && switchBack.isValue()) HvhUtil.select(previousSlot);
            previousSlot = -1;
            cooldown = 0;
            return;
        }
        if (previousSlot == -1) previousSlot = HvhUtil.selectedSlot();

        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (mc.player.isUsingItem()) return;
        if (step()) cooldown = delay.getInt();
    }

    private boolean step() {
        HitResult hit = mc.crosshairTarget;
        if (hit == null) return false;

        if (hit.getType() == HitResult.Type.ENTITY) {
            Entity entity = ((EntityHitResult) hit).getEntity();
            if (entity instanceof EndCrystalEntity crystal && crystal.isAlive() && hitCrystal.isValue()) {
                attack(crystal);
                return true;
            }
            return false;
        }
        if (hit.getType() != HitResult.Type.BLOCK) return false;

        BlockHitResult blockHit = (BlockHitResult) hit;
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = mc.world.getBlockState(pos);

        if (state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK)) {
            List<EndCrystalEntity> crystals = mc.world.getEntitiesByClass(EndCrystalEntity.class,
                    new Box(pos.up()).stretch(0, 1, 0), Entity::isAlive);
            if (!crystals.isEmpty()) {
                if (!hitCrystal.isValue()) return false;
                attack(crystals.get(0));
                return true;
            }
            if (!mc.world.getBlockState(pos.up()).isAir()) return false;

            if (!mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
                int slot = HvhUtil.findHotbar(Items.END_CRYSTAL);
                if (slot == -1) return false;
                HvhUtil.select(slot);
                return true;
            }
            if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, blockHit).isAccepted()) {
                mc.player.swingHand(Hand.MAIN_HAND);
            }
            return true;
        }

        if (!placeObsidian.isValue()) return false;
        BlockPos target = state.isReplaceable() ? pos : pos.offset(blockHit.getSide());
        if (!HvhUtil.canPlace(target)) return false;

        if (!mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) {
            int slot = HvhUtil.findHotbar(Items.OBSIDIAN);
            if (slot == -1) return false;
            HvhUtil.select(slot);
            return true;
        }
        if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, blockHit).isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        return true;
    }

    private void attack(EndCrystalEntity crystal) {
        mc.interactionManager.attackEntity(mc.player, crystal);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private boolean keyHeld() {
        int key = bind.getKey();
        if (key == -1) return false;
        return PlayerInteractionHelper.isKey(bind);
    }
}
