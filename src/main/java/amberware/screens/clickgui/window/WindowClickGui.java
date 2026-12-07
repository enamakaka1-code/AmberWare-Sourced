package amberware.screens.clickgui.window;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import amberware.Initialization;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.screens.clickgui.ClickGui;
import amberware.util.animations.Direction;
import amberware.util.animations.GuiAnimation;
import amberware.util.config.ConfigSystem;
import amberware.util.config.impl.ConfigPath;
import amberware.util.config.impl.ConfigSerializer;
import amberware.util.config.impl.bind.BindConfig;
import amberware.util.math.FrameRateCounter;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.shader.Scissor;
import amberware.util.sounds.SoundManager;
import amberware.util.string.KeyHelper;

import java.awt.Color;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

import static amberware.screens.clickgui.window.ColorTheme.argb;
import static amberware.screens.clickgui.window.ColorTheme.mix;

public class WindowClickGui extends ClickGui {
    public static final WindowClickGui INSTANCE = new WindowClickGui();
    public static final int FIXED_SCALE = 2;

    private static final float WIN_W = 520f;
    private static final float WIN_H = 340f;
    private static final float CORNER = 10f;
    private static final float SIDEBAR_W = 126f;
    private static final float HEADER_H = 34f;
    private static final float NAV_H = 24f;
    private static final float NAV_GAP = 3f;
    private static final float CARD_GAP = 5f;
    private static final float SECTION_H = 14f;
    private static final float CONFIG_ROW_H = 28f;
    private static final float THEME_CARD_H = 22f;
    private static final int THEME_COLS = 4;
    private static final float AVATAR_SIZE = 24f;
    private static final float CAP_TOP = 0.95f - 0.335f;
    private static final int OPEN_MS = 180;
    private static final int CLOSE_MS = 110;

    private static final ModuleCategory[] CATEGORIES = {
            ModuleCategory.COMBAT, ModuleCategory.MOVEMENT, ModuleCategory.RENDER, ModuleCategory.PLAYER, ModuleCategory.MISC,
            ModuleCategory.HVH
    };

    private enum Page { MODULES, CONFIGS, SETTINGS }

