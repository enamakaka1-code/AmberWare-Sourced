package amberware.modules.impl.render.crosshair;

import java.util.Arrays;

public final class CrosshairGrid {
    public static final int SIZE = 21;

    private final boolean[][] cells = new boolean[SIZE][SIZE];

    public CrosshairGrid() {
        reset();
    }

    public int center() {
        return SIZE / 2;
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE;
    }

    public boolean get(int x, int y) {
        return inBounds(x, y) && cells[y][x];
    }

    public void put(int x, int y, boolean filled) {
        if (inBounds(x, y)) cells[y][x] = filled;
    }

    public void clear() {
        for (boolean[] row : cells) Arrays.fill(row, false);
    }

    public void reset() {
        clear();
        int c = center();
        int gap = Math.max(1, SIZE / 7);
        int length = Math.max(2, SIZE / 5);
        for (int i = gap; i < gap + length && c + i < SIZE; i++) {
            put(c, c - i, true);
            put(c, c + i, true);
            put(c - i, c, true);
            put(c + i, c, true);
        }
    }

    public String encode() {
        StringBuilder sb = new StringBuilder();
        int nibble = 0, bits = 0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                nibble = (nibble << 1) | (cells[y][x] ? 1 : 0);
                if (++bits == 4) {
                    sb.append(Character.forDigit(nibble, 16));
                    nibble = bits = 0;
                }
            }
        }
        if (bits > 0) sb.append(Character.forDigit(nibble << (4 - bits), 16));
        return sb.toString();
    }

    public boolean decode(String hex) {
        if (hex == null || hex.length() != (SIZE * SIZE + 3) / 4) return false;
        boolean[][] next = new boolean[SIZE][SIZE];
        int index = 0;
        for (int i = 0; i < hex.length(); i++) {
            int nibble = Character.digit(hex.charAt(i), 16);
            if (nibble < 0) return false;
            for (int b = 3; b >= 0 && index < SIZE * SIZE; b--, index++) {
                next[index / SIZE][index % SIZE] = ((nibble >> b) & 1) == 1;
            }
        }
        for (int y = 0; y < SIZE; y++) System.arraycopy(next[y], 0, cells[y], 0, SIZE);
        return true;
    }
}
