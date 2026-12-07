package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public class AutoMLG extends ModuleStructure {
    private static final int PICKUP_TIMEOUT = 40;
    private static final double MAX_TRIGGER = 2.85;

    private final SliderSettings minFall = new SliderSettings("Min Fall", "Only clutches after falling at least this many blocks").range(2f, 30f).setValue(4f);
    private final SliderSettings detect = new SliderSettings("Detect Distance", "Pours the water when the ground is this close below your feet (bucket reach caps it near 2.8)").range(1f, 2.8f).setValue(2.5f);
    private final BooleanSetting pickUp = new BooleanSetting("Pick Up", "Scoops the water back up after you land").setValue(true);
    private final SliderSettings pickUpDelay = new SliderSettings("Pick Up Delay", "Ticks to wait after landing before scooping the water up").range(0, 10).setValue(2f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);

    private boolean placed;
    private int placedTicks;
    private int landedTicks;
    private int previousSlot = -1;

    public AutoMLG() {
        super("AutoMLG", "Pours a water bucket under you before a big fall lands", ModuleCategory.HVH);
        setSection("Bridging");
        settings(minFall, detect, pickUp, pickUpDelay, switchBack);
    }

    @Override
    public void activate() {
        reset();
    }

    private void reset() {
        placed = false;
        placedTicks = 0;
        landedTicks = 0;
        previousSlot = -1;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;

        if (placed) {
            handlePickup(player);
            return;
        }

        if (player.isOnGround() || player.getVelocity().y >= 0 || player.fallDistance < minFall.getValue()) return;
        if (player.getAbilities().flying || player.isGliding() || player.hasVehicle() || player.isTouchingWater() || player.isInLava()) return;

        Vec3d feet = player.getEntityPos();
        double fallSpeed = Math.abs(player.getVelocity().y);
        double reach = detect.getValue() + fallSpeed;
        BlockHitResult ground = mc.world.raycast(new RaycastContext(feet, feet.add(0, -reach, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, player));
        if (ground.getType() != HitResult.Type.BLOCK) return;
        if (mc.world.getBlockState(ground.getBlockPos()).isOf(Blocks.WATER)) return;
        double trigger = Math.min(MAX_TRIGGER, Math.max(detect.getValue(), fallSpeed + 0.5));
        if (feet.y - ground.getPos().y > trigger) return;

        int slot = HvhUtil.findHotbar(Items.WATER_BUCKET);
        if (slot == -1) return;

        previousSlot = HvhUtil.selectedSlot();
        HvhUtil.select(slot);
        if (useLookingDown()) {
            placed = true;
            placedTicks = 0;
            landedTicks = 0;
        } else if (switchBack.isValue()) {
            HvhUtil.select(previousSlot);
            previousSlot = -1;
        }
    }

    private void handlePickup(ClientPlayerEntity player) {
        placedTicks++;
        if (!pickUp.isValue() || placedTicks > PICKUP_TIMEOUT) {
            finish();
            return;
        }
        if (!player.isOnGround() && !player.isTouchingWater()) return;
        if (landedTicks++ < pickUpDelay.getInt()) return;

        BlockPos feet = player.getBlockPos();
        if (!mc.world.getBlockState(feet).isOf(Blocks.WATER) && !mc.world.getBlockState(feet.down()).isOf(Blocks.WATER)) {
            finish();
            return;
        }
        int slot = HvhUtil.findHotbar(Items.BUCKET);
        if (slot == -1) {
            finish();
            return;
        }
        HvhUtil.select(slot);
        if (useLookingDown()) finish();
    }

    private void finish() {
        if (switchBack.isValue() && previousSlot != -1) HvhUtil.select(previousSlot);
        reset();
    }

    private boolean useLookingDown() {
        ClientPlayerEntity player = mc.player;
        float pitch = player.getPitch();
        player.setPitch(90f);
        boolean accepted;
        try {
            accepted = mc.interactionManager.interactItem(player, Hand.MAIN_HAND).isAccepted();
        } finally {
            player.setPitch(pitch);
        }
        if (accepted) player.swingHand(Hand.MAIN_HAND);
        return accepted;
    }
}
