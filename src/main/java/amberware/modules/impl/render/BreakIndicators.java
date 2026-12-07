package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.breakindicators.BreakPainter;
import amberware.modules.impl.render.breakindicators.BreakTracker;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockBreakingProgressS2CPacket;
import net.minecraft.network.packet.s2c.play.BundleS2CPacket;
import net.minecraft.util.math.BlockPos;

public class BreakIndicators extends ModuleStructure {
    public final BooleanSetting ownMining = new BooleanSetting("Own mining", "Also show the block you are mining.")
            .setValue(true);
    public final BooleanSetting showNames = new BooleanSetting("Show names", "Name of whoever is mining, above the block.")
            .setValue(true);
    public final BooleanSetting showPercentage = new BooleanSetting("Show percentage", "How far the block is mined, in percent.")
            .setValue(true);
    public final SliderSettings range = new SliderSettings("Range", "Only show blocks within this many blocks of you.")
            .range(4, 32).setValue(32);
    public final SliderSettings fillOpacity = new SliderSettings("Fill opacity", "How solid the rising fill is.")
            .range(0.05f, 0.8f).setValue(0.3f);
    public final BooleanSetting outline = new BooleanSetting("Outline", "Outline around the whole block.")
            .setValue(true);
    public final SelectSetting colourMode = new SelectSetting("Colour mode", "Theme goes from your ClickGUI accent to red. Custom uses the two colours below.")
            .value("Theme", "Custom").selected("Theme");
    public final ColorSetting startColour = new ColorSetting("Start colour", "Colour when mining has just started.")
            .value(0xFF4ADE80).visible(() -> colourMode.isSelected("Custom"));
    public final ColorSetting endColour = new ColorSetting("End colour", "Colour when the block is about to break.")
            .value(0xFFFF4D4D).visible(() -> colourMode.isSelected("Custom"));
    public final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Draw the boxes over blocks in front of them.")
            .setValue(false);

    private final BreakTracker tracker = new BreakTracker();
    private final BreakPainter painter = new BreakPainter(this);
    private long lastFrame;

    public BreakIndicators() {
        super("BreakIndicators", "Shows blocks being mined with a rising fill, the miner's name and percentage", ModuleCategory.RENDER);
        settings(ownMining, showNames, showPercentage, range, fillOpacity, outline, colourMode, startColour, endColour, throughWalls);
    }

    @Override
    public void deactivate() {
        tracker.clear();
        lastFrame = 0;
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        tracker.clear();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        tracker.clear();
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend()) return;
        if (e.getPacket() instanceof BlockBreakingProgressS2CPacket packet) {
            queue(packet);
        } else if (e.getPacket() instanceof BundleS2CPacket bundle) {
            for (Packet<?> inner : bundle.getPackets()) {
                if (inner instanceof BlockBreakingProgressS2CPacket packet) queue(packet);
            }
        }
    }

    private void queue(BlockBreakingProgressS2CPacket packet) {
        int id = packet.getEntityId();
        BlockPos pos = packet.getPos();
        int stage = packet.getProgress();
        mc.execute(() -> {
            if (state) tracker.onProgress(id, pos, stage);
        });
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.world == null || mc.player == null) return;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        tracker.update(dt, ownMining.isValue(), range.getValue());
        painter.paint(e, tracker.entries());
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null) return;
        painter.labels(tracker.entries());
    }
}
