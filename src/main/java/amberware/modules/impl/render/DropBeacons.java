package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.dropbeacons.BeaconShapes;
import amberware.modules.impl.render.dropbeacons.DropCategory;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.math.Projection;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class DropBeacons extends ModuleStructure {
    public static DropBeacons getInstance() {
        return Instance.get(DropBeacons.class);
    }

    private static final long FADE_MS = 400L;

    private static final RenderPipeline DEPTH_PIPELINE = pipeline("depth", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final RenderPipeline XRAY_PIPELINE = pipeline("xray", DepthTestFunction.NO_DEPTH_TEST);
    private static final RenderLayer DEPTH_LAYER = RenderLayer.of("amberware_drop_beacons",
            RenderSetup.builder(DEPTH_PIPELINE).expectedBufferSize(262144).build());
    private static final RenderLayer XRAY_LAYER = RenderLayer.of("amberware_drop_beacons_xray",
            RenderSetup.builder(XRAY_PIPELINE).expectedBufferSize(262144).build());

    private static RenderPipeline pipeline(String name, DepthTestFunction depth) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                .withLocation(Identifier.of("amberware", "fx/drop_beacons_" + name))
                .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                .withCull(false)
                .withDepthTestFunction(depth)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Items", "Look", "Labels");

    private final MultiSelectSetting show = new MultiSelectSetting("Show", "Which kinds of drops get a beacon.")
            .value(DropCategory.labels())
            .selected("Netherite", "Diamond", "Totems", "Elytra", "Shulkers", "Golden apples", "Pearls", "Enchanted")
            .visible(() -> page.isSelected("Items"));
    private final SliderSettings range = new SliderSettings("Range", "Maximum distance in blocks.")
            .range(8, 256).setValue(64f)
            .visible(() -> page.isSelected("Items"));
    private final SliderSettings maxBeacons = new SliderSettings("Max beacons", "Closest drops shown at once.")
            .range(1, 64).setValue(24f)
            .visible(() -> page.isSelected("Items"));
    private final BooleanSetting hideClose = new BooleanSetting("Fade when close", "Fades beacons out when you stand on top of them.")
            .setValue(true)
            .visible(() -> page.isSelected("Items"));

    private final SelectSetting style = new SelectSetting("Style",
            "Beam = soft wide column, Pillar = thin bright core with glow, Spiral = ribbons winding up, Marker = no beam, just the crystal.")
            .value("Beam", "Pillar", "Spiral", "Marker")
            .visible(() -> page.isSelected("Look"));
    private final SelectSetting colourBy = new SelectSetting("Colour by",
            "Category = a colour per kind of drop. Rarity = the item's rarity colour. Theme = your ClickGUI colours.")
            .value("Category", "Rarity", "Theme")
            .visible(() -> page.isSelected("Look"));
    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFF4FE3FF, 0xFFFF6BE8,
            () -> page.isSelected("Look") && colourBy.isSelected("Theme"));
    private final SliderSettings height = new SliderSettings("Height", "Beam height in blocks.")
            .range(1f, 40f).setValue(12f)
            .visible(() -> page.isSelected("Look") && !style.isSelected("Marker"));
    private final SliderSettings width = new SliderSettings("Width", "Beam width in blocks.")
            .range(0.05f, 1.2f).setValue(0.35f)
            .visible(() -> page.isSelected("Look") && !style.isSelected("Marker"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "Brightness of the beacons.")
            .range(0.1f, 1f).setValue(0.7f)
            .visible(() -> page.isSelected("Look"));
    private final BooleanSetting groundRing = new BooleanSetting("Ground ring", "A pulsing ring on the ground under the item.")
            .setValue(true)
            .visible(() -> page.isSelected("Look"));
    private final BooleanSetting crystal = new BooleanSetting("Crystal", "A small spinning crystal floating over the item.")
            .setValue(true)
            .visible(() -> page.isSelected("Look"));
    private final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Show beacons behind blocks.")
            .setValue(true)
            .visible(() -> page.isSelected("Look"));

    private final BooleanSetting labels = new BooleanSetting("Name labels", "Item name and count over each beacon.")
            .setValue(true)
            .visible(() -> page.isSelected("Labels"));
    private final BooleanSetting labelDistance = new BooleanSetting("Show distance", "Adds how far away the item is.")
            .setValue(true)
            .visible(() -> page.isSelected("Labels") && labels.isValue());
    private final SliderSettings labelRange = new SliderSettings("Label range", "Only label drops closer than this.")
            .range(4, 128).setValue(32f)
            .visible(() -> page.isSelected("Labels") && labels.isValue());
    private final SliderSettings labelSize = new SliderSettings("Label size", "Text size.")
            .range(4f, 9f).setValue(6f)
            .visible(() -> page.isSelected("Labels") && labels.isValue());

    private final Map<Integer, Beacon> beacons = new HashMap<>();
    private final List<Beacon> visible = new ArrayList<>();
    private final BufferAllocator allocator = new BufferAllocator(262144);

    public DropBeacons() {
        super("DropBeacons", "Beams of light over valuable dropped items", ModuleCategory.RENDER);
        settings(page, show, range, maxBeacons, hideClose,
                style, colourBy, color.mode, color.first, color.second, height, width, opacity, groundRing, crystal, throughWalls,
                labels, labelDistance, labelRange, labelSize);
    }

    @Override
    public void deactivate() {
        beacons.clear();
        visible.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        beacons.clear();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        beacons.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.world == null || mc.player == null) return;
        long now = System.currentTimeMillis();
        double maxSq = range.getValue() * range.getValue();
        for (Beacon beacon : beacons.values()) beacon.seen = false;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof ItemEntity item) || item.squaredDistanceTo(mc.player) > maxSq) continue;
            ItemStack stack = item.getStack();
            if (stack.isEmpty()) continue;
            DropCategory category = DropCategory.of(stack);
            if (!show.isSelected(category.label)) continue;
            Beacon beacon = beacons.computeIfAbsent(item.getId(), id -> new Beacon(now));
            beacon.entity = item;
            beacon.category = category;
            beacon.name = stack.getName().getString();
            beacon.count = stack.getCount();
            beacon.rarity = stack.getRarity().getFormatting();
            beacon.pos = item.getEntityPos();
            beacon.seen = true;
            beacon.goneAt = 0L;
        }
        Iterator<Beacon> it = beacons.values().iterator();
        while (it.hasNext()) {
            Beacon beacon = it.next();
            if (!beacon.seen && beacon.goneAt == 0L) beacon.goneAt = now;
            if (beacon.goneAt != 0L && now - beacon.goneAt > FADE_MS) it.remove();
        }
    }

    private int colourOf(Beacon beacon, int index) {
        return switch (colourBy.getSelected()) {
            case "Rarity" -> {
                Integer value = beacon.rarity == null ? null : beacon.rarity.getColorValue();
                yield value == null ? 0xFFFFFFFF : 0xFF000000 | value;
            }
            case "Theme" -> color.get(index * 25);
            default -> beacon.category.color;
        };
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (beacons.isEmpty() || mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        float delta = e.getPartialTicks();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();

        visible.clear();
        for (Beacon beacon : beacons.values()) {
            if (beacon.entity != null && beacon.goneAt == 0L) beacon.pos = beacon.entity.getLerpedPos(delta);
            beacon.alpha = alphaOf(beacon, now, cam);
            if (beacon.alpha > 0.01f) visible.add(beacon);
        }
        if (visible.isEmpty()) return;
        visible.sort(Comparator.comparingDouble(b -> b.pos.squaredDistanceTo(cam)));
        while (visible.size() > maxBeacons.getInt()) visible.remove(visible.size() - 1);

        Matrix4f m = e.getStack().peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        VertexConsumer buf = immediate.getBuffer(throughWalls.isValue() ? XRAY_LAYER : DEPTH_LAYER);
        float time = (now % 100_000L) / 1000f;
        for (int i = 0; i < visible.size(); i++) draw(buf, m, cam, visible.get(i), i, time);
        immediate.draw();
    }

    private float alphaOf(Beacon beacon, long now, Vec3d cam) {
        float in = Math.min(1f, (now - beacon.born) / (float) FADE_MS);
        float out = beacon.goneAt == 0L ? 1f : 1f - Math.min(1f, (now - beacon.goneAt) / (float) FADE_MS);
        double dist = beacon.pos.distanceTo(cam);
        float far = (float) MathHelper.clamp((range.getValue() - dist) / (range.getValue() * 0.2), 0.0, 1.0);
        float near = hideClose.isValue() ? (float) MathHelper.clamp((dist - 1.2) / 2.0, 0.0, 1.0) : 1f;
        return smooth(in) * smooth(out) * far * (0.25f + 0.75f * near);
    }

    private void draw(VertexConsumer buf, Matrix4f m, Vec3d cam, Beacon beacon, int index, float time) {
        int c = colourOf(beacon, index);
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        float a = beacon.alpha * opacity.getValue();
        float x = (float) (beacon.pos.x - cam.x), y = (float) (beacon.pos.y - cam.y), z = (float) (beacon.pos.z - cam.z);
        float h = height.getValue(), w = width.getValue();
        float spin = time * 0.6f + index;

        switch (style.getSelected()) {
            case "Beam" -> {
                BeaconShapes.column(buf, m, x, y, z, h, w, spin, 4, r, g, b, (int) (150 * a));
                BeaconShapes.column(buf, m, x, y, z, h * 0.6f, w * 2.2f, -spin * 0.5f, 3, r, g, b, (int) (45 * a));
            }
            case "Pillar" -> {
                int wr = Math.min(255, r + 80), wg = Math.min(255, g + 80), wb = Math.min(255, b + 80);
                BeaconShapes.column(buf, m, x, y, z, h, w * 0.18f, spin, 6, wr, wg, wb, (int) (230 * a));
                BeaconShapes.column(buf, m, x, y, z, h * 0.85f, w * 1.6f, spin * 0.3f, 4, r, g, b, (int) (55 * a));
            }
            case "Spiral" -> {
                BeaconShapes.spiral(buf, m, x, y, z, h, w * 1.4f, time + index * 0.7f, r, g, b, (int) (170 * a));
                BeaconShapes.column(buf, m, x, y, z, h * 0.7f, w * 0.25f, spin, 3, r, g, b, (int) (90 * a));
            }
            default -> {
            }
        }

        if (groundRing.isValue()) {
            float pulse = (time * 0.7f + index * 0.37f) % 1f;
            BeaconShapes.ring(buf, m, x, y + 0.02f, z, 0.25f + pulse * 0.6f, 0.05f, r, g, b, (int) (140 * a * (1f - pulse)));
            BeaconShapes.ring(buf, m, x, y + 0.02f, z, 0.32f, 0.04f, r, g, b, (int) (90 * a));
        }
        if (crystal.isValue() || style.isSelected("Marker")) {
            float bob = MathHelper.sin(time * 2.2f + index) * 0.08f;
            float size = style.isSelected("Marker") ? 0.16f : 0.11f;
            BeaconShapes.crystal(buf, m, x, y + 0.95f + bob, z, size, time * 1.7f + index, r, g, b, (int) (200 * a));
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!labels.isValue() || visible.isEmpty() || mc.player == null) return;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        float k = (float) (mc.getWindow().getScaleFactor() / Render2D.getFixedGuiScale());
        float size = labelSize.getValue();
        double maxSq = labelRange.getValue() * labelRange.getValue();
        for (int i = 0; i < visible.size(); i++) {
            Beacon beacon = visible.get(i);
            if (beacon.pos.squaredDistanceTo(cam) > maxSq) continue;
            Vec3d anchor = beacon.pos.add(0, 1.35, 0);
            if (!Projection.isInFrontOfCamera(anchor)) continue;
            Vec3d screen = Projection.worldSpaceToScreenSpace(anchor);
            if (screen.z < 0 || screen.z > 1) continue;
            String text = beacon.name + (beacon.count > 1 ? " x" + beacon.count : "");
            if (labelDistance.isValue()) text += String.format("  %.0fm", beacon.pos.distanceTo(cam));
            float tw = Fonts.BOLD.getWidth(text, size), th = Fonts.BOLD.getHeight(size);
            float x = (float) screen.x * k - tw / 2f, y = (float) screen.y * k - th;
            int alpha = Math.round(beacon.alpha * 255f);
            int accent = colourOf(beacon, i);
            Render2D.rect(x - 4f, y - 2f, tw + 8f, th + 4f, FxColor.getColor(10, 10, 14, Math.round(beacon.alpha * 170f)), 3f);
            Render2D.rect(x - 4f, y + th + 1.5f, tw + 8f, 0.6f, FxColor.replAlpha(accent, alpha), 0f);
            Fonts.BOLD.draw(text, x, y, size, FxColor.replAlpha(0xFFFFFFFF, alpha));
        }
    }

    private static float smooth(float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static final class Beacon {
        final long born;
        ItemEntity entity;
        DropCategory category = DropCategory.OTHER;
        String name = "";
        int count;
        Formatting rarity;
        Vec3d pos = Vec3d.ZERO;
        boolean seen;
        long goneAt;
        float alpha;

        Beacon(long born) {
            this.born = born;
        }
    }
}
