package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.modules.impl.render.music.HudCanvas;
import amberware.modules.impl.render.music.LyricsView;
import amberware.modules.module.setting.Setting;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.sounds.Mp3Player;
import amberware.util.sounds.media.ExternalMediaPoller;
import amberware.util.sounds.media.LyricsService;
import amberware.util.sounds.media.SyncedLyrics;
import cc.monolith.AtlasClient.spotify.SpotifyPlayback;
import cc.monolith.AtlasClient.spotify.SpotifyService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static amberware.modules.impl.render.music.HudCanvas.lerpColor;
import static amberware.modules.impl.render.music.HudCanvas.withAlpha;

public class MusicGUI extends ModuleStructure {
    private static final Identifier MP3_COVER = Identifier.of("amberware", "textures/menu/music_cover.png");
    private static final String MP3_TITLE = "Blue Bands";
    private static final String MP3_ARTIST = "Weiland";
    private static final int MP3_DURATION_MS = 159720;

    private static final float TITLE_SIZE = 9f;
    private static final float ARTIST_SIZE = 7f;
    private static final float TIME_SIZE = 5.6f;
    private static final float SNAP = 6f;
    private static final float MARGIN = 6f;

    private enum CoverPos { LEFT, RIGHT, TOP, HIDDEN }

    private enum Progress { BAR, EDGE, HIDDEN }

    private enum LyricsMode { OFF, LINE, SCROLL }

    private record Spec(float width, CoverPos cover, float coverSize, boolean title, boolean artist,
                        Progress progress, boolean times, LyricsMode lyrics, int lyricLines, boolean inlineLyrics,
                        boolean centered, float radius, float pad) {
    }

    private static final Spec CARD = new Spec(204f, CoverPos.LEFT, 44f, true, true, Progress.BAR, true,
            LyricsMode.LINE, 2, false, false, 9f, 7f);
    private static final Spec COMPACT = new Spec(176f, CoverPos.LEFT, 26f, true, true, Progress.EDGE, false,
            LyricsMode.LINE, 1, true, false, 7f, 5f);
    private static final Spec STAGE = new Spec(232f, CoverPos.LEFT, 38f, true, true, Progress.EDGE, false,
            LyricsMode.SCROLL, 5, false, false, 11f, 9f);

    private record Track(String title, String artist, long progressMs, long durationMs, boolean playing, String key) {
    }

    public SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Panel", "Lyrics", "Look");

    public SelectSetting layout = new SelectSetting("Layout",
            "Card = cover, title, progress bar and the current lyric underneath. "
                    + "Compact = one slim row; the lyric replaces the artist while someone sings. "
                    + "Stage = big scrolling lyrics with the sung line in the middle. "
                    + "Custom = build your own with the options below. Open chat to drag the HUD anywhere.")
            .value("Card", "Compact", "Stage", "Custom")
            .selected("Card");

    public SliderSettings scale = new SliderSettings("Scale",
            "Size of the whole HUD. 1 = normal.")
            .range(0.5f, 2.0f)
            .setValue(1.0f);

    public SliderSettings width = new SliderSettings("Width",
            "How wide the HUD is. Lyrics wrap to fit it.")
            .range(120, 340)
            .setValue(204)
            .visible(this::isCustom);

    public SelectSetting coverPosition = new SelectSetting("Cover",
            "Where the album cover goes. Top = big cover above the title, like a poster.")
            .value("Left", "Right", "Top", "Hidden")
            .selected("Left")
            .visible(this::isCustom);

    public SliderSettings coverSize = new SliderSettings("Cover size",
            "Size of the album cover.")
            .range(16, 120)
            .setValue(44)
            .visible(() -> isCustom() && !coverPosition.isSelected("Hidden"));

    public BooleanSetting showTitle = new BooleanSetting("Show title", "Show the song name.")
            .setValue(true)
            .visible(this::isCustom);

    public BooleanSetting showArtist = new BooleanSetting("Show artist", "Show who made the song.")
            .setValue(true)
            .visible(this::isCustom);

    public SelectSetting progressStyle = new SelectSetting("Progress",
            "Bar = progress bar under the title. Thin edge = a thin line along the bottom of the HUD. "
                    + "Hidden = no progress at all.")
            .value("Bar", "Thin edge", "Hidden")
            .selected("Bar")
            .visible(this::isCustom);

    public BooleanSetting showTimes = new BooleanSetting("Show times",
            "Elapsed and total time under the progress bar.")
            .setValue(true)
            .visible(() -> isCustom() && progressStyle.isSelected("Bar"));

