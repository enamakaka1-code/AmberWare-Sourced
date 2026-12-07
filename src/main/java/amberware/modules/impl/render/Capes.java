package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.capes.CapeArt;
import amberware.modules.impl.render.capes.CapeDesigns;
import amberware.modules.impl.render.capes.CapePalette;
import amberware.modules.impl.render.capes.CapeRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.modules.module.setting.implement.TextSetting;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.Instance;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Random;
import java.util.stream.Stream;

public class Capes extends ModuleStructure {
    public static Capes getInstance() {
        return Instance.get(Capes.class);
    }

    private static final Identifier CAPE_TEXTURE = Identifier.of("amberware", "dynamic/cape");
    private static final Identifier ELYTRA_TEXTURE = Identifier.of("amberware", "dynamic/cape_elytra");
    private static final AssetInfo.TextureAssetInfo ELYTRA_ASSET = new AssetInfo.TextureAssetInfo(ELYTRA_TEXTURE, ELYTRA_TEXTURE);

    private static final String[] PRESETS = {
            "Phoenix", "Abyss", "Celestial", "Cyberpunk", "Blossom", "Thunder God", "Retrowave", "Deep Sea",
            "Glitch Ghost", "Royal Guard", "Toxic Leak", "Classic AmberWare"
    };

    private final SelectSetting page = new SelectSetting("Page", "Which group of cape settings is shown below.")
            .value("Design", "Colours", "Effects", "Emblem", "Players");

    private final SelectSetting design = new SelectSetting("Design",
            "The animated pattern on the cape. Classic is the original AmberWare cape; Custom Image uses a "
                    + "PNG or GIF from your capes folder.")
            .value(CapeDesigns.names())
            .selected("Galaxy")
            .visible(() -> page.isSelected("Design"));

    private final SliderSettings speed = new SliderSettings("Animation speed", "How fast the design moves. 0 freezes it.")
            .range(0f, 3f).setValue(1f)
            .visible(() -> page.isSelected("Design"));

    private final SliderSettings patternScale = new SliderSettings("Pattern scale", "Zooms the design in or out.")
            .range(0.4f, 2.5f).setValue(1f)
            .visible(() -> page.isSelected("Design") && !isImageDesign());

    private final SelectSetting shape = new SelectSetting("Shape", "Cut of the cape's bottom edge.")
            .value("Classic", "Rounded", "Pointed", "Swallowtail", "Tattered", "Scalloped", "Tassels", "Shredded")
            .visible(() -> page.isSelected("Design"));

    private final SelectSetting resolution = new SelectSetting("Resolution",
            "Texture detail. Ultra is razor sharp but costs a little more CPU on the painter thread.")
            .value("Low", "Medium", "High", "Ultra")
            .selected("High")
            .visible(() -> page.isSelected("Design"));

    private final SliderSettings fps = new SliderSettings("Animation FPS", "How many times per second the texture is repainted.")
            .range(10, 60).setValue(30f)
            .visible(() -> page.isSelected("Design"));

    private final TextSetting imageFile = new TextSetting("Image file",
            "File name inside .minecraft/AmberWare/capes. PNG, JPG or animated GIF. Minecraft cape files "
                    + "(64x32 layout) are cropped automatically.")
            .visible(() -> page.isSelected("Design") && design.isSelected("Custom Image"));

    private final ButtonSetting nextImage = new ButtonSetting("Next image", "Cycles through the images in your capes folder.")
            .setButtonName("Next")
            .visible(() -> page.isSelected("Design") && design.isSelected("Custom Image"));

    private final ButtonSetting openFolder = new ButtonSetting("Capes folder", "Opens the folder custom cape images go in.")
            .setButtonName("Open")
            .visible(() -> page.isSelected("Design") && design.isSelected("Custom Image"));

    private final SelectSetting preset = new SelectSetting("Preset", "A ready-made look. Press Apply to load it.")
            .value(PRESETS)
            .visible(() -> page.isSelected("Design"));