    private record Box(float x, float y, float w, float h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private static boolean positioned = false;
    private static float winX, winY;
    private boolean dragging = false;
    private float dragOffX, dragOffY;

    private Page page = Page.MODULES;
    private ModuleCategory category = ModuleCategory.COMBAT;

    private final Map<ModuleCategory, List<ModuleCard>> cards = new EnumMap<>(ModuleCategory.class);
    private String searchQuery = "";
    private boolean searchFocused = false;
    private float scroll, targetScroll;

    private float[] navAnim = new float[0];
    private final GuiAnimation openAnim = new GuiAnimation();
    private boolean closing = false;
    private long lastFrameMs = System.currentTimeMillis();

    private boolean listeningMenuKey = false;
    private int draggingCustomPart = ColorPicker.NONE;

    private static final int[] ACCENT_PRESETS = {
            0xA855F7, 0xC084FC, 0x818CF8, 0x548EFF, 0x5BE1FF, 0x1CFFB4,
            0x10B981, 0xF59E0B, 0xFF4958, 0xD946EF, 0xEC4899, 0xF43F5E,
    };

    private static Identifier customPfpTexture = null;
    private static boolean pfpChecked = false;
    private String customUsername = "Player";
    private boolean editingUsername = false;
    private long copiedUuidTime = 0;

    private final List<String> configList = new ArrayList<>();
    private String activeConfig = "autoconfig";
    private boolean creatingConfig = false;
    private String newConfigName = "";
    private String configFeedback = "";
    private long configFeedbackTime = 0;
    private float configScroll, targetConfigScroll;

    private WindowClickGui() {
        super();
    }

    @Override
    public void openGui() {
        if (mc.currentScreen == null) {
            mc.setScreen(this);
        }
    }

    public void showConfigs() {
        page = Page.CONFIGS;
        refreshConfigList();
        mc.setScreen(this);
    }

    public void showSettings() {
        page = Page.SETTINGS;
        mc.setScreen(this);
    }

    @Override
    protected void init() {
        closing = false;
        openAnim.setMs(OPEN_MS).setValue(1.0).setDirection(Direction.FORWARDS).reset();
        lastFrameMs = System.currentTimeMillis();
        searchFocused = false;
        editingUsername = false;
        dragging = false;
        listeningMenuKey = false;

        loadCustomProfile();
        populateModules();
        refreshConfigList();

        GLFW.glfwSetCursorPos(mc.getWindow().getHandle(), mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() / 2.0);
        amberware.modules.impl.render.CustomCursor.reset();
    }

    @Override
    public void removed() {
        amberware.modules.impl.render.CustomCursor.syncSystemCursor(mc.getWindow().getHandle(), false);
        super.removed();
    }

    @Override
    public boolean isClosing() {
        return closing;
    }

    @Override
    public void close() {
        if (closing) return;
        closing = true;
        dragging = false;
        searchFocused = false;
        editingUsername = false;
        creatingConfig = false;
        forEachCard(ModuleCard::stopTyping);
        openAnim.setMs(CLOSE_MS).setDirection(Direction.BACKWARDS).reset();

        long handle = mc.getWindow().getHandle();
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        GLFW.glfwSetCursorPos(handle, mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() / 2.0);
    }

    @Override
    public void tick() {
        if (closing && openAnim.isFinished(Direction.BACKWARDS)) {
            closing = false;
            mc.setScreen(null);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        FrameRateCounter.INSTANCE.recordFrame();
    }

    private void populateModules() {
        cards.clear();
        for (ModuleCategory cat : ModuleCategory.values()) cards.put(cat, new ArrayList<>());
        try {
            var repo = Initialization.getInstance().getManager().getModuleRepository();
            if (repo == null) return;
            for (ModuleStructure module : repo.modules()) {
                cards.get(module.getCategory()).add(new ModuleCard(module));
            }
        } catch (Exception ignored) {}
    }

    private void forEachCard(java.util.function.Consumer<ModuleCard> action) {
        for (List<ModuleCard> list : cards.values()) list.forEach(action);
    }

    private ModuleCard findCard(java.util.function.Predicate<ModuleCard> filter) {
        for (List<ModuleCard> list : cards.values()) {
            for (ModuleCard c : list) {
                if (filter.test(c)) return c;
            }
        }
        return null;
    }

    private float contentX() {
        return winX + SIDEBAR_W;
    }

    private float contentW() {
        return WIN_W - SIDEBAR_W;
    }

    private Box navBox(int index) {
        float y = winY + 62f + index * (NAV_H + NAV_GAP) + (index >= CATEGORIES.length ? 10f : 0f);
        return new Box(winX + 9f, y, 108f, NAV_H);
    }

    private Box profileBox() {
        return new Box(winX + 9f, winY + WIN_H - 42f, 108f, 34f);
    }

    private Box avatarBox() {
        Box p = profileBox();
        return new Box(p.x + 5f, p.y + 5f, AVATAR_SIZE, AVATAR_SIZE);
    }

    private Box nameBox() {
        Box p = profileBox();
        return new Box(p.x + 34f, p.y + 5f, 70f, 12f);
    }

    private Box uuidBox() {
        Box p = profileBox();
        return new Box(p.x + 34f, p.y + 19f, 70f, 10f);
    }

    private Box searchBox() {
        return new Box(winX + WIN_W - 12f - 120f, winY + 9f, 120f, 16f);
    }

    private Box listBox(float top) {
        return new Box(contentX() + 12f, top, contentW() - 30f, winY + WIN_H - 8f - top);
    }

    private Box newConfigButton() {
        return new Box(winX + WIN_W - 12f - 62f, winY + 9f, 62f, 16f);
    }

    private Box createConfigBox() {
        Box list = listBox(winY + HEADER_H + 6f);
        return new Box(list.x, list.y, list.w, 24f);
    }

    private Box[] configButtons(float rowX, float rowY, float rowW) {
        float by = rowY + 7f;
        Box delete = new Box(rowX + rowW - 8f - 16f, by, 16f, 14f);
        Box save = new Box(delete.x - 4f - 34f, by, 34f, 14f);
        Box load = new Box(save.x - 4f - 34f, by, 34f, 14f);
        return new Box[]{load, save, delete};
    }

    private static final float SEC_PAD = 10f;

    private Box sectionPanel(float top, float height) {
        return new Box(contentX() + 8f, top, contentW() - 20f, height);
    }

    private float keySectionTop() {
        return winY + HEADER_H + 4f;
    }

    private Box menuKeyButton() {
        String text = listeningMenuKey ? "..." : KeyHelper.getKeyName(BindConfig.getInstance().getBindKey());
        float w = Math.max(56f, Fonts.BOLD.getWidth(text, 5f) + 16f);
        Box panel = sectionPanel(keySectionTop(), 32f);
        return new Box(panel.x + panel.w - SEC_PAD - w, panel.y + 8f, w, 16f);
    }

    private float themeSectionTop() {
        return keySectionTop() + 32f + 8f;
    }

    private float themeGridTop() {
        return themeSectionTop() + 20f;
    }

    private Box themeBox(int index) {
        Box panel = sectionPanel(themeSectionTop(), 0f);
        float gridX = panel.x + SEC_PAD;
        float colW = (panel.w - SEC_PAD * 2f - (THEME_COLS - 1) * 5f) / THEME_COLS;
        float y = themeGridTop() + (index / THEME_COLS) * (THEME_CARD_H + 5f);
        return new Box(gridX + (index % THEME_COLS) * (colW + 5f), y, colW, THEME_CARD_H);
    }

    private float themeRows() {
        return (ColorTheme.all().size() + THEME_COLS - 1) / THEME_COLS;
    }

    private float themeSectionHeight() {
        return 20f + themeRows() * (THEME_CARD_H + 5f) + 5f;
    }

    private float accentSectionTop() {
        return themeSectionTop() + themeSectionHeight() + 8f;
    }

    private Box customPicker() {
        Box panel = sectionPanel(accentSectionTop(), 0f);
        return new Box(panel.x + SEC_PAD, accentSectionTop() + 20f,
                panel.w - SEC_PAD * 2f, ColorPicker.height(false, ACCENT_PRESETS.length));
    }

    private float accentSectionHeight() {
        return 20f + ColorPicker.height(false, ACCENT_PRESETS.length) + 8f;
    }

    private Box accentResetButton() {
        Box panel = sectionPanel(accentSectionTop(), 0f);
        return new Box(panel.x + panel.w - SEC_PAD - 42f, accentSectionTop() + 4f, 42f, 13f);
    }

    @Override
    public void renderOverlay(DrawContext context, RenderTickCounter tickCounter) {
        if (mc.getWindow() == null) return;
        float alpha = openAnim.getOutput().floatValue();
        if (alpha <= 0.001f && closing) return;

        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFrameMs) / 1000f, 0.05f);
        lastFrameMs = now;

        int guiScale = mc.getWindow().calculateScaleFactor(mc.options.getGuiScale().getValue(), mc.forcesUnicodeFont());
        float scale = (float) FIXED_SCALE / guiScale;
        float mx = (float) mc.mouse.getScaledX(mc.getWindow()) / scale;
        float my = (float) mc.mouse.getScaledY(mc.getWindow()) / scale;

        context.createNewRootLayer();
        ColorTheme th = ColorTheme.getActive();

        Render2D.rect(0, 0, 6000, 6000, argb(th.backdropDim, 0.5f * alpha), 0);

        int screenW = mc.getWindow().getFramebufferWidth() / FIXED_SCALE;
        int screenH = mc.getWindow().getFramebufferHeight() / FIXED_SCALE;
        if (!positioned) {
            winX = Math.max(8f, (screenW - WIN_W) / 2f);
            winY = Math.max(8f, (screenH - WIN_H) / 2f);
            positioned = true;
        }
        if (dragging) {
            winX = mx - dragOffX;
            winY = my - dragOffY;
        }
        winX = Math.max(4f, Math.min(screenW - WIN_W - 4f, winX));
        winY = Math.max(4f, Math.min(screenH - WIN_H - 4f, winY));
        winX = Math.round(winX * FIXED_SCALE) / (float) FIXED_SCALE;
        winY = Math.round(winY * FIXED_SCALE) / (float) FIXED_SCALE;

        Render2D.softGlow(winX, winY, WIN_W, WIN_H, CORNER, 16f, argb(Color.BLACK, 0.5f * alpha));
        Render2D.softGlow(winX, winY, WIN_W, WIN_H, CORNER, 22f, argb(th.accent, 0.13f * alpha));
        Render2D.rect(winX, winY, WIN_W, WIN_H, argb(th.shellGlass, 0.96f * alpha), CORNER);
        Render2D.outline(winX, winY, WIN_W, WIN_H, 0.5f, argb(th.border, 0.9f * alpha), CORNER);
        Render2D.rect(winX + SIDEBAR_W, winY + 10f, 0.5f, WIN_H - 20f, argb(th.border, 0.7f * alpha));

        drawSidebar(th, mx, my, dt, alpha);
        switch (page) {
            case MODULES -> drawModules(th, mx, my, dt, alpha);
            case CONFIGS -> drawConfigs(th, mx, my, dt, alpha);
            case SETTINGS -> {
                if (draggingCustomPart != ColorPicker.NONE) updateCustomPicker(mx, my);
                drawSettings(ColorTheme.getActive(), mx, my, alpha);
            }
        }

        long handle = mc.getWindow().getHandle();
        amberware.modules.impl.render.CustomCursor.syncSystemCursor(handle, !closing);
        if (!closing) amberware.modules.impl.render.CustomCursor.render(handle, mx, my, dt, alpha);
    }

