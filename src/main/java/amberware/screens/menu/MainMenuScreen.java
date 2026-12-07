package amberware.screens.menu;

import java.nio.file.Path;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import amberware.Initialization;
import amberware.screens.account.AccountsView;
import amberware.util.config.impl.account.AccountConfig;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.sounds.SoundManager;

import java.awt.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class MainMenuScreen extends Screen {
    private static final Identifier STEVE_SKIN = Identifier.of("minecraft", "textures/entity/player/wide/steve.png");

    private static final float FIXED_GUI_SCALE = 2.0f;

    private static final int BUTTON_SIZE = 42;
    private static final int BUTTON_SPACING = 16;
    private static final float BLUR_RADIUS = 15f;
    private static final float OUTLINE_THICKNESS = 1f;
    private static final String[] BUTTON_ICONS = {"a", "b", "x", "s", "i"};

    private static final Identifier LOGO_TEXTURE = Identifier.of("amberware", "textures/menu/long_logo.png");
    private static final float LOGO_W = 1663f;
    private static final float LOGO_H = 936f;

    private float weatherIntensity = 0f;

    private static final long UNLOCK_FADE_DURATION = 300L;
    private static final long MENU_APPEAR_DURATION = 800L;
    private static final long MENU_APPEAR_DELAY = 200L;
    private static final long VIEW_FADE_OUT_DURATION = 200L;
    private static final long VIEW_FADE_IN_DURATION = 250L;
    private static final float SLIDE_DISTANCE = 40f;

    private static final float ZOOM_INITIAL = 1.08f;
    private static final float ZOOM_NORMAL = 1.0f;
    private static final float ZOOM_SPEED = 3f;

    private enum View { MAIN_MENU, ALT_SCREEN }
    private enum TransitionPhase { NONE, FADE_OUT, FADE_IN }

    private View currentView = View.MAIN_MENU;
    private View targetView = View.MAIN_MENU;
    private TransitionPhase transitionPhase = TransitionPhase.NONE;
    private long transitionStart = 0L;

    private long screenStartTime = 0L;
    private boolean initialized = false;
    private long lastRenderTime = 0L;

        private float[] buttonHoverProgress = new float[6];
    private int hoveredButton = -1;
    
    private boolean isUnlocked = false;
    private long unlockTime = 0L;
    private float unlockTextPulse = 0f;

    private float currentZoom = ZOOM_INITIAL;
    private float targetZoom = ZOOM_INITIAL;

    private final AccountConfig accountConfig;
    private final AccountsView accountsView;

    public MainMenuScreen() {
        super(Text.literal("Main Menu"));
        this.accountConfig = AccountConfig.getInstance();
        this.accountConfig.load();
        this.accountsView = new AccountsView(accountConfig, () -> {
            switchToView(View.MAIN_MENU);
            accountConfig.save();
        });
    }

    @Override
    protected void init() {
        initialized = false;
    }

    private int getFixedScaledWidth() {
        return (int) Math.ceil((double) client.getWindow().getFramebufferWidth() / FIXED_GUI_SCALE);
    }

    private int getFixedScaledHeight() {
        return (int) Math.ceil((double) client.getWindow().getFramebufferHeight() / FIXED_GUI_SCALE);
    }

    private float getScaleMultiplier() {
        float currentScale = (float) client.getWindow().getScaleFactor();
        return currentScale / FIXED_GUI_SCALE;
    }

    private float toFixedCoord(double coord) {
        float currentScale = (float) client.getWindow().getScaleFactor();
        return (float) (coord * currentScale / FIXED_GUI_SCALE);
    }

    private void unlock() {
        if (!isUnlocked) {
            isUnlocked = true;
            unlockTime = Util.getMeasuringTimeMs();
            targetZoom = ZOOM_NORMAL;
        }
    }

    private float getUnlockTextAlpha(long currentTime) {
        if (!isUnlocked) return 1f;
        long elapsed = currentTime - unlockTime;
        return 1f - MathHelper.clamp((float) elapsed / UNLOCK_FADE_DURATION, 0f, 1f);
    }

    private float getMenuProgress(long currentTime) {
        if (!isUnlocked) return 0f;
        long elapsed = currentTime - unlockTime - MENU_APPEAR_DELAY;
        if (elapsed < 0) return 0f;
        return MathHelper.clamp((float) elapsed / MENU_APPEAR_DURATION, 0f, 1f);
    }

    private float easeOutCubic(float x) {
        return 1f - (float) Math.pow(1f - x, 3);
    }

    private float easeInCubic(float x) {
        return x * x * x;
    }

    private float easeOutQuart(float x) {
        return 1f - (float) Math.pow(1f - x, 4);
    }

    private void switchToView(View view) {
        if (currentView != view && transitionPhase == TransitionPhase.NONE) {
            targetView = view;
            transitionPhase = TransitionPhase.FADE_OUT;
            transitionStart = Util.getMeasuringTimeMs();
        }
    }

    private void updateTransition(long currentTime) {
        if (transitionPhase == TransitionPhase.NONE) return;

        long elapsed = currentTime - transitionStart;

        if (transitionPhase == TransitionPhase.FADE_OUT) {
            if (elapsed >= VIEW_FADE_OUT_DURATION) {
                currentView = targetView;
                transitionPhase = TransitionPhase.FADE_IN;
                transitionStart = currentTime;
            }
        } else if (transitionPhase == TransitionPhase.FADE_IN) {
            if (elapsed >= VIEW_FADE_IN_DURATION) {
                transitionPhase = TransitionPhase.NONE;
            }
        }
    }

    private float getMainMenuAlpha(long currentTime) {
        if (currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE) {
            return 0f;
        }
        if (currentView == View.MAIN_MENU && transitionPhase == TransitionPhase.NONE) {
            return 1f;
        }

        long elapsed = currentTime - transitionStart;

        if (transitionPhase == TransitionPhase.FADE_OUT) {
            if (currentView == View.MAIN_MENU) {
                return 1f - easeInCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_OUT_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        } else if (transitionPhase == TransitionPhase.FADE_IN) {
            if (currentView == View.MAIN_MENU) {
                return easeOutCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_IN_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        }

        return currentView == View.MAIN_MENU ? 1f : 0f;
    }

    private float getAltScreenAlpha(long currentTime) {
        if (currentView == View.MAIN_MENU && transitionPhase == TransitionPhase.NONE) {
            return 0f;
        }
        if (currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE) {
            return 1f;
        }

        long elapsed = currentTime - transitionStart;

        if (transitionPhase == TransitionPhase.FADE_OUT) {
            if (currentView == View.ALT_SCREEN) {
                return 1f - easeInCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_OUT_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        } else if (transitionPhase == TransitionPhase.FADE_IN) {
            if (currentView == View.ALT_SCREEN) {
                return easeOutCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_IN_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        }

        return currentView == View.ALT_SCREEN ? 1f : 0f;
    }

    private void drawBackground(float zoom) {
        int screenWidth = getFixedScaledWidth();
        int screenHeight = getFixedScaledHeight();

        float zoomedWidth = screenWidth * zoom;
        float zoomedHeight = screenHeight * zoom;
        float offsetX = (screenWidth - zoomedWidth) / 2f;
        float offsetY = (screenHeight - zoomedHeight) / 2f;

        MenuScene.tick();
        MenuScene.render(weatherIntensity);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long currentTime = Util.getMeasuringTimeMs();

        if (!initialized) {
            screenStartTime = currentTime;
            lastRenderTime = currentTime;
            initialized = true;
        }

        float deltaTime = (currentTime - lastRenderTime) / 1000f;
        lastRenderTime = currentTime;
        deltaTime = MathHelper.clamp(deltaTime, 0f, 0.1f);

        updateTransition(currentTime);

        unlockTextPulse += deltaTime * 3f;
        currentZoom = MathHelper.lerp(deltaTime * ZOOM_SPEED, currentZoom, targetZoom);
        weatherIntensity = MathHelper.clamp(weatherIntensity + deltaTime * 0.9f, 0f, 1f);

        int fixedWidth = getFixedScaledWidth();
        int fixedHeight = getFixedScaledHeight();

        float unlockTextAlpha = getUnlockTextAlpha(currentTime);
        float menuProgress = easeOutQuart(getMenuProgress(currentTime));

        float mainAlpha = getMainMenuAlpha(currentTime);
        float altAlpha = getAltScreenAlpha(currentTime);

        float scaledMouseX = toFixedCoord(mouseX);
        float scaledMouseY = toFixedCoord(mouseY);

        boolean canInteractMain = currentView == View.MAIN_MENU && transitionPhase == TransitionPhase.NONE && menuProgress > 0.8f;
        boolean canInteractAlt = currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE;

        hoveredButton = canInteractMain ? getHoveredButton(scaledMouseX, scaledMouseY, fixedWidth, fixedHeight, menuProgress) : -1;
        updateButtonAnimations(deltaTime, fixedHeight);

        Render2D.beginOverlay();

        drawBackground(currentZoom);

        if (mainAlpha > 0.01f) {
            renderMainMenuContent(fixedWidth, fixedHeight, scaledMouseX, scaledMouseY, menuProgress, mainAlpha, unlockTextAlpha, currentTime);
        }

        if (altAlpha > 0.01f) {
            accountsView.render(fixedWidth, fixedHeight, scaledMouseX, scaledMouseY, altAlpha, deltaTime);
        }

        Render2D.blur(scaledMouseX, scaledMouseY, 1, 1, BLUR_RADIUS, 1, new Color(128, 128, 128, 0).getRGB());

        Fonts.TEST.drawCentered("AmberWare", fixedWidth / 2f, fixedHeight - 9, 5f, new Color(140, 120, 180, 90).getRGB());

        Render2D.blur(scaledMouseX, scaledMouseY, 1, 1, BLUR_RADIUS, 1, new Color(128, 128, 128, 0).getRGB());

        Render2D.endOverlay();
    }

    private static final float LOGO_WIDTH = 250f;
    private static final float CARD_W = 264f;
    private static final float CARD_PAD = 10f;
    private static final float BTN_H = 30f;
    private static final float BTN_GAP = 6f;
    private static final float QUIT_H = 24f;
    private static final String[] NAV_LABELS = {"Singleplayer", "Multiplayer", "Accounts", "Options"};
    private static final String[] NAV_ICONS = {"a", "b", "x", "s"};
    private static final int QUIT = 4, ACCOUNT = 5;

    private float logoH() {
        return LOGO_WIDTH * (LOGO_H / LOGO_W);
    }

    private float cardH() {
        return CARD_PAD * 2f + NAV_LABELS.length * BTN_H + (NAV_LABELS.length - 1) * BTN_GAP;
    }

    private float blockTop(int screenHeight) {
        float total = logoH() + 2f + cardH() + 10f + QUIT_H;
        return screenHeight / 2f - total / 2f - 6f;
    }

    private float cardX(int screenWidth) {
        return screenWidth / 2f - CARD_W / 2f;
    }

    private float cardY(int screenHeight) {
        return blockTop(screenHeight) + logoH() + 2f;
    }

    private float buttonY(int screenHeight, int index) {
        return cardY(screenHeight) + CARD_PAD + index * (BTN_H + BTN_GAP);
    }

    private float quitY(int screenHeight) {
        return cardY(screenHeight) + cardH() + 10f;
    }

    private float quitW() {
        return 92f;
    }

    private String accountName() {
        return client == null || client.getSession() == null ? "Player" : client.getSession().getUsername();
    }

    private float[] accountPill(int screenHeight) {
        float h = 28f;
        float w = h + 10f + Math.max(GlassUI.TITLE.getWidth(accountName(), 7.6f), GlassUI.BODY.getWidth("Switch account", 5.8f)) + 14f;
        return new float[]{16f, screenHeight - h - 16f, w, h};
    }

    private void renderMainMenuContent(int screenWidth, int screenHeight, float mouseX, float mouseY, float menuProgress, float alpha, float unlockTextAlpha, long currentTime) {
        float lockedLogoY = screenHeight / 2f - logoH() / 2f - 14f;
        float logoY = MathHelper.lerp(menuProgress, lockedLogoY, blockTop(screenHeight));
        float logoW = MathHelper.lerp(menuProgress, LOGO_WIDTH * 1.12f, LOGO_WIDTH);
        GlassUI.logo(screenWidth / 2f, logoY + (LOGO_WIDTH - logoW) * 0.28f, logoW, alpha);

        if (unlockTextAlpha > 0.01f && alpha > 0.5f) {
            renderUnlockText(unlockTextAlpha * alpha, screenWidth, (int) (lockedLogoY + logoH() + 18f));
        }

        if (menuProgress > 0.01f) {
            renderCard(screenWidth, screenHeight, menuProgress, alpha);
            renderBottomBar(screenWidth, screenHeight, menuProgress, alpha);
        }
    }

    private void renderCard(int screenWidth, int screenHeight, float menuProgress, float alpha) {
        float lift = (1f - menuProgress) * 18f;
        float x = cardX(screenWidth);
        float y = cardY(screenHeight) + lift;
        GlassUI.panel(x, y, CARD_W, cardH(), alpha * menuProgress);

        for (int i = 0; i < NAV_LABELS.length; i++) {
            float delay = 0.12f + i * 0.08f;
            float p = GlassUI.easeOut((menuProgress - delay) / 0.55f);
            float by = buttonY(screenHeight, i) + lift + (1f - p) * 8f;
            GlassUI.button(x + CARD_PAD, by, CARD_W - CARD_PAD * 2f, BTN_H, NAV_LABELS[i], NAV_ICONS[i],
                    buttonHoverProgress[i], i == 0 ? GlassUI.Kind.PRIMARY : GlassUI.Kind.NORMAL, false, alpha * p);
        }

        float qp = GlassUI.easeOut((menuProgress - 0.5f) / 0.5f);
        GlassUI.button(screenWidth / 2f - quitW() / 2f, quitY(screenHeight) + lift, quitW(), QUIT_H, "Quit", "i",
                buttonHoverProgress[QUIT], GlassUI.Kind.DANGER, true, alpha * qp);
    }

    private void renderBottomBar(int screenWidth, int screenHeight, float menuProgress, float alpha) {
        float a = alpha * GlassUI.easeOut((menuProgress - 0.35f) / 0.65f);
        if (a <= 0.01f) return;
        float drop = (1f - menuProgress) * 10f;

        float[] pill = accountPill(screenHeight);
        float hover = buttonHoverProgress[ACCOUNT];
        GlassUI.panel(pill[0], pill[1] + drop, pill[2], pill[3], pill[3] / 2f, a);
        if (hover > 0.01f) {
            Render2D.outline(pill[0], pill[1] + drop, pill[2], pill[3], 0.6f, GlassUI.argb(GlassUI.ACCENT_HI, 0.4f * hover * a), pill[3] / 2f);
        }
        float av = pill[3] - 8f;
        GlassUI.avatar(pill[0] + 4f, pill[1] + drop + 4f, av, accountName(), a);
        float tx = pill[0] + 4f + av + 8f;
        GlassUI.TITLE.draw(accountName(), tx, pill[1] + drop + 5.5f, 7.6f, GlassUI.argb(GlassUI.TEXT, a));
        GlassUI.BODY.draw("Switch account", tx, pill[1] + drop + 15.5f, 5.8f,
                GlassUI.argb(GlassUI.mix(GlassUI.TEXT_FAINT, GlassUI.ACCENT_HI, hover), a));

        LocalTime now = LocalTime.now();
        String time = now.format(DateTimeFormatter.ofPattern("HH:mm"));
        String date = java.time.LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", java.util.Locale.ENGLISH));
        float right = screenWidth - 18f;
        float timeSize = 22f;
        float tw = GlassUI.TITLE.getWidth(time, timeSize);
        GlassUI.TITLE.draw(time, right - tw, screenHeight - 50f + drop, timeSize, GlassUI.argb(GlassUI.TEXT, 0.92f * a));
        float dw = GlassUI.BODY.getWidth(date, 6.6f);
        GlassUI.BODY.draw(date, right - dw, screenHeight - 25f + drop, 6.6f, GlassUI.argb(GlassUI.TEXT_DIM, 0.8f * a));
    }

    private void updateButtonAnimations(float deltaTime, int screenHeight) {
        for (int i = 0; i < buttonHoverProgress.length; i++) {
            buttonHoverProgress[i] = GlassUI.approach(buttonHoverProgress[i], hoveredButton == i ? 1f : 0f, deltaTime, 14f);
        }
    }

    private void renderUnlockText(float opacity, int screenWidth, int y) {
        if (opacity < 0.01f) return;
        float pulse = (float) Math.sin(unlockTextPulse) * 0.18f + 0.82f;
        GlassUI.BODY.drawCentered("Click anywhere to start", screenWidth / 2f, y, 7.4f,
                GlassUI.argb(GlassUI.TEXT_DIM, opacity * pulse));
    }

    private int getHoveredButton(float mouseX, float mouseY, int screenWidth, int screenHeight, float menuProgress) {
        if (menuProgress < 0.6f) return -1;
        float x = cardX(screenWidth) + CARD_PAD;
        float w = CARD_W - CARD_PAD * 2f;
        for (int i = 0; i < NAV_LABELS.length; i++) {
            if (GlassUI.inside(mouseX, mouseY, x, buttonY(screenHeight, i), w, BTN_H)) return i;
        }
        if (GlassUI.inside(mouseX, mouseY, screenWidth / 2f - quitW() / 2f, quitY(screenHeight), quitW(), QUIT_H)) return QUIT;
        float[] pill = accountPill(screenHeight);
        if (GlassUI.inside(mouseX, mouseY, pill[0], pill[1], pill[2], pill[3])) return ACCOUNT;
        return -1;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (transitionPhase != TransitionPhase.NONE) return false;

        float scaledMouseX = toFixedCoord(click.x());
        float scaledMouseY = toFixedCoord(click.y());

        if (currentView == View.MAIN_MENU) {
            if (!isUnlocked) {
                unlock();
                return true;
            }

            if (click.button() == 0 && hoveredButton >= 0) {
                handleMainMenuButtonClick(hoveredButton);
                return true;
            }
        } else if (currentView == View.ALT_SCREEN) {
            return accountsView.click(scaledMouseX, scaledMouseY, click.button());
        }

        return super.mouseClicked(click, doubled);
    }

    private void handleMainMenuButtonClick(int index) {
        switch (index) {
            case 0 -> this.client.setScreen(new AmberWorldsScreen(this));
            case 1 -> this.client.setScreen(new AmberServersScreen(this));
            case 2, ACCOUNT -> switchToView(View.ALT_SCREEN);
            case 3 -> this.client.setScreen(new OptionsScreen(this, this.client.options));
            case QUIT -> this.client.scheduleStop();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (currentView != View.ALT_SCREEN || transitionPhase != TransitionPhase.NONE) return false;
        if (accountsView.scroll(toFixedCoord(mouseX), toFixedCoord(mouseY), verticalAmount)) return true;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (transitionPhase != TransitionPhase.NONE) return false;

        if (currentView == View.MAIN_MENU) {
            if (!isUnlocked) {
                unlock();
                return true;
            }
        } else if (currentView == View.ALT_SCREEN) {
            if (accountsView.key(input.key(), input.modifiers())) return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE && accountsView.typed(input.codepoint())) {
            return true;
        }
        return super.charTyped(input);
    }

    private Identifier getSkinTexturePath(SkinTextures skinTextures) {
        if (skinTextures == null || skinTextures.body() == null) {
            return STEVE_SKIN;
        }
        try {
            return skinTextures.body().texturePath();
        } catch (Exception e) {
            return STEVE_SKIN;
        }
    }

    private Identifier getSkinForPlayer(String playerName) {
        if (client == null || client.player == null || client.player.networkHandler == null) {
            return STEVE_SKIN;
        }
        for (PlayerListEntry entry : client.player.networkHandler.getPlayerList()) {
            if (entry.getProfile() != null && entry.getProfile().name().equalsIgnoreCase(playerName)) {
                try {
                    SkinTextures skinTextures = entry.getSkinTextures();
                    Identifier skin = getSkinTexturePath(skinTextures);
                    if (skin != null && !skin.equals(STEVE_SKIN)) {
                        return skin;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        return STEVE_SKIN;
    }

    private Identifier getLocalPlayerSkin() {
        if (client == null || client.player == null || client.player.networkHandler == null) {
            return STEVE_SKIN;
        }
        try {
            PlayerListEntry entry = client.player.networkHandler.getPlayerListEntry(client.player.getUuid());
            if (entry != null) {
                SkinTextures skinTextures = entry.getSkinTextures();
                return getSkinTexturePath(skinTextures);
            }
        } catch (Exception ignored) {
        }
        return STEVE_SKIN;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        drawBackground(currentZoom);
    }

    @Override
    public void onFilesDropped(List<Path> paths) {
        if (currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE && accountsView.filesDropped(paths)) return;
        super.onFilesDropped(paths);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (MathHelper.clamp(alpha, 0, 255) << 24);
    }
}
