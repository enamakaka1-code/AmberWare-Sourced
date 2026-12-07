package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.render.Render3D;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class Diarrhea extends ModuleStructure {
    private final SelectSetting who = new SelectSetting("Who", "Only you (see it in F5) or every player around you")
            .value("Self", "Everyone").selected("Self");
    private final SliderSettings amount = new SliderSettings("Amount", "How much comes out")
            .range(0.2f, 3.0f).setValue(1.0f);
    private final BooleanSetting fountain = new BooleanSetting("Fight Fountain", "Hitting or getting hit makes it explode out like a fountain")
            .setValue(true);
    private final SliderSettings fountainPower = new SliderSettings("Fountain Power", "How hard and high the fight fountain sprays")
            .range(0.5f, 2.5f).setValue(1.2f).visible(fountain::isValue);
    private final BooleanSetting piles = new BooleanSetting("Piles", "It stays where it lands and stacks up into piles")
            .setValue(true);
    private final SliderSettings lifetime = new SliderSettings("Lifetime", "Seconds before a pile fades away")
            .range(3, 90).setValue(25);
    private final SliderSettings maxBlobs = new SliderSettings("Max Blobs", "Most pieces at once (lower if your FPS drops)")
            .range(100, 2000).setValue(700);
    private final ColorSetting colour = new ColorSetting("Colour", "The colour of the stuff").value(0xFF6B4423);
    private final BooleanSetting sounds = new BooleanSetting("Sounds", "Squelchy sounds when it comes out and lands")
            .setValue(true);

    private final List<Blob> blobs = new ArrayList<>();
    private final Map<Long, Double> pileTops = new HashMap<>();
    private final Map<Integer, Integer> fightTicks = new HashMap<>();
    private final Random random = new Random();
    private int ticks;

    public Diarrhea() {
        super("Diarrhea", "Your player can't hold it in: it sprays out and piles up, worst in fights", ModuleCategory.RENDER);
        settings(who, amount, fountain, fountainPower, piles, lifetime, maxBlobs, colour, sounds);
    }

    @Override
    public void deactivate() {
        blobs.clear();
        pileTops.clear();
        fightTicks.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        deactivate();
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        if (mc.player != null) fightTicks.put(mc.player.getId(), 30);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        ticks++;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player != mc.player && (who.isSelected("Self") || player.squaredDistanceTo(mc.player) > 64 * 64)) continue;
            if (player.isSpectator() || !player.isAlive()) continue;
            emit(player);
        }
        simulate();
        if (ticks % 20 == 0) rebuildPiles();
    }

    private void emit(PlayerEntity player) {
        int id = player.getId();
        int fight = fightTicks.getOrDefault(id, 0);
        if (player.hurtTime >= 9) fight = 30;
        if (fight > 0) fightTicks.put(id, fight - 1);
        else fightTicks.remove(id);

        double moving = Math.min(1.0, player.getVelocity().horizontalLength() / 0.2);
        float rate = amount.getValue();
        int count;
        boolean spraying = fountain.isValue() && fight > 0;
        if (spraying) {
            count = Math.max(1, Math.round((3 + random.nextInt(4)) * rate));
        } else {
            double chance = (0.25 + 0.6 * moving + (player.isSprinting() ? 0.4 : 0.0)) * rate;
            count = (int) chance + (random.nextDouble() < chance % 1.0 ? 1 : 0);
        }
        if (count <= 0) return;

        float yaw = player.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        double backX = MathHelper.sin(yaw), backZ = -MathHelper.cos(yaw);
        double hipY = player.isInSneakingPose() ? 0.55 : 0.72;
        Vec3d base = player.getEntityPos().add(backX * 0.22, hipY, backZ * 0.22);
        Vec3d inherit = player.getVelocity().multiply(0.6, 0.3, 0.6);

        for (int i = 0; i < count; i++) {
            double vx, vy, vz;
            if (spraying) {
                double power = fountainPower.getValue();
                vx = backX * (0.12 + random.nextDouble() * 0.16) * power + random.nextGaussian() * 0.06;
                vz = backZ * (0.12 + random.nextDouble() * 0.16) * power + random.nextGaussian() * 0.06;
                vy = (0.28 + random.nextDouble() * 0.22) * power;
            } else {
                vx = backX * (0.05 + random.nextDouble() * 0.06) + random.nextGaussian() * 0.015;
                vz = backZ * (0.05 + random.nextDouble() * 0.06) + random.nextGaussian() * 0.015;
                vy = random.nextDouble() * 0.04;
            }
            float size = (float) ((spraying ? 0.07 : 0.06) + random.nextDouble() * 0.06);
            blobs.add(new Blob(base.x + random.nextGaussian() * 0.03, base.y + random.nextGaussian() * 0.03,
                    base.z + random.nextGaussian() * 0.03, vx + inherit.x, vy + inherit.y, vz + inherit.z, size,
                    0.82f + random.nextFloat() * 0.3f));
        }

        if (sounds.isValue() && (spraying ? ticks % 4 == 0 : random.nextFloat() < 0.04f * rate)) {
            mc.world.playSoundClient(base.x, base.y, base.z, spraying ? SoundEvents.ENTITY_SLIME_SQUISH : SoundEvents.BLOCK_HONEY_BLOCK_SLIDE,
                    SoundCategory.PLAYERS, spraying ? 0.7f : 0.35f, 0.5f + random.nextFloat() * 0.25f, false);
        }

        int max = maxBlobs.getInt();
        if (blobs.size() > max) blobs.subList(0, blobs.size() - max).clear();
    }

    private void simulate() {
        long now = System.currentTimeMillis();
        long life = (long) (lifetime.getValue() * 1000);
        blobs.removeIf(b -> now - b.born > life || b.y < mc.world.getBottomY() - 4);

        for (Blob b : blobs) {
            b.prevX = b.x;
            b.prevY = b.y;
            b.prevZ = b.z;
            if (b.resting) continue;

            b.vy -= 0.045;
            b.vx *= 0.97;
            b.vz *= 0.97;
            double nx = b.x + b.vx, ny = b.y + b.vy, nz = b.z + b.vz;

            if (solidAt(nx, b.y, nz)) {
                b.vx *= -0.2;
                b.vz *= -0.2;
                nx = b.x;
                nz = b.z;
            }

            double floor = surfaceBelow(nx, b.y + 0.05, nz);
            if (ny - b.size * 0.3 <= floor && b.vy <= 0) {
                land(b, nx, floor, nz);
                continue;
            }
            b.x = nx;
            b.y = ny;
            b.z = nz;
        }
    }

    private void land(Blob b, double x, double floor, double z) {
        b.x = x;
        b.z = z;
        b.y = floor + b.size * 0.3;
        b.vx = b.vy = b.vz = 0;
        b.resting = true;
        if (piles.isValue()) {
            long cell = cell(x, z);
            pileTops.merge(cell, b.y + b.size * 0.3, Math::max);
        } else {
            b.born -= (long) (lifetime.getValue() * 1000) - 1500;
        }
        if (sounds.isValue() && random.nextFloat() < 0.08f) {
            mc.world.playSoundClient(x, floor, z, SoundEvents.BLOCK_MUD_STEP, SoundCategory.PLAYERS, 0.25f,
                    0.6f + random.nextFloat() * 0.3f, false);
        }
    }

    private double surfaceBelow(double x, double y, double z) {
        double ground = Double.NEGATIVE_INFINITY;
        int startY = MathHelper.floor(y);
        for (int dy = 0; dy >= -3; dy--) {
            BlockPos pos = BlockPos.ofFloored(x, startY + dy, z);
            BlockState state = mc.world.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(mc.world, pos);
            if (!shape.isEmpty()) {
                double top = pos.getY() + shape.getMax(net.minecraft.util.math.Direction.Axis.Y);
                if (top <= y + 0.05) {
                    ground = top;
                    break;
                }
            }
        }
        if (piles.isValue()) {
            Double pile = pileTops.get(cell(x, z));
            if (pile != null && pile <= y + 0.05 && pile > ground) ground = pile;
        }
        return ground;
    }

    private boolean solidAt(double x, double y, double z) {
        BlockPos pos = BlockPos.ofFloored(x, y, z);
        VoxelShape shape = mc.world.getBlockState(pos).getCollisionShape(mc.world, pos);
        return !shape.isEmpty() && y - pos.getY() < shape.getMax(net.minecraft.util.math.Direction.Axis.Y);
    }

    private void rebuildPiles() {
        pileTops.clear();
        for (Blob b : blobs) if (b.resting) pileTops.merge(cell(b.x, b.z), b.y + b.size * 0.3, Math::max);
    }

    private static long cell(double x, double z) {
        long cx = MathHelper.floor(x * 8.0), cz = MathHelper.floor(z * 8.0);
        return (cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        if (mc.player == null || blobs.isEmpty()) return;
        float pt = e.getPartialTicks();
        long now = System.currentTimeMillis();
        long life = (long) (lifetime.getValue() * 1000);
        int base = colour.getColor();
        for (Blob b : blobs) {
            double x = MathHelper.lerp(pt, b.prevX, b.x);
            double y = MathHelper.lerp(pt, b.prevY, b.y);
            double z = MathHelper.lerp(pt, b.prevZ, b.z);
            long left = life - (now - b.born);
            float alpha = MathHelper.clamp(left / 1500f, 0f, 1f);
            if (alpha <= 0.01f) continue;
            double half = b.size / 2;
            double halfY = b.resting ? b.size * 0.3 : half;
            double halfXZ = b.resting ? b.size * 0.75 : half;
            drawBlob(x - halfXZ, y - halfY, z - halfXZ, x + halfXZ, y + halfY, z + halfXZ, base, b.shade, alpha);
        }
    }

    private static void drawBlob(double x1, double y1, double z1, double x2, double y2, double z2, int base, float shade, float alpha) {
        int top = tint(base, shade * 1.1f, alpha);
        int side1 = tint(base, shade * 0.85f, alpha);
        int side2 = tint(base, shade * 0.72f, alpha);
        int bottom = tint(base, shade * 0.55f, alpha);
        Vec3d a = new Vec3d(x1, y1, z1), b = new Vec3d(x2, y1, z1), c = new Vec3d(x2, y1, z2), d = new Vec3d(x1, y1, z2);
        Vec3d e = new Vec3d(x1, y2, z1), f = new Vec3d(x2, y2, z1), g = new Vec3d(x2, y2, z2), h = new Vec3d(x1, y2, z2);
        Render3D.drawQuad(e, h, g, f, top, true);
        Render3D.drawQuad(a, b, c, d, bottom, true);
        Render3D.drawQuad(a, e, f, b, side1, true);
        Render3D.drawQuad(c, g, h, d, side1, true);
        Render3D.drawQuad(b, f, g, c, side2, true);
        Render3D.drawQuad(d, h, e, a, side2, true);
    }

    private static int tint(int argb, float factor, float alpha) {
        int r = MathHelper.clamp((int) (((argb >> 16) & 0xFF) * factor), 0, 255);
        int g = MathHelper.clamp((int) (((argb >> 8) & 0xFF) * factor), 0, 255);
        int b = MathHelper.clamp((int) ((argb & 0xFF) * factor), 0, 255);
        int a = (int) (((argb >>> 24) & 0xFF) * alpha);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static final class Blob {
        double x, y, z, prevX, prevY, prevZ, vx, vy, vz;
        final float size, shade;
        long born = System.currentTimeMillis();
        boolean resting;

        Blob(double x, double y, double z, double vx, double vy, double vz, float size, float shade) {
            this.x = this.prevX = x;
            this.y = this.prevY = y;
            this.z = this.prevZ = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.shade = shade;
        }
    }
}
