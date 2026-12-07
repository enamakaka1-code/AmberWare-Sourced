package amberware.util.render.font;

final class FormattingCodes {
    private static final String COLOR_CODES = "0123456789abcdef";
    private static final String STYLE_CODES = "klmnor";
    private static final int[] COLORS = new int[16];

    static {
        for (int i = 0; i < 16; i++) {
            int shade = (i >> 3 & 1) * 85;
            int r = (i >> 2 & 1) * 170 + shade;
            int g = (i >> 1 & 1) * 170 + shade;
            int b = (i & 1) * 170 + shade;
            if (i == 6) r += 85;
            COLORS[i] = (r << 16) | (g << 8) | b;
        }
    }

    private FormattingCodes() {}

    static int length(String text, int i) {
        if (text.charAt(i) != '§' || i + 1 >= text.length()) return 0;
        char code = Character.toLowerCase(text.charAt(i + 1));
        if (code == '#' && i + 8 <= text.length() && isHex(text, i + 2, 6)) return 8;
        return COLOR_CODES.indexOf(code) >= 0 || STYLE_CODES.indexOf(code) >= 0 ? 2 : 0;
    }

    static int apply(String text, int i, int current, int base) {
        int alpha = base & 0xFF000000;
        char code = Character.toLowerCase(text.charAt(i + 1));
        if (code == '#') return alpha | Integer.parseInt(text.substring(i + 2, i + 8), 16);
        if (code == 'r') return base;
        int index = COLOR_CODES.indexOf(code);
        return index >= 0 ? alpha | COLORS[index] : current;
    }

    private static boolean isHex(String text, int from, int count) {
        for (int i = from; i < from + count; i++) {
            if (Character.digit(text.charAt(i), 16) < 0) return false;
        }
        return true;
    }
}
