package amberware.screens.clickgui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import amberware.IMinecraft;
import amberware.modules.impl.render.ClickGUI;
import amberware.screens.clickgui.panel.PanelClickGui;
import amberware.screens.clickgui.window.WindowClickGui;

public abstract class ClickGui extends Screen implements IMinecraft {
    public static final ClickGui INSTANCE = WindowClickGui.INSTANCE;

    protected ClickGui() {
        super(Text.of("AmberWare"));
    }

    public static ClickGui active() {
        ClickGUI settings = ClickGUI.getInstance();
        return settings != null && settings.panels() ? PanelClickGui.INSTANCE : WindowClickGui.INSTANCE;
    }

    public abstract void openGui();

    public abstract boolean isClosing();

    public abstract void renderOverlay(DrawContext context, RenderTickCounter tickCounter);

    @Override
    public boolean shouldPause() {
        return false;
    }
}
