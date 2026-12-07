package amberware.modules.impl.render.glassblock;

import amberware.util.render.pipeline.KawaseBlurPipeline;
import amberware.util.render.pipeline.MaskDiffPipeline;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

public final class GlassBlockRenderer {
    private static GlassBlockRenderer instance;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private KawaseBlurPipeline blur;
    private MaskDiffPipeline maskDiff;
    private GlassBlockComposite composite;
    private GlassBlockOutline outline;

    private GpuTexture sceneBefore, sceneAfter, depthBefore, depthAfter, mask;
    private GpuTextureView sceneBeforeView, sceneAfterView, depthBeforeView, depthAfterView, maskView;
    private int width, height;
    private boolean capturing;

    public boolean blurEnabled = true;
    public float blurRadius = 2.5f;
    public int blurIterations = 3;
    public GlassBlockComposite.Look look = new GlassBlockComposite.Look(1f, true, 0, 0f, 12f, 0f, 18f, 0f, 6f, 0.25f, 40f, 0, 0f);
    public boolean outlineEnabled = true;
    public float outlineGlow = 4f;
    public int outlineWidth = 1;
    public int glowMode = 2;
    public int outlineColor = -1;

    private GlassBlockRenderer() {}

    public static GlassBlockRenderer getInstance() {
        if (instance == null) instance = new GlassBlockRenderer();
        return instance;
    }

    public GlassBlockOutline outline() {
        ensureInitialized();
        return outline;
    }

    private void ensureInitialized() {
        if (blur != null) return;
        blur = new KawaseBlurPipeline();
        maskDiff = new MaskDiffPipeline();
        composite = new GlassBlockComposite();
        outline = new GlassBlockOutline();
        width = height = 0;
    }

    private void ensureTextures(int w, int h) {
        if (w == width && h == height && sceneBefore != null) return;
        closeTextures();
        sceneBefore = RenderSystem.getDevice().createTexture(() -> "amberware:glassblock_scene_before", 13, TextureFormat.RGBA8, w, h, 1, 1);
        sceneBeforeView = RenderSystem.getDevice().createTextureView(sceneBefore);
        sceneAfter = RenderSystem.getDevice().createTexture(() -> "amberware:glassblock_scene_after", 13, TextureFormat.RGBA8, w, h, 1, 1);
        sceneAfterView = RenderSystem.getDevice().createTextureView(sceneAfter);
        depthBefore = RenderSystem.getDevice().createTexture(() -> "amberware:glassblock_depth_before", 13, TextureFormat.DEPTH32, w, h, 1, 1);
        depthBeforeView = RenderSystem.getDevice().createTextureView(depthBefore);
        depthAfter = RenderSystem.getDevice().createTexture(() -> "amberware:glassblock_depth_after", 13, TextureFormat.DEPTH32, w, h, 1, 1);
        depthAfterView = RenderSystem.getDevice().createTextureView(depthAfter);
        mask = RenderSystem.getDevice().createTexture(() -> "amberware:glassblock_mask", 13, TextureFormat.RGBA8, w, h, 1, 1);
        maskView = RenderSystem.getDevice().createTextureView(mask);
        width = w;
        height = h;
    }

    public boolean captureBefore() {
        ensureInitialized();
        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null) return false;
        ensureTextures(fb.textureWidth, fb.textureHeight);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneBefore, 0, 0, 0, 0, 0, width, height);
        if (fb.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(fb.getDepthAttachment(), depthBefore, 0, 0, 0, 0, 0, width, height);
        }
        capturing = true;
        return true;
    }

    public void captureAfter() {
        if (!capturing) return;
        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null) return;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneAfter, 0, 0, 0, 0, 0, width, height);
        if (fb.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(fb.getDepthAttachment(), depthAfter, 0, 0, 0, 0, 0, width, height);
        }
    }

    public void render() {
        if (!capturing) return;
        capturing = false;
        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null) return;

        maskDiff.createMask(maskView, sceneBeforeView, sceneAfterView, depthBeforeView, depthAfterView, width, height);
        GpuTextureView glass = sceneBeforeView;
        if (blurEnabled) {
            glass = blur.blur(sceneBefore, sceneBeforeView, width, height, blurIterations, blurRadius);
            if (glass == null) return;
        }
        composite.composite(fb.getColorAttachmentView(), sceneBeforeView, glass, maskView, width, height, look);
        if (outlineEnabled) {
            outline.render(maskView, fb.getColorAttachmentView(), width, height, outlineGlow, outlineWidth, glowMode, outlineColor);
        }
    }

    public void invalidate() {
        closeTextures();
        if (blur != null) blur.close();
        if (maskDiff != null) maskDiff.close();
        if (composite != null) composite.close();
        if (outline != null) outline.close();
        blur = null;
        maskDiff = null;
        composite = null;
        outline = null;
        capturing = false;
    }

    private void closeTextures() {
        GpuTextureView[] views = {sceneBeforeView, sceneAfterView, depthBeforeView, depthAfterView, maskView};
        GpuTexture[] textures = {sceneBefore, sceneAfter, depthBefore, depthAfter, mask};
        for (GpuTextureView v : views) if (v != null) v.close();
        for (GpuTexture t : textures) if (t != null) t.close();
        sceneBeforeView = sceneAfterView = depthBeforeView = depthAfterView = maskView = null;
        sceneBefore = sceneAfter = depthBefore = depthAfter = mask = null;
        width = height = 0;
    }
}
