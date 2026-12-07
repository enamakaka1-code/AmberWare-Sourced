package amberware.modules.impl.render.reflections;

import amberware.IMinecraft;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

public final class ShelterMap implements IMinecraft {
    public static final int SIZE = 128;
    private static final int SNAP = 8;
    private static final int REFRESH_TICKS = 10;
    private static final ShelterMap INSTANCE = new ShelterMap();

    private final int[] tops = new int[SIZE * SIZE];
    private final byte[] waterSurface = new byte[SIZE * SIZE];
    private final byte[] waterDepth = new byte[SIZE * SIZE];
    private int originX, originZ;
    private boolean valid, dirty;
    private long refreshedAt = Long.MIN_VALUE;
    private ClientWorld world;

    private NativeImage image;
    private GpuTexture texture;
    private GpuTextureView view;

    private ShelterMap() {}

    public static ShelterMap get() {
        return INSTANCE;
    }

    public void tick() {
        ClientWorld w = mc.world;
        if (w == null) {
            valid = false;
            world = null;
            return;
        }
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        int ox = Math.floorDiv(MathHelper.floor(cam.x), SNAP) * SNAP - SIZE / 2;
        int oz = Math.floorDiv(MathHelper.floor(cam.z), SNAP) * SNAP - SIZE / 2;
        long now = w.getTime();
        if (valid && w == world && ox == originX && oz == originZ && now - refreshedAt < REFRESH_TICKS) return;
        world = w;
        originX = ox;
        originZ = oz;
        refreshedAt = now;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int i = z * SIZE + x;
                int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, ox + x, oz + z);
                tops[i] = top;
                pos.set(ox + x, top - 1, oz + z);
                FluidState fluid = w.getFluidState(pos);
                if (fluid.isIn(FluidTags.WATER)) {
                    float frac = MathHelper.clamp(fluid.getHeight(w, pos), 0f, 1f);
                    waterSurface[i] = (byte) (1 + Math.round(frac * 254f));
                    int floor = w.getTopY(Heightmap.Type.OCEAN_FLOOR, ox + x, oz + z);
                    float depth = Math.max(0f, top - 1 + frac - floor);
                    waterDepth[i] = (byte) MathHelper.clamp(Math.round(depth / 16f * 255f), 0, 255);
                } else {
                    waterSurface[i] = 0;
                    waterDepth[i] = 0;
                }
            }
        }
        valid = true;
        dirty = true;
    }

    public boolean isValid() {
        return valid && world == mc.world;
    }

    public int top(int x, int z) {
        int lx = x - originX, lz = z - originZ;
        if (valid && lx >= 0 && lz >= 0 && lx < SIZE && lz < SIZE) return tops[lz * SIZE + lx];
        return mc.world == null ? Integer.MIN_VALUE : mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
    }

    public int originX() {
        return originX;
    }

    public int originZ() {
        return originZ;
    }

    public GpuTextureView upload(CommandEncoder encoder) {
        if (texture == null) {
            image = new NativeImage(SIZE, SIZE, false);
            texture = RenderSystem.getDevice().createTexture(() -> "amberware:shelter_map",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, SIZE, SIZE, 1, 1);
            view = RenderSystem.getDevice().createTextureView(texture);
            dirty = true;
        }
        if (dirty) {
            for (int z = 0; z < SIZE; z++) {
                for (int x = 0; x < SIZE; x++) {
                    int i = z * SIZE + x;
                    int v = MathHelper.clamp(tops[i] + 2048, 0, 0xFFFF);
                    image.setColorArgb(x, z, (waterDepth[i] & 0xFF) << 24 | (v >> 8) << 16 | (v & 0xFF) << 8
                            | (waterSurface[i] & 0xFF));
                }
            }
            encoder.writeToTexture(texture, image);
            dirty = false;
        }
        return view;
    }

    public void close() {
        if (view != null) view.close();
        if (texture != null) texture.close();
        if (image != null) image.close();
        view = null;
        texture = null;
        image = null;
        valid = false;
    }
}
