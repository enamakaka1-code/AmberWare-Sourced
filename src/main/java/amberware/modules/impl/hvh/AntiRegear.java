package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.Set;

public class AntiRegear extends ModuleStructure {
    private final SliderSettings range = new SliderSettings("Range", "How far from your eyes it looks for and breaks shulkers").range(2f, 6f).setValue(4.5f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had once the shulker breaks").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the shulker when mining it").setValue(true);

    private final HvhBlockMiner miner = new HvhBlockMiner();
    private final Set<BlockPos> ownShulkers = new HashSet<>();
    private ClientWorld trackedWorld;

    public AntiRegear() {
        super("AntiRegear", "Breaks enemy shulker boxes placed near you", ModuleCategory.HVH);
        setSection("Player");
        settings(range, switchBack, rotate);
    }

    @Override
    public void activate() {
        miner.reset();
    }

    @Override
    public void deactivate() {
        miner.abort();
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() || !(event.getPacket() instanceof PlayerInteractBlockC2SPacket packet) || mc.player == null) return;
        ItemStack held = mc.player.getStackInHand(packet.getHand());
        if (!(held.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof ShulkerBoxBlock)) return;
        BlockHitResult hit = packet.getBlockHitResult();
        ownShulkers.add(hit.getBlockPos().toImmutable());
        ownShulkers.add(hit.getBlockPos().offset(hit.getSide()).toImmutable());
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            miner.reset();
            return;
        }
        if (trackedWorld != mc.world) {
            trackedWorld = mc.world;
            ownShulkers.clear();
            miner.reset();
        }
        ownShulkers.removeIf(pos -> !isShulker(pos));

        if (miner.isMining()) {
            if (!isShulker(miner.pos())) {
                miner.abort();
            } else {
                miner.tick(range.getValue(), 1f, rotate.isValue(), switchBack.isValue());
                return;
            }
        }

        BlockPos target = nearestEnemyShulker();
        if (target != null) miner.start(target, rotate.isValue());
    }

    private BlockPos nearestEnemyShulker() {
        Vec3d eye = mc.player.getEyePos();
        double r = range.getValue();
        int ri = MathHelper.ceil(r);
        BlockPos origin = BlockPos.ofFloored(eye);
        BlockPos best = null;
        double bestDist = r * r;
        for (BlockPos pos : BlockPos.iterate(origin.add(-ri, -ri, -ri), origin.add(ri, ri, ri))) {
            if (!isShulker(pos) || ownShulkers.contains(pos)) continue;
            double d = eye.squaredDistanceTo(Vec3d.ofCenter(pos));
            if (d <= bestDist) {
                bestDist = d;
                best = pos.toImmutable();
            }
        }
        return best;
    }

    private boolean isShulker(BlockPos pos) {
        return mc.world.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock;
    }
}