    private final ButtonSetting applyPreset = new ButtonSetting("Apply preset", "Loads the preset above into every page.")
            .setButtonName("Apply")
            .visible(() -> page.isSelected("Design"));

    private final ButtonSetting randomize = new ButtonSetting("Randomize", "Rolls a random design, palette, shape and effects.")
            .setButtonName("Roll")
            .visible(() -> page.isSelected("Design"));

    private final SelectSetting palette = new SelectSetting("Palette",
            "Colours the design is drawn with. Client follows your ClickGUI theme.")
            .value(CapePalette.NAMES)
            .visible(() -> page.isSelected("Colours"));

    private final ColorSetting colorBackground = new ColorSetting("Background", "Darkest colour of the custom palette.")
            .value(0xFF0B0716)
            .visible(() -> page.isSelected("Colours") && palette.isSelected("Custom"));

    private final ColorSetting colorPrimary = new ColorSetting("Primary", "Main colour of the custom palette.")
            .value(0xFFF59E0B)
            .visible(() -> page.isSelected("Colours") && palette.isSelected("Custom"));

    private final ColorSetting colorSecondary = new ColorSetting("Secondary", "Second colour of the custom palette.")
            .value(0xFF7C3AED)
            .visible(() -> page.isSelected("Colours") && palette.isSelected("Custom"));

    private final ColorSetting colorHighlight = new ColorSetting("Highlight", "Brightest colour of the custom palette.")
            .value(0xFFFFF1C2)
            .visible(() -> page.isSelected("Colours") && palette.isSelected("Custom"));

    private final SliderSettings hueShift = new SliderSettings("Hue shift", "Rotates every palette colour around the colour wheel.")
            .range(0f, 1f).setValue(0f)
            .visible(() -> page.isSelected("Colours"));

    private final SliderSettings colourCycle = new SliderSettings("Colour cycle", "Slowly rotates the hue over time. 0 is off.")
            .range(0f, 3f).setValue(0f)
            .visible(() -> page.isSelected("Colours"));

    private final SliderSettings chromaSaturation = new SliderSettings("Chroma saturation", "How vivid the Chroma rainbow is.")
            .range(0.2f, 1f).setValue(0.85f)
            .visible(() -> page.isSelected("Colours") && design.isSelected("Chroma"));

    private final SliderSettings brightness = new SliderSettings("Brightness", "Overall brightness of the cape.")
            .range(0.5f, 1.6f).setValue(1f)
            .visible(() -> page.isSelected("Colours"));

    private final SliderSettings saturation = new SliderSettings("Saturation", "0 is greyscale, above 1 is extra vivid.")
            .range(0f, 1.6f).setValue(1f)
            .visible(() -> page.isSelected("Colours"));

    private final SelectSetting lining = new SelectSetting("Lining", "What the inside of the cape looks like.")
            .value("Darker", "Same", "Palette", "Solid")
            .visible(() -> page.isSelected("Colours"));

    private final ColorSetting liningColor = new ColorSetting("Lining colour", "Colour of a Solid lining.")
            .value(0xFF1A1020)
            .visible(() -> page.isSelected("Colours") && lining.isSelected("Solid"));

    private final MultiSelectSetting overlays = new MultiSelectSetting("Overlays", "Extra effects layered on top of the design.")
            .value("Shimmer", "Sparkles", "Vignette", "Pulse", "Scanlines", "Hologram", "Glitch", "Pixelate", "Grain")
            .selected("Shimmer", "Vignette")
            .visible(() -> page.isSelected("Effects"));

    private final SelectSetting border = new SelectSetting("Border", "A trim around the edge of the cape.")
            .value("Off", "Solid", "Glow", "Chase", "Rainbow")
            .selected("Glow")
            .visible(() -> page.isSelected("Effects"));

    private final SliderSettings borderWidth = new SliderSettings("Border width", "Thickness of the trim.")
            .range(0.5f, 4f).setValue(1.2f)
            .visible(() -> page.isSelected("Effects") && !border.isSelected("Off"));

