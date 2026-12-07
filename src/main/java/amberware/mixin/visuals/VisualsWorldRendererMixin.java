package amberware.mixin.visuals;

import amberware.modules.impl.render.ShaderEsp;
import amberware.modules.impl.render.ShaderSky;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.util.ObjectAllocator;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class VisualsWorldRendererMixin {
    @Shadow
    private @Nullable Framebuffer entityOutlineFramebuffer;

    @Inject(method = "drawEntityOutlinesFramebuffer", at = @At("HEAD"), cancellable = true)
    private void amberware$skipVanillaOutlines(CallbackInfo ci) {
        if (ShaderEsp.active()) ci.cancel();
    }

    @Inject(method = "method_62215",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/SkyRendering;renderTopSky(I)V", shift = At.Shift.AFTER),
            require = 0)
    private static void amberware$shaderSkyLayer(GpuBufferSlice fogBuffer, SkyRenderState state, SkyRendering sky, CallbackInfo ci) {
        ShaderSky.renderSkyLayer();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void amberware$shaderEspComposite(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline,
                                              Camera camera, Matrix4f positionMatrix, Matrix4f basicProjectionMatrix,
                                              Matrix4f projectionMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor,
                                              boolean renderSky, CallbackInfo ci) {
        if (ShaderEsp.active()) ShaderEsp.getInstance().renderComposite(entityOutlineFramebuffer);
    }
}
