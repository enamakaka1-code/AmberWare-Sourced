package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.modules.impl.render.worldlyrics.KineticScene;
import amberware.modules.impl.render.worldlyrics.LineScene;
import amberware.modules.impl.render.worldlyrics.LyricLook;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.Instance;
import amberware.util.sounds.Mp3Player;
import amberware.util.sounds.media.ExternalMediaPoller;
import amberware.util.sounds.media.LyricsService;
import amberware.util.sounds.media.SyncedLyrics;
import net.minecraft.util.math.MathHelper;

public class WorldLyrics extends ModuleStructure {
    public static WorldLyrics getInstance() {
        return Instance.get(WorldLyrics.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Style", "Glow", "Colours", "Placement");

    private final SelectSetting mode = new SelectSetting("Mode",
            "Kinetic: single words pop up around you in the world as they're sung. "
                    + "Line: the whole line floats in front of you and fills in word by word.")
            .value("Kinetic", "Line")
            .visible(() -> page.isSelected("Style"));

    private final SelectSetting font = new SelectSetting("Font",
            "Wide: big extended capitals. Tech: thin and square. Round: heavy and round. Client: AmberWare's font.")
            .value("Wide", "Tech", "Round", "Client")
            .visible(() -> page.isSelected("Style"));

    private final SliderSettings size = new SliderSettings("Size", "How big the words are.")
            .range(0.4f, 3f).setValue(1.2f)
            .visible(() -> page.isSelected("Style"));

    private final BooleanSetting capitals = new BooleanSetting("Capitals", "Write everything in capital letters.")
            .setValue(true)
            .visible(() -> page.isSelected("Style"));

    private final SliderSettings spacing = new SliderSettings("Letter spacing", "Extra space between letters.")
            .range(0f, 0.5f).setValue(0.06f)
            .visible(() -> page.isSelected("Style"));

    private final SelectSetting reveal = new SelectSetting("Words appear",
            "Type: letter by letter as the word is sung. Fade: the whole word fades in. Pop: letters pop in.")
            .value("Type", "Fade", "Pop")
            .visible(() -> page.isSelected("Style") && mode.isSelected("Kinetic"));

    private final SliderSettings together = new SliderSettings("Words together",
            "How many words share one spot. 1 = every word gets its own spot.")
            .range(1, 4).setValue(1f)
            .visible(() -> page.isSelected("Style") && mode.isSelected("Kinetic"));

    private final SliderSettings onScreen = new SliderSettings("Words on screen", "Most word spots visible at once.")
            .range(1, 5).setValue(2f)
            .visible(() -> page.isSelected("Style") && mode.isSelected("Kinetic"));

    private final SliderSettings stay = new SliderSettings("Stay time",
            "Seconds a word stays after the next one appears, before it fades away.")
            .range(0.1f, 2.5f).setValue(0.55f)
            .visible(() -> page.isSelected("Style") && mode.isSelected("Kinetic"));

    private final SliderSettings grow = new SliderSettings("Held words grow",
            "Long held words slowly get bigger while they're sung. 0 = off.")
            .range(0f, 1f).setValue(0.6f)
            .visible(() -> page.isSelected("Style") && mode.isSelected("Kinetic"));

    private final BooleanSetting nextLine = new BooleanSetting("Show next line", "The upcoming line shows small underneath.")
            .setValue(true)
            .visible(() -> page.isSelected("Style") && mode.isSelected("Line"));

    private final SliderSettings timing = new SliderSettings("Timing",
            "Shifts the lyrics in milliseconds. Words too early: raise it. Words too late: lower it.")
            .range(-2000, 2000).setValue(0f)
            .visible(() -> page.isSelected("Style"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "A soft glow around the word being sung.")
            .setValue(true)
            .visible(() -> page.isSelected("Glow"));

    private final SliderSettings glowStrength = new SliderSettings("Strength", "How bright the glow is.")
            .range(0f, 2.5f).setValue(0.8f)
            .visible(() -> page.isSelected("Glow") && glow.isValue());

    private final SliderSettings glowSize = new SliderSettings("Spread", "How far the glow reaches around the word.")
            .range(0.6f, 2f).setValue(1.1f)
            .visible(() -> page.isSelected("Glow") && glow.isValue());

    private final BooleanSetting flash = new BooleanSetting("Flash", "The glow flashes brighter the moment a word is sung.")
            .setValue(true)
            .visible(() -> page.isSelected("Glow") && glow.isValue());

    private final BooleanSetting pulse = new BooleanSetting("Pulse", "The glow breathes gently while a word is held.")
            .setValue(true)
            .visible(() -> page.isSelected("Glow") && glow.isValue());

    private final BooleanSetting glowSung = new BooleanSetting("Glow sung words",
            "Words that were already sung keep a faint glow too.")
            .setValue(false)
            .visible(() -> page.isSelected("Glow") && glow.isValue());

    private final SelectSetting textColour = new SelectSetting("Text colour",
            "Album: taken from the song's cover. Theme: your ClickGUI colour. Custom: the colour below.")
            .value("White", "Album", "Theme", "Custom")
            .visible(() -> page.isSelected("Colours"));

    private final ColorSetting customText = new ColorSetting("Custom text", "Text colour when Text colour is Custom.")
            .value(0xFFFFFFFF)
            .visible(() -> page.isSelected("Colours") && textColour.isSelected("Custom"));

    private final SelectSetting glowColour = new SelectSetting("Glow colour", "Colour of the glow.")
            .value("Same as text", "Album", "Theme", "Custom")
            .visible(() -> page.isSelected("Colours"));

    private final ColorSetting customGlow = new ColorSetting("Custom glow", "Glow colour when Glow colour is Custom.")
            .value(0xFFA855F7)
            .visible(() -> page.isSelected("Colours") && glowColour.isSelected("Custom"));

    private final BooleanSetting dimSung = new BooleanSetting("Grey out sung words",
            "Words that were already sung turn grey, so the current one stands out.")
            .setValue(true)
            .visible(() -> page.isSelected("Colours"));

    private final ColorSetting sungColour = new ColorSetting("Sung word colour", "Colour of words that were already sung.")
            .value(0xFF8C8C8C)
            .visible(() -> page.isSelected("Colours") && dimSung.isValue());

    private final SliderSettings opacity = new SliderSettings("Opacity", "How see-through the lyrics are.")
            .range(0.1f, 1f).setValue(1f)
            .visible(() -> page.isSelected("Colours"));

    private final SliderSettings minDistance = new SliderSettings("Closest", "Nearest a word appears, in blocks.")
            .range(1.5f, 16f).setValue(2.5f)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Kinetic"));

    private final SliderSettings maxDistance = new SliderSettings("Furthest", "Furthest a word appears, in blocks.")
            .range(2f, 24f).setValue(5.5f)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Kinetic"));

    private final SliderSettings spread = new SliderSettings("Spread",
            "How much of your screen width words can land on. 1 = edge to edge.")
            .range(0.15f, 1f).setValue(0.85f)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Kinetic"));

    private final BooleanSetting terrain = new BooleanSetting("Stand on the ground",
            "Words sit a little above the ground where they appear, following hills and drops. "
                    + "Off: they float at eye height.")
            .setValue(true)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Kinetic"));

    private final SliderSettings height = new SliderSettings("Height", "Moves the words up or down, in blocks.")
            .range(-1.5f, 3f).setValue(0f)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Kinetic"));

    private final SliderSettings lineDistance = new SliderSettings("Distance", "How far in front of you the line floats.")
            .range(1.5f, 12f).setValue(4f)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Line"));

    private final SliderSettings lineHeight = new SliderSettings("Line height", "Moves the line up or down, in blocks.")
            .range(-2f, 3f).setValue(0f)
            .visible(() -> page.isSelected("Placement") && mode.isSelected("Line"));

    private final KineticScene kinetic = new KineticScene();
    private final LineScene line = new LineScene();
    private long lastFrame;

    public WorldLyrics() {
        super("WorldLyrics", "Lyrics of the song you're playing, out in the world", ModuleCategory.RENDER);
        settings(page,
                mode, font, size, capitals, spacing, reveal, together, onScreen, stay, grow, nextLine, timing,
                glow, glowStrength, glowSize, flash, pulse, glowSung,
                textColour, customText, glowColour, customGlow, dimSung, sungColour, opacity,
                minDistance, maxDistance, spread, terrain, height, lineDistance, lineHeight);
    }

    @Override
    public void deactivate() {
        kinetic.reset();
        line.reset();
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        long now = System.nanoTime();
        float dt = lastFrame == 0L ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (mc.player == null || mc.world == null) return;

        String title;
        String artist;
        long progress, duration;
        boolean playing;
        if (Mp3Player.isRunning()) {
            title = "Blue Bands";
            artist = "Weiland";
            duration = 159720;
            progress = MathHelper.clamp(Mp3Player.getPosition(), 0, duration);
            playing = true;
        } else {
            playing = ExternalMediaPoller.isPlaying();
            if (!playing) {
                kinetic.reset();
                line.reset();
                return;
            }
            title = ExternalMediaPoller.getTrack();
            artist = ExternalMediaPoller.getArtist();
            progress = Math.max(0, ExternalMediaPoller.getProgressMs());
            duration = Math.max(0, ExternalMediaPoller.getDurationMs());
        }
        LyricsService.request(title, artist, duration);
        SyncedLyrics lyrics = LyricsService.current();
        long time = progress - (long) timing.getValue();
        LyricLook look = look();
        if (mode.isSelected("Line")) {
            kinetic.reset();
            line.render(lyrics, time, look, dt);
        } else {
            line.reset();
            kinetic.render(lyrics, time, look);
        }
    }

    private LyricLook look() {
        int text = colour(textColour.getSelected(), customText.getColor(), 0xFFFFFFFF);
        int glowRgb = glowColour.isSelected("Same as text") ? text : colour(glowColour.getSelected(), customGlow.getColor(), text);
        return new LyricLook(font.getSelected(), size.getValue(), capitals.isValue(), spacing.getValue(),
                reveal.getSelected(), grow.getValue(), together.getInt(), onScreen.getInt(), stay.getValue(),
                glow.isValue(), glowStrength.getValue(), glowSize.getValue(), flash.isValue(), pulse.isValue(), glowSung.isValue(),
                text, glowRgb, dimSung.isValue(), sungColour.getColor() | 0xFF000000, opacity.getValue(),
                minDistance.getValue(), maxDistance.getValue(), spread.getValue(), height.getValue(), terrain.isValue(),
                lineDistance.getValue(), lineHeight.getValue(), nextLine.isValue());
    }

    private static int colour(String choice, int custom, int fallback) {
        return switch (choice) {
            case "Album" -> {
                MusicGUI music = Instance.get(MusicGUI.class);
                yield music != null ? music.accent() : ColorTheme.getActive().accent.getRGB() | 0xFF000000;
            }
            case "Theme" -> ColorTheme.getActive().accent.getRGB() | 0xFF000000;
            case "Custom" -> custom | 0xFF000000;
            case "White" -> 0xFFFFFFFF;
            default -> fallback;
        };
    }
}
