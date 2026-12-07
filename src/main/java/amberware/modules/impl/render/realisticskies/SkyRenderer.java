package amberware.modules.impl.render.realisticskies;

import amberware.IMinecraft;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public final class SkyRenderer implements IMinecraft {
    private static final Identifier VERTEX = Identifier.of("amberware", "core/fx/rskies");
    private static final BlendFunction PREMULTIPLIED = new BlendFunction(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA,
            SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
    private static final BlendFunction ADDITIVE = new BlendFunction(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ONE, DestFactor.ONE);

    private static final RenderPipeline SKY = pipeline("rskies_sky", null, "DepthSampler");
    private static final RenderPipeline COMPOSITE = pipeline("rskies_composite", PREMULTIPLIED, "DepthSampler", "SkySampler");
    private static final RenderPipeline RAYS = pipeline("rskies_rays", null, "DepthSampler", "SkySampler");
    private static final RenderPipeline RAY_COMPOSITE = pipeline("rskies_raycomp", ADDITIVE, "RaysSampler");

    private static final int UNIFORM_SIZE = 2 * 64 + 10 * 16;
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    public static final class Frame {
        public float time, wallTime;
        public int theme;
        public float quality;
        public float sunX, sunY = 1f, sunZ, daylight = 1f;
        public float lightX, lightY = 1f, lightZ, lightStrength = 1f;
        public int accent1, accent2;
        public float starRotation, brightness = 1f;
        public float clouds, stars, flash, rain;
        public float rayIntensity, rayLength = 0.85f, rayDecay = 0.96f;
        public int raySamples = 40;
        public int rayColor = 0xFFFFE8C0;
        public boolean raysFromSky = true;
        public float themeExtra;
        public int horizon;
        public float skyScale = 0.5f, rayScale = 0.25f;
        public boolean drawSky = true;
    }

    private static RenderPipeline pipeline(String name, BlendFunction blend, String... samplers) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("amberware", "pipeline/fx/" + name))
                .withVertexShader(VERTEX)
                .withFragmentShader(Identifier.of("amberware", "core/fx/" + name))
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .withUniform("SkiesData", UniformType.UNIFORM_BUFFER)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false);
        builder = blend == null ? builder.withoutBlend() : builder.withBlend(blend);
        for (String sampler : samplers) builder = builder.withSampler(sampler);
        return RenderPipelines.register(builder.build());
    }

    private final Matrix4f inverseView = new Matrix4f();
    private ByteBuffer data;
    private GpuBuffer uniform;
    private GpuBuffer dummyVertices;
    private GpuTexture skyTex, raysTex;
    private GpuTextureView skyView, raysView;
    private int skyW, skyH, raysW, raysH;
    private boolean skyValid;
    private boolean uploaded;

    public void renderSky(Frame f, Matrix4f view) {
        uploaded = false;
        skyValid = false;
        Framebuffer fb = mc.getFramebuffer();
        if (!usable(fb)) return;
        int w = fb.textureWidth, h = fb.textureHeight;
        ensureBuffers();
        ensureSky(Math.max(1, Math.round(w * f.skyScale)), Math.max(1, Math.round(h * f.skyScale)));

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        writeUniforms(f, view, w, h, f.drawSky);
        encoder.writeToBuffer(uniform.slice(), data);
        uploaded = true;
        if (!f.drawSky) return;

        GpuBufferSlice transforms = transforms();
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:rskies_sky", skyView, OptionalInt.of(0))) {
            begin(pass, SKY, transforms);
            pass.bindTexture("DepthSampler", fb.getDepthAttachmentView(), nearest);
            pass.draw(0, 3);
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:rskies_composite", fb.getColorAttachmentView(), OptionalInt.empty())) {
            begin(pass, COMPOSITE, transforms);
            pass.bindTexture("DepthSampler", fb.getDepthAttachmentView(), nearest);
            pass.bindTexture("SkySampler", skyView, linear);
            pass.draw(0, 3);
        }
        skyValid = true;
    }

    public void renderRays(Frame f) {
        if (!uploaded || f.rayIntensity <= 0.001f) return;
        Framebuffer fb = mc.getFramebuffer();
        if (!usable(fb)) return;
        int w = fb.textureWidth, h = fb.textureHeight;
        ensureRays(Math.max(1, Math.round(w * f.rayScale)), Math.max(1, Math.round(h * f.rayScale)));

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBufferSlice transforms = transforms();
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:rskies_rays", raysView, OptionalInt.of(0))) {
            begin(pass, RAYS, transforms);
            pass.bindTexture("DepthSampler", fb.getDepthAttachmentView(), nearest);
            pass.bindTexture("SkySampler", skyView, linear);
            pass.draw(0, 3);
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:rskies_raycomp", fb.getColorAttachmentView(), OptionalInt.empty())) {
            begin(pass, RAY_COMPOSITE, transforms);
            pass.bindTexture("RaysSampler", raysView, linear);
            pass.draw(0, 3);
        }
    }

    private void begin(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice transforms) {
        pass.setPipeline(pipeline);
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transforms);
        pass.setUniform("SkiesData", uniform);
        pass.setVertexBuffer(0, dummyVertices);
    }

    private static GpuBufferSlice transforms() {
        return RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
    }

    private static boolean usable(Framebuffer fb) {
        return fb != null && fb.textureWidth > 0 && fb.textureHeight > 0 && fb.getColorAttachmentView() != null
                && fb.getDepthAttachmentView() != null;
    }

    private void writeUniforms(Frame f, Matrix4f view, int w, int h, boolean skyTexture) {
        ByteBuffer b = data;
        b.clear();
        view.get(b.position(), b);
        b.position(b.position() + 64);
        inverseView.set(view).invert();
        inverseView.get(b.position(), b);
        b.position(b.position() + 64);
        b.putFloat(f.time).putFloat(f.wallTime).putFloat(f.theme).putFloat(f.quality);
        b.putFloat(f.sunX).putFloat(f.sunY).putFloat(f.sunZ).putFloat(f.daylight);
        b.putFloat(f.lightX).putFloat(f.lightY).putFloat(f.lightZ).putFloat(f.lightStrength);
        putLinear(b, f.accent1, f.starRotation);
        putLinear(b, f.accent2, f.brightness);
        b.putFloat(f.clouds).putFloat(f.stars).putFloat(f.flash).putFloat(f.rain);
        b.putFloat(f.rayIntensity).putFloat(f.rayLength).putFloat(f.rayDecay).putFloat(f.raySamples);
        b.putFloat((f.rayColor >> 16 & 0xFF) / 255f).putFloat((f.rayColor >> 8 & 0xFF) / 255f).putFloat((f.rayColor & 0xFF) / 255f)
                .putFloat(f.raysFromSky ? 1f : 0f);
        b.putFloat((float) w / h).putFloat(1f / skyW).putFloat(1f / skyH).putFloat(f.themeExtra);
        b.putFloat((f.horizon >> 16 & 0xFF) / 255f).putFloat((f.horizon >> 8 & 0xFF) / 255f).putFloat((f.horizon & 0xFF) / 255f)
                .putFloat(skyTexture ? 1f : 0f);
        b.flip();
    }

    private static void putLinear(ByteBuffer b, int argb, float w) {
        b.putFloat((float) Math.pow((argb >> 16 & 0xFF) / 255.0, 2.2))
                .putFloat((float) Math.pow((argb >> 8 & 0xFF) / 255.0, 2.2))
                .putFloat((float) Math.pow((argb & 0xFF) / 255.0, 2.2))
                .putFloat(w);
    }

    private void ensureBuffers() {
        if (data == null) data = MemoryUtil.memAlloc(UNIFORM_SIZE);
        if (uniform == null) {
            uniform = RenderSystem.getDevice().createBuffer(() -> "amberware:rskies_uniform",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        }
        if (dummyVertices == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertices = RenderSystem.getDevice().createBuffer(() -> "amberware:rskies_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    private void ensureSky(int w, int h) {
        if (skyTex != null && w == skyW && h == skyH) return;
        if (skyView != null) skyView.close();
        if (skyTex != null) skyTex.close();
        skyTex = RenderSystem.getDevice().createTexture(() -> "amberware:rskies_sky",
                GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, 1);
        skyView = RenderSystem.getDevice().createTextureView(skyTex);
        skyW = w;
        skyH = h;
    }

    private void ensureRays(int w, int h) {
        if (raysTex != null && w == raysW && h == raysH) return;
        if (raysView != null) raysView.close();
        if (raysTex != null) raysTex.close();
        raysTex = RenderSystem.getDevice().createTexture(() -> "amberware:rskies_rays",
                GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, 1);
        raysView = RenderSystem.getDevice().createTextureView(raysTex);
        raysW = w;
        raysH = h;
    }

    public boolean skyValid() {
        return skyValid;
    }

    public void close() {
        if (skyView != null) skyView.close();
        if (skyTex != null) skyTex.close();
        if (raysView != null) raysView.close();
        if (raysTex != null) raysTex.close();
        skyView = raysView = null;
        skyTex = raysTex = null;
        skyW = skyH = raysW = raysH = 0;
        if (uniform != null) uniform.close();
        if (dummyVertices != null) dummyVertices.close();
        uniform = dummyVertices = null;
        if (data != null) MemoryUtil.memFree(data);
        data = null;
        uploaded = skyValid = false;
    }
}
