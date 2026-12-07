package amberware.license;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class Hwid {
    private static String cached;

    private Hwid() {}

    public static synchronized String get() {
        if (cached == null) {
            String raw = machineId() + "|" + env("PROCESSOR_IDENTIFIER") + "|" + env("NUMBER_OF_PROCESSORS")
                    + "|" + System.getProperty("os.name", "") + "|" + System.getProperty("os.arch", "");
            cached = sha256("amberware-hwid-v1|" + raw);
        }
        return cached;
    }

    private static String machineId() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("win")) {
                String out = run("reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid");
                for (String line : out.split("\\R")) {
                    if (line.contains("MachineGuid")) {
                        String[] parts = line.trim().split("\\s+");
                        return parts[parts.length - 1];
                    }
                }
            } else if (os.contains("mac")) {
                String out = run("ioreg", "-rd1", "-c", "IOPlatformExpertDevice");
                for (String line : out.split("\\R")) {
                    if (line.contains("IOPlatformUUID")) return line.replaceAll(".*=\\s*\"?([^\"]+)\"?.*", "$1");
                }
            } else {
                for (String file : new String[]{"/etc/machine-id", "/var/lib/dbus/machine-id"}) {
                    Path p = Path.of(file);
                    if (Files.isReadable(p)) return Files.readString(p).trim();
                }
            }
        } catch (Exception ignored) {}
        return System.getProperty("user.name", "") + "@" + env("COMPUTERNAME");
    }

    private static String run(String... command) throws Exception {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        StringBuilder out = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) out.append(line).append('\n');
        }
        p.waitFor(5, TimeUnit.SECONDS);
        return out.toString();
    }

    private static String env(String name) {
        String v = System.getenv(name);
        return v == null ? "" : v.trim();
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
