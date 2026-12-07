package amberware.util.render.fx;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class FxBuffers extends VertexConsumerProvider.Immediate {
    private static final int MAX_LAYERS = 64;
    private static final Map<BufferAllocator, FxBuffers> CACHE = new IdentityHashMap<>();

    private FxBuffers(BufferAllocator fallback) {
        super(fallback, new LinkedHashMap<>());
    }

    public static FxBuffers of(BufferAllocator fallback) {
        return CACHE.computeIfAbsent(fallback, FxBuffers::new);
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        layerBuffers.computeIfAbsent(layer, l -> new BufferAllocator(Math.max(256, l.getExpectedBufferSize())));
        return super.getBuffer(layer);
    }

    @Override
    public void draw() {
        super.draw();
        if (layerBuffers.size() > MAX_LAYERS) {
            layerBuffers.values().forEach(BufferAllocator::close);
            layerBuffers.clear();
        }
    }
}
