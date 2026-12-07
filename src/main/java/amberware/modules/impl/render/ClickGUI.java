package amberware.modules.impl.render;

import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.modules.module.setting.implement.TextSetting;
import amberware.screens.clickgui.ClickGui;
import amberware.screens.clickgui.panel.PanelClickGui;
import amberware.screens.clickgui.window.ColorTheme;

import java.awt.Color;

public class ClickGUI extends ModuleStructure {
    private static ClickGUI instance;

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Glass", "Motion", "Extras")
            .selected("Look");

    public final SliderSettings panelWidth = new SliderSettings("Panel width", "How wide each category panel is.")
            .range(90f, 170f).setValue(116f).visible(() -> page.isSelected("Look"));
    public final SliderSettings rowHeight = new SliderSettings("Row height", "How tall each module row is.")
            .range(11f, 20f).setValue(14f).visible(() -> page.isSelected("Look"));
    public final SliderSettings rounding = new SliderSettings("Rounding", "How round the corners of the panels are.")
            .range(0f, 10f).setValue(6f).visible(() -> page.isSelected("Look"));
    public final SelectSetting header = new SelectSetting("Header",
            "The top of each panel. Gradient = accent fading into the second colour, Accent = solid accent, "
                    + "Glass = see-through with an accent line, Line = a thin accent line along the top.")
            .value("Gradient", "Accent", "Glass", "Line")
            .selected("Gradient")
            .visible(() -> page.isSelected("Look"));
    public final SelectSetting enabledLook = new SelectSetting("Enabled modules",
            "How enabled modules stand out. Fill = a colour sweep fills the row, Bar = a bar at the side, "
                    + "Text = coloured text, Glow = glowing coloured text.")
            .value("Fill", "Bar", "Text", "Glow")
            .selected("Fill")
            .visible(() -> page.isSelected("Look"));
    public final SelectSetting colours = new SelectSetting("Colours",
            "Theme = the colours of your menu theme (pick one in Settings). Custom = choose your own two colours.")
            .value("Theme", "Custom")
            .selected("Theme")
            .visible(() -> page.isSelected("Look"));
    public final ColorSetting accent = new ColorSetting("Accent", "The main colour.")
            .value(0xFFA855F7)
            .visible(() -> page.isSelected("Look") && colours.isSelected("Custom"));
    public final ColorSetting accent2 = new ColorSetting("Second colour", "Gradients run from the accent into this colour.")
            .value(0xFFEC4899)
            .visible(() -> page.isSelected("Look") && colours.isSelected("Custom"));
    public final SliderSettings textSize = new SliderSettings("Text size", "How big the text in the panels is.")
            .range(4.8f, 7.2f).setValue(5.8f).visible(() -> page.isSelected("Look"));
    public final BooleanSetting icons = new BooleanSetting("Category icons", "An icon next to each panel's name.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final BooleanSetting binds = new BooleanSetting("Show keybinds", "Shows a module's key at the end of its row.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    public final SliderSettings dim = new SliderSettings("Darken world", "How much the game behind the menu is darkened.")
            .range(0f, 0.85f).setValue(0.3f).visible(() -> page.isSelected("Look"));

    public final BooleanSetting glass = new BooleanSetting("Liquid glass",
            "Panels turn into glass that blurs and bends whatever is behind them. Off = solid panels (slightly faster).")
            .setValue(true).visible(() -> page.isSelected("Glass"));
    public final SliderSettings blur = new SliderSettings("Blur", "How frosted the glass is.")
            .range(0f, 30f).setValue(14f).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final SliderSettings refraction = new SliderSettings("Refraction",
            "How strongly the edges bend the picture behind them, like a thick lens.")
            .range(0f, 14f).setValue(6f).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final SliderSettings edge = new SliderSettings("Edge size", "How wide the bent rim of the glass is.")
            .range(2f, 20f).setValue(9f).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final SliderSettings tint = new SliderSettings("Tint", "Low = clear glass, high = dark smoky glass.")
            .range(0f, 1f).setValue(0.55f).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final SliderSettings rim = new SliderSettings("Rim light", "The bright line where the glass catches the light.")
            .range(0f, 1f).setValue(0.55f).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final SliderSettings saturation = new SliderSettings("Saturation", "Makes the colours seen through the glass more vivid.")
            .range(0.5f, 1.8f).setValue(1.2f).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final BooleanSetting fringe = new BooleanSetting("Colour fringe", "A thin rainbow fringe where the glass bends, like a real lens.")
            .setValue(true).visible(() -> page.isSelected("Glass") && glass.isValue());
    public final BooleanSetting blurWorld = new BooleanSetting("Blur world", "Also blurs the whole game behind the menu.")
            .setValue(false).visible(() -> page.isSelected("Glass"));
    public final SliderSettings worldBlur = new SliderSettings("World blur", "How blurry the game behind the menu gets.")
            .range(1f, 24f).setValue(8f).visible(() -> page.isSelected("Glass") && blurWorld.isValue());

    public final SelectSetting opening = new SelectSetting("Opening",
            "Cascade = panels drop in one after another. Drop = all at once with a little bounce. "
                    + "Slide = in from the sides. Fade = just fade in.")
            .value("Cascade", "Drop", "Slide", "Fade")
            .selected("Cascade")
            .visible(() -> page.isSelected("Motion"));
    public final SliderSettings speed = new SliderSettings("Animation speed", "How fast everything animates.")
            .range(0.4f, 2.5f).setValue(1f).visible(() -> page.isSelected("Motion"));
    public final SliderSettings dragSmoothing = new SliderSettings("Drag smoothing",
            "How softly a panel follows the mouse while you drag it. 0 = glued to the mouse.")
            .range(0f, 1f).setValue(0.45f).visible(() -> page.isSelected("Motion"));
    public final BooleanSetting hoverEffects = new BooleanSetting("Hover effects", "Rows light up and nudge sideways under the mouse.")
            .setValue(true).visible(() -> page.isSelected("Motion"));
    public final BooleanSetting snap = new BooleanSetting("Snap panels", "Dropped panels snap to the screen edges and line up with each other.")
            .setValue(true).visible(() -> page.isSelected("Motion"));

    public final BooleanSetting search = new BooleanSetting("Search bar", "A search bar at the top. Typing anywhere searches too.")
            .setValue(true).visible(() -> page.isSelected("Extras"));
    public final BooleanSetting tooltips = new BooleanSetting("Descriptions", "Shows what a module or setting does when you hover over it.")
            .setValue(true).visible(() -> page.isSelected("Extras"));
    public final BooleanSetting sounds = new BooleanSetting("Click sounds", "A sound when you turn a module on or off.")
            .setValue(true).visible(() -> page.isSelected("Extras"));
    public final ButtonSetting resetLayout = new ButtonSetting("Reset layout", "Puts every panel back in a row along the top.")
            .setButtonName("Reset panel layout")
            .setRunnable(() -> PanelClickGui.INSTANCE.resetLayout())
            .visible(() -> page.isSelected("Extras"));
    public final TextSetting layout = new TextSetting("Layout", "Where the panels are; saved automatically.")
            .setMax(4096)
            .visible(() -> false);

    public ClickGUI() {
        super("ClickGUI", "On = the new Meteor-style panel menu, off = the classic window", ModuleCategory.RENDER);
        instance = this;
        settings(page, panelWidth, rowHeight, rounding, header, enabledLook, colours, accent, accent2, textSize,
                icons, binds, dim, glass, blur, refraction, edge, tint, rim, saturation, fringe, blurWorld, worldBlur,
                opening, speed, dragSmoothing, hoverEffects, snap, search, tooltips, sounds, resetLayout, layout);
    }

    public static ClickGUI getInstance() {
        return instance;
    }

    public boolean panels() {
        return isState();
    }

    @Override
    public void setState(boolean state) {
        super.setState(state);
        if (mc.currentScreen instanceof ClickGui open && !open.isClosing() && open != ClickGui.active()) {
            mc.execute(() -> {
                if (mc.currentScreen instanceof ClickGui current && current != ClickGui.active()) mc.setScreen(ClickGui.active());
            });
        }
    }

    public Color accentColour() {
        return colours.isSelected("Custom") ? new Color(accent.getColorNoAlpha()) : ColorTheme.getActive().accent;
    }

    public Color secondColour() {
        return colours.isSelected("Custom") ? new Color(accent2.getColorNoAlpha()) : ColorTheme.getActive().secondaryAccent;
    }
}