    private void drawHeader(String title, String subtitle, ColorTheme th, float alpha) {
        Fonts.BOLD.draw(title, contentX() + 14f, winY + 8f, 9f, argb(th.primaryText, alpha));
        if (subtitle != null) {
            Fonts.REGULAR.draw(subtitle, contentX() + 14f, winY + 20f, 5.2f, argb(th.disabledText, alpha));
        }
        Render2D.rect(contentX() + 12f, winY + HEADER_H, contentW() - 24f, 0.5f, argb(th.border, 0.7f * alpha));
    }

    private void drawButton(Box b, String text, boolean primary, boolean hover, ColorTheme th, float alpha) {
        Color bg = primary ? (hover ? mix(th.accent, Color.WHITE, 0.12f) : th.accent) : (hover ? th.cardHover : th.controlGlass);
        Render2D.rect(b.x, b.y, b.w, b.h, argb(bg, alpha), 3.5f);
        Color fg = primary ? Color.WHITE : (hover ? th.primaryText : th.secondaryText);
        Fonts.BOLD.drawCentered(text, b.x + b.w / 2f, b.y + (b.h - 5f) / 2f - 0.5f, 5f, argb(fg, alpha));
    }

    private void drawSidebar(ColorTheme th, float mx, float my, float dt, float alpha) {
        Render2D.texture(ThemedLogo.get(th.accent), winX - 8f, winY - 8.5f, 140f, 79f, argb(Color.WHITE, alpha));

        int navCount = CATEGORIES.length + 2;
        if (navAnim.length != navCount) navAnim = new float[navCount];

        for (int i = 0; i < navCount; i++) {
            Box b = navBox(i);
            boolean active;
            String label, icon;
            if (i < CATEGORIES.length) {
                ModuleCategory cat = CATEGORIES[i];
                active = page == Page.MODULES && category == cat;
                label = cat.getReadableName();
                icon = String.valueOf((char) ('a' + i));
            } else {
                boolean configs = i == CATEGORIES.length;
                active = page == (configs ? Page.CONFIGS : Page.SETTINGS);
                label = configs ? "Configs" : "Settings";
                icon = configs ? "j" : "l";
            }
            if (i == CATEGORIES.length) {
                Render2D.rect(b.x + 4f, b.y - 7f, b.w - 8f, 0.5f, argb(th.border, 0.7f * alpha));
            }
            float ease = 1f - (float) Math.exp(-dt * 16f);
            navAnim[i] += ((b.contains(mx, my) ? 1f : 0f) - navAnim[i]) * ease;
            drawNavItem(b, label, icon, active, navAnim[i], th, alpha);
        }

        drawProfile(th, mx, my, alpha);
    }

    private void drawNavItem(Box b, String label, String icon, boolean active, float hover, ColorTheme th, float alpha) {
        if (active) {
            Render2D.rect(b.x, b.y, b.w, b.h, argb(mix(th.cardHover, th.accent, 0.10f), alpha), 5f);
            float markH = b.h - 12f;
            Render2D.rect(b.x + 2f, b.y + (b.h - markH) / 2f, 2f, markH, argb(th.accent, alpha), 1f);
        } else if (hover > 0.01f) {
            Render2D.rect(b.x, b.y, b.w, b.h, argb(th.cardGlass, hover * alpha), 5f);
        }
        Color iconCol = active ? th.accent : mix(th.secondaryText, th.primaryText, hover);
        Fonts.CATEGORY_ICONS.drawIconCentered(icon, b.x + 15f, b.y + b.h / 2f, 9f, argb(iconCol, alpha));
        Color textCol = active ? th.primaryText : mix(th.secondaryText, th.primaryText, hover);
        Fonts.BOLD.draw(label, b.x + 26f, b.y + b.h / 2f - CAP_TOP * 6f, 6f, argb(textCol, alpha));
    }

