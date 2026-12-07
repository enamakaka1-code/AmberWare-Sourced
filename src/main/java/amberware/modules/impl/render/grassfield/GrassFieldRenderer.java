package amberware.modules.impl.render.grassfield;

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
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class GrassFieldRenderer {
    public static final VertexFormat VERTEX_FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV0", VertexFormatElement.UV0)
            .add("UV1", VertexFormatElement.UV1)
            .add("UV2", VertexFormatElement.UV2)
            .add("Normal", VertexFormatElement.NORMAL)
            .padding(1)
            .build();

    private static final RenderPipeline GRASS_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/grass_field"))
                    .withVertexShader(Identifier.of("amberware", "core/grass_field"))
                    .withFragmentShader(Identifier.of("amberware", "core/grass_field"))
                    .withVertexFormat(VERTEX_FORMAT, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("GrassData", UniformType.UNIFORM_BUFFER)
                    .withSampler("TrampleSampler")
                    .withoutBlend()
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/drugs_composite"))
                    .withVertexShader(Identifier.of("amberware", "core/drugs_composite"))
                    .withFragmentShader(Identifier.of("amberware", "core/drugs_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("GrassData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withSampler("HistorySampler")
                    .withoutBlend()
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int UNIFORM_SIZE = 7 * 16 + 64 + 5 * 16;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private GpuBuffer vertexBuffer;
    private GpuBuffer indexBuffer;
    private List<GrassFieldMesh.Sector> sectors = List.of();
    private GrassFieldMesh.Snapshot meshSnapshot;
    private long meshGeneration = -1;

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer uniformData;

    private GpuTexture sceneTexture;
    private GpuTextureView sceneView;
    private GpuTexture historyTexture;
    private GpuTextureView historyView;
    private int textureWidth;
    private int textureHeight;
    private boolean historyValid;

    private GpuTexture trampleTexture;
    private GpuTextureView trampleView;

    private final FrustumIntersection frustum = new FrustumIntersection();
    private final Matrix4f scratch = new Matrix4f();

    public static final class FrameData {
        public double cameraX, cameraY, cameraZ;
        public float time;
        public float windX, windZ, windStrength, windSpeed;
        public float sunX, sunY, sunZ, daylight;
        public float lodStart, radius, rain;
        public float cloudAmount, growth;
        public float horizonR, horizonG, horizonB;
        public float zenithR, zenithG, zenithB;
        public float envelope;
        public boolean fog;
        public float visibility;
        public float visuals, trails, warp, saturation;
        public float gradeR = 1f, gradeG = 1f, gradeB = 1f, bloom;
        public float realism, eyelids, breath;
        public float cloudShadows = 1f;
        public float hueShift, aberration;
    }

    public void uploadTrample(ByteBuffer pixels) {
        ensureTrampleTexture();
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(trampleTexture, pixels,
                NativeImage.Format.RGBA, 0, 0, 0, 0, TrampleSimulation.SIZE, TrampleSimulation.SIZE);
    }

    private void ensureTrampleTexture() {
        if (trampleTexture != null) return;
        trampleTexture = RenderSystem.getDevice().createTexture(() -> "amberware:grass_trample",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8,
                TrampleSimulation.SIZE, TrampleSimulation.SIZE, 1, 1);
        trampleView = RenderSystem.getDevice().createTextureView(trampleTexture);
        ByteBuffer neutral = MemoryUtil.memAlloc(TrampleSimulation.SIZE * TrampleSimulation.SIZE * 4);
        for (int i = 0; i < TrampleSimulation.SIZE * TrampleSimulation.SIZE; i++) {
            neutral.put((byte) 128).put((byte) 128).put((byte) 0).put((byte) 255);
        }
        neutral.flip();
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(trampleTexture, neutral,
                NativeImage.Format.RGBA, 0, 0, 0, 0, TrampleSimulation.SIZE, TrampleSimulation.SIZE);
        MemoryUtil.memFree(neutral);
    }

    public boolean hasMesh() {
        return vertexBuffer != null && indexBuffer != null && meshSnapshot != null;
    }

    public GrassFieldMesh.Snapshot meshSnapshot() {
        return meshSnapshot;
    }

    public long meshGeneration() {
        return meshGeneration;
    }

    public long latestGeneration() {
        return staging != null ? staging.generation : meshGeneration;
    }

    public void upload(GrassFieldMesh.Result result) {
        cancelStaging();
        if (result.indexCount == 0 || result.vertexCount == 0) {
            releaseMesh();
            meshSnapshot = result.snapshot;
            meshGeneration = result.generation;
            result.free();
            return;
        }
        GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "amberware:grass_field_vertices",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, result.vertices.remaining());
        GpuBuffer indices = RenderSystem.getDevice().createBuffer(() -> "amberware:grass_field_indices",
                GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, result.indices.remaining());
        staging = new Staging(result, vertices, indices);
        advanceUpload(hasMesh() ? UPLOAD_BYTES_PER_FRAME : Long.MAX_VALUE);
    }

    private void advanceUpload(long budget) {
        Staging s = staging;
        if (s == null) return;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        budget -= s.copy(encoder, s.result.vertices, s.vertices, budget);
        s.copy(encoder, s.result.indices, s.indices, budget);

        if (!s.result.vertices.hasRemaining() && !s.result.indices.hasRemaining()) {
            releaseMesh();
            vertexBuffer = s.vertices;
            indexBuffer = s.indices;
            sectors = s.result.sectors;
            meshSnapshot = s.result.snapshot;
            meshGeneration = s.result.generation;
            s.result.free();
            staging = null;
        }
    }

    private void cancelStaging() {
        if (staging != null) {
            staging.vertices.close();
            staging.indices.close();
            staging.result.free();
            staging = null;
        }
    }

    private static final long UPLOAD_BYTES_PER_FRAME = 6L * 1024 * 1024;

    private Staging staging;

    private static final class Staging {
        final GrassFieldMesh.Result result;
        final GpuBuffer vertices;
        final GpuBuffer indices;
        final long generation;

        Staging(GrassFieldMesh.Result result, GpuBuffer vertices, GpuBuffer indices) {
            this.result = result;
            this.vertices = vertices;
            this.indices = indices;
            this.generation = result.generation;
        }

        long copy(CommandEncoder encoder, ByteBuffer src, GpuBuffer dst, long budget) {
            if (budget <= 0 || !src.hasRemaining()) return 0;
            int offset = src.position();
            int length = (int) Math.min(src.remaining(), budget);
            ByteBuffer chunk = src.slice(offset, length);
            encoder.writeToBuffer(dst.slice(offset, length), chunk);
            src.position(offset + length);
            return length;
        }
    }

    public void render(FrameData frame, Matrix4f modelView, Matrix4f projection, boolean drawGrass, boolean drawComposite) {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null) return;
        advanceUpload(UPLOAD_BYTES_PER_FRAME);
        boolean grass = drawGrass && hasMesh();
        boolean composite = drawComposite && framebuffer.useDepthAttachment && framebuffer.getColorAttachment() != null;
        if (!composite) historyValid = false;
        if (!grass && !composite) return;

        ensureResources();
        if (composite) ensureTextures(framebuffer.textureWidth, framebuffer.textureHeight);
        writeUniforms(frame, modelView, framebuffer.textureWidth, framebuffer.textureHeight);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), uniformData);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(modelView, COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        if (grass) {
            ensureTrampleTexture();
            drawGrass(encoder, framebuffer, transforms, frame, modelView, projection);
        }
        if (composite) {
            drawComposite(encoder, framebuffer, transforms, frame.visuals > 0f && frame.trails > 0f);
        }
    }

    private void drawGrass(CommandEncoder encoder, Framebuffer framebuffer, GpuBufferSlice transforms,
                           FrameData frame, Matrix4f modelView, Matrix4f projection) {
        GrassFieldMesh.Snapshot snap = meshSnapshot;
        float offX = (float) (snap.anchorX() - frame.cameraX);
        float offY = (float) (snap.anchorY() - frame.cameraY);
        float offZ = (float) (snap.anchorZ() - frame.cameraZ);

        boolean cull = Math.abs(projection.determinant()) > 1e-12f;
        if (cull) {
            frustum.set(scratch.set(projection).mul(modelView), false);
        }
        float cullRadius = frame.radius + 1.5f;

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:grass_field",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty(),
                framebuffer.getDepthAttachmentView(),
                OptionalDouble.empty())) {
            pass.setPipeline(GRASS_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("GrassData", uniformBuffer);
            pass.bindTexture("TrampleSampler", trampleView, RenderSystem.getSamplerCache().getRepeated(FilterMode.LINEAR));
            pass.setVertexBuffer(0, vertexBuffer);
            pass.setIndexBuffer(indexBuffer, VertexFormat.IndexType.INT);

            for (GrassFieldMesh.Sector sector : sectors) {
                float minX = sector.minX() + offX - 1f, maxX = sector.maxX() + offX + 1f;
                float minY = sector.minY() + offY - 0.5f, maxY = sector.maxY() + offY + 0.5f;
                float minZ = sector.minZ() + offZ - 1f, maxZ = sector.maxZ() + offZ + 1f;

                float nearestX = Math.max(minX, Math.min(0f, maxX));
                float nearestZ = Math.max(minZ, Math.min(0f, maxZ));
                if (nearestX * nearestX + nearestZ * nearestZ > cullRadius * cullRadius) continue;
                if (cull && !frustum.testAab(minX, minY, minZ, maxX, maxY, maxZ)) continue;

                pass.drawIndexed(0, sector.firstIndex(), sector.indexCount(), 1);
            }
        }
    }

    private void drawComposite(CommandEncoder encoder, Framebuffer framebuffer, GpuBufferSlice transforms, boolean trails) {
        int width = framebuffer.textureWidth;
        int height = framebuffer.textureHeight;
        GpuTexture color = framebuffer.getColorAttachment();

        encoder.copyTextureToTexture(color, sceneTexture, 0, 0, 0, 0, 0, width, height);
        if (trails && !historyValid) {
            encoder.copyTextureToTexture(color, historyTexture, 0, 0, 0, 0, 0, width, height);
        }

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:drugs_composite",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty())) {
            pass.setPipeline(COMPOSITE_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("GrassData", uniformBuffer);
            pass.bindTexture("SceneSampler", sceneView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.bindTexture("DepthSampler", framebuffer.getDepthAttachmentView(),
                    RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.bindTexture("HistorySampler", historyView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.draw(0, 3);
        }

        if (trails) {
            encoder.copyTextureToTexture(color, historyTexture, 0, 0, 0, 0, 0, width, height);
            historyValid = true;
        } else {
            historyValid = false;
        }
    }

    private void ensureTextures(int width, int height) {
        if (sceneTexture != null && width == textureWidth && height == textureHeight) return;
        releaseTextures();
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        sceneTexture = RenderSystem.getDevice().createTexture(() -> "amberware:drugs_scene", usage,
                TextureFormat.RGBA8, width, height, 1, 1);
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);
        historyTexture = RenderSystem.getDevice().createTexture(() -> "amberware:drugs_history", usage,
                TextureFormat.RGBA8, width, height, 1, 1);
        historyView = RenderSystem.getDevice().createTextureView(historyTexture);
        textureWidth = width;
        textureHeight = height;
        historyValid = false;
    }

    private void releaseTextures() {
        if (sceneView != null) sceneView.close();
        if (sceneTexture != null) sceneTexture.close();
        if (historyView != null) historyView.close();
        if (historyTexture != null) historyTexture.close();
        sceneView = null;
        sceneTexture = null;
        historyView = null;
        historyTexture = null;
        historyValid = false;
    }

    private void writeUniforms(FrameData f, Matrix4f modelView, int width, int height) {
        ByteBuffer b = uniformData;
        b.clear();

        GrassFieldMesh.Snapshot snap = meshSnapshot;
        double anchorX = snap != null ? snap.anchorX() : Math.floor(f.cameraX);
        double anchorY = snap != null ? snap.anchorY() : Math.floor(f.cameraY);
        double anchorZ = snap != null ? snap.anchorZ() : Math.floor(f.cameraZ);

        b.putFloat((float) (anchorX - f.cameraX)).putFloat((float) (anchorY - f.cameraY))
                .putFloat((float) (anchorZ - f.cameraZ)).putFloat(f.time);
        b.putFloat(f.windX).putFloat(f.windZ).putFloat(f.windStrength).putFloat(f.windSpeed);
        b.putFloat(f.sunX).putFloat(f.sunY).putFloat(f.sunZ).putFloat(f.daylight);
        b.putFloat(f.lodStart).putFloat(f.radius).putFloat((float) wrap(anchorY)).putFloat(f.rain);
        b.putFloat((float) wrap(anchorX)).putFloat((float) wrap(anchorZ)).putFloat(f.cloudAmount).putFloat(f.growth);
        b.putFloat(f.horizonR).putFloat(f.horizonG).putFloat(f.horizonB).putFloat(1f);
        b.putFloat(f.zenithR).putFloat(f.zenithG).putFloat(f.zenithB).putFloat(1f);
        scratch.set(modelView).invert();
        scratch.get(b.position(), b);
        b.position(b.position() + 64);
        b.putFloat(f.envelope).putFloat(f.fog ? 1f : 0f).putFloat(f.visibility).putFloat((float) width / Math.max(1, height));
        b.putFloat(f.visuals).putFloat(historyValid ? f.trails : 0f).putFloat(f.warp).putFloat(f.saturation);
        b.putFloat(f.gradeR).putFloat(f.gradeG).putFloat(f.gradeB).putFloat(f.bloom);
        b.putFloat(f.realism).putFloat(f.eyelids).putFloat(f.cloudShadows).putFloat(f.breath);
        b.putFloat(1f / Math.max(1, width)).putFloat(1f / Math.max(1, height)).putFloat(f.hueShift).putFloat(f.aberration);
        b.flip();
    }

    private static double wrap(double v) {
        double m = v % 4096.0;
        return m < 0 ? m + 4096.0 : m;
    }

    private void ensureResources() {
        if (uniformData == null) {
            uniformData = MemoryUtil.memAlloc(UNIFORM_SIZE);
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:grass_field_uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE);
        }
        if (dummyVertexBuffer == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:grass_haze_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    private void releaseMesh() {
        if (vertexBuffer != null) {
            vertexBuffer.close();
            vertexBuffer = null;
        }
        if (indexBuffer != null) {
            indexBuffer.close();
            indexBuffer = null;
        }
        sectors = List.of();
    }

    public void close() {
        cancelStaging();
        releaseMesh();
        releaseTextures();
        if (trampleView != null) trampleView.close();
        if (trampleTexture != null) trampleTexture.close();
        trampleView = null;
        trampleTexture = null;
        meshSnapshot = null;
        meshGeneration = -1;
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        if (uniformData != null) {
            MemoryUtil.memFree(uniformData);
            uniformData = null;
        }
    }
}
