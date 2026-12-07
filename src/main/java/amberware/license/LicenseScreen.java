package amberware.license;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

public class LicenseScreen extends Screen {
    private TextFieldWidget username;
    private TextFieldWidget password;
    private ButtonWidget login;
    private ButtonWidget retry;
    private volatile boolean busy;
    private String error;

    public LicenseScreen() {
        super(Text.literal("AmberWare"));
    }

    @Override
    protected void init() {
        int x = width / 2 - 104;
        int y = height / 2 + 4;
        String oldUser = username != null ? username.getText() : "";
        username = new TextFieldWidget(textRenderer, x, y, 208, 20, Text.literal("Username"));
        username.setMaxLength(64);
        username.setPlaceholder(Text.literal("Username"));
        username.setText(oldUser);
        addDrawableChild(username);

        password = new TextFieldWidget(textRenderer, x, y + 24, 208, 20, Text.literal("Password"));
        password.setMaxLength(128);
        password.setPlaceholder(Text.literal("Password"));
        password.addFormatter((text, start) -> Text.literal("*".repeat(text.length())).asOrderedText());
        addDrawableChild(password);

        login = addDrawableChild(ButtonWidget.builder(Text.literal("Log in"), b -> login())
                .dimensions(x, y + 52, 208, 20).build());
        retry = addDrawableChild(ButtonWidget.builder(Text.literal("Retry"), b -> retry())
                .dimensions(x, y + 76, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Quit"), b -> client.scheduleStop())
                .dimensions(x + 108, y + 76, 100, 20).build());
        setInitialFocus(username);
        updateButtons();
    }

    private void login() {
        String user = username.getText().trim();
        String pass = password.getText();
        if (user.isEmpty() || pass.isEmpty() || busy) return;
        busy = true;
        login.setMessage(Text.literal("Logging in…"));
        updateButtons();
        Thread t = new Thread(() -> {
            String failure = License.login(user, pass);
            client.execute(() -> {
                error = failure;
                done(failure == null);
            });
        }, "AmberWare-Login");
        t.setDaemon(true);
        t.start();
    }

    private void retry() {
        if (busy) return;
        busy = true;
        retry.setMessage(Text.literal("Checking…"));
        updateButtons();
        License.recheck(() -> {
            error = null;
            done(License.isActive());
        });
    }

    private void done(boolean ok) {
        busy = false;
        if (ok) {
            client.setScreen(new TitleScreen());
            return;
        }
        if (client.currentScreen != this) return;
        password.setText("");
        login.setMessage(Text.literal("Log in"));
        retry.setMessage(Text.literal("Retry"));
        updateButtons();
    }

    private void updateButtons() {
        login.active = !busy;
        retry.active = !busy;
        username.setEditable(!busy);
        password.setEditable(!busy);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        if (input.isEnter() && (getFocused() == username || getFocused() == password)) {
            if (getFocused() == username && password.getText().isEmpty()) setFocused(password);
            else login();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xFF0B0A0F);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("AmberWare isn't activated"), width / 2, height / 2 - 60, 0xFFAC76F8);
        List<OrderedText> lines = textRenderer.wrapLines(Text.literal(error != null ? error : License.message()), Math.min(320, width - 40));
        int y = height / 2 - 42;
        for (OrderedText line : lines) {
            context.drawCenteredTextWithShadow(textRenderer, line, width / 2, y, error != null ? 0xFFF87171 : 0xFFB3AAC4);
            y += 11;
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
