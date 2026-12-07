package amberware.screens.clickgui.panel;

import amberware.modules.impl.render.ClickGUI;
import amberware.screens.clickgui.window.ColorTheme;

import java.awt.Color;

final class PanelStyle {
    final ColorTheme theme;
    final Color accent, accent2;
    final float width, rowH, radius, text, label, speed, dragSmoothing, dim;
    final String header, enabledLook, opening;
    final boolean icons, binds, hoverEffects, tooltips, sounds, snap, search;
    final boolean glass, fringe, blurWorld;
    final float blur, refraction, edge, tint, rim, saturation, worldBlur;

    private PanelStyle(ClickGUI s) {
        theme = ColorTheme.getActive();
        boolean has = s != null;
        accent = has ? s.accentColour() : theme.accent;
        accent2 = has ? s.secondColour() : theme.secondaryAccent;
        width = has ? s.panelWidth.getValue() : 116f;
        rowH = has ? s.rowHeight.getValue() : 14f;
        radius = has ? s.rounding.getValue() : 6f;
        text = has ? s.textSize.getValue() : 5.8f;
        label = text * 0.9f;
        speed = has ? Math.max(0.1f, s.speed.getValue()) : 1f;
        dragSmoothing = has ? s.dragSmoothing.getValue() : 0.45f;
        dim = has ? s.dim.getValue() : 0.3f;
        header = has ? s.header.getSelected() : "Gradient";
        enabledLook = has ? s.enabledLook.getSelected() : "Fill";
        opening = has ? s.opening.getSelected() : "Cascade";
        icons = !has || s.icons.isValue();
        binds = !has || s.binds.isValue();
        hoverEffects = !has || s.hoverEffects.isValue();
        tooltips = !has || s.tooltips.isValue();
        sounds = !has || s.sounds.isValue();
        snap = !has || s.snap.isValue();
        search = !has || s.search.isValue();
        glass = !has || s.glass.isValue();
        fringe = !has || s.fringe.isValue();
        blurWorld = has && s.blurWorld.isValue();
        blur = has ? s.blur.getValue() : 14f;
        refraction = has ? s.refraction.getValue() : 6f;
        edge = has ? s.edge.getValue() : 9f;
        tint = has ? s.tint.getValue() : 0.55f;
        rim = has ? s.rim.getValue() : 0.55f;
        saturation = has ? s.saturation.getValue() : 1.2f;
        worldBlur = has ? s.worldBlur.getValue() : 8f;
    }

    static PanelStyle read() {
        return new PanelStyle(ClickGUI.getInstance());
    }

    float headerH() {
        return rowH + 5f;
    }

    float settingH() {
        return Math.max(11f, rowH - 1f);
    }

    float ease(float dt, float rate) {
        return 1f - (float) Math.exp(-dt * rate * speed);
    }
}