    private final BooleanSetting borderPalette = new BooleanSetting("Border uses palette", "Colours the trim with the palette highlight.")
            .setValue(true)
            .visible(() -> page.isSelected("Effects") && (border.isSelected("Solid") || border.isSelected("Glow")));

    private final ColorSetting borderColor = new ColorSetting("Border colour", "Trim colour when it doesn't follow the palette.")
            .value(0xFFFFD27A)
            .visible(() -> page.isSelected("Effects") && (border.isSelected("Solid") || border.isSelected("Glow"))
                    && !borderPalette.isValue());

    private final BooleanSetting emissive = new BooleanSetting("Fullbright", "Ignores world lighting, so the cape is never dark.")
            .setValue(false)
            .visible(() -> page.isSelected("Effects"));

    private final SliderSettings opacity = new SliderSettings("Opacity", "Below 1 the cape turns see-through.")
            .range(0.2f, 1f).setValue(1f)
            .visible(() -> page.isSelected("Effects"));

    private final SelectSetting particles = new SelectSetting("Trail", "Particles shed by your cape. Auto picks ones matching the design.")
            .value("Off", "Auto", "Palette dust", "Embers", "Sparks", "Stars", "Snow", "Hearts", "Souls", "Petals", "Enchant")
            .visible(() -> page.isSelected("Effects"));

    private final SliderSettings particleDensity = new SliderSettings("Trail density", "How many particles the trail spawns.")
            .range(0.1f, 3f).setValue(1f)
            .visible(() -> page.isSelected("Effects") && !particles.isSelected("Off"));

    private final BooleanSetting trailWhileMoving = new BooleanSetting("Trail only when moving", "Stops the trail while you stand still.")
            .setValue(true)
            .visible(() -> page.isSelected("Effects") && !particles.isSelected("Off"));

    private final BooleanSetting trailFirstPerson = new BooleanSetting("Trail in first person", "Also spawns the trail when you can't see your cape.")
            .setValue(false)
            .visible(() -> page.isSelected("Effects") && !particles.isSelected("Off"));

    private final SelectSetting emblem = new SelectSetting("Emblem", "A logo or text printed on the cape.")
            .value("None", "AmberWare", "Star", "Text")
            .selected("AmberWare")
            .visible(() -> page.isSelected("Emblem"));

    private final TextSetting emblemText = new TextSetting("Emblem text", "What the Text emblem says.")
            .setText("AmberWare").setMax(20)
            .visible(() -> page.isSelected("Emblem") && emblem.isSelected("Text"));

    private final SelectSetting emblemStyle = new SelectSetting("Emblem style",
            "Cutout punches the emblem through the cape so you can see through it.")
            .value("Solid", "Glow", "Outline", "Engraved", "Cutout", "Rainbow")
            .selected("Glow")
            .visible(() -> page.isSelected("Emblem") && !emblem.isSelected("None"));

    private final SelectSetting emblemPosition = new SelectSetting("Emblem position", "Where on the cape the emblem sits.")
            .value("Top", "Center", "Bottom")
            .selected("Center")
            .visible(() -> page.isSelected("Emblem") && !emblem.isSelected("None"));

    private final SliderSettings emblemSize = new SliderSettings("Emblem size", "Size of the emblem.")
            .range(0.4f, 1.6f).setValue(1f)
            .visible(() -> page.isSelected("Emblem") && !emblem.isSelected("None"));

    private final BooleanSetting emblemVertical = new BooleanSetting("Vertical text", "Runs text down the cape like the original AmberWare cape.")
            .setValue(true)
            .visible(() -> page.isSelected("Emblem") && (emblem.isSelected("AmberWare") || emblem.isSelected("Text")));

    private final BooleanSetting emblemPalette = new BooleanSetting("Emblem uses palette", "Colours the emblem with the palette highlight.")
            .setValue(true)
            .visible(() -> page.isSelected("Emblem") && !emblem.isSelected("None") && !emblemStyle.isSelected("Rainbow"));

