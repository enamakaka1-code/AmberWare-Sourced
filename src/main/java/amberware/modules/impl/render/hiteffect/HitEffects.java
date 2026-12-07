package amberware.modules.impl.render.hiteffect;

import amberware.util.render.Render3D;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public final class HitEffects {
    private HitEffects() {
    }

    public interface Palette {
        int colour(float shift);
    }

    public abstract static class Fx {
        private final long start = System.nanoTime();
        protected final float speed;
        protected final float size;
        protected final Palette palette;

        protected Fx(float speed, float size, Palette palette) {
            this.speed = speed;
            this.size = size;
            this.palette = palette;
        }

        protected float age() {
            return (System.nanoTime() - start) / 1e9f * speed;
        }

        public boolean finished() {
            return age() > duration();
        }

        protected abstract float duration();

        public void renderWorld() {
        }

        public void renderScreen() {
        }
    }

    static int withAlpha(int rgb, float alpha) {
        return (MathHelper.clamp(Math.round(alpha * 255f), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    static int lerpRgb(int a, int b, float t) {
        float f = MathHelper.clamp(t, 0f, 1f);
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * f);
        return (r << 16) | (g << 8) | bl;
    }

    static float ease(float t) {
        return 1f - (float) Math.pow(1f - MathHelper.clamp(t, 0f, 1f), 3);
    }

    public static double groundY(Vec3d from) {
        MinecraftClient mc = MinecraftClient.getInstance();
        BlockPos pos = BlockPos.ofFloored(from);
        for (int i = 0; i < 12 && mc.world != null; i++) {
            BlockPos check = pos.down(i);
            BlockState state = mc.world.getBlockState(check);
            VoxelShape shape = state.getCollisionShape(mc.world, check);
            if (!shape.isEmpty()) return check.getY() + shape.getMax(Direction.Axis.Y);
        }
        return from.y - 1.0;
    }

    public static final class Ripple extends Fx {
        private static final int MAX_RADIUS = 8;
        private final Map<Long, Integer> blocks = new HashMap<>();

        public Ripple(Vec3d origin, float speed, float size, Palette palette) {
            super(speed, size, palette);
            flood(BlockPos.ofFloored(origin.x, groundY(origin) - 0.5, origin.z));
        }

        @Override
        protected float duration() {
            return 0.5f;
        }

        private void flood(BlockPos start) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.world == null) return;
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            Map<Long, Integer> visited = new HashMap<>();
            queue.add(start);
            visited.put(start.asLong(), 0);
            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                int d = visited.get(current.asLong());
                if (!mc.world.getBlockState(current).isAir()
                        && !mc.world.getBlockState(current).getOutlineShape(mc.world, current).isEmpty()) {
                    blocks.put(current.asLong(), d);
                }
                if (d >= MAX_RADIUS) continue;
                for (Direction dir : Direction.Type.HORIZONTAL) {
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos next = current.offset(dir).up(dy);
                        if (!mc.world.isInBuildLimit(next) || visited.containsKey(next.asLong())) continue;
                        if (mc.world.getBlockState(next).isAir() || !mc.world.getBlockState(next.up()).isAir()) continue;
                        visited.put(next.asLong(), d + 1);
                        queue.add(next);
                    }
                }
            }
        }

        @Override
        public void renderWorld() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.world == null) return;
            float t = age() / duration();
            float front = t * MAX_RADIUS * size;
            float width = 2.5f;
            float fade = (float) Math.sqrt(1f - t);
            int colour = palette.colour(0f);
            for (Map.Entry<Long, Integer> e : blocks.entrySet()) {
                float d = e.getValue();
                if (d < front - width || d > front + 0.5f) continue;
                float a = MathHelper.clamp(1f - Math.abs(d - front) / width, 0f, 1f) * fade;
                if (a < 0.02f) continue;
                BlockPos pos = BlockPos.fromLong(e.getKey());
                VoxelShape shape = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos);
                if (shape.isEmpty()) continue;
                Render3D.drawShapeAlternative(pos, shape, withAlpha(colour, a * 0.45f), 1f, true, true);
            }
        }
    }

    public static final class DamageNumber extends Fx {
        private final Vec3d origin;
        private final String text;
        private final boolean crit;
        private final float drift;

        public DamageNumber(Vec3d origin, float damage, boolean crit, float speed, Palette palette, Random random) {
            super(speed, 1f, palette);
            this.origin = origin.add((random.nextDouble() - 0.5) * 0.5, 0, (random.nextDouble() - 0.5) * 0.5);
            this.text = format(damage);
            this.crit = crit;
            this.drift = (random.nextFloat() - 0.5f) * 0.4f;
        }

        private static String format(float damage) {
            float rounded = Math.round(damage * 10f) / 10f;
            return rounded == (int) rounded ? String.valueOf((int) rounded) : String.valueOf(rounded);
        }

        @Override
        protected float duration() {
            return 1.0f;
        }

        @Override
        public void renderScreen() {
            float t = age() / duration();
            Vec3d pos = origin.add(drift * t, 0.9 * ease(t), 0);
            float[] p = ScreenSpace.project(pos);
            if (p == null) return;
            float pop = t < 0.15f ? 0.6f + 0.6f * ease(t / 0.15f) : 1.2f - 0.2f * Math.min(1f, (t - 0.15f) / 0.2f);
            float textSize = 0.32f * ScreenSpace.pixelsPerBlock(pos) * pop * (crit ? 1.2f : 1f);
            textSize = MathHelper.clamp(textSize, 5f, 22f);
            float alpha = t < 0.7f ? 1f : 1f - (t - 0.7f) / 0.3f;
            int colour = crit ? 0xFFC94A : lerpRgb(0xFFFFFF, palette.colour(0f), 0.35f);
            float w = amberware.util.render.font.Fonts.BOLD.getWidth(text, textSize);
            amberware.util.render.font.Fonts.BOLD.draw(text, p[0] - w / 2f + 0.6f, p[1] - textSize / 2f + 0.6f, textSize,
                    withAlpha(0x000000, alpha * 0.6f));
            amberware.util.render.font.Fonts.BOLD.draw(text, p[0] - w / 2f, p[1] - textSize / 2f, textSize,
                    withAlpha(colour, alpha));
        }
    }
}