    public SelectSetting lyricsStyle = new SelectSetting("Lyrics style",
            "Current line = only the line being sung, swapping as the song goes. "
                    + "In place of artist = the lyric replaces the artist line while someone sings. "
                    + "Scrolling = several lines that scroll, with the sung line in the middle.")
            .value("Current line", "In place of artist", "Scrolling")
            .selected("Current line")
            .visible(this::isCustom);

    public SliderSettings lyricLines = new SliderSettings("Lyric lines",
            "How many lines of lyrics are visible at once.")
            .range(3, 11)
            .setValue(5)
            .visible(() -> isCustom() && lyricsStyle.isSelected("Scrolling"));

    public SelectSetting textAlign = new SelectSetting("Align",
            "Left or centred text. Centred looks best with Scrolling lyrics or a Top cover.")
            .value("Left", "Center")
            .selected("Left")
            .visible(this::isCustom);

    public SliderSettings cornerRadius = new SliderSettings("Corner radius",
            "How round the corners are. 0 = square.")
            .range(0f, 16f)
            .setValue(9f)
            .visible(this::isCustom);

    public SliderSettings padding = new SliderSettings("Padding",
            "Space between the edge of the HUD and what's inside.")
            .range(3f, 14f)
            .setValue(7f)
            .visible(this::isCustom);

    public BooleanSetting lyrics = new BooleanSetting("Lyrics",
            "Show lyrics for the song that's playing. They're looked up on lrclib.net (only the song name, "
                    + "artist and length are sent) and most songs are synced to the music.")
            .setValue(true);

    public SliderSettings lyricsSize = new SliderSettings("Lyrics size",
            "Text size of the lyrics.")
            .range(5f, 13f)
            .setValue(7.5f)
            .visible(() -> lyrics.isValue());

    public SelectSetting highlight = new SelectSetting("Highlight",
            "How words light up as they're sung. Sweep = each word fills left to right. Word = each word lights up "
                    + "the moment it's sung. Pop = like Word, with a little jump. Glow = Sweep with a glow behind the "
                    + "sung word. Off = plain lyrics.")
            .value("Sweep", "Word", "Pop", "Glow", "Off")
            .selected("Sweep")
            .visible(() -> lyrics.isValue());

    public SelectSetting hudFont = new SelectSetting("Lyrics font",
            "Font of the lyrics in the HUD. Wide = big extended capitals like the TikTok lyrics mod.")
            .value("Client", "Wide", "Tech", "Round")
            .selected("Client")
            .visible(() -> lyrics.isValue());

    public BooleanSetting wordSync = new BooleanSetting("Word sync",
            "Get word-by-word timing from NetEase Cloud Music, so every word lights up exactly when it's sung. "
                    + "Only the song name, artist and length are sent. Without it, word timing is estimated.")
            .setValue(true)
            .visible(() -> lyrics.isValue());

    public BooleanSetting gapDots = new BooleanSetting("Break dots",
            "Three dots fill up during instrumental breaks, counting down to the next line.")
            .setValue(true)
            .visible(() -> lyrics.isValue());

    public SliderSettings lyricsOffset = new SliderSettings("Lyrics timing",
            "Shifts the lyrics in milliseconds. If the words show up before they're sung, raise it; "
                    + "if they're late, lower it.")
            .range(-2000, 2000)
            .setValue(0)
            .visible(() -> lyrics.isValue());

    public BooleanSetting showHud = new BooleanSetting("Show HUD",
            "Turn off to only use world lyrics, without the music panel.")
            .setValue(true);

    public SelectSetting background = new SelectSetting("Background",
            "Glass = blurred, dark see-through panel. Solid = flat colour (Background colour). "
                    + "Album colour = tinted with the colours of the cover, changes every song. None = just the content.")
            .value("Glass", "Solid", "Album colour", "None")
            .selected("Glass");

    public SliderSettings opacity = new SliderSettings("Opacity",
            "How see-through the background is. 0 = invisible, 1 = fully solid.")
            .range(0f, 1f)
            .setValue(0.7f)
            .visible(() -> !background.isSelected("None"));

    public ColorSetting bgColor = new ColorSetting("Background colour", "Colour of the Solid background.")
            .value(0xFF14121C)
            .visible(() -> background.isSelected("Solid"));

    public SelectSetting accentSource = new SelectSetting("Accent",
            "Colour of the progress bar, karaoke fill and glow. Album = taken from the cover, so every song "
                    + "has its own colour. Theme = your ClickGUI theme. Custom = Accent colour below.")
            .value("Album", "Theme", "Custom")
            .selected("Album");