    private final ColorSetting emblemColor = new ColorSetting("Emblem colour", "Emblem colour when it doesn't follow the palette.")
            .value(0xFFFFFFFF)
            .visible(() -> page.isSelected("Emblem") && !emblem.isSelected("None") && !emblemStyle.isSelected("Rainbow")
                    && !emblemPalette.isValue());

    private final MultiSelectSetting showOn = new MultiSelectSetting("Show on", "Who wears the cape on your screen. Only you can see it.")
            .value("Self", "Friends", "Everyone")
            .selected("Self")
            .visible(() -> page.isSelected("Players"));

    private final BooleanSetting elytraSkin = new BooleanSetting("Elytra skin", "Paints the design onto elytra too.")
            .setValue(true)
            .visible(() -> page.isSelected("Players"));

    private final ButtonSetting preview = new ButtonSetting("Preview", "Switches to the back camera so you can look at your cape.")
            .setButtonName("Toggle")
            .visible(() -> page.isSelected("Players"));

    private final CapeArt art = new CapeArt();
    private final Set<Integer> wearers = new HashSet<>();
    private final Random random = new Random();
    private NativeImageBackedTexture capeTexture;
    private NativeImageBackedTexture elytraTexture;
    private boolean capeReady;
    private boolean elytraReady;
    private long ticks;
    private Perspective previewReturn;

    public Capes() {
        super("Capes", "Animated custom capes", ModuleCategory.RENDER);
        nextImage.setRunnable(this::cycleImage);
        openFolder.setRunnable(() -> Util.getOperatingSystem().open(capesFolder().toFile()));
        applyPreset.setRunnable(() -> applyPreset(preset.getSelected()));
        randomize.setRunnable(this::randomize);
        preview.setRunnable(this::togglePreview);
        imageFile.setText("");
        settings(page,
                design, speed, patternScale, shape, resolution, fps, imageFile, nextImage, openFolder, preset, applyPreset, randomize,
                palette, colorBackground, colorPrimary, colorSecondary, colorHighlight, hueShift, colourCycle, chromaSaturation,
                brightness, saturation, lining, liningColor,
                overlays, border, borderWidth, borderPalette, borderColor, emissive, opacity,
                particles, particleDensity, trailWhileMoving, trailFirstPerson,
                emblem, emblemText, emblemStyle, emblemPosition, emblemSize, emblemVertical, emblemPalette, emblemColor,
                showOn, elytraSkin, preview);
        this.setState(true);
    }

    @Override
    public void activate() {
        art.start();
    }

    @Override
    public void deactivate() {
        art.stop();
        wearers.clear();
        capeReady = elytraReady = false;
    }

    private boolean isImageDesign() {
        return design.isSelected("Classic") || design.isSelected("Custom Image");
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.world == null || mc.player == null) return;
        art.start();
        art.setConfig(snapshot());
        ticks++;

