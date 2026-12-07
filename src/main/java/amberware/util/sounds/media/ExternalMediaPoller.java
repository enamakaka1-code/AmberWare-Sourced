package amberware.util.sounds.media;

import cc.monolith.AtlasClient.spotify.SpotifyPlayback;
import cc.monolith.AtlasClient.spotify.SpotifyService;

public class ExternalMediaPoller {
    public static void init() {
        if (!SpotifyService.INSTANCE.isConnected()) {
            SpotifyService.INSTANCE.start();
        }
    }

    public static void setSpotifyToken(String token) {
    }

    public static byte[] getArtworkBytes() {
        return SpotifyService.INSTANCE.playback().artworkBytes();
    }

    public static String getArtworkKey() {
        return SpotifyService.INSTANCE.playback().artworkKey();
    }

    public static int getProgressMs() {
        return (int) SpotifyService.INSTANCE.playback().estimatedProgressMs(System.nanoTime());
    }

    public static int getDurationMs() {
        return (int) SpotifyService.INSTANCE.playback().durationMs();
    }

    public static boolean isPlaying() {
        SpotifyPlayback.State state = SpotifyService.INSTANCE.playback().state();
        return state == SpotifyPlayback.State.PLAYING;
    }

    public static boolean isPaused() {
        SpotifyPlayback.State state = SpotifyService.INSTANCE.playback().state();
        return state == SpotifyPlayback.State.PAUSED;
    }

    public static String getTrack() {
        String title = SpotifyService.INSTANCE.playback().title();
        return title != null && !title.isEmpty() ? title : "Unknown";
    }

    public static String getArtist() {
        String artist = SpotifyService.INSTANCE.playback().artist();
        return artist != null && !artist.isEmpty() ? artist : "Unknown";
    }
}
