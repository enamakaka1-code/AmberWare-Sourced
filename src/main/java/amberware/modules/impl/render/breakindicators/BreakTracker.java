package amberware.modules.impl.render.breakindicators;

import amberware.mixin.visuals.BreakIndicatorsInteractionAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public final class BreakTracker {
    private static final int STOPPED = 255;
    private static final long TIMEOUT_MS = 20_000L;
    private static final int MAX_ENTRIES = 128;
    private static final float FADE_IN = 0.15f;
    private static final float FADE_OUT = 0.45f;

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final List<BreakEntry> entries = new ArrayList<>();

    public List<BreakEntry> entries() {
        return entries;
    }

    public void clear() {
        entries.clear();
    }

    public void onProgress(int breakerId, BlockPos pos, int stage) {
        if (mc.world == null || mc.player == null || breakerId == mc.player.getId()) return;
        long now = System.currentTimeMillis();
        BreakEntry entry = find(breakerId, false);
        if (stage < 0 || stage >= STOPPED) {
            if (entry != null) entry.live = false;
            return;
        }
        BlockState state = mc.world.getBlockState(pos);
        float carry = 0f;
        if (entry != null && !entry.pos.equals(pos)) {
            entry.live = false;
            if (entry.measured && entry.block == state.getBlock()) carry = entry.stageMs;
            entry = null;
        }
        if (entry == null) {
            if (state.isAir() || entries.size() >= MAX_ENTRIES) return;
            entry = new BreakEntry(breakerId, false, pos.toImmutable(), state, mc.world, stage, now);
            entry.measured = carry > 0f;
            entry.stageMs = carry > 0f ? carry : estimateStageMs(breakerId, pos, state);
            entry.shown = entry.target = Math.min(stage, 10) / 10f;
            entries.add(entry);
        } else {
            entry.advance(stage, now);
        }
        entry.lastUpdate = now;
        Entity breaker = mc.world.getEntityById(breakerId);
        if (breaker != null) entry.name = breaker.getName().getString();
    }

    private float estimateStageMs(int breakerId, BlockPos pos, BlockState state) {
        if (!(mc.world.getEntityById(breakerId) instanceof PlayerEntity player)) return 0f;
        float perTick = state.calcBlockBreakingDelta(player, mc.world, pos);
        return perTick > 0f ? 0.1f / perTick * 50f : 0f;
    }

    private void updateOwn(boolean enabled, long now) {
        BreakEntry own = find(mc.player.getId(), true);
        ClientPlayerInteractionManager im = mc.interactionManager;
        if (!enabled || im == null || !im.isBreakingBlock()) {
            if (own != null) own.live = false;
            return;
        }
        BreakIndicatorsInteractionAccessor access = (BreakIndicatorsInteractionAccessor) im;
        BlockPos pos = access.amberware$getBreakingPos();
        if (own != null && !own.pos.equals(pos)) {
            own.live = false;
            own = null;
        }
        if (own == null) {
            BlockState state = mc.world.getBlockState(pos);
            if (state.isAir() || entries.size() >= MAX_ENTRIES) return;
            own = new BreakEntry(mc.player.getId(), true, pos.toImmutable(), state, mc.world, 0, now);
            own.name = "You";
            entries.add(own);
        }
        own.target = MathHelper.clamp(access.amberware$getBreakingProgress(), 0f, 1f);
        own.lastUpdate = now;
    }

    public void update(float dt, boolean ownMining, float range) {
        if (mc.world == null || mc.player == null) return;
        long now = System.currentTimeMillis();
        updateOwn(ownMining, now);
        double rangeSq = (double) range * range;
        float rise = 1f - (float) Math.exp(-dt * 12f);
        float drop = 1f - (float) Math.exp(-dt * 20f);
        for (int i = entries.size() - 1; i >= 0; i--) {
            BreakEntry b = entries.get(i);
            BlockState state = mc.world.getBlockState(b.pos);
            if (state.getBlock() != b.block) {
                b.broken = true;
                b.live = false;
            } else if (state != b.state) {
                b.shape(state, mc.world);
            }
            if (b.live && !b.own && now - b.lastUpdate > Math.max(TIMEOUT_MS, (long) (b.stageMs * 3f))) b.live = false;
            if (b.broken) b.target = 1f;
            else if (b.live && !b.own) b.target = b.predicted(now);
            b.shown += (b.target - b.shown) * (b.target >= b.shown ? rise : drop);
            boolean near = mc.player.squaredDistanceTo(b.pos.getX() + 0.5, b.pos.getY() + 0.5, b.pos.getZ() + 0.5) <= rangeSq;
            if (b.live && near) b.alpha = Math.min(1f, b.alpha + dt / FADE_IN);
            else b.alpha = Math.max(0f, b.alpha - dt / FADE_OUT);
            if (!b.live && b.alpha <= 0f) entries.remove(i);
        }
    }

    private BreakEntry find(int breakerId, boolean own) {
        for (int i = 0; i < entries.size(); i++) {
            BreakEntry b = entries.get(i);
            if (b.live && b.own == own && (own || b.breakerId == breakerId)) return b;
        }
        return null;
    }
}