    private void drawProfile(ColorTheme th, float mx, float my, float alpha) {
        Box p = profileBox();
        Render2D.rect(p.x, p.y, p.w, p.h, argb(th.cardGlass, alpha), 5f);

        Box av = avatarBox();
        Render2D.rect(av.x, av.y, av.w, av.h, argb(th.controlGlass, alpha), 4.5f);
        if (customPfpTexture != null) {
            Render2D.texture(customPfpTexture, av.x, av.y, av.w, av.h, 1.0f, 4.5f, argb(Color.WHITE, alpha));
        } else {
            String initial = customUsername == null || customUsername.isBlank() ? "A" : customUsername.trim().substring(0, 1).toUpperCase();
            Fonts.BOLD.drawCentered(initial, av.x + av.w / 2f, av.y + 6.5f, 9f, argb(th.accent, alpha));
        }
        if (av.contains(mx, my)) {
            Render2D.outline(av.x, av.y, av.w, av.h, 0.5f, argb(th.accent, alpha), 4.5f);
        }

        Box name = nameBox();
        boolean nameHover = name.contains(mx, my);
        if (editingUsername || nameHover) {
            Render2D.rect(name.x - 2f, name.y, name.w, name.h, argb(th.controlGlass, alpha), 3f);
        }
        if (editingUsername) {
            Render2D.outline(name.x - 2f, name.y, name.w, name.h, 0.5f, argb(th.accent, alpha), 3f);
        }
        boolean empty = customUsername == null || customUsername.isEmpty();
        String shown = empty ? (editingUsername ? "" : "Set name") : customUsername;
        Fonts.BOLD.draw(shown, name.x, name.y + 2f, 6.4f, argb(empty ? th.disabledText : th.primaryText, alpha));
        if (editingUsername && System.currentTimeMillis() % 1000 < 500) {
            float caretX = Math.min(name.x + (empty ? 0f : Fonts.BOLD.getWidth(customUsername, 6.4f)) + 1f, name.x + name.w - 4f);
            Render2D.rect(caretX, name.y + 2f, 0.5f, 8f, argb(th.accent, alpha));
        }

        Box uuid = uuidBox();
        boolean copied = System.currentTimeMillis() - copiedUuidTime < 1500;
        String uuidText = copied ? "Copied UUID" : "UID " + shortUuid();
        Color uuidCol = copied ? th.accent : (uuid.contains(mx, my) ? th.secondaryText : th.disabledText);
        Fonts.REGULAR.draw(uuidText, uuid.x, uuid.y + 1f, 5.2f, argb(uuidCol, alpha));
    }

    private String fullUuid() {
        UUID id = mc.getSession() != null ? mc.getSession().getUuidOrNull() : null;
        return id != null ? id.toString() : "00000000-0000-0000-0000-000000000000";
    }

    private String shortUuid() {
        return fullUuid().substring(0, 8).toUpperCase();
    }

    private List<ModuleCard> visibleCards() {
        List<ModuleCard> result = new ArrayList<>();
        String q = searchQuery.trim().toLowerCase();
        Collection<ModuleCard> source = q.isEmpty() ? cards.getOrDefault(category, List.of()) : allCards();
        for (ModuleCard c : source) {
            ModuleStructure m = c.getModule();
            String listed = ModuleDescriptions.get(m.getName());
            if (q.isEmpty() || m.getName().toLowerCase().contains(q)
                    || (listed != null && listed.toLowerCase().contains(q))
                    || (m.getDescription() != null && m.getDescription().toLowerCase().contains(q))) {
                result.add(c);
            }
        }
        if (showsSections()) {
            result.sort(Comparator
                    .comparingInt((ModuleCard c) -> ModuleCategory.sectionRank(c.getModule().getSection()))
                    .thenComparing(c -> c.getModule().getSection())
                    .thenComparing(c -> c.getModule().getName().toLowerCase()));
        }
        return result;
    }

    private boolean showsSections() {
        return category == ModuleCategory.HVH && searchQuery.isBlank();
    }

    private String sectionBefore(List<ModuleCard> list, int i) {
        if (!showsSections()) return null;
        String section = list.get(i).getModule().getSection();
        if (section == null || section.isEmpty()) return null;
        return i == 0 || !section.equals(list.get(i - 1).getModule().getSection()) ? section : null;
    }

    private List<ModuleCard> allCards() {
        List<ModuleCard> all = new ArrayList<>();
        for (ModuleCategory cat : CATEGORIES) all.addAll(cards.getOrDefault(cat, List.of()));
        return all;
    }

    private void drawModules(ColorTheme th, float mx, float my, float dt, float alpha) {
        List<ModuleCard> list = visibleCards();
        boolean searching = !searchQuery.isBlank();
        String title = searching ? "Search" : category.getReadableName();
        String subtitle = list.size() + (list.size() == 1 ? " module" : " modules") + "  ·  right-click for details, middle-click to bind";
        drawHeader(title, subtitle, th, alpha);

        Box s = searchBox();
        Render2D.rect(s.x, s.y, s.w, s.h, argb(th.cardGlass, alpha), 4f);
        Render2D.outline(s.x, s.y, s.w, s.h, 0.5f, argb(searchFocused ? th.accent : th.border, alpha), 4f);
        Scissor.enable(s.x + 2f, s.y, s.w - 16f, s.h, FIXED_SCALE);
        if (searchQuery.isEmpty() && !searchFocused) {
            Fonts.REGULAR.draw("Search modules", s.x + 6f, s.y + 4.5f, 5.2f, argb(th.disabledText, alpha));
        } else {
            Fonts.REGULAR.draw(searchQuery, s.x + 6f, s.y + 4.5f, 5.2f, argb(th.primaryText, alpha));
        }
        if (searchFocused && System.currentTimeMillis() % 1000 < 500) {
            Render2D.rect(s.x + 6.5f + Fonts.REGULAR.getWidth(searchQuery, 5.2f), s.y + 4f, 0.5f, 8f, argb(th.accent, alpha));
        }
        Scissor.disable();
        if (!searchQuery.isEmpty()) {
            Fonts.REGULAR.draw("×", s.x + s.w - 10f, s.y + 3.5f, 6f, argb(th.secondaryText, alpha));
        }

        Box area = listBox(winY + HEADER_H + 6f);
        float totalH = 0f;
        for (int i = 0; i < list.size(); i++) {
            if (sectionBefore(list, i) != null) totalH += SECTION_H;
            totalH += list.get(i).getHeight() + CARD_GAP;
        }
        targetScroll = Math.max(0f, Math.min(Math.max(0f, totalH - area.h), targetScroll));
        scroll += (targetScroll - scroll) * (1f - (float) Math.exp(-dt * 16f));

        if (list.isEmpty()) {
            Fonts.REGULAR.drawCentered(searching ? "No modules match \"" + searchQuery.trim() + "\"" : "No modules in this category",
                    area.x + area.w / 2f, area.y + 40f, 5.4f, argb(th.disabledText, alpha));
        }

        ModuleCard.beginTooltipFrame();
        Scissor.enable(area.x, area.y, area.w, area.h, FIXED_SCALE);
        float y = area.y - scroll;
        for (int i = 0; i < list.size(); i++) {
            ModuleCard c = list.get(i);
            String section = sectionBefore(list, i);
            if (section != null) {
                if (y + SECTION_H >= area.y && y <= area.y + area.h) {
                    String label = section.toUpperCase();
                    float labelW = Fonts.BOLD.getWidth(label, 5f);
                    Fonts.BOLD.draw(label, area.x + 2f, y + 3.5f, 5f, argb(th.secondaryText, alpha));
                    Render2D.rect(area.x + labelW + 8f, y + 6.5f, area.w - labelW - 10f, 0.5f, argb(th.border, 0.7f * alpha));
                }
                y += SECTION_H;
            }
            float h = c.getHeight();
            if (y + h >= area.y && y <= area.y + area.h) {
                c.render(area.x, y, area.w, mx, my, dt, alpha, true, searching, th);
            }
            c.updateDrag(area.x, area.w, mx, my);
            y += h + CARD_GAP;
        }
        Scissor.disable();

        drawScrollbar(area, totalH, scroll, th, alpha);
        ModuleCard.drawTooltip(mx, my, dt, area.x, area.y, winX + WIN_W - 4f, area.y + area.h, alpha, th);
    }

