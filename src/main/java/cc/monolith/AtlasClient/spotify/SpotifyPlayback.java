package cc.monolith.AtlasClient.spotify;

public record SpotifyPlayback(
        State state,
        String title,
        String artist,
        long progressMs,
        long durationMs,
        boolean playing,
        String artworkKey,
        byte[] artworkBytes,
        long receivedAtNanos,
        String detail
) {
    public enum State {
        DISCONNECTED,
        WAITING_FOR_CLIENT_ID,
        CONNECTING,
        IDLE,
        PLAYING,
        PAUSED,
        ADVERTISEMENT,
        UNSUPPORTED,
        ERROR,
        AUTH_EXPIRED
    }

    public static SpotifyPlayback disconnected() {
        return status(State.DISCONNECTED, "Spotify not connected", "Open module settings to connect");
    }

    public static SpotifyPlayback status(State state, String title, String detail) {
        return new SpotifyPlayback(
                state,
                title,
                detail == null ? "" : detail,
                0L,
                0L,
                false,
                "",
                null,
                System.nanoTime(),
                detail == null ? "" : detail
        );
    }

    public long estimatedProgressMs(long nowNanos) {
        if (!playing || durationMs <= 0L) {
            return clamp(progressMs, 0L, Math.max(0L, durationMs));
        }
        long elapsedMs = Math.max(0L, (nowNanos - receivedAtNanos) / 1_000_000L);
        return clamp(progressMs + elapsedMs, 0L, durationMs);
    }

    public SpotifyPlayback withArtwork(byte[] bytes) {
        return new SpotifyPlayback(
                state,
                title,
                artist,
                progressMs,
                durationMs,
                playing,
                artworkKey,
                bytes,
                receivedAtNanos,
                detail
        );
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
