package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.blockoverlay.OverlayPainter;
import amberware.modules.impl.render.cosmetics.FadeOutDriver;
import amberware.modules.impl.render.cosmetics.LookedBlock;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;

public class BlockOverlay extends ModuleStructure {
    public static BlockOverlay getInstance() {
        return Instance.get(BlockOverlay.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of overlay settings is shown below.")
            .value("Style", "Look", "Behaviour");

    public final SelectSetting style = new SelectSetting("Style", "How the looked-at block is marked.")
            .value("Glow edges", "Animated fill", "Corner brackets", "Breaking progress").selected("Glow edges")
            .visible(() -> page.isSelected("Style"));
    public final SliderSettings thickness = new SliderSettings("Thickness", "Width of the edges.")
            .range(0.003f, 0.04f).setValue(0.012f).visible(() -> page.isSelected("Style"));
    public final SliderSettings expand = new SliderSettings("Expand", "Grows the box slightly so it doesn't clip into the block.")
            .range(0f, 0.06f).setValue(0.004f).visible(() -> page.isSelected("Style"));
    public final SliderSettings fillOpacity = new SliderSettings("Fill opacity", "How strongly the block faces are filled.")
            .range(0f, 0.6f).setValue(0.12f).visible(() -> page.isSelected("Style"));
    public final SliderSettings bracketLength = new SliderSettings("Bracket length", "Length of each corner bracket arm.")
            .range(0.08f, 0.5f).setValue(0.22f)
            .visible(() -> page.isSelected("Style") && style.isSelected("Corner brackets"));
    public final BooleanSetting breakingFill = new BooleanSetting("Breaking meter on all styles", "Shows mining progress as a rising fill with every style.")
            .setValue(true).visible(() -> page.isSelected("Style") && !style.isSelected("Breaking progress"));

    public final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFFFFFFFF, 0xFFFF4D4D, () -> page.isSelected("Look"));
    public final SliderSettings edgeOpacity = new SliderSettings("Edge opacity", "How solid the edges are.")
            .range(0.1f, 1f).setValue(0.9f).visible(() -> page.isSelected("Look"));
    public final BooleanSetting glow = new BooleanSetting("Glow", "Soft light around the edges.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final SliderSettings glowSize = new SliderSettings("Glow size", "How wide the glow is.")
            .range(1.5f, 8f).setValue(4f).visible(() -> page.isSelected("Look") && glow.isValue());
    public final BooleanSetting pulse = new BooleanSetting("Pulse", "Gently breathes brighter and dimmer.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    public final BooleanSetting hideVanilla = new BooleanSetting("Hide vanilla outline", "Removes Minecraft's thin black outline.")
            .setValue(true).visible(() -> page.isSelected("Behaviour"));
    public final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Draws over everything instead of hiding behind blocks.")
            .setValue(false).visible(() -> page.isSelected("Behaviour"));
    public final SliderSettings glideTime = new SliderSettings("Glide time", "Seconds the overlay takes to slide to a new block. 0 snaps.")
            .range(0f, 0.5f).setValue(0.12f).visible(() -> page.isSelected("Behaviour"));
    public final SliderSettings fadeTime = new SliderSettings("Fade time", "Seconds to fade in or out when you look at or away from a block.")
            .range(0.05f, 0.6f).setValue(0.18f).visible(() -> page.isSelected("Behaviour"));

    private final LookedBlock looked = new LookedBlock();
    private final ModuleFade fade = new ModuleFade(this, 0.25f);
    private final OverlayPainter painter = new OverlayPainter(this);
    private final FadeOutDriver fadeOut = FadeOutDriver.world(this::draw);

    public BlockOverlay() {
        super("BlockOverlay", "Custom glowing outline, fill or brackets on the block you look at", ModuleCategory.RENDER);
        settings(page, style, thickness, expand, fillOpacity, bracketLength, breakingFill,
                color.mode, color.first, color.second, edgeOpacity, glow, glowSize, pulse,
                hideVanilla, throughWalls, glideTime, fadeTime);
    }

    @Override
    public void activate() {
        fadeOut.stop();
    }

    @Override
    public void deactivate() {
        fadeOut.start();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        looked.reset();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        looked.reset();
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        draw(e);
    }

    private boolean draw(WorldRenderEvent e) {
        float moduleFade = fade.get();
        if (mc.world == null || mc.player == null) return moduleFade > 0.004f;
        looked.update(null, 0f, glideTime.getValue(), fadeTime.getValue());
        float alpha = moduleFade * looked.presence();
        if (alpha > 0.004f && !looked.boxes().isEmpty()) painter.paint(e, looked, alpha);
        return moduleFade > 0.004f;
    }

    public boolean hidesVanillaOutline() {
        return isState() && hideVanilla.isValue();
    }
}