    public ColorSetting accentColor = new ColorSetting("Accent colour", "Used when Accent is set to Custom.")
            .value(0xFFA855F7)
            .visible(() -> accentSource.isSelected("Custom"));

    public ColorSetting textColor = new ColorSetting("Text colour", "Colour of the title and lyrics.")
            .value(0xFFFFFFFF);

    public BooleanSetting outline = new BooleanSetting("Outline", "A faint border around the HUD.")
            .setValue(true)
            .visible(() -> !background.isSelected("None"));

    public BooleanSetting glow = new BooleanSetting("Glow", "A soft glow in the accent colour around the HUD.")
            .setValue(false);

    public BooleanSetting hideWhenIdle = new BooleanSetting("Hide when idle",
            "Hide the HUD when nothing is playing. It still shows while chat is open so you can move it.")
            .setValue(false);

    public ButtonSetting resetPosition = new ButtonSetting("Position",
            "Puts the HUD back in the top left corner. To move it, open chat and drag it.")
            .setButtonName("Reset position");

    public SliderSettings xPos = new SliderSettings("X", "X position").range(0f, 4000f).setValue(10f)
            .visible(() -> false);
    public SliderSettings yPos = new SliderSettings("Y", "Y position").range(0f, 4000f).setValue(30f)
            .visible(() -> false);

