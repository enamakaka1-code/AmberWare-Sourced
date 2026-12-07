package amberware.screens.account;

import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

final class SkinPanel {
    private static final float INPUT_H = 18f;
    private static final float PREVIEW_W = 64f;
    private static final int TEXT = 0xECE9F2;
    private static final int MUTED = 0x928CA0;
    private static final int FAINT = 0x5F5A6E;
    private static final int RED = 0xF87171;

    private final Supplier<String> token;
    private final Supplier<String> accountName;
    private final BiConsumer<String, Boolean> status;

    private SkinChanger.Profile profile;
    private boolean loading;
    private boolean busy;
    private boolean slim;
    private String input = "";
    private boolean focused;
    private Identifier preview;
    private String previewUrl;
    private boolean previewLegacy;
    private int previewSerial;

    private float x, y, w, h, mouseX, mouseY;
    private float rx, rw, fieldW, applyX, applyW, uploadX, uploadW, resetX, resetW, rowB, rowC, rowD;
    private float classicX, slimX, segW;
    private final List<float[]> capeChips = new ArrayList<>();
    private final List<String> capeIds = new ArrayList<>();

    SkinPanel(Supplier<String> token, Supplier<String> accountName, BiConsumer<String, Boolean> status) {
        this.token = token;
        this.accountName = accountName;
        this.status = status;
    }

