package amberware.util.sounds;

import javazoom.jl.player.Player;
import java.io.FileInputStream;

public class Mp3Player {
    private static Player player;
    private static Thread playerThread;
    private static volatile boolean paused = false;
    private static volatile boolean running = false;

    public static void play() {
        if (playerThread != null && running) {
            paused = false;
            return;
        }

        stop();
        running = true;
        paused = false;

        playerThread = new Thread(() -> {
            while (running && !Thread.currentThread().isInterrupted()) {
                try {
                    java.io.InputStream is = Mp3Player.class.getResourceAsStream("/assets/amberware/sounds/menu_music.mp3");
                    if (is == null) {
                        System.err.println("MP3 Resource not found!");
                        break;
                    }
                    player = new Player(is);

                    while (running && !Thread.currentThread().isInterrupted()) {
                        if (paused) {
                            Thread.sleep(50);
                        } else {
                            if (!player.play(1)) {
                                break;
                            }
                        }
                    }
                    if (player != null) {
                        player.close();
                        player = null;
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    break;
                }
            }
        });

        playerThread.setDaemon(true);
        playerThread.start();
    }

    public static void pause() {
        paused = true;
    }

    public static void stop() {
        running = false;
        paused = false;
        if (playerThread != null) {
            playerThread.interrupt();
            playerThread = null;
        }
        if (player != null) {
            player.close();
            player = null;
        }
    }

    public static int getPosition() {
        if (player != null) return player.getPosition();
        return 0;
    }

    public static boolean isRunning() {
        return running && !paused && player != null;
    }
}
