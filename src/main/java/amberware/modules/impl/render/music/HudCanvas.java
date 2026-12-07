package amberware.modules.impl.render.music;

import amberware.util.render.Render2D;
import amberware.util.render.font.Font;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public final class HudCanvas {
    private float ox, oy, z = 1f;

    public void set(float originX, float originY, float scale) {
        this.ox = originX;
        this.oy = originY;
        this.z = scale;
    }

    public float scale() {
        return z;
    }

    public void rect(float x, float y, float w, float h, int color, float radius) {
        if ((color >>> 24) == 0 || w <= 0f || h <= 0f) return;
        Render2D.rect(ox + x * z, oy + y * z, w * z, h * z, color, radius * z);
    }

    public void gradient(float x, float y, float w, float h, int[] colors, float radius) {
        Render2D.gradientRect(ox + x * z, oy + y * z, w * z, h * z, colors, radius * z);
    }

    public void outline(float x, float y, float w, float h, float thickness, int color, float radius) {
        if ((color >>> 24) == 0) return;
        Render2D.outline(ox + x * z, oy + y * z, w * z, h * z, thickness, color, radius * z);
    }

    public void blur(float x, float y, float w, float h, float strength, float radius, int tint) {
        Render2D.blur(ox + x * z, oy + y * z, w * z, h * z, strength, radius * z, tint);
    }

    public void glow(float x, float y, float w, float h, float radius, float spread, int color) {
        Render2D.softGlow(ox + x * z, oy + y * z, w * z, h * z, radius * z, spread * z, color);
    }

    public void texture(Identifier id, float x, float y, float w, float h, int color, float radius) {
        if ((color >>> 24) == 0) return;
        Render2D.texture(id, ox + x * z, oy + y * z, w * z, h * z, 0f, 0f, 1f, 1f, color, 1f, radius * z);
    }

    public void text(Font font, String text, float x, float y, float size, int color) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) return;
        font.draw(text, ox + x * z, oy + y * z, size * z, color);
    }

    public void textOutlined(Font font, String text, float x, float y, float size, int color, float outlineWidth, int outlineColor) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) return;
        font.drawWithOutline(text, ox + x * z, oy + y * z, size * z, color, outlineWidth * z, outlineColor);
    }

    public float width(Font font, String text, float size) {
        if (text == null || text.isEmpty()) return 0f;
        return font.getWidth(text, size * z) / z;
    }

    public String ellipsize(Font font, String text, float size, float maxWidth) {
        if (text == null) return "";
        if (width(font, text, size) <= maxWidth) return text;
        int lo = 0, hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (width(font, text.substring(0, mid).stripTrailing() + "…", size) <= maxWidth) lo = mid;
            else hi = mid - 1;
        }
        return lo == 0 ? "…" : text.substring(0, lo).stripTrailing() + "…";
    }

    public List<String> wrap(Font font, String text, float size, float maxWidth) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            String candidate = row.isEmpty() ? word : row + " " + word;
            if (width(font, candidate, size) <= maxWidth) {
                row.setLength(0);
                row.append(candidate);
                continue;
            }
            if (!row.isEmpty()) {
                rows.add(row.toString());
                row.setLength(0);
            }
            String rest = word;
            while (width(font, rest, size) > maxWidth && rest.length() > 1) {
                int cut = rest.length() - 1;
                while (cut > 1 && width(font, rest.substring(0, cut), size) > maxWidth) cut--;
                rows.add(rest.substring(0, cut));
                rest = rest.substring(cut);
            }
            row.append(rest);
        }
        if (!row.isEmpty() || rows.isEmpty()) rows.add(row.toString());
        return rows;
    }

    public static int withAlpha(int color, float alpha) {
        int a = MathHelper.clamp(Math.round(((color >>> 24) & 0xFF) * alpha), 0, 255);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static int lerpColor(int a, int b, float t) {
        float f = MathHelper.clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * f) << 24)
                | (Math.round(ar + (br - ar) * f) << 16)
                | (Math.round(ag + (bg - ag) * f) << 8)
                | Math.round(ab + (bb - ab) * f);
    }
}
