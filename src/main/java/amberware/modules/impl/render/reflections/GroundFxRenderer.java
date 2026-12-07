package amberware.modules.impl.render.reflections;

import amberware.IMinecraft;
import amberware.events.api.EventManager;
import amberware.events.impl.WorldRenderEvent;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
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
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;
import java.util.function.Predicate;

public final class GroundFxRenderer implements IMinecraft {
    private static final Identifier VERTEX = Identifier.of("amberware", "core/fx/groundfx");
    private static final RenderPipeline TRACE = pipeline("groundfx_trace",
            "DepthSampler", "SceneSampler", "ShelterSampler");
    private static final RenderPipeline COMPOSITE = pipeline("groundfx_composite",
            "DepthSampler", "SceneSampler", "ReflectSampler", "MirrorSampler", "ShelterSampler");

    private static final int UNIFORM_SIZE = 2 * 64 + 12 * 16;
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    public static final class Frame {
        public float strength, blur, reflectivity, flatness;
        public int steps;
        public float maxDistance, thickness, edgeFade;
        public float wetness, ripples, rippleDensity, puddles, smear, darken, haze;
        public float mirror, planeY, planeTolerance;
        public float resolution;
        public int sky, zenith;
        public boolean water;
        public float waveHeight, waveSize, waveSpeed, foam, refraction, deepTint, waterReflect, windAngle;
        public float sunX, sunY = 1f, sunZ, glint;

        void reset() {
            water = false;
            waveHeight = waveSize = waveSpeed = foam = refraction = deepTint = waterReflect = windAngle = glint = 0f;
            sunX = sunZ = 0f;
            sunY = 1f;
            zenith = 0x5A86C8;
            strength = blur = wetness = ripples = puddles = smear = darken = haze = mirror = 0f;
            reflectivity = 0.35f;
            flatness = 0.88f;
            steps = 28;
            maxDistance = 40f;
            thickness = 0.25f;
            edgeFade = 0.06f;
            rippleDensity = 0.6f;
            planeY = 0f;
            planeTolerance = 0.6f;
            resolution = 0.5f;
            sky = 0x8FA8C8;
        }
    }

