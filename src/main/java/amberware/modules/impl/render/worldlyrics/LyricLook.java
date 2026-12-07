package amberware.modules.impl.render.worldlyrics;

public record LyricLook(
        String font, float size, boolean capitals, float tracking, String reveal, float holdGrowth,
        int wordsTogether, int maxOnScreen, float stay,
        boolean glow, float glowStrength, float glowSize, boolean flash, boolean pulse, boolean glowSung,
        int textColour, int glowColour, boolean dimSung, int sungColour, float opacity,
        float minDistance, float maxDistance, float spread, float groundHeight, boolean terrain,
        float lineDistance, float lineHeight, boolean nextLine
) {
    public String shown(String word) {
        String t = word.strip();
        return capitals ? t.toUpperCase(java.util.Locale.ROOT) : t;
    }
}