    private void drawScrollbar(Box area, float contentH, float offset, ColorTheme th, float alpha) {
        if (contentH <= area.h) return;
        float trackX = area.x + area.w + 5f;
        float trackW = 3f;
        Render2D.rect(trackX, area.y, trackW, area.h, argb(th.controlGlass, 0.45f * alpha), trackW / 2f);
        float thumbH = Math.max(22f, area.h * area.h / contentH);
        float thumbY = area.y + (offset / (contentH - area.h)) * (area.h - thumbH);
        Render2D.rect(trackX, thumbY, trackW, thumbH, argb(mix(th.border, th.accent, 0.55f), alpha), trackW / 2f);
    }

    private void drawConfigs(ColorTheme th, float mx, float my, float dt, float alpha) {
        boolean feedback = !configFeedback.isEmpty() && System.currentTimeMillis() - configFeedbackTime < 3000;
        drawHeader("Configs", feedback ? configFeedback : "Active: " + activeConfig, th, alpha);

        Box nb = newConfigButton();
        drawButton(nb, creatingConfig ? "Cancel" : "New config", !creatingConfig, nb.contains(mx, my), th, alpha);

        float top = winY + HEADER_H + 6f;
        if (creatingConfig) {
            Box cb = createConfigBox();
            Render2D.rect(cb.x, cb.y, cb.w, cb.h, argb(th.cardGlass, alpha), 5f);
            Render2D.outline(cb.x, cb.y, cb.w, cb.h, 0.5f, argb(th.accent, alpha), 5f);
            boolean empty = newConfigName.isEmpty();
            Fonts.REGULAR.draw(empty ? "Config name, then Enter" : newConfigName, cb.x + 10f, cb.y + 8.5f, 5.4f,
                    argb(empty ? th.disabledText : th.primaryText, alpha));
            if (System.currentTimeMillis() % 1000 < 500) {
                float caretX = cb.x + 10.5f + (empty ? 0f : Fonts.REGULAR.getWidth(newConfigName, 5.4f));
                Render2D.rect(caretX, cb.y + 8f, 0.5f, 8f, argb(th.accent, alpha));
            }
            top += cb.h + 6f;
        }

        Box area = listBox(top);
        float totalH = configList.size() * (CONFIG_ROW_H + CARD_GAP);
        targetConfigScroll = Math.max(0f, Math.min(Math.max(0f, totalH - area.h), targetConfigScroll));
        configScroll += (targetConfigScroll - configScroll) * (1f - (float) Math.exp(-dt * 16f));

        if (configList.isEmpty() && !creatingConfig) {
            Fonts.REGULAR.drawCentered("No saved configs yet", area.x + area.w / 2f, area.y + 40f, 5.4f, argb(th.disabledText, alpha));
        }

        Scissor.enable(area.x, area.y, area.w, area.h, FIXED_SCALE);
        float y = area.y - configScroll;
        for (String cfg : configList) {
            if (y + CONFIG_ROW_H >= area.y && y <= area.y + area.h) {
                boolean loaded = cfg.equalsIgnoreCase(activeConfig);
                boolean hover = new Box(area.x, y, area.w, CONFIG_ROW_H).contains(mx, my);
                Render2D.rect(area.x, y, area.w, CONFIG_ROW_H, argb(hover ? th.cardHover : th.cardGlass, alpha), 5f);
                Render2D.outline(area.x, y, area.w, CONFIG_ROW_H, 0.5f, argb(loaded ? th.accent : th.border, alpha), 5f);

                Fonts.BOLD.draw(cfg, area.x + 10f, y + 10f, 5.8f, argb(th.primaryText, alpha));
                if (loaded) {
                    float bx = area.x + 10f + Fonts.BOLD.getWidth(cfg, 5.8f) + 6f;
                    Render2D.rect(bx, y + 9.5f, Fonts.BOLD.getWidth("Active", 4.8f) + 8f, 10f, argb(mix(th.controlGlass, th.accent, 0.3f), alpha), 2.5f);
                    Fonts.BOLD.draw("Active", bx + 4f, y + 10.5f, 4.8f, argb(th.primaryText, alpha));
                }

                Box[] buttons = configButtons(area.x, y, area.w);
                drawButton(buttons[0], "Load", true, buttons[0].contains(mx, my), th, alpha);
                drawButton(buttons[1], "Save", false, buttons[1].contains(mx, my), th, alpha);
                Box del = buttons[2];
                boolean delHover = del.contains(mx, my);
                Render2D.rect(del.x, del.y, del.w, del.h, argb(delHover ? th.danger : th.controlGlass, alpha), 3.5f);
                Fonts.CATEGORY_ICONS.drawCentered("v", del.x + del.w / 2f, del.y + 3f, 7f,
                        argb(delHover ? Color.WHITE : th.secondaryText, alpha));
            }
            y += CONFIG_ROW_H + CARD_GAP;
        }
        Scissor.disable();

        drawScrollbar(area, totalH, configScroll, th, alpha);
    }

