package amberware.modules.impl.combat.pvpbot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

final class Enemies {
    record MaceThreat(PlayerEntity player, int eta, Vec3d at) {}

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Map<UUID, TargetTracker> trackers = new HashMap<>();
    private final List<PlayerEntity> list = new ArrayList<>();

    void update(double range, Predicate<PlayerEntity> valid) {
        list.clear();
        for (PlayerEntity p : mc.world.getPlayers()) if (valid.test(p) && mc.player.distanceTo(p) <= range) list.add(p);
        list.sort(Comparator.comparingDouble(p -> mc.player.distanceTo(p)));
        Set<UUID> seen = new HashSet<>();
        for (PlayerEntity p : list) {
            seen.add(p.getUuid());
            trackers.computeIfAbsent(p.getUuid(), k -> new TargetTracker()).update(p);
        }
        trackers.keySet().retainAll(seen);
    }

    void reset() {
        list.clear();
        trackers.clear();
    }

    List<PlayerEntity> all() {
        return list;
    }

    TargetTracker tracker(PlayerEntity p) {
        return trackers.computeIfAbsent(p.getUuid(), k -> new TargetTracker());
    }

    int near(double distance) {
        int n = 0;
        for (PlayerEntity p : list) if (mc.player.distanceTo(p) <= distance) n++;
        return n;
    }

    int around(PlayerEntity p, double distance) {
        int n = 0;
        for (PlayerEntity o : list) if (o != p && o.distanceTo(p) <= distance) n++;
        return n;
    }

    double nearestDistance() {
        double best = 99;
        for (PlayerEntity p : list) best = Math.min(best, CrystalPlanner.boxDistance(mc.player.getEyePos(), p.getBoundingBox()));
        return best;
    }

    Vec3d centroid(double distance) {
        double x = 0, y = 0, z = 0;
        int n = 0;
        for (PlayerEntity p : list) {
            if (mc.player.distanceTo(p) > distance) continue;
            x += p.getX();
            y += p.getY();
            z += p.getZ();
            n++;
        }
        return n == 0 ? null : new Vec3d(x / n, y / n, z / n);
    }

    PlayerEntity flanker(PlayerEntity target) {
        if (target == null) return null;
        Vec3d me = mc.player.getEntityPos();
        Vec3d toTarget = flat(target.getEntityPos().subtract(me));
        PlayerEntity best = null;
        double bestDistance = 7.0;
        for (PlayerEntity p : list) {
            if (p == target) continue;
            double d = mc.player.distanceTo(p);
            if (d > bestDistance) continue;
            Vec3d toOther = flat(p.getEntityPos().subtract(me));
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, toTarget.dotProduct(toOther)))));
            if (angle < 35) continue;
            best = p;
            bestDistance = d;
        }
        return best;
    }

    MaceThreat maceThreat() {
        MaceThreat best = null;
        Box mine = mc.player.getBoundingBox();
        for (PlayerEntity p : list) {
            ItemStack held = p.getMainHandStack();
            boolean mace = held.isOf(Items.MACE);
            if (!mace && !held.isIn(ItemTags.AXES)) continue;
            if (p.isOnGround() || p.isTouchingWater() || p.getY() - mc.player.getY() < (mace ? 1.5 : 3.0)) continue;
            Vec3d at = p.getInterpolator() != null ? p.getInterpolator().getLerpedPos() : p.getEntityPos();
            if (Math.hypot(at.x - mc.player.getX(), at.z - mc.player.getZ()) > 14) continue;
            Vec3d v = tracker(p).velocity();
            double x = at.x, y = at.y, z = at.z, vx = v.x, vz = v.z;
            double vy = v.y < 0 ? v.y - 0.12 : v.y;
            boolean gliding = p.isGliding();
            for (int t = 1; t <= 40; t++) {
                if (!gliding) {
                    Vec3d toMe = flat(new Vec3d(mc.player.getX() - x, 0, mc.player.getZ() - z));
                    vx += toMe.x * 0.026;
                    vz += toMe.z * 0.026;
                }
                x += vx;
                y += vy;
                z += vz;
                if (!gliding) {
                    vx *= 0.91;
                    vz *= 0.91;
                    vy = (vy - 0.08) * 0.98;
                }
                if (y < mc.player.getY() - 0.5) break;
                if (CrystalPlanner.boxDistance(new Vec3d(x, y + 1.62, z), mine) <= 3.2) {
                    if (best == null || t < best.eta()) best = new MaceThreat(p, t, new Vec3d(x, y, z));
                    break;
                }
            }
        }
        return best;
    }

    static Vec3d flat(Vec3d v) {
        double l = Math.hypot(v.x, v.z);
        return l < 1.0E-6 ? Vec3d.ZERO : new Vec3d(v.x / l, 0, v.z / l);
    }
}
