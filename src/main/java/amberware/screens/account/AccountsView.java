package amberware.screens.account;

import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.config.impl.account.AccountConfig;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.shader.Scissor;
import amberware.util.session.MicrosoftAuthenticator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public final class AccountsView {
    private static final float MAX_W = 340f;
    private static final float MAX_H = 300f;
    private static final float PAD = 12f;
    private static final float RADIUS = amberware.screens.menu.GlassUI.RADIUS;
    private static final float HEADER_H = 34f;
    private static final float SESSION_H = 38f;
    private static final float INPUT_H = 18f;
    private static final float ROW_H = 21f;

    private static final int BG = 0x0F0E14;
    private static final int TEXT = 0xECE9F2;
    private static final int MUTED = 0x928CA0;
    private static final int FAINT = 0x5F5A6E;
    private static final int RED = 0xF87171;
    private static final int BLUE = amberware.screens.menu.GlassUI.ACCENT_HI;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    private final AccountConfig config;
    private final Runnable back;
    private final Random random = new Random();
    private final Map<String, Float> hover = new HashMap<>();

    private String input = "";
    private boolean focused;
    private float scroll;
    private float scrollTarget;
    private String status = "";
    private boolean statusError;
    private long statusAt;
    private long clearArmedAt;
    private float time;

    private float x, y, w, h;
    private float mouseX, mouseY;
    private float listY, listH;
    private float fieldX, fieldW, inputY, addX, addW, randX, randW, msX, msW;
    private float clearX, clearW, backW;
    private float skinX, skinY, skinW, skinH;
    private boolean skinMode;
    private final SkinPanel skinPanel;

    public AccountsView(AccountConfig config, Runnable back) {
        this.config = config;
        this.back = back;
        this.skinPanel = new SkinPanel(this::token, config::getActiveAccountName, this::setStatus);
    }

    private String token() {
        AccountEntry entry = find(config.getActiveAccountName());
        if (entry == null || !"msa".equalsIgnoreCase(entry.getAccountType())) return null;
        return entry.getAccessToken();
    }

    private boolean activeIsMicrosoft() {
        AccountEntry entry = find(config.getActiveAccountName());
        return entry != null && "msa".equalsIgnoreCase(entry.getAccountType());
    }

    private static int c(int rgb, float a) {
        return (MathHelper.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int accentRgb() {
        return amberware.screens.menu.GlassUI.ACCENT;
    }

    private boolean over(float rx, float ry, float rw, float rh) {
        return mouseX >= rx && mouseX < rx + rw && mouseY >= ry && mouseY < ry + rh;
    }

    private void layout(int screenW, int screenH, float rise) {
        w = Math.min(MAX_W, screenW - 24f);
        h = Math.min(MAX_H, screenH - 24f);
        x = Math.round(screenW / 2f - w / 2f);
        y = Math.round(screenH / 2f - h / 2f + rise);

        inputY = y + HEADER_H + SESSION_H + 10f;
        addW = Fonts.BOLD.getWidth("Add", 5.8f) + 16f;
        randW = Fonts.BOLD.getWidth("Random", 5.8f) + 16f;
        msW = Fonts.BOLD.getWidth("Microsoft", 5.8f) + 16f;
        fieldX = x + PAD;
        fieldW = w - PAD * 2f - addW - randW - msW - 12f;
        addX = fieldX + fieldW + 4f;
        randX = addX + addW + 4f;
        msX = randX + randW + 4f;

        listY = inputY + INPUT_H + 10f;
        listH = y + h - PAD + 2f - listY;
    }

    public void render(int screenW, int screenH, float mx, float my, float alpha, float dt) {
        if (alpha <= 0.01f) return;
        mouseX = mx;
        mouseY = my;
        time += dt;
        layout(screenW, screenH, (1f - alpha) * 10f);

        scroll += (scrollTarget - scroll) * (float) (1.0 - Math.exp(-dt * 16.0));
        if (Math.abs(scrollTarget - scroll) < 0.1f) scroll = scrollTarget;

        float a = alpha;
        amberware.screens.menu.GlassUI.panel(x, y, w, h, RADIUS, a);

        drawHeader(a);
        drawSession(a);
        if (skinMode) {
            skinPanel.render(x + PAD, inputY, w - PAD * 2f, y + h - PAD - inputY, mouseX, mouseY, a, time);
        } else {
            drawInput(a);
            drawList(a, dt);
        }
    }

    private void drawHeader(float a) {
        float cy = y + HEADER_H / 2f + 1f;
        backW = 12f;
        boolean backHover = over(x + PAD - 3f, cy - 7f, backW, 14f);
        Fonts.REGULAR.draw("<", x + PAD - 1f, cy - 4.4f, 8f, c(backHover ? TEXT : MUTED, a));
        Fonts.BOLD.draw(skinMode ? "Skin" : "Accounts", x + PAD + 10f, cy - 4f, 8.2f, c(TEXT, a));
        if (skinMode) {
            Render2D.rect(x, y + HEADER_H, w, 0.5f, c(0xFFFFFF, 0.06f * a), 0f);
            return;
        }

        int count = config.getAccounts().size();
        boolean armed = System.currentTimeMillis() - clearArmedAt < 3000;
        String clear = armed ? "Click to confirm" : "Clear all";
        clearW = Fonts.BOLD.getWidth(clear, 5.6f);
        clearX = x + w - PAD - clearW;
        if (count > 0) {
            boolean ch = over(clearX - 3f, cy - 6f, clearW + 6f, 12f);
            Fonts.BOLD.draw(clear, clearX, cy - 2.7f, 5.6f, c(armed || ch ? RED : FAINT, a));
        }
        String label = count == 1 ? "1 account" : count + " accounts";
        float lx = (count > 0 ? clearX - 9f : x + w - PAD) - Fonts.REGULAR.getWidth(label, 5.6f);
        Fonts.REGULAR.draw(label, lx, cy - 2.7f, 5.6f, c(MUTED, a));
        if (count > 0) Render2D.rect(clearX - 5f, cy - 2.5f, 0.5f, 5f, c(0xFFFFFF, 0.12f * a), 0f);

        Render2D.rect(x, y + HEADER_H, w, 0.5f, c(0xFFFFFF, 0.06f * a), 0f);
    }

    private AccountEntry find(String name) {
        if (name == null) return null;
        for (AccountEntry e : config.getAccounts()) {
            if (e.getName().equalsIgnoreCase(name)) return e;
        }
        return null;
    }

    private void drawSession(float a) {
        float sy = y + HEADER_H + 8f;
        float face = 22f;
        float fx = x + PAD;
        float fy = sy + (SESSION_H - 8f - face) / 2f;
        String name = config.getActiveAccountName();

        if (name == null || name.isEmpty()) {
            Render2D.rect(fx, fy, face, face, c(0xFFFFFF, 0.05f * a), 3f);
            Fonts.BOLD.draw("Not signed in", fx + face + 8f, fy + 3f, 6.6f, c(TEXT, a));
            Fonts.REGULAR.draw("Add an account below to play as it", fx + face + 8f, fy + 12.5f, 5.4f, c(MUTED, a));
        } else {
            face(SkinManager.getSkin(name), fx, fy, face, a, 3f);
            AccountEntry entry = find(name);
            boolean msa = entry != null && "msa".equalsIgnoreCase(entry.getAccountType());
            Fonts.BOLD.draw(name, fx + face + 8f, fy + 3f, 6.6f, c(TEXT, a));
            String date = config.getActiveAccountDate();
            String sub = (msa ? "Microsoft" : "Offline") + (date != null && !date.isEmpty() ? "  ·  added " + date : "");
            Fonts.REGULAR.draw(sub, fx + face + 8f, fy + 12.5f, 5.4f, c(msa ? BLUE : MUTED, a));
        }

        float statusRight = x + w - PAD;
        skinW = 0f;
        if (!skinMode && activeIsMicrosoft()) {
            skinW = Fonts.BOLD.getWidth("Skin", 5.8f) + 16f;
            skinH = INPUT_H;
            skinX = x + w - PAD - skinW;
            skinY = fy + (face - skinH) / 2f;
            boolean hv = over(skinX, skinY, skinW, skinH);
            Render2D.rect(skinX, skinY, skinW, skinH, c(0xFFFFFF, (hv ? 0.07f : 0.03f) * a), 4f);
            Render2D.outline(skinX, skinY, skinW, skinH, 0.5f, c(0xFFFFFF, (hv ? 0.14f : 0.08f) * a), 4f);
            Fonts.BOLD.drawCentered("Skin", skinX + skinW / 2f, skinY + 6.1f, 5.8f, c(hv ? TEXT : MUTED, a));
            statusRight = skinX - 8f;
        }

        long age = System.currentTimeMillis() - statusAt;
        if (!status.isEmpty() && age < 5000) {
            float fade = MathHelper.clamp((5000 - age) / 500f, 0f, 1f) * MathHelper.clamp(age / 150f, 0f, 1f) * a;
            float sw = Fonts.REGULAR.getWidth(status, 5.4f);
            Fonts.REGULAR.draw(status, statusRight - sw, fy + 8f, 5.4f, c(statusError ? RED : MUTED, fade));
        }
    }

    private void drawInput(float a) {
        int accent = accentRgb();
        boolean fh = over(fieldX, inputY, fieldW, INPUT_H);
        Render2D.rect(fieldX, inputY, fieldW, INPUT_H, c(0x000000, 0.28f * a), 4f);
        Render2D.outline(fieldX, inputY, fieldW, INPUT_H, focused ? 0.75f : 0.5f,
                focused ? c(accent, 0.8f * a) : c(0xFFFFFF, (fh ? 0.14f : 0.08f) * a), 4f);

        float ty = inputY + 6.1f;
        if (input.isEmpty() && !focused) {
            Fonts.REGULAR.draw("Nickname", fieldX + 7f, ty, 5.8f, c(FAINT, a));
        } else {
            Fonts.BOLD.draw(input, fieldX + 7f, ty, 5.8f, c(TEXT, a));
            if (focused && (time % 1f) < 0.55f) {
                Render2D.rect(fieldX + 7.5f + Fonts.BOLD.getWidth(input, 5.8f), inputY + 4.5f, 0.6f, INPUT_H - 9f, c(TEXT, a), 0f);
            }
        }

        boolean canAdd = valid(input);
        boolean ah = canAdd && over(addX, inputY, addW, INPUT_H);
        Render2D.rect(addX, inputY, addW, INPUT_H, c(accent, (canAdd ? (ah ? 1f : 0.88f) : 0.25f) * a), 4f);
        Fonts.BOLD.drawCentered("Add", addX + addW / 2f, ty, 5.8f, c(0xFFFFFF, (canAdd ? 1f : 0.5f) * a));

        ghost(randX, randW, "Random", a);
        ghost(msX, msW, "Microsoft", a);
    }

    private void ghost(float bx, float bw, String label, float a) {
        boolean hv = over(bx, inputY, bw, INPUT_H);
        Render2D.rect(bx, inputY, bw, INPUT_H, c(0xFFFFFF, (hv ? 0.07f : 0.03f) * a), 4f);
        Render2D.outline(bx, inputY, bw, INPUT_H, 0.5f, c(0xFFFFFF, (hv ? 0.14f : 0.08f) * a), 4f);
        Fonts.BOLD.drawCentered(label, bx + bw / 2f, inputY + 6.1f, 5.8f, c(hv ? TEXT : MUTED, a));
    }

    private float contentHeight() {
        return config.getAccounts().size() * ROW_H;
    }

    private float maxScroll() {
        return Math.max(0f, contentHeight() - listH);
    }

    private void drawList(float a, float dt) {
        List<AccountEntry> accounts = config.getSortedAccounts();
        if (accounts.isEmpty()) {
            Fonts.REGULAR.drawCentered("No saved accounts", x + w / 2f, listY + listH / 2f - 6f, 6f, c(MUTED, a));
            Fonts.REGULAR.drawCentered("Type a nickname, press Random or sign in with Microsoft", x + w / 2f, listY + listH / 2f + 3f, 5.2f, c(FAINT, a));
            return;
        }

        String active = config.getActiveAccountName();
        int accent = accentRgb();
        boolean inList = over(x, listY, w, listH);
        Scissor.enable(x, listY, w, listH, 2f);
        for (int i = 0; i < accounts.size(); i++) {
            AccountEntry e = accounts.get(i);
            float ry = listY + i * ROW_H - scroll;
            if (ry + ROW_H < listY || ry > listY + listH) continue;

            String key = e.getName().toLowerCase(Locale.ROOT);
            boolean hv = inList && over(x + 4f, ry, w - 8f, ROW_H);
            float t = hover.getOrDefault(key, 0f);
            t += ((hv ? 1f : 0f) - t) * (float) (1.0 - Math.exp(-dt * 18.0));
            hover.put(key, t);
            boolean isActive = e.getName().equalsIgnoreCase(active);

            if (t > 0.01f) Render2D.rect(x + 4f, ry, w - 8f, ROW_H, c(0xFFFFFF, 0.04f * t * a), 4f);
            if (isActive) Render2D.rect(x + 4f, ry + 5f, 1.5f, ROW_H - 10f, c(accent, a), 0f);

            float face = 13f;
            float fx = x + PAD;
            face(SkinManager.getSkin(e.getName()), fx, ry + (ROW_H - face) / 2f, face, a, 2f);
            float nx = fx + face + 7f;
            Fonts.BOLD.draw(e.getName(), nx, ry + 7.3f, 6f, c(TEXT, a));
            float after = nx + Fonts.BOLD.getWidth(e.getName(), 6f) + 5f;
            boolean msa = "msa".equalsIgnoreCase(e.getAccountType());
            String meta = msa ? "Microsoft" : "Offline";
            if (e.isPinned()) meta += "  ·  pinned";
            Fonts.REGULAR.draw(meta, after, ry + 7.9f, 5.2f, c(msa ? BLUE : FAINT, a));

            float right = x + w - PAD;
            if (t > 0.02f) {
                String remove = "Remove";
                String pin = e.isPinned() ? "Unpin" : "Pin";
                float rw = Fonts.BOLD.getWidth(remove, 5.4f);
                float pw = Fonts.BOLD.getWidth(pin, 5.4f);
                boolean rh = over(right - rw - 2f, ry, rw + 4f, ROW_H);
                boolean ph = over(right - rw - 10f - pw - 2f, ry, pw + 4f, ROW_H);
                Fonts.BOLD.draw(remove, right - rw, ry + 7.9f, 5.4f, c(rh ? RED : MUTED, t * a));
                Fonts.BOLD.draw(pin, right - rw - 10f - pw, ry + 7.9f, 5.4f, c(ph ? TEXT : MUTED, t * a));
            }
            if (isActive && t < 0.98f) {
                String label = "In use";
                Fonts.BOLD.draw(label, right - Fonts.BOLD.getWidth(label, 5.4f), ry + 7.9f, 5.4f, c(accent, (1f - t) * a));
            }
        }
        Scissor.disable();

        float max = maxScroll();
        if (max > 0f) {
            float thumb = Math.max(14f, listH * listH / (listH + max));
            float ty = listY + (listH - thumb) * (scroll / max);
            Render2D.rect(x + w - 4f, ty, 1.5f, thumb, c(0xFFFFFF, 0.18f * a), 0.75f);
        }
    }

    private void face(Identifier skin, float fx, float fy, float size, float a, float radius) {
        int color = c(0xFFFFFF, a);
        Render2D.texture(skin, fx, fy, size, size, 8f / 64f, 8f / 64f, 16f / 64f, 16f / 64f, color, 0f, radius);
        float hat = size * 1.08f;
        float off = (hat - size) / 2f;
        Render2D.texture(skin, fx - off, fy - off, hat, hat, 40f / 64f, 8f / 64f, 48f / 64f, 16f / 64f, color, 0f, radius);
    }

    public boolean click(float mx, float my, int button) {
        mouseX = mx;
        mouseY = my;
        if (button != 0) return false;

        float cy = y + HEADER_H / 2f + 1f;
        if (over(x + PAD - 3f, cy - 7f, backW, 14f)) {
            if (skinMode) skinMode = false;
            else back.run();
            return true;
        }
        if (skinMode) return skinPanel.click(mx, my) || over(x, y, w, h);
        if (skinW > 0f && over(skinX, skinY, skinW, skinH)) {
            openSkin();
            return true;
        }
        if (!config.getAccounts().isEmpty() && over(clearX - 3f, cy - 6f, clearW + 6f, 12f)) {
            if (System.currentTimeMillis() - clearArmedAt < 3000) {
                config.clearAllAccounts();
                scroll = scrollTarget = 0f;
                clearArmedAt = 0;
                setStatus("All accounts removed", false);
            } else {
                clearArmedAt = System.currentTimeMillis();
            }
            return true;
        }

        if (over(fieldX, inputY, fieldW, INPUT_H)) {
            focused = true;
            return true;
        }
        focused = false;

        if (over(addX, inputY, addW, INPUT_H)) {
            if (valid(input)) {
                add(input);
                input = "";
            }
            return true;
        }
        if (over(randX, inputY, randW, INPUT_H)) {
            add(randomName());
            return true;
        }
        if (over(msX, inputY, msW, INPUT_H)) {
            microsoft();
            return true;
        }

        if (!over(x, listY, w, listH)) return over(x, y, w, h);
        List<AccountEntry> accounts = config.getSortedAccounts();
        int index = (int) Math.floor((my - listY + scroll) / ROW_H);
        if (index < 0 || index >= accounts.size()) return true;
        AccountEntry e = accounts.get(index);
        float ry = listY + index * ROW_H - scroll;
        float right = x + w - PAD;
        float rw = Fonts.BOLD.getWidth("Remove", 5.4f);
        float pw = Fonts.BOLD.getWidth(e.isPinned() ? "Unpin" : "Pin", 5.4f);
        if (over(right - rw - 2f, ry, rw + 4f, ROW_H)) {
            config.removeAccount(e);
            scrollTarget = MathHelper.clamp(scrollTarget, 0f, maxScroll());
            return true;
        }
        if (over(right - rw - 10f - pw - 2f, ry, pw + 4f, ROW_H)) {
            e.togglePinned();
            config.save();
            return true;
        }
        config.setActiveAccount(e);
        setStatus("Switched to " + e.getName(), false);
        return true;
    }

    public boolean scroll(float mx, float my, double amount) {
        mouseX = mx;
        mouseY = my;
        if (!over(x, y, w, h)) return false;
        if (skinMode) return true;
        scrollTarget = MathHelper.clamp(scrollTarget - (float) amount * ROW_H * 2f, 0f, maxScroll());
        return true;
    }

    public boolean key(int key, int modifiers) {
        if (skinMode) {
            if (skinPanel.key(key, modifiers)) return true;
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                skinMode = false;
                return true;
            }
            return false;
        }
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        if (focused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (ctrl) input = "";
                else if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (valid(input)) {
                    add(input);
                    input = "";
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                focused = false;
                return true;
            }
            if (key == GLFW.GLFW_KEY_V && ctrl) {
                StringBuilder sb = new StringBuilder(input);
                for (char ch : MinecraftClient.getInstance().keyboard.getClipboard().toCharArray()) {
                    if (sb.length() >= 16) break;
                    if (ch < 128 && (Character.isLetterOrDigit(ch) || ch == '_')) sb.append(ch);
                }
                input = sb.toString();
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            back.run();
            return true;
        }
        return false;
    }

    public boolean typed(int codepoint) {
        if (skinMode) return skinPanel.typed(codepoint);
        if (!focused) return false;
        if (codepoint < 128 && (Character.isLetterOrDigit(codepoint) || codepoint == '_') && input.length() < 16) {
            input += Character.toString(codepoint);
        }
        return true;
    }

    private static boolean valid(String name) {
        return name.length() >= 3 && name.length() <= 16;
    }

    private void add(String name) {
        AccountEntry existing = find(name);
        if (existing != null) {
            config.setActiveAccount(existing);
            setStatus("Switched to " + existing.getName(), false);
            return;
        }
        AccountEntry entry = new AccountEntry(name, LocalDate.now().format(DATE), null);
        config.addAccount(entry);
        config.setActiveAccount(entry);
        scrollTarget = maxScroll();
        setStatus("Added " + name, false);
    }

    private void microsoft() {
        setStatus("Opening Microsoft sign-in...", false);
        MicrosoftAuthenticator.login(
                s -> MinecraftClient.getInstance().execute(() -> {
                    String lower = s == null ? "" : s.toLowerCase(Locale.ROOT);
                    setStatus(s, lower.contains("fail") || lower.contains("error"));
                }),
                session -> MinecraftClient.getInstance().execute(() -> {
                    AccountEntry entry = find(session.getUsername());
                    if (entry == null) {
                        entry = new AccountEntry(session.getUsername(), LocalDate.now().format(DATE));
                        config.addAccount(entry);
                    }
                    try {
                        entry.setUuid(session.getUuidOrNull() != null ? session.getUuidOrNull().toString() : "");
                    } catch (Exception ignored) {
                        entry.setUuid("");
                    }
                    entry.setAccessToken(session.getAccessToken());
                    entry.setAccountType("msa");
                    config.setActiveAccount(entry);
                    setStatus("Signed in as " + session.getUsername(), false);
                }));
    }

    private void openSkin() {
        skinMode = true;
        focused = false;
        skinPanel.open();
    }

    public boolean filesDropped(List<Path> paths) {
        if (!activeIsMicrosoft()) {
            setStatus("Sign in with Microsoft to change your skin", true);
            return false;
        }
        if (!skinMode) openSkin();
        skinPanel.filesDropped(paths);
        return true;
    }

    private void setStatus(String text, boolean error) {
        status = text == null ? "" : text;
        statusError = error;
        statusAt = System.currentTimeMillis();
    }

    private String randomName() {
        char[] vowels = {'a', 'e', 'i', 'o', 'u'};
        char[] consonants = "bcdfghjklmnprstvwxyz".toCharArray();
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder();
            int len = 6 + random.nextInt(5);
            boolean vowel = random.nextBoolean();
            for (int i = 0; i < len; i++) {
                boolean v = (i % 2 == 0) == vowel;
                sb.append(v ? vowels[random.nextInt(vowels.length)] : consonants[random.nextInt(consonants.length)]);
            }
            if (random.nextInt(100) < 30) sb.append(random.nextInt(100));
            String name = Character.toUpperCase(sb.charAt(0)) + sb.substring(1);
            if (name.length() <= 16 && find(name) == null) return name;
        }
        return "Player" + (System.currentTimeMillis() % 10000);
    }

    public void save() {
        config.save();
    }
}
