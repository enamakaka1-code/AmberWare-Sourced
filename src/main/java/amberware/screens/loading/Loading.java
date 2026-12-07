package amberware.screens.loading;

import amberware.util.render.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

public class Loading {
    private static Loading instance;

    private static final float FIXED_GUI_SCALE = 2.0f;
    private static final float MIN_SHOW = 1.1f;
    private static final float HOLD_AFTER_LOAD = 0.3f;
    private static final float EXIT_TIME = 0.45f;
    private static final String[] STATUS = {"Loading resources", "Preparing", "Almost ready", "Ready"};

    private float clock;
    private long lastRenderTime;
    private boolean initialized;
    private long startTime;

    private float animatedProgress;
    private float targetProgress;

    private boolean resourcesLoaded;
    private float loadedAt = -1f;
    private float exitStart = -1f;
    private boolean readyToClose;
    private float contentAlpha;

    public Loading() {
        instance = this;
        startTime = Util.getMeasuringTimeMs();
    }

    public static Loading getInstance() {
        if (instance == null) instance = new Loading();
        return instance;
    }

    public void render(int width, int height, float opacity) {
        long now = Util.getMeasuringTimeMs();
        if (!initialized) {
            lastRenderTime = now;
            initialized = true;
        }
        float dt = MathHelper.clamp((now - lastRenderTime) / 1000f, 0f, 0.05f);
        lastRenderTime = now;
        clock += dt;

        animatedProgress += (targetProgress - animatedProgress) * Math.min(1f, dt * 5f);
        if (resourcesLoaded && loadedAt < 0f) loadedAt = clock;
        if (exitStart < 0f && resourcesLoaded && clock >= MIN_SHOW && clock - loadedAt >= HOLD_AFTER_LOAD) {
            exitStart = clock;
        }
        float exit = exitStart < 0f ? 0f : MathHelper.clamp((clock - exitStart) / EXIT_TIME, 0f, 1f);
        if (exit >= 1f) readyToClose = true;
        float exitEase = exit * exit * (3f - 2f * exit);
        contentAlpha = (1f - exitEase) * opacity;

        float sw = fixedWidth(), sh = fixedHeight();
        Render2D.beginOverlay();
        Render2D.backgroundImage(MathHelper.clamp(clock / 0.4f, 0f, 1f) * opacity);
        LoadingCard.vignette(sw, sh, opacity);
        LoadingCard.draw(sw, sh, status(), null, resourcesLoaded ? 1f : animatedProgress, clock, contentAlpha);
        Render2D.endOverlay();
    }

    private String status() {
        if (resourcesLoaded) return STATUS[3];
        if (animatedProgress > 0.8f) return STATUS[2];
        if (animatedProgress > 0.45f) return STATUS[1];
        return STATUS[0];
    }

    private float fixedWidth() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return (float) Math.ceil(mc.getWindow().getFramebufferWidth() / FIXED_GUI_SCALE);
    }

    private float fixedHeight() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return (float) Math.ceil(mc.getWindow().getFramebufferHeight() / FIXED_GUI_SCALE);
    }

    public void markComplete() {
        resourcesLoaded = true;
    }

    public boolean isContentFadedOut() {
        return exitStart >= 0f && contentAlpha <= 0.01f;
    }

    public boolean isReadyToClose() {
        return readyToClose;
    }

    public boolean isComplete() {
        return resourcesLoaded;
    }

    public boolean isFadingOut() {
        return exitStart >= 0f;
    }

    public float getContentAlpha() {
        return contentAlpha;
    }

    public void setProgress(float progress) {
        targetProgress = MathHelper.clamp(progress, 0f, 1f);
    }

    public float getProgress() {
        return animatedProgress;
    }

    public void reset() {
        clock = 0f;
        initialized = false;
        animatedProgress = targetProgress = 0f;
        resourcesLoaded = false;
        loadedAt = exitStart = -1f;
        readyToClose = false;
        contentAlpha = 0f;
        startTime = Util.getMeasuringTimeMs();
    }

    public long getStartTime() {
        return startTime;
    }
}
