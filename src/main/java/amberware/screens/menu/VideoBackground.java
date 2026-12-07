package amberware.screens.menu;

import amberware.Initialization;
import amberware.util.render.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.util.Comparator;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.PriorityBlockingQueue;

public final class VideoBackground {
    public static final Identifier TEXTURE_ID = Identifier.of("amberware", "menu_video");
    public static final int PLACEHOLDER_COLOR = 0xFF0B171B;

    private static final String FRAME_PATH = "/assets/amberware/textures/menu/video/%04d.jpg";
    private static final int FRAME_COUNT = 413;
    private static final double FPS = 30.0;
    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;
    private static final int DECODERS = 2;
    private static final int FRAMES_PER_DECODER = 3;

    public static final class VideoTexture extends NativeImageBackedTexture {
        VideoTexture(NativeImage image) {
            super(() -> "amberware menu video", image);
        }
    }

    private record Frame(long index, NativeImage image, BlockingQueue<NativeImage> pool) {}

    private static VideoTexture texture;
    private static final PriorityBlockingQueue<Frame> ready = new PriorityBlockingQueue<>(16, Comparator.comparingLong(Frame::index));
    private static long shownIndex = -1L;
    private static long startTime = -1L;
    private static long lastUpdate;

    private VideoBackground() {}

    public static void draw(float x, float y, float width, float height, float opacity) {
        int alpha = Math.round(Math.max(0f, Math.min(1f, opacity)) * 255);
        if (!update()) {
            Render2D.rect(x, y, width, height, (alpha << 24) | (PLACEHOLDER_COLOR & 0xFFFFFF));
            return;
        }

        float u0 = 0, v0 = 0, u1 = 1, v1 = 1;
        float screenAspect = width / height;
        float videoAspect = WIDTH / (float) HEIGHT;
        if (screenAspect > videoAspect) {
            float visible = videoAspect / screenAspect;
            v0 = (1 - visible) / 2f;
            v1 = 1 - v0;
        } else {
            float visible = screenAspect / videoAspect;
            u0 = (1 - visible) / 2f;
            u1 = 1 - u0;
        }

        int color = (alpha << 24) | 0xFFFFFF;
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(TEXTURE_ID, x, y, width, height, u0, v0, u1, v1,
                        new int[]{color, color, color, color}, new float[]{0, 0, 0, 0}, 1f);
    }

    public static boolean update() {
        if (texture == null) start();

        long now = System.nanoTime();
        if (startTime >= 0 && now - lastUpdate > 250_000_000L) startTime += now - lastUpdate;
        lastUpdate = now;

        long target = startTime < 0 ? 0 : (long) ((now - startTime) / 1e9 * FPS);
        Frame latest = null;
        for (Frame next = ready.peek(); next != null && next.index() <= target; next = ready.peek()) {
            ready.poll();
            if (latest != null) latest.pool().offer(latest.image());
            latest = next;
        }

        if (latest != null) {
            if (latest.index() > shownIndex) {
                texture.getImage().copyFrom(latest.image());
                texture.upload();
                shownIndex = latest.index();
                if (startTime < 0) startTime = now;
            }
            latest.pool().offer(latest.image());
        }
        return shownIndex >= 0;
    }

    private static void start() {
        texture = new VideoTexture(new NativeImage(WIDTH, HEIGHT, false));
        MinecraftClient.getInstance().getTextureManager().registerTexture(TEXTURE_ID, texture);

        for (int d = 0; d < DECODERS; d++) {
            BlockingQueue<NativeImage> pool = new ArrayBlockingQueue<>(FRAMES_PER_DECODER);
            for (int i = 0; i < FRAMES_PER_DECODER; i++) pool.add(new NativeImage(WIDTH, HEIGHT, false));

            int first = d;
            Thread decoder = new Thread(() -> decodeLoop(first, pool), "AmberWare Menu Video " + d);
            decoder.setDaemon(true);
            decoder.start();
        }
    }

    private static void decodeLoop(long first, BlockingQueue<NativeImage> pool) {
        try {
            for (long index = first; ; index += DECODERS) {
                NativeImage target = pool.take();
                decodeInto((int) (index % FRAME_COUNT), target);
                ready.put(new Frame(index, target, pool));
            }
        } catch (InterruptedException ignored) {
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void decodeInto(int frame, NativeImage target) throws Exception {
        BufferedImage img;
        try (InputStream in = VideoBackground.class.getResourceAsStream(String.format(FRAME_PATH, frame))) {
            if (in == null) throw new IllegalStateException("Missing menu video frame " + frame);
            img = ImageIO.read(in);
        }
        if (img.getType() != BufferedImage.TYPE_3BYTE_BGR || img.getWidth() != WIDTH || img.getHeight() != HEIGHT) {
            BufferedImage converted = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
            converted.getGraphics().drawImage(img, 0, 0, WIDTH, HEIGHT, null);
            img = converted;
        }

        byte[] bgr = ((DataBufferByte) img.getRaster().getDataBuffer()).getData();
        IntBuffer dst = MemoryUtil.memIntBuffer(target.imageId(), WIDTH * HEIGHT);
        for (int p = 0, i = 0; p < WIDTH * HEIGHT; p++, i += 3) {
            dst.put(p, 0xFF000000 | (bgr[i] & 0xFF) << 16 | (bgr[i + 1] & 0xFF) << 8 | (bgr[i + 2] & 0xFF));
        }
    }
}
