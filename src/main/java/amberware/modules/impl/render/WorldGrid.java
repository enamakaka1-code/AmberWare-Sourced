package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.ambientfx.View;
import amberware.modules.impl.render.worldgrid.GridGeometry;
import amberware.modules.impl.render.worldgrid.GridPulse;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public class WorldGrid extends ModuleStructure {
    public static WorldGrid getInstance() {
        return Instance.get(WorldGrid.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Grid", "Pulse");

    private final SelectSetting style = new SelectSetting("Style",
            "Lattice: a 3D grid. Floor: a flat grid at your feet. Hex: a hexagon floor. Dots: twinkling points in the air.")
            .value("Floor", "Lattice", "Hex", "Dots").visible(() -> page.isSelected("Look"));

    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFF22D3EE, 0xFFA855F7, () -> page.isSelected("Look"));

    private final SliderSettings lineOpacity = new SliderSettings("Line opacity", "Brightness of the grid lines.")
            .range(0.04f, 1f).setValue(0.3f).visible(() -> page.isSelected("Look") && !style.isSelected("Dots"));

    private final BooleanSetting cornerGlow = new BooleanSetting("Corner lights", "Lights at every lattice intersection.")
            .setValue(true).visible(() -> page.isSelected("Look") && style.isSelected("Lattice"));

    private final SliderSettings glowSize = new SliderSettings("Light size", "Size of the corner lights and dots.")
            .range(0.02f, 1f).setValue(0.12f)
            .visible(() -> page.isSelected("Look") && (style.isSelected("Dots") || style.isSelected("Lattice") && cornerGlow.isValue()));

    private final SliderSettings glowBrightness = new SliderSettings("Light brightness", "Strength of the corner lights and dots.")
            .range(0.5f, 4f).setValue(1.8f)
            .visible(() -> page.isSelected("Look") && (style.isSelected("Dots") || style.isSelected("Lattice") && cornerGlow.isValue()));

    private final SliderSettings cellSize = new SliderSettings("Cell size", "Spacing of the grid in blocks.")
            .range(2, 24).setValue(4f).visible(() -> page.isSelected("Grid"));

    private final SliderSettings radius = new SliderSettings("Radius", "How far the grid reaches, in cells.")
            .range(1, 30).setValue(6f).visible(() -> page.isSelected("Grid"));

    private final SliderSettings height = new SliderSettings("Height", "How many cells the 3D styles reach up and down.")
            .range(1, 20).setValue(2f).visible(() -> page.isSelected("Grid") && (style.isSelected("Lattice") || style.isSelected("Dots")));

    private final SliderSettings floorOffset = new SliderSettings("Floor height", "Height of the floor grids above your feet.")
            .range(0f, 1.5f).setValue(0.03f).visible(() -> page.isSelected("Grid") && (style.isSelected("Floor") || style.isSelected("Hex")));

    private final BooleanSetting fadeEdges = new BooleanSetting("Fade edges", "The grid fades out towards its outer cells.")
            .setValue(true).visible(() -> page.isSelected("Grid"));

    private final SelectSetting quality = new SelectSetting("Quality", "Low draws fewer line pieces (faster), High looks smoother.")
            .value("Medium", "Low", "High").visible(() -> page.isSelected("Grid"));

    private final SelectSetting pulse = new SelectSetting("Pulse",
            "Ring: a wave of light travels outward. Breathe: the whole grid fades in and out. Scan: a bright band sweeps upward.")
            .value("Ring", "Breathe", "Scan", "Off").visible(() -> page.isSelected("Pulse"));

    private final SliderSettings pulseSpeed = new SliderSettings("Pulse speed", "How fast the pulse moves.")
            .range(0.2f, 3f).setValue(1f).visible(() -> page.isSelected("Pulse") && !pulse.isSelected("Off"));

    private final FxAnimation shift = new FxAnimation();
    private final BufferAllocator allocator = new BufferAllocator(524288);
    private final Linger linger = new Linger();
    private int cx, cy, cz, px, py, pz, lastCell;
    private boolean first = true;
    private double floorY = Double.NaN;

    public WorldGrid() {
        super("WorldGrid", "Glowing lattice, floor, hex or dot grid with travelling pulses", ModuleCategory.RENDER);
        settings(page, style, color.mode, color.first, color.second, lineOpacity, cornerGlow, glowSize, glowBrightness,
                cellSize, radius, height, floorOffset, fadeEdges, quality, pulse, pulseSpeed);
    }

    @Override
    public void activate() {
        first = true;
        floorY = Double.NaN;
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, () -> first = true);
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        float fade = linger.value();
        if (fade <= 0.005f) return;
        View view = View.current();
        Matrix4f mat = e.getStack().peek().getPositionMatrix();
        Vec3d feet = mc.player.getLerpedPos(e.getPartialTicks());
        int col = color.get();
        int cell = cellSize.getInt();
        int steps = switch (quality.getSelected()) {
            case "Low" -> 1;
            case "High" -> 3;
            default -> 2;
        };
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);

        switch (style.getSelected()) {
            case "Floor", "Hex" -> {
                double targetY = feet.y + floorOffset.getValue();
                floorY = Double.isNaN(floorY) || Math.abs(floorY - targetY) > 6 ? targetY : MathHelper.lerp(0.12, floorY, targetY);
                double reach = radius.getInt() * cell;
                GridPulse p = new GridPulse(feet, reach, fadeEdges.isValue(), pulse.getSelected(), pulseSpeed.getValue(), floorY - 1, floorY + 1);
                GridGeometry g = new GridGeometry(view, mat, p, col);
                float alpha = lineOpacity.getValue() * 255f * fade;
                if (style.isSelected("Floor")) g.floor(immediate.getBuffer(AmbientDraw.lines(false)), feet.x, floorY, feet.z, Math.max(1, cell / 2), reach, alpha);
                else g.hex(immediate.getBuffer(AmbientDraw.lines(false)), feet.x, floorY, feet.z, Math.max(0.75, cell / 3.0), reach, alpha);
            }
            default -> drawLattice(immediate, view, mat, feet, col, cell, steps, fade);
        }
        immediate.draw();
    }

    private void drawLattice(VertexConsumerProvider.Immediate immediate, View view, Matrix4f mat, Vec3d feet, int col, int cell, int steps, float fade) {
        int ox = snap(feet.x, cell), oy = snap(feet.y, cell), oz = snap(feet.z, cell);
        if (first || cell != lastCell) {
            cx = px = ox;
            cy = py = oy;
            cz = pz = oz;
            shift.set(1.0);
            first = false;
            lastCell = cell;
        } else if (ox != cx || oy != cy || oz != cz) {
            px = cx;
            py = cy;
            pz = cz;
            cx = ox;
            cy = oy;
            cz = oz;
            shift.set(0.0);
            shift.run(1.0, 0.25, FxEasing.QUAD_OUT);
        }
        shift.update();
        float t = shift.get();
        int range = radius.getInt(), vRange = height.getInt();
        double reach = range * cell;
        GridPulse p = new GridPulse(view.cam, reach, fadeEdges.isValue(), pulse.getSelected(), pulseSpeed.getValue(),
                oy - (vRange - 1) * cell, oy + vRange * cell);
        GridGeometry g = new GridGeometry(view, mat, p, col);
        float bright = glowBrightness.getValue();

        if (style.isSelected("Dots")) {
            g.points(immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW)), cx, cy, cz, cell, range, vRange,
                    Math.min(255f, 40f * bright) * fade * t, glowSize.getValue() * 2.5f, true);
            g.points(immediate.getBuffer(AmbientDraw.tex(AmbientDraw.CIRCLE)), cx, cy, cz, cell, range, vRange,
                    Math.min(255f, 160f * bright) * fade * t, glowSize.getValue(), true);
            return;
        }
        float lineAlpha = lineOpacity.getValue() * 255f * fade;
        if (t < 0.999f) g.lattice(immediate.getBuffer(AmbientDraw.lines(false)), px, py, pz, cell, range, vRange, lineAlpha * (1f - t), steps);
        g.lattice(immediate.getBuffer(AmbientDraw.lines(false)), cx, cy, cz, cell, range, vRange, lineAlpha * t, steps);
        if (cornerGlow.isValue()) {
            g.points(immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW)), cx, cy, cz, cell, range, vRange,
                    Math.min(255f, 15f * bright) * fade * t, glowSize.getValue() * 2f, false);
            g.points(immediate.getBuffer(AmbientDraw.tex(AmbientDraw.CIRCLE)), cx, cy, cz, cell, range, vRange,
                    Math.min(255f, 255f * bright) * fade * t, glowSize.getValue(), false);
        }
    }

    private static int snap(double v, int cell) {
        return (int) Math.floor(v / cell) * cell;
    }
}