    private static RenderPipeline pipeline(String name, String... samplers) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("amberware", "pipeline/fx/" + name))
                .withVertexShader(VERTEX)
                .withFragmentShader(Identifier.of("amberware", "core/fx/" + name))
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .withUniform("GroundData", UniformType.UNIFORM_BUFFER)
                .withoutBlend()
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false);
        for (String sampler : samplers) builder = builder.withSampler(sampler);
        return RenderPipelines.register(builder.build());
    }

    public static void registerPipelines() {
    }

    private final Matrix4f inverseView = new Matrix4f();
    private final Matrix4f mirrorMatrix = new Matrix4f();
    private final long start = System.currentTimeMillis();

    private ByteBuffer data;
    private GpuBuffer uniform;
    private GpuBuffer dummyVertices;

    private GpuTexture sceneCopy, reflect, mirrorColor, mirrorDepth;
    private GpuTextureView sceneView, reflectView, mirrorColorView, mirrorDepthView;
    private int width, height, reflectWidth, reflectHeight;

    private boolean mirroring;

    public boolean isMirroring() {
        return mirroring;
    }

    public void renderMirror(WorldRenderEvent event, float planeRelY, Predicate<Object> listeners) {
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || mirroring) return;
        ensureTargets(fb.textureWidth, fb.textureHeight, 0.5f);

        mc.getBufferBuilders().getEntityVertexConsumers().draw();
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(mirrorColor, 0, mirrorDepth, 1.0);

        GpuTextureView oldColor = RenderSystem.outputColorTextureOverride;
        GpuTextureView oldDepth = RenderSystem.outputDepthTextureOverride;
        MatrixStack stack = event.getStack();
        stack.push();
        stack.multiplyPositionMatrix(mirrorMatrix.identity().translate(0f, 2f * planeRelY, 0f).scale(1f, -1f, 1f));
        RenderSystem.outputColorTextureOverride = mirrorColorView;
        RenderSystem.outputDepthTextureOverride = mirrorDepthView;
        mirroring = true;
        try {
            EventManager.callEvent(event, listeners);
            mc.getBufferBuilders().getEntityVertexConsumers().draw();
        } finally {
            mirroring = false;
            RenderSystem.outputColorTextureOverride = oldColor;
            RenderSystem.outputDepthTextureOverride = oldDepth;
            stack.pop();
        }
    }

    public void render(Frame f, Matrix4f view, Vec3d camera) {
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getDepthAttachment() == null
                || fb.getColorAttachmentView() == null || fb.getDepthAttachmentView() == null) return;
        int w = fb.textureWidth, h = fb.textureHeight;
        if (w <= 0 || h <= 0) return;
        ensureTargets(w, h, f.resolution);
        ensureBuffers();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        ShelterMap shelter = ShelterMap.get();
        GpuTextureView shelterView = shelter.upload(encoder);
        boolean shelterValid = shelter.isValid();

        writeUniforms(f, view, camera, w, h, shelterValid, shelter);
        encoder.writeToBuffer(uniform.slice(), data);
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneCopy, 0, 0, 0, 0, 0, w, h);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:groundfx_trace", reflectView, OptionalInt.of(0))) {
            pass.setPipeline(TRACE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("GroundData", uniform);
            pass.bindTexture("DepthSampler", fb.getDepthAttachmentView(), nearest);
            pass.bindTexture("SceneSampler", sceneView, linear);
            pass.bindTexture("ShelterSampler", shelterView, nearest);
            pass.setVertexBuffer(0, dummyVertices);
            pass.draw(0, 3);
        }

        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:groundfx_composite",
                fb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(COMPOSITE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("GroundData", uniform);
            pass.bindTexture("DepthSampler", fb.getDepthAttachmentView(), nearest);
            pass.bindTexture("SceneSampler", sceneView, nearest);
            pass.bindTexture("ReflectSampler", reflectView, linear);
            pass.bindTexture("MirrorSampler", mirrorColorView, linear);
            pass.bindTexture("ShelterSampler", shelterView, nearest);
            pass.setVertexBuffer(0, dummyVertices);
            pass.draw(0, 3);
        }
    }

    private void writeUniforms(Frame f, Matrix4f view, Vec3d cam, int w, int h, boolean shelterValid, ShelterMap shelter) {
        ByteBuffer b = data;
        b.clear();
        view.get(b.position(), b);
        b.position(b.position() + 64);
        inverseView.set(view).invert();
        inverseView.get(b.position(), b);
        b.position(b.position() + 64);
        float time = ((System.currentTimeMillis() - start) % 3_600_000L) / 1000f;
        b.putFloat((float) wrap(cam.x)).putFloat((float) cam.y).putFloat((float) wrap(cam.z)).putFloat(time);
        b.putFloat(1f / w).putFloat(1f / h).putFloat(f.resolution).putFloat((float) w / h);
        b.putFloat(f.steps).putFloat(f.maxDistance).putFloat(f.thickness).putFloat(f.edgeFade);
        b.putFloat(f.strength).putFloat(f.blur).putFloat(f.reflectivity).putFloat(f.flatness);
        b.putFloat(f.wetness).putFloat(f.ripples).putFloat(f.puddles).putFloat(f.smear);
        b.putFloat(f.darken).putFloat(f.rippleDensity).putFloat(shelterValid ? 1f : 0f).putFloat(f.mirror);
        b.putFloat(f.planeY).putFloat(f.planeTolerance)
                .putFloat((float) (shelter.originX() - cam.x)).putFloat((float) (shelter.originZ() - cam.z));
        b.putFloat((f.sky >> 16 & 0xFF) / 255f).putFloat((f.sky >> 8 & 0xFF) / 255f).putFloat((f.sky & 0xFF) / 255f)
                .putFloat(f.haze);
        b.putFloat((f.zenith >> 16 & 0xFF) / 255f).putFloat((f.zenith >> 8 & 0xFF) / 255f).putFloat((f.zenith & 0xFF) / 255f)
                .putFloat(f.water ? 1f : 0f);
        b.putFloat(f.sunX).putFloat(f.sunY).putFloat(f.sunZ).putFloat(f.glint);
        b.putFloat(f.waveHeight).putFloat(f.waveSize).putFloat(f.waveSpeed).putFloat(f.foam);
        b.putFloat(f.refraction).putFloat(f.deepTint).putFloat(f.waterReflect).putFloat(f.windAngle);
        b.flip();
    }

    private static double wrap(double v) {
        return v - Math.floor(v / 2048.0) * 2048.0;
    }

    private void ensureBuffers() {
        if (data == null) data = MemoryUtil.memAlloc(UNIFORM_SIZE);
        if (uniform == null) {
            uniform = RenderSystem.getDevice().createBuffer(() -> "amberware:groundfx_uniform",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        }
        if (dummyVertices == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertices = RenderSystem.getDevice().createBuffer(() -> "amberware:groundfx_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    private void ensureTargets(int w, int h, float resolution) {
        if (sceneCopy == null || w != width || h != height) {
            releaseFullSize();
            int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;
            sceneCopy = RenderSystem.getDevice().createTexture(() -> "amberware:groundfx_scene", usage, TextureFormat.RGBA8, w, h, 1, 1);
            sceneView = RenderSystem.getDevice().createTextureView(sceneCopy);
            int mw = Math.max(1, w / 2), mh = Math.max(1, h / 2);
            mirrorColor = RenderSystem.getDevice().createTexture(() -> "amberware:groundfx_mirror", usage, TextureFormat.RGBA8, mw, mh, 1, 1);
            mirrorColorView = RenderSystem.getDevice().createTextureView(mirrorColor);
            mirrorDepth = RenderSystem.getDevice().createTexture(() -> "amberware:groundfx_mirror_depth", usage, TextureFormat.DEPTH32, mw, mh, 1, 1);
            mirrorDepthView = RenderSystem.getDevice().createTextureView(mirrorDepth);
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(mirrorColor, 0, mirrorDepth, 1.0);
            width = w;
            height = h;
        }
        int rw = Math.max(1, Math.round(w * resolution)), rh = Math.max(1, Math.round(h * resolution));
        if (reflect == null || rw != reflectWidth || rh != reflectHeight) {
            if (reflectView != null) reflectView.close();
            if (reflect != null) reflect.close();
            reflect = RenderSystem.getDevice().createTexture(() -> "amberware:groundfx_reflect",
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, rw, rh, 1, 1);
            reflectView = RenderSystem.getDevice().createTextureView(reflect);
            reflectWidth = rw;
            reflectHeight = rh;
        }
    }

    private void releaseFullSize() {
        if (sceneView != null) sceneView.close();
        if (sceneCopy != null) sceneCopy.close();
        if (mirrorColorView != null) mirrorColorView.close();
        if (mirrorColor != null) mirrorColor.close();
        if (mirrorDepthView != null) mirrorDepthView.close();
        if (mirrorDepth != null) mirrorDepth.close();
        sceneView = mirrorColorView = mirrorDepthView = null;
        sceneCopy = mirrorColor = mirrorDepth = null;
    }

    public void close() {
        releaseFullSize();
        if (reflectView != null) reflectView.close();
        if (reflect != null) reflect.close();
        reflectView = null;
        reflect = null;
        if (uniform != null) uniform.close();
        if (dummyVertices != null) dummyVertices.close();
        uniform = dummyVertices = null;
        if (data != null) MemoryUtil.memFree(data);
        data = null;
        width = height = reflectWidth = reflectHeight = 0;
    }
}
