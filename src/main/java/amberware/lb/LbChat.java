package amberware.lb;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public final class LbChat {
    private LbChat() {
    }

    public static void chat(String message) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.inGameHud == null) return;
        mc.execute(() -> mc.inGameHud.getChatHud().addMessage(Text.literal("§6[AmberWare] §r" + message)));
    }

    public static void notify(String title, String message) {
        chat(title + ": " + message);
    }
}