    private static int c(int rgb, float a) {
        return (MathHelper.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int accent() {
        return ColorTheme.getActive().accent.getRGB() & 0xFFFFFF;
    }

    private boolean over(float bx, float by, float bw, float bh) {
        return mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
    }

    void open() {
        focused = false;
        input = "";
        loading = true;
        run(SkinChanger.profile(token.get()), null);
    }

    void render(float x, float y, float w, float h, float mx, float my, float a, float time) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        mouseX = mx;
        mouseY = my;
        layout();
        drawPreview(a);
        drawControls(a, time);
    }

    private void layout() {
        rx = x + PREVIEW_W + 10f;
        rw = w - PREVIEW_W - 10f;
        applyW = Fonts.BOLD.getWidth("Apply", 5.8f) + 16f;
        fieldW = rw - applyW - 4f;
        applyX = rx + fieldW + 4f;
        rowB = y + 8f + INPUT_H + 8f;
        uploadW = Fonts.BOLD.getWidth("Upload PNG", 5.8f) + 16f;
        uploadX = rx;
        resetW = Fonts.BOLD.getWidth("Reset to default", 5.8f) + 16f;
        resetX = uploadX + uploadW + 4f;
        rowC = rowB + INPUT_H + 18f;
        segW = Math.max(Fonts.BOLD.getWidth("Classic", 5.8f), Fonts.BOLD.getWidth("Slim", 5.8f)) + 18f;
        classicX = rx;
        slimX = rx + segW;
        rowD = rowC + INPUT_H + 18f;
    }

    private void drawPreview(float a) {
        Render2D.rect(x, y, PREVIEW_W, h, c(0x000000, 0.22f * a), 5f);
        Render2D.outline(x, y, PREVIEW_W, h, 0.5f, c(0xFFFFFF, 0.06f * a), 5f);
        Identifier skin = preview != null ? preview : SkinManager.getSkin(accountName.get());
        boolean thin = profile != null ? profile.slim() : slim;
        float u = Math.min(3f, (h - 22f) / 32f);
        float cx = x + PREVIEW_W / 2f;
        float top = y + (h - 14f - 32f * u) / 2f;
        int color = c(0xFFFFFF, a);
        int arm = thin ? 3 : 4;
        boolean legacy = preview != null && previewLegacy;

        part(skin, cx - 4 * u, top, 8, 8, 8, 8, u, color);
        part(skin, cx - 4 * u, top + 8 * u, 8, 12, 20, 20, u, color);
        part(skin, cx - (4 + arm) * u, top + 8 * u, arm, 12, 44, 20, u, color);
        part(skin, cx + 4 * u, top + 8 * u, arm, 12, legacy ? 44 : 36, legacy ? 20 : 52, u, color);
        part(skin, cx - 4 * u, top + 20 * u, 4, 12, 4, 20, u, color);
        part(skin, cx, top + 20 * u, 4, 12, legacy ? 4 : 20, legacy ? 20 : 52, u, color);
        overlay(skin, cx - 4 * u, top, 8, 8, 40, 8, u, color);
        if (!legacy) {
            overlay(skin, cx - 4 * u, top + 8 * u, 8, 12, 20, 36, u, color);
            overlay(skin, cx - (4 + arm) * u, top + 8 * u, arm, 12, 44, 36, u, color);
            overlay(skin, cx + 4 * u, top + 8 * u, arm, 12, 52, 52, u, color);
            overlay(skin, cx - 4 * u, top + 20 * u, 4, 12, 4, 36, u, color);
            overlay(skin, cx, top + 20 * u, 4, 12, 4, 52, u, color);
        }

        String label = loading ? "Loading..." : profile == null ? "" : profile.skinUrl() == null ? "Default" : thin ? "Slim" : "Classic";
        Fonts.REGULAR.drawCentered(label, cx, y + h - 11f, 5.2f, c(MUTED, a));
    }

    private static void part(Identifier skin, float px, float py, int pw, int ph, int su, int sv, float u, int color) {
        Render2D.texture(skin, px, py, pw * u, ph * u, su / 64f, sv / 64f, (su + pw) / 64f, (sv + ph) / 64f, color, 0f, 0f);
    }

    private static void overlay(Identifier skin, float px, float py, int pw, int ph, int su, int sv, float u, int color) {
        float grow = u * 0.25f;
        Render2D.texture(skin, px - grow, py - grow, pw * u + grow * 2, ph * u + grow * 2,
                su / 64f, sv / 64f, (su + pw) / 64f, (sv + ph) / 64f, color, 0f, 0f);
    }

    private void drawControls(float a, float time) {
        int accent = accent();
        boolean idle = !busy && !loading;

        Fonts.REGULAR.draw("Copy a player's skin or paste an image link", rx, y, 5.2f, c(MUTED, a));
        float fy = y + 8f;
        boolean fh = over(rx, fy, fieldW, INPUT_H);
        Render2D.rect(rx, fy, fieldW, INPUT_H, c(0x000000, 0.28f * a), 4f);
        Render2D.outline(rx, fy, fieldW, INPUT_H, focused ? 0.75f : 0.5f,
                focused ? c(accent, 0.8f * a) : c(0xFFFFFF, (fh ? 0.14f : 0.08f) * a), 4f);
        float ty = fy + 6.1f;
        if (input.isEmpty() && !focused) {
            Fonts.REGULAR.draw("Player name or https://...", rx + 7f, ty, 5.8f, c(FAINT, a));
        } else {
            String shown = input;
            float max = fieldW - 16f;
            while (shown.length() > 1 && Fonts.BOLD.getWidth(shown, 5.8f) > max) shown = shown.substring(1);
            Fonts.BOLD.draw(shown, rx + 7f, ty, 5.8f, c(TEXT, a));
            if (focused && (time % 1f) < 0.55f) {
                Render2D.rect(rx + 7.5f + Fonts.BOLD.getWidth(shown, 5.8f), fy + 4.5f, 0.6f, INPUT_H - 9f, c(TEXT, a), 0f);
            }
        }
        boolean canApply = idle && !input.isBlank();
        boolean ah = canApply && over(applyX, fy, applyW, INPUT_H);
        Render2D.rect(applyX, fy, applyW, INPUT_H, c(accent, (canApply ? (ah ? 1f : 0.88f) : 0.25f) * a), 4f);
        Fonts.BOLD.drawCentered("Apply", applyX + applyW / 2f, ty, 5.8f, c(0xFFFFFF, (canApply ? 1f : 0.5f) * a));

        ghost(uploadX, rowB, uploadW, "Upload PNG", false, idle, a);
        ghost(resetX, rowB, resetW, "Reset to default", true, idle && profile != null && profile.skinUrl() != null, a);
        Fonts.REGULAR.draw("or drop a 64x64 .png onto this window", rx, rowB + INPUT_H + 4f, 5f, c(FAINT, a));

        Fonts.REGULAR.draw("Arms", rx, rowC - 8f, 5.2f, c(MUTED, a));
        boolean current = profile != null ? profile.slim() : slim;
        segment(classicX, "Classic", !current, idle, a, accent, true);
        segment(slimX, "Slim", current, idle, a, accent, false);

        Fonts.REGULAR.draw("Mojang cape", rx, rowD - 8f, 5.2f, c(MUTED, a));
        capeChips.clear();
        capeIds.clear();
        if (profile == null) {
            Fonts.REGULAR.draw(loading ? "Loading..." : "Couldn't load the account", rx, rowD + 4f, 5.4f, c(FAINT, a));
        } else if (profile.capes().isEmpty()) {
            Fonts.REGULAR.draw("This account owns no Mojang capes", rx, rowD + 4f, 5.4f, c(FAINT, a));
        } else {
            float cx = rx, cy = rowD;
            SkinChanger.Cape active = profile.activeCape();
            List<String[]> chips = new ArrayList<>();
            chips.add(new String[]{null, "None"});
            for (SkinChanger.Cape cape : profile.capes()) chips.add(new String[]{cape.id(), cape.alias()});
            for (String[] chip : chips) {
                float cw = Fonts.BOLD.getWidth(chip[1], 5.4f) + 12f;
                if (cx + cw > rx + rw) {
                    cx = rx;
                    cy += 15f;
                }
                if (cy + 12f > y + h - 10f) break;
                boolean on = chip[0] == null ? active == null : active != null && chip[0].equals(active.id());
                boolean hv = idle && over(cx, cy, cw, 12f);
                Render2D.rect(cx, cy, cw, 12f, on ? c(accent, 0.9f * a) : c(0xFFFFFF, (hv ? 0.08f : 0.03f) * a), 6f);
                if (!on) Render2D.outline(cx, cy, cw, 12f, 0.5f, c(0xFFFFFF, (hv ? 0.16f : 0.08f) * a), 6f);
                Fonts.BOLD.drawCentered(chip[1], cx + cw / 2f, cy + 3.6f, 5.4f, c(on ? 0xFFFFFF : hv ? TEXT : MUTED, a));
                capeChips.add(new float[]{cx, cy, cw});
                capeIds.add(chip[0]);
                cx += cw + 4f;
            }
        }

        String foot = busy ? "Talking to Mojang..." : "Changes your real skin on every server";
        Fonts.REGULAR.draw(foot, rx, y + h - 7f, 5f, c(busy ? accent : FAINT, a));
    }

    private void ghost(float bx, float by, float bw, String label, boolean danger, boolean enabled, float a) {
        boolean hv = enabled && over(bx, by, bw, INPUT_H);
        Render2D.rect(bx, by, bw, INPUT_H, c(0xFFFFFF, (hv ? 0.07f : 0.03f) * a), 4f);
        Render2D.outline(bx, by, bw, INPUT_H, 0.5f, c(0xFFFFFF, (hv ? 0.14f : 0.08f) * a), 4f);
        int color = !enabled ? FAINT : hv ? (danger ? RED : TEXT) : MUTED;
        Fonts.BOLD.drawCentered(label, bx + bw / 2f, by + 6.1f, 5.8f, c(color, a));
    }

    private void segment(float sx, String label, boolean on, boolean enabled, float a, int accent, boolean left) {
        boolean hv = enabled && !on && over(sx, rowC, segW, INPUT_H);
        Render2D.rect(sx, rowC, segW, INPUT_H, on ? c(accent, 0.9f * a) : c(0xFFFFFF, (hv ? 0.07f : 0.03f) * a), 4f);
        if (!on) Render2D.outline(sx, rowC, segW, INPUT_H, 0.5f, c(0xFFFFFF, (hv ? 0.14f : 0.08f) * a), 4f);
        Fonts.BOLD.drawCentered(label, sx + segW / 2f, rowC + 6.1f, 5.8f, c(on ? 0xFFFFFF : hv ? TEXT : MUTED, a));
    }

    boolean click(float mx, float my) {
        mouseX = mx;
        mouseY = my;
        float fy = y + 8f;
        if (over(rx, fy, fieldW, INPUT_H)) {
            focused = true;
            return true;
        }
        focused = false;
        if (busy || loading) return over(x, y, w, h);

        if (over(applyX, fy, applyW, INPUT_H)) {
            apply();
            return true;
        }
        if (over(uploadX, rowB, uploadW, INPUT_H)) {
            pickFile();
            return true;
        }
        if (profile != null && profile.skinUrl() != null && over(resetX, rowB, resetW, INPUT_H)) {
            run(SkinChanger.reset(token.get()), "Skin reset to default");
            return true;
        }
        boolean current = profile != null ? profile.slim() : slim;
        if (over(classicX, rowC, segW, INPUT_H) && current) {
            setArms(false);
            return true;
        }
        if (over(slimX, rowC, segW, INPUT_H) && !current) {
            setArms(true);
            return true;
        }
        for (int i = 0; i < capeChips.size(); i++) {
            float[] chip = capeChips.get(i);
            if (over(chip[0], chip[1], chip[2], 12f)) {
                String id = capeIds.get(i);
                SkinChanger.Cape active = profile == null ? null : profile.activeCape();
                boolean already = id == null ? active == null : active != null && id.equals(active.id());
                if (!already) run(SkinChanger.equipCape(token.get(), id), id == null ? "Cape hidden" : "Cape changed");
                return true;
            }
        }
        return over(x, y, w, h);
    }

    private void setArms(boolean toSlim) {
        slim = toSlim;
        if (profile != null && profile.skinUrl() != null) {
            run(SkinChanger.fromUrl(token.get(), profile.skinUrl(), toSlim), toSlim ? "Switched to slim arms" : "Switched to classic arms");
        }
    }

    private void apply() {
        String text = input.trim();
        if (text.isEmpty()) return;
        if (text.startsWith("http://") || text.startsWith("https://")) {
            run(SkinChanger.fromUrl(token.get(), text, slim), "Skin changed");
        } else if (text.matches("[A-Za-z0-9_]{1,16}")) {
            run(SkinChanger.copyPlayer(token.get(), text), "Copied " + text + "'s skin");
        } else {
            status.accept("Type a player name or an image link", true);
            return;
        }
        input = "";
    }

    private void pickFile() {
        new Thread(() -> {
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.PointerBuffer filters = stack.mallocPointer(1);
                filters.put(stack.UTF8("*.png")).flip();
                String file = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(
                        "Choose a skin", "", filters, "Minecraft skin (64x64 PNG)", false);
                if (file != null) MinecraftClient.getInstance().execute(() -> uploadFile(Path.of(file)));
            } catch (Exception ignored) {
            }
        }, "AmberWare skin picker").start();
    }