    private final HudCanvas canvas = new HudCanvas();
    private final LyricsView lyricsView = new LyricsView();
    private final ExecutorService coverWorker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AmberWare-MusicCover");
        t.setDaemon(true);
        return t;
    });

    private Identifier cover;
    private Identifier previousCover;
    private long coverSwapNanos;
    private String coverKey = "";
    private byte[] coverBytes;
    private volatile int coverGeneration;
    private volatile int albumColor;

    private int shownAccent = 0xFFA855F7;
    private int shownAlbum = 0xFF2A2440;
    private float visibility;
    private float shownHeight = -1f;
    private long lastFrameNanos;

    private boolean dragging;
    private boolean mouseWasDown;
    private float dragOffsetX, dragOffsetY;
    private boolean snappedCentreX;

    public MusicGUI() {
        super("MusicGUI", ModuleCategory.RENDER);
        resetPosition.setRunnable(() -> {
            xPos.setValue(10f);
            yPos.setValue(30f);
        });
        onPage("Panel", layout, scale, width, coverPosition, coverSize, showTitle, showArtist, progressStyle, showTimes,
                textAlign, cornerRadius, padding, showHud, hideWhenIdle, resetPosition);
        onPage("Lyrics", lyrics, lyricsStyle, lyricLines, lyricsSize, highlight, hudFont, wordSync, gapDots, lyricsOffset);
        onPage("Look", background, opacity, bgColor, accentSource, accentColor, textColor, outline, glow);
        settings(page,
                layout, scale, width, coverPosition, coverSize, showTitle, showArtist, progressStyle, showTimes,
                textAlign, cornerRadius, padding, showHud, hideWhenIdle, resetPosition,
                lyrics, lyricsStyle, lyricLines, lyricsSize, highlight, hudFont, wordSync, gapDots, lyricsOffset,
                background, opacity, bgColor, accentSource, accentColor, textColor, outline, glow,
                xPos, yPos);
        ExternalMediaPoller.init();
        this.setState(true);
    }

    public int accent() {
        return shownAccent;
    }

    private boolean isCustom() {
        return layout.isSelected("Custom");
    }

    private void onPage(String name, Setting... list) {
        for (Setting setting : list) {
            java.util.function.Supplier<Boolean> own = setting.getVisible();
            setting.setVisible(() -> page.isSelected(name) && (own == null || own.get()));
        }
    }

    private static amberware.util.render.font.Font fontOf(String name) {
        return switch (name) {
            case "Wide" -> Fonts.WIDE;
            case "Tech" -> Fonts.TECH;
            case "Round" -> Fonts.ROUND;
            default -> Fonts.BOLD;
        };
    }

    private LyricsView.Highlight highlightMode() {
        return switch (highlight.getSelected()) {
            case "Word" -> LyricsView.Highlight.WORD;
            case "Pop" -> LyricsView.Highlight.POP;
            case "Glow" -> LyricsView.Highlight.GLOW;
            case "Off" -> LyricsView.Highlight.OFF;
            default -> LyricsView.Highlight.SWEEP;
        };
    }

    private Spec spec() {
        return switch (layout.getSelected()) {
            case "Compact" -> COMPACT;
            case "Stage" -> STAGE;
            case "Custom" -> {
                CoverPos coverPos = switch (coverPosition.getSelected()) {
                    case "Right" -> CoverPos.RIGHT;
                    case "Top" -> CoverPos.TOP;
                    case "Hidden" -> CoverPos.HIDDEN;
                    default -> CoverPos.LEFT;
                };
                Progress progress = switch (progressStyle.getSelected()) {
                    case "Thin edge" -> Progress.EDGE;
                    case "Hidden" -> Progress.HIDDEN;
                    default -> Progress.BAR;
                };
                boolean scrolling = lyricsStyle.isSelected("Scrolling");
                boolean inline = lyricsStyle.isSelected("In place of artist");
                yield new Spec(width.getValue(), coverPos, coverSize.getValue(), showTitle.isValue(),
                        showArtist.isValue() || inline, progress, showTimes.isValue(),
                        scrolling ? LyricsMode.SCROLL : LyricsMode.LINE,
                        scrolling ? lyricLines.getInt() : (inline ? 1 : 2), inline,
                        textAlign.isSelected("Center"), cornerRadius.getValue(), padding.getValue());
            }
            default -> CARD;
        };
    }

    @EventHandler
    public void onDraw(DrawEvent event) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastFrameNanos) / 1e9f);
        lastFrameNanos = now;

        boolean editing = mc.currentScreen instanceof ChatScreen;
        Track track = currentTrack();
        Spec spec = spec();
        boolean wantLyrics = lyrics.isValue() && spec.lyrics() != LyricsMode.OFF;
        LyricsService.wordSync = wordSync.isValue();

        if (wantLyrics && track != null) {
            LyricsService.request(track.title(), track.artist(), track.durationMs());
        }
        updateCover(track);

        LyricsView.setFont(fontOf(hudFont.getSelected()));

        boolean show = (track != null || !hideWhenIdle.isValue() || editing) && (showHud.isValue() || editing);
        visibility = approach(visibility, show ? 1f : 0f, dt * 6f);
        if (visibility < 0.01f) {
            dragging = false;
            mouseWasDown = false;
            return;
        }

        int targetAccent = switch (accentSource.getSelected()) {
            case "Theme" -> ColorTheme.getActive().accent.getRGB() | 0xFF000000;
            case "Custom" -> accentColor.getColor() | 0xFF000000;
            default -> albumColor != 0 ? albumColor : ColorTheme.getActive().accent.getRGB() | 0xFF000000;
        };
        float colourRate = Math.min(1f, dt * 3.5f);
        shownAccent = lerpColor(shownAccent, targetAccent, colourRate);
        shownAlbum = lerpColor(shownAlbum, albumColor != 0 ? albumColor : 0xFF2A2440, colourRate);

        draw(spec, track, wantLyrics && track != null, editing, dt);
    }

    private void draw(Spec spec, Track track, boolean showLyrics, boolean editing, float dt) {
        float z = scale.getValue();
        float pad = spec.pad();
        float w = spec.width();
        float alpha = visibility;

        SyncedLyrics lyricsData = showLyrics ? LyricsService.current() : null;
        LyricsService.Status status = showLyrics ? LyricsService.status() : LyricsService.Status.IDLE;
        boolean inlineLyric = showLyrics && spec.inlineLyrics() && LyricsView.hasLines(lyricsData);
        boolean lyricBlock = showLyrics && !spec.inlineLyrics();

        float textH = 0f;
        if (spec.title()) textH += 11f;
        if (spec.artist()) textH += 9f;
        boolean bar = spec.progress() == Progress.BAR && track != null;
        if (bar) textH += 7f + (spec.times() ? 7f : 0f);
        if (track == null) textH = 20f;

        float cs = spec.cover() == CoverPos.HIDDEN ? 0f : Math.min(spec.coverSize(), w - pad * 2f);
        float headerH;
        float textX, textW, textY, coverX, coverY;
        switch (spec.cover()) {
            case LEFT -> {
                headerH = Math.max(cs, textH);
                coverX = pad;
                coverY = pad + (headerH - cs) / 2f;
                textX = pad + cs + 7f;
                textW = w - pad * 2f - cs - 7f;
                textY = pad + (headerH - textH) / 2f;
            }
            case RIGHT -> {
                headerH = Math.max(cs, textH);
                coverX = w - pad - cs;
                coverY = pad + (headerH - cs) / 2f;
                textX = pad;
                textW = w - pad * 2f - cs - 7f;
                textY = pad + (headerH - textH) / 2f;
            }
            case TOP -> {
                headerH = cs + 6f + textH;
                coverX = spec.centered() ? (w - cs) / 2f : pad;
                coverY = pad;
                textX = pad;
                textW = w - pad * 2f;
                textY = pad + cs + 6f;
            }
            default -> {
                headerH = textH;
                coverX = coverY = 0f;
                textX = pad;
                textW = w - pad * 2f;
                textY = pad;
            }
        }

        float lyricSize = lyricsSize.getValue();
        float blockY = pad + headerH + 6f;
        float blockH = 0f;
        if (lyricBlock) {
            blockH = spec.lyrics() == LyricsMode.SCROLL
                    ? spec.lyricLines() * lyricSize * 1.62f
                    : spec.lyricLines() * lyricSize * 1.45f;
        }
        float h = lyricBlock ? blockY + blockH + pad : pad + headerH + pad;
        if (spec.progress() == Progress.EDGE) h += 1.5f;
        shownHeight = shownHeight < 0f || Math.abs(h - shownHeight) < 0.3f
                ? h : shownHeight + (h - shownHeight) * Math.min(1f, dt * 12f);
        float hh = shownHeight;

        float sw = Render2D.getFixedScaledWidth();
        float sh = Render2D.getFixedScaledHeight();
        float boxW = w * z, boxH = hh * z;
        handleDrag(editing, boxW, boxH, sw, sh);
        float x = MathHelper.clamp(xPos.getValue(), 0f, Math.max(0f, sw - boxW));
        float y = MathHelper.clamp(yPos.getValue(), 0f, Math.max(0f, sh - boxH));
        canvas.set(x, y, z);

        int text = textColor.getColor();
        int sub = withAlpha(text, 0.62f);
        int faint = withAlpha(text, 0.36f);
        float radius = spec.radius();

        if (glow.isValue()) {
            canvas.glow(0f, 0f, w, hh, radius, 10f, withAlpha(shownAccent, 0.32f * alpha));
        }
        drawBackground(w, hh, radius, alpha);

        if (cs > 0f) drawCover(coverX, coverY, cs, track, alpha);

        float cursor = textY;
        boolean centered = spec.centered();
        if (track == null) {
            SpotifyPlayback playback = SpotifyService.INSTANCE.playback();
            String head = idleTitle(playback);
            String detail = playback.artist() == null ? "" : playback.artist();
            drawTextLine(Fonts.BOLD, head, textX, cursor, textW, TITLE_SIZE, withAlpha(sub, alpha), centered);
            drawTextLine(Fonts.REGULAR, detail, textX, cursor + 11f, textW, ARTIST_SIZE - 0.6f,
                    withAlpha(faint, alpha), centered);
        } else {
            if (spec.title()) {
                drawTextLine(Fonts.BOLD, track.title(), textX, cursor, textW, TITLE_SIZE, withAlpha(text, alpha), centered);
                cursor += 11f;
            }
            if (spec.artist()) {
                long lyricTime = lyricTime(track);
                boolean drew = false;
                if (inlineLyric) {
                    drew = lyricsView.drawLine(canvas, lyricsData, status, lyricTime, track.durationMs(),
                            textX, cursor - 1f, textW, 9f, ARTIST_SIZE + 0.4f, 1, lyricStyle(text, centered, alpha));
                }
                if (!drew) {
                    String artist = track.artist() + (track.playing() ? "" : "  ·  paused");
                    drawTextLine(Fonts.REGULAR, artist, textX, cursor, textW, ARTIST_SIZE, withAlpha(sub, alpha), centered);
                }
                cursor += 9f;
            }
            if (bar) {
                drawProgressBar(track, textX, cursor + 3f, textW, spec.times(), sub, alpha);
            }
        }

        if (lyricBlock && track != null) {
            long lyricTime = lyricTime(track);
            LyricsView.Style style = lyricStyle(text, spec.centered() || spec.lyrics() == LyricsMode.SCROLL, alpha);
            float lx = pad, lw = w - pad * 2f;
            if (spec.lyrics() == LyricsMode.SCROLL) {
                lyricsView.drawScroll(canvas, lyricsData, status, lyricTime, track.durationMs(),
                        lx, blockY, lw, blockH, lyricSize, style, dt);
            } else {
                lyricsView.drawLine(canvas, lyricsData, status, lyricTime, track.durationMs(),
                        lx, blockY, lw, blockH, lyricSize, spec.lyricLines(), style);
            }
        }

        if (spec.progress() == Progress.EDGE && track != null && track.durationMs() > 0) {
            float inset = Math.max(radius * 0.7f, 3f);
            float ew = w - inset * 2f;
            float p = MathHelper.clamp(track.progressMs() / (float) track.durationMs(), 0f, 1f);
            canvas.rect(inset, hh - 2.6f, ew, 1.4f, withAlpha(0xFFFFFFFF, 0.14f * alpha), 0.7f);
            canvas.rect(inset, hh - 2.6f, ew * p, 1.4f, withAlpha(shownAccent, alpha), 0.7f);
        }

        if (editing) drawEditOverlay(w, hh, radius, sw, sh);
    }

    private void drawBackground(float w, float h, float radius, float alpha) {
        float a = opacity.getValue() * alpha;
        switch (background.getSelected()) {
            case "Solid" -> canvas.rect(0f, 0f, w, h, withAlpha(bgColor.getColor(), a), radius);
            case "Album colour" -> {
                canvas.blur(0f, 0f, w, h, 10f, radius, withAlpha(0xFF08070C, 0.45f * alpha));
                float[] hsb = Color.RGBtoHSB((shownAlbum >> 16) & 0xFF, (shownAlbum >> 8) & 0xFF, shownAlbum & 0xFF, null);
                float s = Math.min(hsb[1], 0.7f);
                int tl = (Color.HSBtoRGB(hsb[0], s, 0.30f) & 0xFFFFFF) | 0xFF000000;
                int tr = (Color.HSBtoRGB(hsb[0], s * 0.9f, 0.17f) & 0xFFFFFF) | 0xFF000000;
                int br = (Color.HSBtoRGB(hsb[0], s * 0.8f, 0.09f) & 0xFFFFFF) | 0xFF000000;
                int bl = (Color.HSBtoRGB(hsb[0], s * 0.9f, 0.18f) & 0xFFFFFF) | 0xFF000000;
                canvas.gradient(0f, 0f, w, h, new int[]{withAlpha(tl, a), withAlpha(tr, a), withAlpha(br, a), withAlpha(bl, a)}, radius);
            }
            case "None" -> {
                return;
            }
            default -> {
                canvas.blur(0f, 0f, w, h, 10f, radius, withAlpha(0xFF08070C, 0.55f * alpha));
                int top = withAlpha(0xFF141219, a);
                int bottom = withAlpha(0xFF0A090E, a);
                canvas.gradient(0f, 0f, w, h, new int[]{top, top, bottom, bottom}, radius);
            }
        }
        if (outline.isValue()) {
            canvas.outline(0f, 0f, w, h, 0.5f, withAlpha(0xFFFFFFFF, 0.1f * alpha), radius);
        }
    }

    private void drawCover(float x, float y, float size, Track track, float alpha) {
        float r = Math.min(6f, size * 0.16f);
        if (track == null || cover == null) {
            canvas.rect(x, y, size, size, withAlpha(0xFFFFFFFF, 0.08f * alpha), r);
            float gs = size * 0.42f;
            canvas.text(Fonts.BOLD, "♫", x + (size - canvas.width(Fonts.BOLD, "♫", gs)) / 2f,
                    y + (size - gs) / 2f, gs, withAlpha(0xFFFFFFFF, 0.35f * alpha));
            if (track == null) return;
        } else {
            float t = MathHelper.clamp((System.nanoTime() - coverSwapNanos) / 1e9f / 0.35f, 0f, 1f);
            if (previousCover != null && t < 1f) {
                canvas.texture(previousCover, x, y, size, size, withAlpha(0xFFFFFFFF, alpha), r);
            }
            canvas.texture(cover, x, y, size, size, withAlpha(0xFFFFFFFF, t * alpha), r);
            if (t >= 1f && previousCover != null) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(previousCover);
                previousCover = null;
            }
        }

        if (!track.playing()) {
            canvas.rect(x, y, size, size, withAlpha(0xFF000000, 0.45f * alpha), r);
            float bh = size * 0.3f, bw = Math.max(1.5f, size * 0.075f), gap = bw * 1.1f;
            float cx = x + size / 2f, cy = y + (size - bh) / 2f;
            canvas.rect(cx - gap / 2f - bw, cy, bw, bh, withAlpha(0xFFFFFFFF, 0.9f * alpha), bw / 2f);
            canvas.rect(cx + gap / 2f, cy, bw, bh, withAlpha(0xFFFFFFFF, 0.9f * alpha), bw / 2f);
        }
    }

    private void drawProgressBar(Track track, float x, float y, float w, boolean times, int sub, float alpha) {
        float p = track.durationMs() > 0 ? MathHelper.clamp(track.progressMs() / (float) track.durationMs(), 0f, 1f) : 0f;
        canvas.rect(x, y, w, 2.4f, withAlpha(0xFFFFFFFF, 0.15f * alpha), 1.2f);
        if (track.durationMs() > 0) {
            canvas.rect(x, y, w * p, 2.4f, withAlpha(shownAccent, alpha), 1.2f);
            if (w * p > 3f) {
                canvas.rect(x + w * p - 2.1f, y - 0.9f, 4.2f, 4.2f, withAlpha(0xFFFFFFFF, alpha), 2.1f);
            }
        } else if (track.playing()) {
            float pulse = (float) ((Math.sin(System.currentTimeMillis() / 800.0) + 1.0) / 2.0);
            canvas.rect(x + pulse * w * 0.7f, y, w * 0.3f, 2.4f, withAlpha(shownAccent, 0.8f * alpha), 1.2f);
        }
        if (times && track.durationMs() > 0) {
            String elapsed = formatTime(track.progressMs());
            String total = formatTime(track.durationMs());
            canvas.text(Fonts.REGULAR, elapsed, x, y + 5f, TIME_SIZE, withAlpha(sub, alpha));
            canvas.text(Fonts.REGULAR, total, x + w - canvas.width(Fonts.REGULAR, total, TIME_SIZE), y + 5f,
                    TIME_SIZE, withAlpha(sub, alpha));
        }
    }

    private void drawTextLine(amberware.util.render.font.Font font, String value, float x, float y, float w,
                              float size, int color, boolean centered) {
        String fitted = canvas.ellipsize(font, value, size, w);
        float tx = centered ? x + (w - canvas.width(font, fitted, size)) / 2f : x;
        canvas.text(font, fitted, tx, y, size, color);
    }

    private void drawEditOverlay(float w, float h, float radius, float sw, float sh) {
        float pulse = dragging ? 1f : 0.55f + 0.2f * (float) Math.sin(System.currentTimeMillis() / 300.0);
        canvas.outline(-2f, -2f, w + 4f, h + 4f, 0.8f, withAlpha(shownAccent, pulse), radius + 2f);
        if (!dragging) {
            String hint = "drag to move";
            canvas.text(Fonts.REGULAR, hint, (w - canvas.width(Fonts.REGULAR, hint, 5.5f)) / 2f, -9f, 5.5f,
                    withAlpha(0xFFFFFFFF, 0.6f));
        }
        if (dragging && snappedCentreX) {
            Render2D.rect(sw / 2f - 0.4f, 0f, 0.8f, sh, withAlpha(shownAccent, 0.5f));
        }
    }

    private LyricsView.Style lyricStyle(int text, boolean centered, float alpha) {
        return new LyricsView.Style(text, shownAccent, highlightMode(), centered, alpha, gapDots.isValue());
    }

    private long lyricTime(Track track) {
        return track.progressMs() - (long) lyricsOffset.getValue();
    }

    private static String idleTitle(SpotifyPlayback playback) {
        String title = playback.title();
        return title == null || title.isBlank() ? "Nothing playing" : title;
    }

    private void handleDrag(boolean editing, float boxW, float boxH, float sw, float sh) {
        long handle = mc.getWindow().getHandle();
        boolean down = editing && GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        float toRender = mc.getWindow().getWidth() > 0
                ? (float) mc.getWindow().getFramebufferWidth() / mc.getWindow().getWidth() / Render2D.getFixedGuiScale()
                : 1f / Render2D.getFixedGuiScale();
        float mx = (float) mc.mouse.getX() * toRender;
        float my = (float) mc.mouse.getY() * toRender;

        float x = xPos.getValue(), y = yPos.getValue();
        if (down && !mouseWasDown && mx >= x && mx <= x + boxW && my >= y && my <= y + boxH) {
            dragging = true;
            dragOffsetX = mx - x;
            dragOffsetY = my - y;
        }
        if (!down) dragging = false;
        mouseWasDown = down;

        snappedCentreX = false;
        if (!dragging) return;

        float nx = mx - dragOffsetX;
        float ny = my - dragOffsetY;
        if (Math.abs(nx - MARGIN) < SNAP) nx = MARGIN;
        if (Math.abs(nx + boxW - (sw - MARGIN)) < SNAP) nx = sw - MARGIN - boxW;
        if (Math.abs(nx + boxW / 2f - sw / 2f) < SNAP) {
            nx = sw / 2f - boxW / 2f;
            snappedCentreX = true;
        }
        if (Math.abs(ny - MARGIN) < SNAP) ny = MARGIN;
        if (Math.abs(ny + boxH - (sh - MARGIN)) < SNAP) ny = sh - MARGIN - boxH;
        xPos.setValue(MathHelper.clamp(nx, 0f, Math.max(0f, sw - boxW)));
        yPos.setValue(MathHelper.clamp(ny, 0f, Math.max(0f, sh - boxH)));
    }

    private Track currentTrack() {
        if (Mp3Player.isRunning()) {
            long position = MathHelper.clamp(Mp3Player.getPosition(), 0, MP3_DURATION_MS);
            return new Track(MP3_TITLE, MP3_ARTIST, position, MP3_DURATION_MS, true, "mp3");
        }
        if (ExternalMediaPoller.isPlaying() || ExternalMediaPoller.isPaused()) {
            String key = ExternalMediaPoller.getArtworkKey();
            return new Track(ExternalMediaPoller.getTrack(), ExternalMediaPoller.getArtist(),
                    Math.max(0, ExternalMediaPoller.getProgressMs()), Math.max(0, ExternalMediaPoller.getDurationMs()),
                    ExternalMediaPoller.isPlaying(), key == null ? "" : key);
        }
        return null;
    }

    private void updateCover(Track track) {
        if (track == null) return;
        if (track.key().equals("mp3")) {
            if (!coverKey.equals("mp3")) {
                coverKey = "mp3";
                coverBytes = null;
                int generation = ++coverGeneration;
                coverWorker.execute(() -> {
                    try (InputStream in = MinecraftClient.getInstance().getResourceManager().open(MP3_COVER)) {
                        processCover(in.readAllBytes(), generation);
                    } catch (Exception ignored) {
                    }
                });
            }
            return;
        }

        byte[] bytes = ExternalMediaPoller.getArtworkBytes();
        boolean newTrack = !track.key().equals(coverKey);
        if (!newTrack && bytes == coverBytes) return;
        coverKey = track.key();
        coverBytes = bytes;
        int generation = ++coverGeneration;
        if (bytes != null && bytes.length > 0) {
            coverWorker.execute(() -> processCover(bytes, generation));
        } else if (newTrack) {
            retireCover();
            albumColor = 0;
        }
    }

    private void processCover(byte[] bytes, int generation) {
        try {
            BufferedImage source = javax.imageio.ImageIO.read(new ByteArrayInputStream(bytes));
            if (source == null || generation != coverGeneration) return;

            int size = 256;
            BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, size, size, null);
            g.dispose();

            int vibrant = vibrantColor(scaled);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(scaled, "png", png);
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png.toByteArray()));

            MinecraftClient.getInstance().execute(() -> {
                if (generation != coverGeneration) {
                    image.close();
                    return;
                }
                MinecraftClient client = MinecraftClient.getInstance();
                Identifier id = Identifier.of("amberware", "music_cover_" + generation);
                NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "music cover", image);
                client.getTextureManager().registerTexture(id, texture);
                texture.upload();
                retireCover();
                cover = id;
                coverSwapNanos = System.nanoTime();
                albumColor = vibrant;
            });
        } catch (Exception ignored) {
        }
    }

    private void retireCover() {
        if (previousCover != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(previousCover);
        }
        previousCover = cover;
        cover = null;
    }

    private static int vibrantColor(BufferedImage image) {
        double r = 0, g = 0, b = 0, total = 0;
        float[] hsb = new float[3];
        for (int y = 0; y < image.getHeight(); y += 4) {
            for (int x = 0; x < image.getWidth(); x += 4) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) < 128) continue;
                int pr = (argb >> 16) & 0xFF, pg = (argb >> 8) & 0xFF, pb = argb & 0xFF;
                Color.RGBtoHSB(pr, pg, pb, hsb);
                double weight = 0.02 + hsb[1] * hsb[1] * (0.25 + hsb[2]);
                r += pr * weight;
                g += pg * weight;
                b += pb * weight;
                total += weight;
            }
        }
        if (total <= 0) return 0;
        Color.RGBtoHSB((int) (r / total), (int) (g / total), (int) (b / total), hsb);
        float saturation = hsb[1] < 0.12f ? hsb[1] : Math.min(0.85f, hsb[1] * 1.25f);
        float brightness = Math.max(0.78f, hsb[2]);
        return Color.HSBtoRGB(hsb[0], saturation, brightness) | 0xFF000000;
    }

    private static float approach(float current, float target, float maxStep) {
        if (Math.abs(target - current) <= maxStep) return target;
        return current + Math.signum(target - current) * maxStep;
    }

    private static String formatTime(long ms) {
        long totalSeconds = Math.max(0L, ms) / 1000L;
        return String.format("%d:%02d", totalSeconds / 60L, totalSeconds % 60L);
    }
}