    private void refreshConfigList() {
        configList.clear();
        try {
            Path dir = ConfigPath.getConfigDirectory();
            if (!Files.exists(dir)) return;
            try (var stream = Files.list(dir)) {
                stream.map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(".json"))
                        .map(n -> n.substring(0, n.length() - 5))
                        .filter(n -> !n.equalsIgnoreCase("autoconfig"))
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .forEach(configList::add);
            }
        } catch (Exception ignored) {}
    }

    private void configMessage(String message) {
        configFeedback = message;
        configFeedbackTime = System.currentTimeMillis();
    }

    private void saveCurrentConfigAs(String name) throws Exception {
        Files.createDirectories(ConfigPath.getConfigDirectory());
        ConfigSystem.getInstance().save();
        Files.copy(ConfigPath.getConfigFile(), ConfigPath.getConfigDirectory().resolve(name + ".json"), StandardCopyOption.REPLACE_EXISTING);
        activeConfig = name;
    }

    private void handleCreateConfig() {
        String name = newConfigName.trim();
        if (name.isEmpty() || name.equalsIgnoreCase("autoconfig")) return;
        try {
            saveCurrentConfigAs(name);
            creatingConfig = false;
            newConfigName = "";
            refreshConfigList();
            configMessage("Saved '" + name + "'");
            playSound(true);
        } catch (Exception e) {
            configMessage("Could not save config");
        }
    }

    private void handleLoadConfig(String name) {
        try {
            Path file = ConfigPath.getConfigDirectory().resolve(name + ".json");
            if (!Files.exists(file)) return;
            String data = Files.readString(file);
            if (data == null || data.isEmpty()) return;
            new ConfigSerializer().deserialize(data);
            activeConfig = name;
            populateModules();
            configMessage("Loaded '" + name + "'");
            playSound(true);
        } catch (Exception e) {
            configMessage("Could not load config");
        }
    }

    private void handleOverwriteConfig(String name) {
        try {
            saveCurrentConfigAs(name);
            configMessage("Updated '" + name + "'");
            playSound(true);
        } catch (Exception e) {
            configMessage("Could not update config");
        }
    }

    private void handleDeleteConfig(String name) {
        try {
            Files.deleteIfExists(ConfigPath.getConfigDirectory().resolve(name + ".json"));
            if (name.equalsIgnoreCase(activeConfig)) activeConfig = "autoconfig";
            refreshConfigList();
            configMessage("Deleted '" + name + "'");
        } catch (Exception e) {
            configMessage("Could not delete config");
        }
    }

    private static void playSound(boolean on) {
        try {
            SoundManager.playSound(on ? SoundManager.ON : SoundManager.OFF);
        } catch (Exception ignored) {}
    }

    private void drawSettings(ColorTheme th, float mx, float my, float alpha) {
        drawHeader("Settings", "Menu keybind and colour theme", th, alpha);

        Box keyPanel = sectionPanel(keySectionTop(), 32f);
        drawPanel(keyPanel, th, alpha);
        Box key = menuKeyButton();
        Fonts.BOLD.draw("Menu keybind", keyPanel.x + SEC_PAD, keyPanel.y + 8f, 6f, argb(th.primaryText, alpha));
        Fonts.REGULAR.draw("Opens this menu", keyPanel.x + SEC_PAD, keyPanel.y + 18f, 5.2f,
                argb(th.disabledText, alpha));
        String keyText = listeningMenuKey ? "..." : KeyHelper.getKeyName(BindConfig.getInstance().getBindKey());
        drawButton(key, keyText, listeningMenuKey, key.contains(mx, my), th, alpha);

        List<ColorTheme> themes = ColorTheme.all();
        Box themePanel = sectionPanel(themeSectionTop(), themeSectionHeight());
        drawPanel(themePanel, th, alpha);
        Fonts.BOLD.draw("Theme", themePanel.x + SEC_PAD, themePanel.y + 7f, 6f, argb(th.primaryText, alpha));
        Fonts.REGULAR.draw(themes.size() + " palettes",
                themePanel.x + SEC_PAD + Fonts.BOLD.getWidth("Theme", 6f) + 6f, themePanel.y + 8f, 5.2f,
                argb(th.disabledText, alpha));
        for (int i = 0; i < themes.size(); i++) {
            ColorTheme t = themes.get(i);
            Box b = themeBox(i);
            boolean active = t.name.equals(th.name);
            boolean hover = b.contains(mx, my);
            Render2D.rect(b.x, b.y, b.w, b.h, argb(hover ? t.cardHover : t.cardGlass, alpha), 4f);
            Render2D.outline(b.x, b.y, b.w, b.h, active ? 1f : 0.5f,
                    argb(active ? t.accent : t.border, (active ? 0.95f : 0.6f) * alpha), 4f);
            float dy = b.y + b.h / 2f;
            Render2D.rect(b.x + 5f, dy - 4f, 8f, 8f, argb(t.accent, alpha), 4f);
            Render2D.rect(b.x + 10f, dy - 3f, 6f, 6f, argb(t.secondaryAccent, alpha), 3f);
            Fonts.BOLD.draw(t.name, b.x + 20f, dy - CAP_TOP * 5f, 5f,
                    argb(active ? t.primaryText : t.secondaryText, alpha));
        }

        Box accentPanel = sectionPanel(accentSectionTop(), accentSectionHeight());
        drawPanel(accentPanel, th, alpha);
        Fonts.BOLD.draw("Custom accent", accentPanel.x + SEC_PAD, accentPanel.y + 7f, 6f,
                argb(th.primaryText, alpha));
        Fonts.REGULAR.draw("drag the square, the hue bar or pick a swatch",
                accentPanel.x + SEC_PAD + Fonts.BOLD.getWidth("Custom accent", 6f) + 6f, accentPanel.y + 8f, 5.2f,
                argb(th.disabledText, alpha));
        Box reset = accentResetButton();
        drawButton(reset, "Reset", false, reset.contains(mx, my), th, alpha);

        Box pick = customPicker();
        ColorPicker.render(pick.x, pick.y, pick.w, ColorTheme.getCustomHsb(), false, ACCENT_PRESETS, alpha, th, mx, my);
    }

    private void drawPanel(Box b, ColorTheme th, float alpha) {
        Render2D.rect(b.x, b.y, b.w, b.h, argb(th.cardGlass, 0.75f * alpha), 6f);
        Render2D.outline(b.x, b.y, b.w, b.h, 0.5f, argb(th.border, 0.5f * alpha), 6f);
    }

    private void updateCustomPicker(double mx, double my) {
        Box b = customPicker();
        float[] hsba = ColorTheme.getCustomHsb();
        ColorPicker.drag(b.x, b.y, b.w, draggingCustomPart, mx, my, hsba);
        ColorTheme.setCustomHsb(hsba[0], hsba[1], hsba[2]);
    }

    private double[] toGui(double x, double y) {
        int guiScale = mc.getWindow().calculateScaleFactor(mc.options.getGuiScale().getValue(), mc.forcesUnicodeFont());
        float scale = (float) FIXED_SCALE / guiScale;
        return new double[]{x / scale, y / scale};
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closing) return false;
        double[] m = toGui(click.x(), click.y());
        double mx = m[0], my = m[1];
        int button = click.button();

        ModuleCard bindingCard = findCard(ModuleCard::isBinding);
        if (bindingCard != null) {
            if (button != 0) bindingCard.bindMouse(button);
            else bindingCard.cancelBinding();
            return true;
        }
        if (listeningMenuKey) {
            if (button != 0) BindConfig.getInstance().setKeyAndSave(button);
            listeningMenuKey = false;
            return true;
        }

        boolean wasEditingName = editingUsername;
        editingUsername = false;
        searchFocused = false;
        forEachCard(ModuleCard::stopTyping);
        if (wasEditingName) saveCustomUsername();

        if (button == 0 && clickSidebar(mx, my)) return true;

        boolean handled = switch (page) {
            case MODULES -> clickModules(mx, my, button);
            case CONFIGS -> button == 0 && clickConfigs(mx, my);
            case SETTINGS -> button == 0 && clickSettings(mx, my);
        };
        if (handled) return true;

        boolean onHeader = my >= winY && my <= winY + HEADER_H && mx >= winX && mx <= winX + WIN_W;
        boolean onLogo = new Box(winX, winY, SIDEBAR_W, 56f).contains(mx, my);
        if (button == 0 && (onHeader || onLogo)) {
            dragging = true;
            dragOffX = (float) (mx - winX);
            dragOffY = (float) (my - winY);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    private boolean clickSidebar(double mx, double my) {
        for (int i = 0; i < CATEGORIES.length + 2; i++) {
            if (!navBox(i).contains(mx, my)) continue;
            if (i < CATEGORIES.length) {
                page = Page.MODULES;
                category = CATEGORIES[i];
                searchQuery = "";
                scroll = targetScroll = 0f;
            } else if (i == CATEGORIES.length) {
                page = Page.CONFIGS;
                refreshConfigList();
            } else {
                page = Page.SETTINGS;
            }
            return true;
        }
        if (avatarBox().contains(mx, my)) {
            openPfpSelector();
            return true;
        }
        if (nameBox().contains(mx, my)) {
            editingUsername = true;
            return true;
        }
        if (uuidBox().contains(mx, my)) {
            GLFW.glfwSetClipboardString(mc.getWindow().getHandle(), fullUuid());
            copiedUuidTime = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    private boolean clickModules(double mx, double my, int button) {
        Box s = searchBox();
        if (s.contains(mx, my) && button == 0) {
            if (!searchQuery.isEmpty() && mx >= s.x + s.w - 14f) {
                searchQuery = "";
            } else {
                searchFocused = true;
            }
            return true;
        }

        Box area = listBox(winY + HEADER_H + 6f);
        if (!area.contains(mx, my)) return false;
        float y = area.y - scroll;
        List<ModuleCard> list = visibleCards();
        for (int i = 0; i < list.size(); i++) {
            ModuleCard c = list.get(i);
            if (sectionBefore(list, i) != null) y += SECTION_H;
            float h = c.getHeight();
            if (my >= y && my <= y + h && c.mouseClicked(area.x, y, area.w, mx, my, button)) return true;
            y += h + CARD_GAP;
        }
        return false;
    }

    private boolean clickConfigs(double mx, double my) {
        if (newConfigButton().contains(mx, my)) {
            creatingConfig = !creatingConfig;
            newConfigName = "";
            return true;
        }
        float top = winY + HEADER_H + 6f;
        if (creatingConfig) {
            if (createConfigBox().contains(mx, my)) return true;
            top += createConfigBox().h + 6f;
        }
        Box area = listBox(top);
        if (!area.contains(mx, my)) return false;
        float y = area.y - configScroll;
        for (String cfg : configList) {
            Box[] buttons = configButtons(area.x, y, area.w);
            if (buttons[0].contains(mx, my)) {
                handleLoadConfig(cfg);
                return true;
            }
            if (buttons[1].contains(mx, my)) {
                handleOverwriteConfig(cfg);
                return true;
            }
            if (buttons[2].contains(mx, my)) {
                handleDeleteConfig(cfg);
                return true;
            }
            y += CONFIG_ROW_H + CARD_GAP;
        }
        return false;
    }

    private boolean clickSettings(double mx, double my) {
        if (menuKeyButton().contains(mx, my)) {
            listeningMenuKey = true;
            return true;
        }
        List<ColorTheme> themes = ColorTheme.all();
        for (int i = 0; i < themes.size(); i++) {
            if (themeBox(i).contains(mx, my)) {
                ColorTheme.setActive(themes.get(i));
                return true;
            }
        }
        if (accentResetButton().contains(mx, my)) {
            ColorTheme.setCustomAccent(new Color(0xA855F7));
            ColorTheme.save();
            return true;
        }
        Box pick = customPicker();
        int preset = ColorPicker.presetIndex(pick.x, pick.y, pick.w, false, ACCENT_PRESETS.length, mx, my);
        if (preset >= 0) {
            ColorTheme.setCustomAccent(new Color(ACCENT_PRESETS[preset]));
            ColorTheme.save();
            return true;
        }
        int part = ColorPicker.part(pick.x, pick.y, pick.w, false, mx, my);
        if (part != ColorPicker.NONE) {
            draggingCustomPart = part;
            updateCustomPicker(mx, my);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = false;
        if (draggingCustomPart != ColorPicker.NONE) {
            draggingCustomPart = ColorPicker.NONE;
            ColorTheme.save();
        }
        forEachCard(ModuleCard::mouseReleased);
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (closing) return false;
        if (page == Page.MODULES) targetScroll -= (float) (vertical * 28.0);
        else if (page == Page.CONFIGS) targetConfigScroll -= (float) (vertical * 28.0);
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

        if (listeningMenuKey) {
            boolean reset = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE;
            BindConfig.getInstance().setKeyAndSave(reset ? GLFW.GLFW_KEY_RIGHT_SHIFT : key);
            listeningMenuKey = false;
            return true;
        }

        ModuleCard active = findCard(c -> c.isBinding() || c.isTyping());
        if (active != null) {
            active.keyPressed(key);
            return true;
        }

        if (editingUsername) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                editingUsername = false;
                saveCustomUsername();
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !customUsername.isEmpty()) {
                customUsername = customUsername.substring(0, customUsername.length() - 1);
            }
            return true;
        }

        if (creatingConfig) {
            if (key == GLFW.GLFW_KEY_ENTER) {
                handleCreateConfig();
            } else if (key == GLFW.GLFW_KEY_ESCAPE) {
                creatingConfig = false;
                newConfigName = "";
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !newConfigName.isEmpty()) {
                newConfigName = newConfigName.substring(0, newConfigName.length() - 1);
            }
            return true;
        }

        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                targetScroll = 0f;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                searchFocused = false;
                return true;
            }
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (searchFocused || !searchQuery.isEmpty()) {
                searchFocused = false;
                searchQuery = "";
                return true;
            }
            close();
            return true;
        }

        if (key == BindConfig.getInstance().getBindKey() && !searchFocused) {
            close();
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (closing) return false;
        char c = (char) input.codepoint();
        if (!Character.isDefined(c) || Character.isISOControl(c)) return super.charTyped(input);

        ModuleCard typing = findCard(ModuleCard::isTyping);
        if (typing != null) return typing.charTyped(c);

        if (editingUsername) {
            if (customUsername.length() < 20 && (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == ' ')) {
                customUsername += c;
            }
            return true;
        }
        if (creatingConfig) {
            if (newConfigName.length() < 24 && (Character.isLetterOrDigit(c) || c == '_' || c == '-')) {
                newConfigName += c;
            }
            return true;
        }
        if (page == Page.MODULES && (searchFocused || c != ' ')) {
            searchFocused = true;
            searchQuery += c;
            targetScroll = 0f;
            return true;
        }
        return super.charTyped(input);
    }

    private Path modsDir() throws java.io.IOException {
        Path dir = mc.runDirectory.toPath().resolve("mods");
        Files.createDirectories(dir);
        return dir;
    }

    private void loadCustomProfile() {
        try {
            Path userFile = modsDir().resolve("amberware_user.txt");
            if (Files.exists(userFile)) {
                String saved = Files.readString(userFile).trim();
                if (!saved.isEmpty()) customUsername = saved;
            }
        } catch (Exception ignored) {}

        if (customUsername == null || customUsername.isBlank()) {
            customUsername = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        }

        if (pfpChecked && customPfpTexture != null) return;
        pfpChecked = true;
        try {
            Path pfpFile = modsDir().resolve("amberware_pfp.png");
            if (Files.exists(pfpFile)) registerAvatar(pfpFile);
        } catch (Exception ignored) {}
    }

    private void saveCustomUsername() {
        try {
            Files.writeString(modsDir().resolve("amberware_user.txt"), customUsername);
        } catch (Exception ignored) {}
    }

    private void openPfpSelector() {
        new Thread(() -> {
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.PointerBuffer filters = stack.mallocPointer(2);
                filters.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).flip();
                String file = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(
                        "Select Profile Picture", "", filters, "Image Files", false);
                if (file == null) return;

                Path dest = modsDir().resolve("amberware_pfp.png");
                Files.copy(Path.of(file), dest, StandardCopyOption.REPLACE_EXISTING);
                mc.execute(() -> registerAvatar(dest));
            } catch (Exception ignored) {}
        }, "AmberWare avatar picker").start();
    }

    private void registerAvatar(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage image = createSmoothAvatarImage(in);
            if (image == null) return;
            Identifier id = Identifier.of("amberware", "user_pfp_" + System.currentTimeMillis());
            mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "amberware_user_pfp", image));
            if (customPfpTexture != null) mc.getTextureManager().destroyTexture(customPfpTexture);
            customPfpTexture = id;
        } catch (Exception ignored) {}
    }

    private static NativeImage createSmoothAvatarImage(InputStream in) {
        try {
            byte[] bytes = in.readAllBytes();
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            if (src == null) return NativeImage.read(new java.io.ByteArrayInputStream(bytes));

            int side = Math.min(src.getWidth(), src.getHeight());
            java.awt.image.BufferedImage square = src.getSubimage((src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
            int px = Math.round(AVATAR_SIZE * FIXED_SCALE);
            java.awt.Image averaged = square.getScaledInstance(px, px, java.awt.Image.SCALE_AREA_AVERAGING);
            java.awt.image.BufferedImage scaled = new java.awt.image.BufferedImage(px, px, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = scaled.createGraphics();
            g.drawImage(averaged, 0, 0, null);
            g.dispose();

            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(scaled, "png", out);
            return NativeImage.read(new java.io.ByteArrayInputStream(out.toByteArray()));
        } catch (Exception e) {
            return null;
        }
    }
}