    void filesDropped(List<Path> paths) {
        for (Path path : paths) {
            if (path.getFileName().toString().toLowerCase().endsWith(".png")) {
                uploadFile(path);
                return;
            }
        }
        status.accept("Drop a .png skin file", true);
    }

    private void uploadFile(Path file) {
        if (busy || loading) return;
        run(SkinChanger.upload(token.get(), file, slim), "Skin uploaded");
    }

    boolean key(int key, int modifiers) {
        if (!focused) return false;
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (ctrl) input = "";
            else if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (!busy && !loading) apply();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            focused = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_V && ctrl) {
            StringBuilder sb = new StringBuilder(input);
            for (char ch : MinecraftClient.getInstance().keyboard.getClipboard().toCharArray()) {
                if (sb.length() >= 300) break;
                if (ch > 32 && ch < 127) sb.append(ch);
            }
            input = sb.toString();
            return true;
        }
        return true;
    }

    boolean typed(int codepoint) {
        if (!focused) return false;
        if (codepoint > 32 && codepoint < 127 && input.length() < 300) input += Character.toString(codepoint);
        return true;
    }

    private void run(CompletableFuture<SkinChanger.Profile> request, String success) {
        busy = success != null;
        if (busy) status.accept("Talking to Mojang...", false);
        request.whenComplete((result, error) -> MinecraftClient.getInstance().execute(() -> {
            busy = false;
            loading = false;
            if (error != null) {
                status.accept(SkinChanger.message(error), true);
                return;
            }
            profile = result;
            slim = result.slim();
            if (success != null) {
                status.accept(success, false);
                SkinManager.reloadSkin(accountName.get());
            }
            loadPreview(result.skinUrl());
        }));
    }

    private void loadPreview(String url) {
        if (url == null) {
            dropPreview();
            previewUrl = null;
            return;
        }
        if (url.equals(previewUrl)) return;
        previewUrl = url;
        SkinChanger.download(url).whenComplete((bytes, error) -> MinecraftClient.getInstance().execute(() -> {
            if (error != null || !url.equals(previewUrl)) return;
            try {
                NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
                previewLegacy = image.getHeight() == 32;
                if (previewLegacy) {
                    NativeImage full = new NativeImage(64, 64, true);
                    for (int py = 0; py < 32; py++) {
                        for (int px = 0; px < 64; px++) full.setColorArgb(px, py, image.getColorArgb(px, py));
                    }
                    image.close();
                    image = full;
                }
                dropPreview();
                Identifier id = Identifier.of("amberware", "account_skin_preview_" + (++previewSerial));
                MinecraftClient.getInstance().getTextureManager()
                        .registerTexture(id, new NativeImageBackedTexture(() -> "amberware account skin", image));
                preview = id;
            } catch (Exception ignored) {
            }
        }));
    }

    private void dropPreview() {
        if (preview != null) MinecraftClient.getInstance().getTextureManager().destroyTexture(preview);
        preview = null;
    }
}
