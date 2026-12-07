package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.modules.impl.render.shaderesp.EspTargets;
import amberware.modules.impl.render.shaderesp.ShaderEspPipeline;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

public class ShaderEsp extends ModuleStructure {
    private static ShaderEsp instance;

    public static ShaderEsp getInstance() {
        return instance;
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Targets", "Colour", "Fill", "Glow & rim", "Effects");

    private final BooleanSetting self = new BooleanSetting("Self", "Highlight yourself (visible in third person).")
            .setValue(false).visible(() -> page.isSelected("Targets"));
    private final BooleanSetting players = new BooleanSetting("Players", "Highlight other players.")
            .setValue(true).visible(() -> page.isSelected("Targets"));
    private final SelectSetting playerFilter = new SelectSetting("Player filter", "Which players get highlighted.")
            .value("Everyone", "Enemies only", "Friends only")
            .visible(() -> page.isSelected("Targets") && players.isValue());
    private final BooleanSetting ignoreNaked = new BooleanSetting("Ignore naked", "Skip players wearing no armour.")
            .setValue(false).visible(() -> page.isSelected("Targets") && players.isValue());
    private final BooleanSetting hostiles = new BooleanSetting("Hostile mobs", "Highlight monsters.")
            .setValue(true).visible(() -> page.isSelected("Targets"));
    private final BooleanSetting passives = new BooleanSetting("Passive mobs", "Highlight animals and villagers.")
            .setValue(false).visible(() -> page.isSelected("Targets"));
    private final BooleanSetting items = new BooleanSetting("Items", "Highlight dropped items.")
            .setValue(false).visible(() -> page.isSelected("Targets"));
    private final SliderSettings range = new SliderSettings("Range", "Maximum distance in blocks. 0 = no limit.")
            .range(0, 256).setValue(96f).visible(() -> page.isSelected("Targets"));
    private final SelectSetting quality = new SelectSetting("Quality", "Glow blur quality. Low is cheapest.")
            .value("Low", "Medium", "High").selected("High").visible(() -> page.isSelected("Targets"));

    private final SelectSetting colourBy = new SelectSetting("Colour by",
            "Theme = one colour for everything. Type = players, friends, monsters, animals and items each get a colour. "
                    + "Health = green when healthy, red when low. Distance = shifts as targets get closer.")
            .value("Theme", "Type", "Health", "Distance").visible(() -> page.isSelected("Colour"));
    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFFFF4D55, 0xFFFFB347,
            () -> page.isSelected("Colour") && colourBy.isSelected("Theme"));
    private final BooleanSetting friendColor = new BooleanSetting("Friend colour", "Draw friends in their own colour.")
            .setValue(true).visible(() -> page.isSelected("Colour") && colourBy.isSelected("Theme"));
    private final ColorSetting friendTint = new ColorSetting("Friend tint", "Colour used for friends.")
            .value(0xFF55FF8A).visible(() -> page.isSelected("Colour")
                    && (colourBy.isSelected("Type") || colourBy.isSelected("Theme") && friendColor.isValue()));
    private final ColorSetting playerTint = new ColorSetting("Player tint", "Colour of other players.")
            .value(0xFFFF5A6E).visible(() -> page.isSelected("Colour") && colourBy.isSelected("Type"));
    private final ColorSetting hostileTint = new ColorSetting("Monster tint", "Colour of monsters.")
            .value(0xFFFF9F43).visible(() -> page.isSelected("Colour") && colourBy.isSelected("Type"));
    private final ColorSetting passiveTint = new ColorSetting("Animal tint", "Colour of animals and villagers.")
            .value(0xFF6BCBFF).visible(() -> page.isSelected("Colour") && colourBy.isSelected("Type"));
    private final ColorSetting itemTint = new ColorSetting("Item tint", "Colour of dropped items.")
            .value(0xFFF5E663).visible(() -> page.isSelected("Colour") && colourBy.isSelected("Type"));
    private final ColorSetting lowTint = new ColorSetting("Low / near", "Health mode: colour at low health. Distance mode: colour up close.")
            .value(0xFFFF3B3B).visible(() -> page.isSelected("Colour") && (colourBy.isSelected("Health") || colourBy.isSelected("Distance")));
    private final ColorSetting highTint = new ColorSetting("High / far", "Health mode: colour at full health. Distance mode: colour far away.")
            .value(0xFF4CFF7A).visible(() -> page.isSelected("Colour") && (colourBy.isSelected("Health") || colourBy.isSelected("Distance")));
    private final SliderSettings saturation = new SliderSettings("Saturation", "0 = greyscale, above 1 = extra vivid.")
            .range(0f, 2f).setValue(1.15f).visible(() -> page.isSelected("Colour"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "Overall strength of the effect.")
            .range(0.05f, 1f).setValue(1f).visible(() -> page.isSelected("Colour"));

    private final SelectSetting fillStyle = new SelectSetting("Fill style",
            "Solid tint, a two-colour Gradient, sliding Stripes, Halftone dots or a Scan band running down the body.")
            .value("None", "Solid", "Gradient", "Stripes", "Halftone", "Scan").selected("Solid")
            .visible(() -> page.isSelected("Fill"));
    private final SliderSettings fillOpacity = new SliderSettings("Fill opacity", "Strength of the inside tint.")
            .range(0f, 1.5f).setValue(0.4f).visible(() -> page.isSelected("Fill") && !fillStyle.isSelected("None"));
    private final SliderSettings innerGlow = new SliderSettings("Inner glow", "Extra light towards the edges inside.")
            .range(0f, 2f).setValue(0.6f).visible(() -> page.isSelected("Fill") && !fillStyle.isSelected("None"));
    private final ColorSetting gradientEnd = new ColorSetting("Gradient end", "Bottom colour of the Gradient fill.")
            .value(0xFF7C3AED).visible(() -> page.isSelected("Fill") && fillStyle.isSelected("Gradient"));
    private final SliderSettings patternScale = new SliderSettings("Pattern scale", "Size of stripes and dots.")
            .range(0.4f, 3f).setValue(1f).visible(() -> page.isSelected("Fill")
                    && (fillStyle.isSelected("Stripes") || fillStyle.isSelected("Halftone")));
    private final SliderSettings patternSpeed = new SliderSettings("Pattern speed", "How fast stripes, scan and gradient move.")
            .range(0f, 3f).setValue(1f).visible(() -> page.isSelected("Fill")
                    && (fillStyle.isSelected("Stripes") || fillStyle.isSelected("Scan") || fillStyle.isSelected("Gradient")));

    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft halo around the silhouette.")
            .setValue(true).visible(() -> page.isSelected("Glow & rim"));
    private final SliderSettings glowRadius = new SliderSettings("Glow radius", "How far the halo spreads.")
            .range(0f, 1f).setValue(0.55f).visible(() -> page.isSelected("Glow & rim") && glow.isValue());
    private final SliderSettings glowStrength = new SliderSettings("Glow strength", "Brightness of the halo.")
            .range(0f, 4f).setValue(1.6f).visible(() -> page.isSelected("Glow & rim") && glow.isValue());
    private final SliderSettings glowFalloff = new SliderSettings("Glow falloff", "Higher = the halo fades faster.")
            .range(0.2f, 4f).setValue(1.1f).visible(() -> page.isSelected("Glow & rim") && glow.isValue());
    private final BooleanSetting outline = new BooleanSetting("Outline", "Sharp rim along the silhouette.")
            .setValue(true).visible(() -> page.isSelected("Glow & rim"));
    private final SelectSetting outlineSide = new SelectSetting("Outline side", "Draw the rim outside, inside or on both sides.")
            .value("Outside", "Inside", "Both").visible(() -> page.isSelected("Glow & rim") && outline.isValue());
    private final SliderSettings outlineWidth = new SliderSettings("Outline width", "Rim thickness in pixels.")
            .range(1, 5).setValue(2f).visible(() -> page.isSelected("Glow & rim") && outline.isValue());
    private final SliderSettings outlineStrength = new SliderSettings("Outline strength", "Rim brightness.")
            .range(0f, 3f).setValue(1.8f).visible(() -> page.isSelected("Glow & rim") && outline.isValue());
    private final SliderSettings outlineWhite = new SliderSettings("Outline whiteness", "Blends the rim towards white.")
            .range(0f, 1f).setValue(0.45f).visible(() -> page.isSelected("Glow & rim") && outline.isValue());

    private final BooleanSetting pulse = new BooleanSetting("Pulse", "Breathing brightness.")
            .setValue(false).visible(() -> page.isSelected("Effects"));
    private final SliderSettings pulseSpeed = new SliderSettings("Pulse speed", "Pulses per second.")
            .range(0.1f, 5f).setValue(1f).visible(() -> page.isSelected("Effects") && pulse.isValue());
    private final SliderSettings pulseAmount = new SliderSettings("Pulse amount", "How strong the pulse is.")
            .range(0f, 1f).setValue(0.3f).visible(() -> page.isSelected("Effects") && pulse.isValue());
    private final BooleanSetting shimmer = new BooleanSetting("Shimmer", "A light sweep running down the screen.")
            .setValue(false).visible(() -> page.isSelected("Effects"));
    private final SliderSettings shimmerWidth = new SliderSettings("Shimmer width", "Width of the sweep.")
            .range(0.01f, 0.15f).setValue(0.04f).visible(() -> page.isSelected("Effects") && shimmer.isValue());
    private final SliderSettings shimmerPeriod = new SliderSettings("Shimmer period", "Seconds per sweep.")
            .range(1f, 15f).setValue(5f).visible(() -> page.isSelected("Effects") && shimmer.isValue());
    private final SliderSettings shimmerBrightness = new SliderSettings("Shimmer brightness", "Brightness of the sweep.")
            .range(0f, 2f).setValue(0.8f).visible(() -> page.isSelected("Effects") && shimmer.isValue());
    private final SliderSettings fadeIn = new SliderSettings("Fade in", "Seconds the effect takes to fade in when you turn it on.")
            .range(0f, 2f).setValue(0.4f).visible(() -> page.isSelected("Effects"));

    private final EspTargets targets = new EspTargets();
    private final ShaderEspPipeline pipeline = new ShaderEspPipeline();
    private final ShaderEspPipeline.Params params = new ShaderEspPipeline.Params();
    private final FxAnimation appear = new FxAnimation();

    public ShaderEsp() {
        super("ShaderESP", "Shader glow, patterned fill and rim around entities", ModuleCategory.RENDER);
        instance = this;
        settings(page, self, players, playerFilter, ignoreNaked, hostiles, passives, items, range, quality,
                colourBy, color.mode, color.first, color.second, friendColor, friendTint, playerTint, hostileTint,
                passiveTint, itemTint, lowTint, highTint, saturation, opacity,
                fillStyle, fillOpacity, innerGlow, gradientEnd, patternScale, patternSpeed,
                glow, glowRadius, glowStrength, glowFalloff, outline, outlineSide, outlineWidth, outlineStrength, outlineWhite,
                pulse, pulseSpeed, pulseAmount, shimmer, shimmerWidth, shimmerPeriod, shimmerBrightness, fadeIn);
    }

    public static boolean active() {
        ShaderEsp esp = getInstance();
        return esp != null && esp.isState() && !esp.targets.isEmpty();
    }

    public static boolean isTarget(Entity entity) {
        ShaderEsp esp = getInstance();
        return esp != null && esp.targets.contains(entity);
    }

    public static int maskColor(Entity entity) {
        ShaderEsp esp = getInstance();
        return esp == null ? EspTargets.MASK_PLAIN : esp.targets.maskOf(entity);
    }

    @Override
    public void activate() {
        appear.set(0);
        appear.run(1, Math.max(0.001f, fadeIn.getValue()), FxEasing.SINE_OUT);
    }

    @Override
    public void deactivate() {
        targets.clear();
        pipeline.close();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        targets.clear();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        targets.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        targets.clear();
        if (mc.world == null || mc.player == null) return;
        double maxSq = range.getValue() <= 0 ? Double.MAX_VALUE : range.getValue() * range.getValue();
        for (Entity entity : mc.world.getEntities()) {
            double distSq = entity.squaredDistanceTo(mc.player);
            if (distSq <= maxSq && wanted(entity)) targets.put(entity, maskFor(entity, Math.sqrt(distSq)));
        }
    }

    private boolean wanted(Entity entity) {
        if (entity instanceof ClientPlayerEntity) return entity == mc.player && self.isValue();
        if (entity instanceof PlayerEntity p) {
            if (!players.isValue()) return false;
            if (ignoreNaked.isValue() && !hasArmor(p)) return false;
            boolean friend = FriendUtils.isFriend(p);
            return switch (playerFilter.getSelected()) {
                case "Enemies only" -> !friend;
                case "Friends only" -> friend;
                default -> true;
            };
        }
        if (entity instanceof Monster) return hostiles.isValue();
        if (entity instanceof LivingEntity) return passives.isValue();
        return entity instanceof ItemEntity && items.isValue();
    }

    private int maskFor(Entity entity, double distance) {
        boolean friend = entity instanceof PlayerEntity && entity != mc.player && FriendUtils.isFriend(entity);
        return switch (colourBy.getSelected()) {
            case "Type" -> {
                if (friend || entity == mc.player) yield friendTint.getColor();
                if (entity instanceof PlayerEntity) yield playerTint.getColor();
                if (entity instanceof Monster) yield hostileTint.getColor();
                if (entity instanceof LivingEntity) yield passiveTint.getColor();
                yield itemTint.getColor();
            }
            case "Health" -> {
                float k = entity instanceof LivingEntity living && living.getMaxHealth() > 0
                        ? Math.min(1f, living.getHealth() / living.getMaxHealth()) : 1f;
                yield FxColor.overCol(lowTint.getColor(), highTint.getColor(), k);
            }
            case "Distance" -> {
                float max = range.getValue() <= 0 ? 64f : range.getValue();
                yield FxColor.overCol(lowTint.getColor(), highTint.getColor(), (float) Math.min(1.0, distance / max));
            }
            default -> friend && friendColor.isValue() ? EspTargets.MASK_FRIEND : EspTargets.MASK_PLAIN;
        };
    }

    private static boolean hasArmor(PlayerEntity p) {
        return !p.getEquippedStack(EquipmentSlot.HEAD).isEmpty() || !p.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
                || !p.getEquippedStack(EquipmentSlot.LEGS).isEmpty() || !p.getEquippedStack(EquipmentSlot.FEET).isEmpty();
    }

    public void renderComposite(Framebuffer outlineBuffer) {
        if (mc.world == null || mc.player == null || targets.isEmpty() || outlineBuffer == null) return;
        Framebuffer main = mc.getFramebuffer();
        if (main == null || main.getColorAttachmentView() == null || outlineBuffer.getColorAttachmentView() == null) return;
        appear.update();
        fillParams();
        pipeline.render(outlineBuffer.getColorAttachmentView(), main.getColorAttachmentView(), main.textureWidth, main.textureHeight, params);
    }

    private void fillParams() {
        ShaderEspPipeline.Params p = params;
        p.color = color.get(0);
        p.secondColor = gradientEnd.getColor();
        p.entityColours = !colourBy.isSelected("Theme");
        p.friendEnabled = friendColor.isValue();
        p.friendColor = friendTint.getColor();
        p.opacity = opacity.getValue() * appear.get();
        p.saturation = saturation.getValue();
        p.maxLevels = quality.isSelected("Low") ? 2 : quality.isSelected("Medium") ? 3 : 5;
        p.glowEnabled = glow.isValue();
        p.glowRadius = glowRadius.getValue();
        p.glowStrength = glowStrength.getValue();
        p.glowFalloff = glowFalloff.getValue();
        p.fillEnabled = !fillStyle.isSelected("None");
        p.fillStyle = Math.max(0, fillStyle.getList().indexOf(fillStyle.getSelected()));
        p.fillOpacity = fillOpacity.getValue();
        p.innerGlow = innerGlow.getValue();
        p.patternScale = patternScale.getValue();
        p.patternSpeed = patternSpeed.getValue();
        p.outlineEnabled = outline.isValue();
        p.outlineMode = outlineSide.isSelected("Inside") ? 1 : outlineSide.isSelected("Both") ? 2 : 0;
        p.outlineWidth = quality.isSelected("Low") ? Math.min(2, outlineWidth.getInt()) : outlineWidth.getInt();
        p.outlineStrength = outlineStrength.getValue();
        p.outlineWhite = outlineWhite.getValue();
        p.pulseEnabled = pulse.isValue();
        p.pulseSpeed = pulseSpeed.getValue();
        p.pulseAmount = pulseAmount.getValue();
        p.shimmerEnabled = shimmer.isValue();
        p.shimmerWidth = shimmerWidth.getValue();
        p.shimmerPeriodSec = shimmerPeriod.getValue();
        p.shimmerBrightness = shimmerBrightness.getValue();
    }
}
