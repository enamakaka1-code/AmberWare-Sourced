package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.cosmetics.FadeOutDriver;
import amberware.modules.impl.render.cosmetics.LookedBlock;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.impl.render.glassblock.GlassBlockComposite;
import amberware.modules.impl.render.glassblock.GlassBlockMask;
import amberware.modules.impl.render.glassblock.GlassBlockRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;

public class GlassBlock extends ModuleStructure {
    public static GlassBlock getInstance() {
        return Instance.get(GlassBlock.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of glass settings is shown below.")
            .value("Target", "Glass", "Rim");

    private final SelectSetting targets = new SelectSetting("Targets", "Which blocks turn to glass when you look at them.")
            .value("Any block", "Containers", "Ores", "Interactables").selected("Any block")
            .visible(() -> page.isSelected("Target"));
    private final SliderSettings maxDistance = new SliderSettings("Max distance", "Blocks further than this stay normal.")
            .range(1f, 8f).setValue(6f).visible(() -> page.isSelected("Target"));
    private final SliderSettings glideTime = new SliderSettings("Glide time", "Seconds the glass takes to glide to a new block.")
            .range(0f, 0.6f).setValue(0.18f).visible(() -> page.isSelected("Target"));
    private final SliderSettings fadeTime = new SliderSettings("Fade time", "Seconds to fade in or out.")
            .range(0.05f, 0.6f).setValue(0.15f).visible(() -> page.isSelected("Target"));

    private final SelectSetting style = new SelectSetting("Style", "Kind of glass.")
            .value("Frosted", "Crystal", "Liquid", "Ice").selected("Crystal")
            .visible(() -> page.isSelected("Glass"));
    private final SliderSettings styleStrength = new SliderSettings("Style strength", "How strong the crystal, liquid or ice effect is.")
            .range(0f, 1.5f).setValue(0.7f).visible(() -> page.isSelected("Glass") && !style.isSelected("Frosted"));
    private final BooleanSetting blur = new BooleanSetting("Blur", "Blurs what is behind the glass.")
            .setValue(true).visible(() -> page.isSelected("Glass"));
    private final SliderSettings blurRadius = new SliderSettings("Blur radius", "Size of the blur.")
            .range(1f, 5f).setValue(2.5f).visible(() -> page.isSelected("Glass") && blur.isValue());
    private final SliderSettings blurQuality = new SliderSettings("Blur quality", "Blur passes. More is smoother but heavier.")
            .range(1, 5).setValue(3f).visible(() -> page.isSelected("Glass") && blur.isValue());
    private final SliderSettings saturation = new SliderSettings("Saturation", "0 is grey glass, 1 is natural, 2 is vivid.")
            .range(0f, 2f).setValue(1.1f).visible(() -> page.isSelected("Glass"));
    private final BooleanSetting tint = new BooleanSetting("Tint", "Colours the glass.")
            .setValue(false).visible(() -> page.isSelected("Glass"));
    private final SliderSettings tintStrength = new SliderSettings("Tint strength", "How strongly the glass is coloured.")
            .range(0f, 0.6f).setValue(0.2f).visible(() -> page.isSelected("Glass") && tint.isValue());
    private final ColorSetting tintColor = new ColorSetting("Tint colour", "Colour of the glass.")
            .value(0xFF00E5FF).visible(() -> page.isSelected("Glass") && tint.isValue());
    private final SliderSettings softness = new SliderSettings("Edge softness", "Rounds off the glass silhouette (pixels).")
            .range(0f, 24f).setValue(10f).visible(() -> page.isSelected("Glass"));
    private final SliderSettings refraction = new SliderSettings("Refraction", "How much the glass bends the world near its edges.")
            .range(0f, 30f).setValue(7f).visible(() -> page.isSelected("Glass"));
    private final SliderSettings mist = new SliderSettings("Mist", "Wisps of haze rising off the glass. 0 is off.")
            .range(0f, 1f).setValue(0f).visible(() -> page.isSelected("Glass"));

    private final BooleanSetting edgeGlow = new BooleanSetting("Edge glow", "Glowing rim around the glass.")
            .setValue(true).visible(() -> page.isSelected("Rim"));
    private final SelectSetting glowSide = new SelectSetting("Glow side", "Where the rim glows.")
            .value("Outside", "Inside", "Both").selected("Both").visible(() -> page.isSelected("Rim") && edgeGlow.isValue());
    private final SliderSettings glowStrength = new SliderSettings("Glow strength", "Brightness and spread of the rim.")
            .range(0f, 1f).setValue(0.3f).visible(() -> page.isSelected("Rim") && edgeGlow.isValue());
    private final FxColorMode glowColor = new FxColorMode("Glow colour", "Theme", 0xFFFFFFFF, 0xFF7C3AED,
            () -> page.isSelected("Rim") && edgeGlow.isValue());
    private final BooleanSetting shimmer = new BooleanSetting("Shimmer", "A light line sweeping across the glass.")
            .setValue(true).visible(() -> page.isSelected("Rim") && edgeGlow.isValue());
    private final SliderSettings shimmerWidth = new SliderSettings("Shimmer width", "Thickness of the shimmer line.")
            .range(0.01f, 0.15f).setValue(0.04f).visible(() -> page.isSelected("Rim") && edgeGlow.isValue() && shimmer.isValue());
    private final SliderSettings shimmerPeriod = new SliderSettings("Shimmer period", "Seconds between two sweeps.")
            .range(1f, 15f).setValue(4f).visible(() -> page.isSelected("Rim") && edgeGlow.isValue() && shimmer.isValue());

    private final LookedBlock looked = new LookedBlock();
    private final ModuleFade fade = new ModuleFade(this, 0.25f);
    private final GlassBlockMask mask = new GlassBlockMask();
    private final FadeOutDriver fadeOut = FadeOutDriver.world(this::draw);

    public GlassBlock() {
        super("GlassBlock", "Turns the block you look at into frosted, crystal, liquid or icy glass", ModuleCategory.RENDER);
        settings(page,
                targets, maxDistance, glideTime, fadeTime,
                style, styleStrength, blur, blurRadius, blurQuality, saturation, tint, tintStrength, tintColor,
                softness, refraction, mist,
                edgeGlow, glowSide, glowStrength, glowColor.mode, glowColor.first, glowColor.second,
                shimmer, shimmerWidth, shimmerPeriod);
    }

    @Override
    public void activate() {
        fadeOut.stop();
        looked.reset();
        GlassBlockRenderer.getInstance().invalidate();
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
        boolean alive = moduleFade > 0.004f;
        if (mc.world == null || mc.player == null) return alive;
        looked.update(this::matches, maxDistance.getValue(), glideTime.getValue(), fadeTime.getValue());
        float alpha = moduleFade * looked.presence();
        if (alpha > 0.01f && !looked.boxes().isEmpty()) {
            GlassBlockRenderer renderer = GlassBlockRenderer.getInstance();
            applySettings(renderer);
            if (renderer.captureBefore()) {
                mask.draw(e, looked.origin(), looked.boxes(), alpha);
                renderer.captureAfter();
                renderer.render();
            }
        }
        if (!alive) GlassBlockRenderer.getInstance().invalidate();
        return alive;
    }

    private void applySettings(GlassBlockRenderer r) {
        r.blurEnabled = blur.isValue();
        r.blurRadius = blurRadius.getValue();
        r.blurIterations = blurQuality.getInt();
        boolean tinted = tint.isValue();
        r.look = new GlassBlockComposite.Look(saturation.getValue(), true,
                tinted ? tintColor.getColor() : 0, tinted ? tintStrength.getValue() : 0f,
                softness.getValue(), refraction.getValue(), 18f,
                mist.getValue(), 6f, 0.25f, 40f,
                GlassBlockComposite.styleId(style.getSelected()), styleStrength.getValue());
        r.outlineEnabled = edgeGlow.isValue();
        r.outlineGlow = glowStrength.getValue() * 20f;
        r.glowMode = switch (glowSide.getSelected()) {
            case "Outside" -> 0;
            case "Inside" -> 1;
            default -> 2;
        };
        r.outlineColor = glowColor.get(0);
        r.outline().setShimmer(shimmer.isValue(), shimmerWidth.getValue(), shimmerPeriod.getValue());
    }

    private boolean matches(BlockPos pos, BlockState state) {
        return switch (targets.getSelected()) {
            case "Containers" -> {
                BlockEntity be = mc.world.getBlockEntity(pos);
                yield be instanceof Inventory || be instanceof EnderChestBlockEntity;
            }
            case "Ores" -> {
                String path = Registries.BLOCK.getId(state.getBlock()).getPath();
                yield path.endsWith("_ore") || path.equals("ancient_debris");
            }
            case "Interactables" -> state.isIn(BlockTags.DOORS) || state.isIn(BlockTags.TRAPDOORS)
                    || state.isIn(BlockTags.BUTTONS) || state.isIn(BlockTags.FENCE_GATES)
                    || state.isIn(BlockTags.ANVIL) || state.isIn(BlockTags.BEDS)
                    || Registries.BLOCK.getId(state.getBlock()).getPath().equals("lever")
                    || mc.world.getBlockEntity(pos) != null;
            default -> true;
        };
    }
}