        wearers.clear();
        for (AbstractClientPlayerEntity player : mc.world.getPlayers()) {
            if (wears(player)) wearers.add(player.getId());
        }
        if (wearers.contains(mc.player.getId())) spawnTrail();
        art.setPaused(!capeOnScreen());
    }

    private boolean capeOnScreen() {
        if (!capeReady) return true;
        for (int id : wearers) {
            if (id != mc.player.getId()) return true;
        }
        if (!wearers.contains(mc.player.getId())) return false;
        return mc.currentScreen != null || !mc.options.getPerspective().isFirstPerson();
    }

    private boolean wears(PlayerEntity player) {
        if (player == mc.player) return showOn.isSelected("Self");
        if (showOn.isSelected("Everyone")) return true;
        return showOn.isSelected("Friends") && FriendUtils.isFriend(player);
    }

    private CapeArt.Config snapshot() {
        int w = switch (resolution.getSelected()) {
            case "Low" -> 60;
            case "Medium" -> 100;
            case "Ultra" -> 240;
            default -> 160;
        };
        String file = imageFile.getText();
        Path image = file == null || file.isBlank() ? null : capesFolder().resolve(file).normalize();
        return new CapeArt.Config(
                design.getSelected(), speed.getValue(), patternScale.getValue(), shape.getSelected(),
                paletteColors(), hueShift.getValue(), colourCycle.getValue(), chromaSaturation.getValue(),
                brightness.getValue(), saturation.getValue(),
                List.copyOf(overlays.getSelected()),
                border.getSelected(), borderWidth.getValue(), borderColor.getColor(), borderPalette.isValue(),
                emblem.getSelected(), emblemStyle.getSelected(), emblemText.getText(), emblemPosition.getSelected(),
                emblemSize.getValue(), emblemVertical.isValue(), emblemColor.getColor(), emblemPalette.isValue(),
                lining.getSelected(), liningColor.getColor(),
                w, Math.round(w * 1.6f), fps.getInt(), elytraSkin.isValue(), image);
    }

    private int[] paletteColors() {
        int[] out = new int[4];
        String name = palette.getSelected();
        if (name.equals("Custom")) {
            out[0] = colorBackground.getColor() & 0xFFFFFF;
            out[1] = colorPrimary.getColor() & 0xFFFFFF;
            out[2] = colorSecondary.getColor() & 0xFFFFFF;
            out[3] = colorHighlight.getColor() & 0xFFFFFF;
        } else if (!CapePalette.preset(name, out)) {
            ColorTheme theme = ColorTheme.getActive();
            CapePalette.fromAccent(theme.accent, theme.secondaryAccent, out);
        }
        return out;
    }

    private void spawnTrail() {
        String mode = particles.getSelected();
        if (mode.equals("Off")) return;
        if (!trailFirstPerson.isValue() && mc.options.getPerspective().isFirstPerson()) return;
        double speedSq = mc.player.getVelocity().horizontalLengthSquared();
        if (trailWhileMoving.isValue() && speedSq < 0.002 && mc.player.isOnGround()) return;

        float rate = particleDensity.getValue() * (speedSq > 0.02 ? 1.6f : 0.8f);
        int count = (int) rate + (random.nextFloat() < rate % 1f ? 1 : 0);
        if (mode.equals("Auto")) mode = autoTrail();
        int[] pal = paletteColors();
        double yaw = Math.toRadians(mc.player.bodyYaw);
        double sideX = Math.cos(yaw), sideZ = Math.sin(yaw);
        double backX = Math.sin(yaw), backZ = -Math.cos(yaw);
        for (int k = 0; k < count; k++) {
            double side = (random.nextDouble() - 0.5) * 0.55;
            double back = 0.2 + random.nextDouble() * 0.25;
            double x = mc.player.getX() + backX * back + sideX * side;
            double y = mc.player.getY() + 0.5 + random.nextDouble() * 0.85;
            double z = mc.player.getZ() + backZ * back + sideZ * side;
            ParticleEffect effect = switch (mode) {
                case "Embers" -> ParticleTypes.SMALL_FLAME;
                case "Sparks" -> ParticleTypes.ELECTRIC_SPARK;
                case "Stars" -> ParticleTypes.END_ROD;
                case "Snow" -> ParticleTypes.SNOWFLAKE;
                case "Hearts" -> ParticleTypes.HEART;
                case "Souls" -> random.nextBoolean() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SOUL;
                case "Petals" -> ParticleTypes.CHERRY_LEAVES;
                case "Enchant" -> ParticleTypes.ENCHANT;
                default -> new DustParticleEffect(pal[1 + random.nextInt(3)], 0.6f + random.nextFloat() * 0.6f);
            };
            double drift = mode.equals("Stars") || mode.equals("Sparks") ? 0.02 : 0.005;
            mc.world.addParticleClient(effect, x, y, z,
                    (random.nextDouble() - 0.5) * drift, mode.equals("Embers") ? 0.02 : (random.nextDouble() - 0.5) * drift,
                    (random.nextDouble() - 0.5) * drift);
        }
    }

    private String autoTrail() {
        return switch (design.getSelected()) {
            case "Flames", "Lava Lamp" -> "Embers";
            case "Galaxy", "Warp", "Black Hole", "Aurora", "Synthwave" -> "Stars";
            case "Storm", "Circuit" -> "Sparks";
            case "Sakura" -> "Petals";
            default -> "Palette dust";
        };
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        uploadTextures();
    }

    private void uploadTextures() {
        CapeArt.Output out = art.take();
        if (out == null) return;
        int tw = out.textureWidth, th = out.textureHeight;
        if (capeTexture == null || capeTexture.getImage() == null
                || capeTexture.getImage().getWidth() != tw || capeTexture.getImage().getHeight() != th) {
            capeTexture = new NativeImageBackedTexture(() -> "amberware cape", new NativeImage(tw, th, false));
            mc.getTextureManager().registerTexture(CAPE_TEXTURE, capeTexture);
        }
        copy(out.cape, capeTexture.getImage(), tw, th);
        capeTexture.upload();
        capeReady = true;

        if (out.hasElytra) {
            if (elytraTexture == null || elytraTexture.getImage() == null
                    || elytraTexture.getImage().getWidth() != out.elytraWidth) {
                elytraTexture = new NativeImageBackedTexture(() -> "amberware cape elytra",
                        new NativeImage(out.elytraWidth, out.elytraHeight, false));
                mc.getTextureManager().registerTexture(ELYTRA_TEXTURE, elytraTexture);
            }
            copy(out.elytra, elytraTexture.getImage(), out.elytraWidth, out.elytraHeight);
            elytraTexture.upload();
            elytraReady = true;
        }
        art.recycle(out);
    }

    private static void copy(int[] src, NativeImage dst, int w, int h) {
        long ptr = dst.imageId();
        if (dst.getFormat() == NativeImage.Format.RGBA && ptr != 0L && dst.getWidth() == w && dst.getHeight() >= h) {
            int n = w * h;
            for (int i = 0; i < n; i++) {
                int c = src[i];
                org.lwjgl.system.MemoryUtil.memPutInt(ptr + 4L * i, c & 0xFF00FF00 | (c >> 16 & 0xFF) | (c & 0xFF) << 16);
            }
            return;
        }
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) dst.setColorArgb(x, y, src[row + x]);
        }
    }

    public boolean wears(int entityId) {
        return isState() && capeReady && wearers.contains(entityId);
    }

    public CapeRenderer.Style style() {
        return new CapeRenderer.Style(CAPE_TEXTURE, opacity.getValue(), emissive.isValue());
    }

    public void applyElytra(PlayerLikeEntity entity, PlayerEntityRenderState state) {
        if (!isState() || !elytraReady || !elytraSkin.isValue()) return;
        if (!(entity instanceof PlayerEntity player) || !wearers.contains(player.getId())) return;
        SkinTextures old = state.skinTextures;
        state.skinTextures = new SkinTextures(old.body(), old.cape(), ELYTRA_ASSET, old.model(), old.secure());
    }

    private Path capesFolder() {
        Path dir = mc.runDirectory.toPath().resolve("AmberWare").resolve("capes");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        return dir;
    }

    private void cycleImage() {
        List<String> files = new ArrayList<>();
        try (Stream<Path> list = Files.list(capesFolder())) {
            list.map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase().matches(".*\\.(png|gif|jpe?g)$"))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(files::add);
        } catch (Exception ignored) {
        }
        if (files.isEmpty()) {
            imageFile.setText("");
            return;
        }
        int at = files.indexOf(imageFile.getText());
        imageFile.setText(files.get((at + 1) % files.size()));
    }

    private void togglePreview() {
        if (mc.options.getPerspective() == Perspective.THIRD_PERSON_BACK && previewReturn != null) {
            mc.options.setPerspective(previewReturn);
            previewReturn = null;
        } else {
            previewReturn = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        }
    }

    private void randomize() {
        String[] designs = Arrays.stream(CapeDesigns.names())
                .filter(n -> !n.equals("Classic") && !n.equals("Custom Image")).toArray(String[]::new);
        design.setSelected(pick(designs));
        palette.setSelected(pick(Arrays.copyOf(CapePalette.NAMES, CapePalette.NAMES.length - 1)));
        shape.setSelected(pick(shape.getList().toArray(new String[0])));
        border.setSelected(pick(border.getList().toArray(new String[0])));
        hueShift.setValue(random.nextFloat() < 0.3f ? random.nextFloat() : 0f);
        List<String> fx = new ArrayList<>(List.of("Shimmer", "Sparkles", "Vignette", "Pulse", "Scanlines", "Grain"));
        java.util.Collections.shuffle(fx, random);
        overlays.setSelected(new ArrayList<>(fx.subList(0, random.nextInt(3))));
        emblem.setSelected(pick(new String[]{"None", "AmberWare", "Star"}));
        emblemStyle.setSelected(pick(new String[]{"Solid", "Glow", "Outline", "Engraved", "Rainbow"}));
        emissive.setValue(random.nextBoolean());
        particles.setSelected(random.nextBoolean() ? "Auto" : "Off");
    }

    private String pick(String[] options) {
        return options[random.nextInt(options.length)];
    }

    private void applyPreset(String name) {
        switch (name) {
            case "Phoenix" -> look("Flames", "Inferno", "Swallowtail", "Glow", "Star", "Glow", 0.6f, "Embers", "Shimmer");
            case "Abyss" -> look("Black Hole", "Royal", "Tattered", "Off", "None", "Solid", 0.45f, "Souls", "Vignette");
            case "Celestial" -> look("Galaxy", "Midnight", "Classic", "Chase", "Star", "Glow", 0.4f, "Stars", "Sparkles", "Shimmer");
            case "Cyberpunk" -> look("Circuit", "Toxic", "Classic", "Solid", "Text", "Glow", 0.5f, "Sparks", "Scanlines", "Glitch");
            case "Blossom" -> look("Sakura", "Sakura", "Scalloped", "Solid", "None", "Solid", 0.15f, "Petals", "Shimmer");
            case "Thunder God" -> look("Storm", "Frost", "Shredded", "Glow", "AmberWare", "Engraved", 0.5f, "Sparks", "Vignette");
            case "Retrowave" -> look("Synthwave", "Vaporwave", "Pointed", "Rainbow", "None", "Solid", 0.35f, "Off", "Scanlines");
            case "Deep Sea" -> look("Ocean", "Ocean", "Rounded", "Glow", "None", "Solid", 0.25f, "Palette dust", "Vignette", "Shimmer");
            case "Glitch Ghost" -> look("Matrix", "Toxic", "Tattered", "Off", "AmberWare", "Cutout", 0.6f, "Palette dust", "Hologram", "Glitch");
            case "Royal Guard" -> look("Liquid", "Royal", "Tassels", "Solid", "Star", "Solid", 0.2f, "Off", "Shimmer", "Vignette");
            case "Toxic Leak" -> look("Lava Lamp", "Toxic", "Pointed", "Glow", "None", "Solid", 0.5f, "Palette dust", "Pulse");
            default -> look("Classic", "Amber", "Classic", "Off", "None", "Solid", 0f, "Off");
        }
    }

    private void look(String design, String palette, String shape, String border, String emblem, String emblemStyle,
                      float glow, String trail, String... overlays) {
        this.design.setSelected(design);
        this.palette.setSelected(palette);
        this.shape.setSelected(shape);
        this.border.setSelected(border);
        this.emblem.setSelected(emblem);
        this.emblemStyle.setSelected(emblemStyle);
        this.emissive.setValue(glow >= 0.4f);
        this.particles.setSelected(trail);
        this.overlays.setSelected(new ArrayList<>(List.of(overlays)));
        this.hueShift.setValue(0f);
        this.colourCycle.setValue(0f);
        if (emblem.equals("Text") && (emblemText.getText() == null || emblemText.getText().isBlank())) emblemText.setText("AmberWare");
    }
}
