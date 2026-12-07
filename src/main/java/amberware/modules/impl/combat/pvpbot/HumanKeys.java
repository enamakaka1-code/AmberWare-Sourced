package amberware.modules.impl.combat.pvpbot;

import java.util.concurrent.ThreadLocalRandom;

final class HumanKeys {
    static final int W = 0, A = 1, S = 2, D = 3;
    private static final int[] OPPOSITE = {S, D, W, A};

    private final boolean[] down = new boolean[4];
    private final int[] age = new int[4], minAge = new int[4];
    private final int[] holdBack = new int[4];
    private boolean jumpDown, leftGround;
    private int jumpAge, jumpHold;

    HumanKeys() {
        reset();
    }

    void reset() {
        for (int k = 0; k < 4; k++) {
            down[k] = false;
            age[k] = 100;
            minAge[k] = 0;
            holdBack[k] = 0;
        }
        jumpDown = leftGround = false;
        jumpAge = 100;
    }

    boolean down(int key) {
        return down[key];
    }

    boolean jump() {
        return jumpDown;
    }

    void update(boolean[] want, boolean[] mustUp, boolean wantJump, boolean urgent, boolean onGround, boolean fluid) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int k = 0; k < 4; k++) age[k]++;
        jumpAge++;
        if (jumpDown && !onGround) leftGround = true;

        if (urgent) {
            for (int k = 0; k < 4; k++) set(k, want[k] && !mustUp[k], random);
            setJump(wantJump, onGround, fluid, random);
            return;
        }

        boolean[] change = new boolean[4];
        int changes = 0;
        for (int k = 0; k < 4; k++) {
            if (mustUp[k]) {
                if (down[k]) set(k, false, random);
                holdBack[k] = 0;
                continue;
            }
            if (want[k] == down[k]) {
                holdBack[k] = 0;
                continue;
            }
            if (age[k] < minAge[k]) continue;
            if (want[k] && holdBack[k] > 0) {
                holdBack[k]--;
                continue;
            }
            change[k] = true;
            changes++;
        }

        for (int k = 0; k < 4; k++) {
            int o = OPPOSITE[k];
            if (!change[k] || !want[k] || !down[o] || want[o] || mustUp[o]) continue;
            if (!change[o]) {
                change[k] = false;
                changes--;
                continue;
            }
            float roll = random.nextFloat();
            if (roll < 0.62f) {
                change[k] = false;
                changes--;
                holdBack[k] = roll < 0.4f ? 0 : 1;
            } else if (roll < 0.72f) {
                change[o] = false;
                changes--;
            }
        }

        if (changes >= 2) {
            int keep = random.nextInt(changes);
            for (int k = 0, seen = 0; k < 4; k++) {
                if (!change[k]) continue;
                boolean cleanSwitch = change[OPPOSITE[k]];
                if (seen++ != keep && !cleanSwitch && random.nextFloat() < 0.75f) change[k] = false;
            }
        }
        for (int k = 0; k < 4; k++) {
            if (change[k]) set(k, want[k], random);
        }
        setJump(wantJump, onGround, fluid, random);
    }

    private void set(int k, boolean press, ThreadLocalRandom random) {
        if (down[k] == press) return;
        down[k] = press;
        age[k] = 0;
        float roll = random.nextFloat();
        minAge[k] = press ? (roll < 0.2f ? 1 : roll < 0.55f ? 2 : roll < 0.82f ? 3 : 4)
                : (roll < 0.08f ? 1 : roll < 0.53f ? 2 : roll < 0.83f ? 3 : 4);
    }

    private void setJump(boolean want, boolean onGround, boolean fluid, ThreadLocalRandom random) {
        if (fluid) {
            if (want != jumpDown) jumpAge = 0;
            jumpDown = want;
            leftGround = false;
            return;
        }
        if (want) {
            if (!jumpDown) {
                jumpDown = true;
                jumpAge = 0;
                leftGround = false;
                float roll = random.nextFloat();
                jumpHold = roll < 0.12f ? 2 : roll < 0.37f ? 3 : roll < 0.62f ? 4 : roll < 0.8f ? 5 : roll < 0.9f ? 6 : 7;
            }
            return;
        }
        if (!jumpDown) return;
        boolean landed = leftGround && onGround;
        boolean neverJumped = !leftGround && jumpAge >= 2 && onGround;
        if (jumpAge >= jumpHold || landed || neverJumped) {
            jumpDown = false;
            jumpAge = 0;
        }
    }
}
