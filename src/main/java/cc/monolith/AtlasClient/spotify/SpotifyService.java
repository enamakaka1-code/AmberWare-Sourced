package cc.monolith.AtlasClient.spotify;

import cc.monolith.AtlasClient.util.AtlasStorage;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SpotifyService {
    public static final SpotifyService INSTANCE = new SpotifyService();

    private static final int MAX_ARTWORK_BYTES = 8 * 1024 * 1024;
    private static final long POLL_DELAY_MS = 500L;
    private static final String LINUX_SEPARATOR = "\u001F";
    private static final String ARTWORK_LOOKUP_PREFIX = "lookup:";
    private static final String WINDOWS_SCRIPT = """
            $ErrorActionPreference = 'Stop'
            $OutputEncoding = [Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
            [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
            [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime] | Out-Null
            [Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime] | Out-Null
            $script:asTaskMethod = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetGenericArguments().Count -eq 1 -and $_.GetParameters().Count -eq 1 } | Select-Object -First 1)
            $script:asStreamForRead = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [Type[]]@([Windows.Storage.Streams.IInputStream]))
            function Await-WinRt([object]$operation, [Type]$resultType) {
                $method = $script:asTaskMethod.MakeGenericMethod($resultType)
                $task = $method.Invoke($null, @($operation))
                $task.Wait()
                $task.Result
            }
            function B64([string]$value) {
                if ($null -eq $value) { return '' }
                [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($value))
            }
            function Emit([string]$state, [long]$progress, [long]$duration, [string]$title, [string]$artist, [string]$source, [string]$key, [string]$artwork, [long]$updated = 0) {
                [Console]::WriteLine($state + "`t" + $progress + "`t" + $duration + "`t" + (B64 $title) + "`t" + (B64 $artist) + "`t" + (B64 $source) + "`t" + (B64 $key) + "`t" + $artwork + "`t" + $updated)
            }
            function Read-Thumbnail([object]$thumbnail) {
                if ($null -eq $thumbnail) { return '' }
                # Windows PowerShell hands the stream back as a bare COM object, which PowerShell can't match to
                # AsStreamForRead or call methods on directly; going through reflection is what actually works.
                try {
                    $stream = Await-WinRt ($thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
                    $netStream = $script:asStreamForRead.Invoke($null, @($stream))
                    $memory = [System.IO.MemoryStream]::new()
                    try {
                        $netStream.CopyTo($memory)
                        if ($memory.Length -gt 0 -and $memory.Length -le 8388608) { return [Convert]::ToBase64String($memory.ToArray()) }
                    } finally {
                        $memory.Dispose()
                        $netStream.Dispose()
                    }
                } catch {
                }
                try {
                    $stream = Await-WinRt ($thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
                    try {
                        $netStream = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
                        $memory = [System.IO.MemoryStream]::new()
                        try {
                            $buffer = New-Object byte[] 81920
                            while (($read = $netStream.Read($buffer, 0, $buffer.Length)) -gt 0) {
                                if (($memory.Length + $read) -gt 8388608) { return '' }
                                $memory.Write($buffer, 0, $read)
                            }
                            $bytes = $memory.ToArray()
                            if ($bytes.Length -gt 0) { return [Convert]::ToBase64String($bytes) }
                        } finally {
                            $memory.Dispose()
                            $netStream.Dispose()
                        }
                    } finally {
                        $stream.Dispose()
                    }
                } catch {
                    try {
                        $stream = Await-WinRt ($thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
                        try {
                            $length = [uint32][Math]::Min([double]$stream.Size, 8388608)
                            if ($length -eq 0) { return '' }
                            $reader = [Windows.Storage.Streams.DataReader]::new($stream.GetInputStreamAt(0))
                            try {
                                $loaded = Await-WinRt ($reader.LoadAsync($length)) ([uint32])
                                if ($loaded -eq 0) { return '' }
                                $bytes = New-Object byte[] $loaded
                                $reader.ReadBytes($bytes)
                                return [Convert]::ToBase64String($bytes)
                            } finally {
                                $reader.Dispose()
                            }
                        } finally {
                            $stream.Dispose()
                        }
                    } catch {
                        return ''
                    }
                }
                return ''
            }
            $manager = Await-WinRt ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sentArtworkKey = ''
            $sentArtworkHash = 0
            $sentAlbum = ''
            $trackKey = ''
            $trackSince = [DateTime]::UtcNow
            $pollCount = 0
            while ($true) {
                try {
                    $session = @($manager.GetSessions()) | Where-Object { $_.SourceAppUserModelId -match '(?i)spotify' } | Select-Object -First 1
                    if ($null -eq $session) {
                        $sentArtworkKey = ''
                        Emit 'idle' 0 0 'Spotify not playing' 'Open Spotify and play something' '' '' ''
                        Start-Sleep -Milliseconds 500
                        continue
                    }
                    $properties = Await-WinRt ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
                    $timeline = $session.GetTimelineProperties()
                    $playback = $session.GetPlaybackInfo()
                    $title = [string]$properties.Title
                    $artist = [string]$properties.Artist
                    if ([string]::IsNullOrWhiteSpace($artist)) { $artist = [string]$properties.AlbumArtist }
                    $progress = [long][Math]::Max(0, $timeline.Position.TotalMilliseconds)
                    $duration = [long][Math]::Max(0, ($timeline.EndTime - $timeline.StartTime).TotalMilliseconds)
                    $source = [string]$session.SourceAppUserModelId
                    $playbackStatus = [string]$playback.PlaybackStatus
                    $state = if ($playbackStatus -eq 'Playing') { 'playing' } elseif ($playbackStatus -eq 'Paused') { 'paused' } else { 'idle' }
                    # Spotify refreshes Position about every 4.5 s; it is the position at LastUpdatedTime. Send both
                    # and let the client add the time since then when the line arrives (reading the cover below
                    # can take hundreds of ms, so doing it here would already be stale).
                    $updated = [long]$timeline.LastUpdatedTime.ToUnixTimeMilliseconds()
                    if ($state -eq 'idle') {
                        $sentArtworkKey = ''
                        Emit 'idle' 0 0 'Spotify not playing' 'Spotify is connected' $source '' ''
                        Start-Sleep -Milliseconds 500
                        continue
                    }
                    if ($title -match '(?i)advertisement') { $state = 'advertisement' }
                    $album = [string]$properties.AlbumTitle
                    $key = $source + '|' + $title + '|' + $artist + '|' + $album + '|' + $duration
                    if ($key -ne $trackKey) { $trackKey = $key; $trackSince = [DateTime]::UtcNow }
                    $age = ([DateTime]::UtcNow - $trackSince).TotalSeconds
                    $artwork = ''
                    # Spotify often updates the title before the picture, so keep re-reading the cover for the
                    # first seconds of a song and send it again whenever it changes. A song still without a
                    # cover keeps being checked, every poll at first and every few seconds after that.
                    $pollCount++
                    $unsent = $key -ne $sentArtworkKey
                    if (($unsent -and (($age -lt 30) -or ($pollCount % 6 -eq 0))) -or ($age -lt 6)) {
                        $candidate = Read-Thumbnail $properties.Thumbnail
                        if (-not [string]::IsNullOrWhiteSpace($candidate)) {
                            $hash = $candidate.GetHashCode()
                            # The last song's exact picture on a song from a different album is stale; never use it.
                            # The client looks the cover up online instead until Spotify updates the picture.
                            $stale = $unsent -and ($hash -eq $sentArtworkHash) -and ($album -ne $sentAlbum)
                            if ((-not $stale) -and (($key -ne $sentArtworkKey) -or ($hash -ne $sentArtworkHash))) {
                                $artwork = $candidate
                                $sentArtworkKey = $key
                                $sentArtworkHash = $hash
                                $sentAlbum = $album
                            }
                        }
                    }
                    Emit $state $progress $duration $title $artist $source $key $artwork $updated
                } catch {
                    $sentArtworkKey = ''
                    Emit 'error' 0 0 'Windows media session error' ([string]$_.Exception.Message) '' '' ''
                }
                Start-Sleep -Milliseconds 500
            }
            """;

    private final Platform platform = Platform.detect();
    private final ExecutorService workerExecutor = Executors.newSingleThreadExecutor(new NamedThreadFactory("AtlasClient-SpotifyWorker"));
    private final ExecutorService artworkExecutor = Executors.newSingleThreadExecutor(new NamedThreadFactory("AtlasClient-SpotifyArtwork"));
    private final ExecutorService installerExecutor = Executors.newSingleThreadExecutor(new NamedThreadFactory("AtlasClient-SpotifyInstaller"));
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final CoverArtLookup coverLookup = new CoverArtLookup(http, this::loadArtwork);
    private final Set<String> artworkLookupsTried = ConcurrentHashMap.newKeySet();
    private volatile String artworkMissingKey = "";
    private volatile long artworkMissingSinceNanos;
    private final AtomicReference<SpotifyPlayback> playback = new AtomicReference<>(SpotifyPlayback.disconnected());
    private final AtomicReference<Process> activeProcess = new AtomicReference<>();
    private final AtomicBoolean requested = new AtomicBoolean();
    private final AtomicBoolean installingLinuxHelper = new AtomicBoolean();
    private final AtomicReference<ArtworkCache> artworkCache = new AtomicReference<>(ArtworkCache.empty());
    private final Set<String> artworkRequests = ConcurrentHashMap.newKeySet();

    private volatile Future<?> worker;
    private volatile String rawTrackKey = "";
    private volatile long rawProgressMs;
    private volatile long rawReceivedAtNanos;
    private volatile String linuxInstallStatus = "";

    private SpotifyService() {
    }

    public synchronized void start() {
        if (!requested.compareAndSet(false, true)) {
            return;
        }
        if (platform == Platform.UNSUPPORTED) {
            playback.set(SpotifyPlayback.status(
                    SpotifyPlayback.State.UNSUPPORTED,
                    "Unsupported operating system",
                    "SpotifyHUD supports Windows and Linux"
            ));
            requested.set(false);
            return;
        }
        playback.set(SpotifyPlayback.status(
                SpotifyPlayback.State.CONNECTING,
                "Starting Spotify listener",
                platform == Platform.WINDOWS ? "Reading Windows media sessions" : "Reading Linux MPRIS"
        ));
        worker = workerExecutor.submit(platform == Platform.WINDOWS ? this::runWindows : this::runLinux);
    }

    public synchronized void stop() {
        requested.set(false);
        Process process = activeProcess.getAndSet(null);
        if (process != null) {
            process.destroyForcibly();
        }
        Future<?> running = worker;
        worker = null;
        if (running != null) {
            running.cancel(true);
        }
        clearArtworkState();
        playback.set(SpotifyPlayback.disconnected());
    }

    public void connect() {
        start();
    }

    public void disconnect() {
        stop();
    }

    public SpotifyPlayback playback() {
        return playback.get();
    }

    public boolean isConnected() {
        return requested.get();
    }

    public boolean canConnect() {
        return !requested.get();
    }

    public boolean isLinux() {
        return platform == Platform.LINUX;
    }

    public boolean canInstallLinuxHelper() {
        return isLinux() && !commandAvailable("playerctl") && !installingLinuxHelper.get();
    }

    public String linuxInstallButtonText() {
        if (!isLinux()) {
            return "Linux only";
        }
        if (installingLinuxHelper.get()) {
            return "Installing...";
        }
        if (commandAvailable("playerctl")) {
            return "Installed";
        }
        return "Install playerctl";
    }

    public void installLinuxHelper() {
        if (!canInstallLinuxHelper() || !installingLinuxHelper.compareAndSet(false, true)) {
            return;
        }
        linuxInstallStatus = "Requesting administrator permission";
        installerExecutor.execute(() -> {
            try {
                String command = linuxInstallCommand();
                if (command.isBlank()) {
                    linuxInstallStatus = "Unsupported package manager";
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.ERROR,
                            "Could not install playerctl",
                            "Install playerctl with your package manager"
                    ));
                    return;
                }
                if (!commandAvailable("pkexec")) {
                    linuxInstallStatus = "pkexec is missing";
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.ERROR,
                            "Could not install playerctl",
                            "Install playerctl manually or install pkexec"
                    ));
                    return;
                }
                Process process = new ProcessBuilder("pkexec", "sh", "-c", command)
                        .redirectErrorStream(true)
                        .start();
                boolean finished = process.waitFor(10L, TimeUnit.MINUTES);
                if (!finished) {
                    process.destroyForcibly();
                    linuxInstallStatus = "Installation timed out";
                    return;
                }
                if (process.exitValue() == 0 && commandAvailable("playerctl")) {
                    linuxInstallStatus = "playerctl installed";
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.IDLE,
                            "Linux support installed",
                            "Start Spotify and enable SpotifyHUD"
                    ));
                } else {
                    linuxInstallStatus = "Installation failed";
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.ERROR,
                            "Could not install playerctl",
                            "Install playerctl manually with your package manager"
                    ));
                }
            } catch (Exception exception) {
                linuxInstallStatus = safeMessage(exception);
                playback.set(SpotifyPlayback.status(
                        SpotifyPlayback.State.ERROR,
                        "Could not install playerctl",
                        safeMessage(exception)
                ));
            } finally {
                installingLinuxHelper.set(false);
            }
        });
    }

    public String connectionLabel() {
        if (platform == Platform.UNSUPPORTED) {
            return "Windows or Linux required";
        }
        if (isLinux() && !linuxInstallStatus.isBlank() && !requested.get()) {
            return linuxInstallStatus;
        }
        if (!requested.get()) {
            return "Disconnected";
        }
        return switch (playback.get().state()) {
            case CONNECTING -> "Starting local listener...";
            case PLAYING -> "Spotify playing";
            case PAUSED -> "Spotify paused";
            case ADVERTISEMENT -> "Spotify advertisement";
            case ERROR -> "Local listener error";
            case UNSUPPORTED -> "Spotify unavailable";
            default -> "Listening locally";
        };
    }

    private void runWindows() {
        while (requested.get() && !Thread.currentThread().isInterrupted()) {
            String lastOutput = "";
            try {
                Path script = writeWindowsScript();
                Process process = launchPowerShell(script);
                activeProcess.set(process);
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (requested.get() && (line = reader.readLine()) != null) {
                        if (acceptWindowsLine(line)) {
                            lastOutput = "";
                        } else if (!line.isBlank()) {
                            lastOutput = line.trim();
                        }
                    }
                }
            } catch (Exception exception) {
                lastOutput = safeMessage(exception);
            } finally {
                Process process = activeProcess.getAndSet(null);
                if (process != null && process.isAlive()) {
                    process.destroyForcibly();
                }
            }
            if (requested.get()) {
                clearArtworkState();
                playback.set(SpotifyPlayback.status(
                        SpotifyPlayback.State.ERROR,
                        "Spotify listener stopped",
                        lastOutput.isBlank() ? "Restarting local listener" : lastOutput
                ));
                sleep(1500L);
            }
        }
    }

    private void runLinux() {
        if (!commandAvailable("playerctl")) {
            clearArtworkState();
            playback.set(SpotifyPlayback.status(
                    SpotifyPlayback.State.UNSUPPORTED,
                    "playerctl is required",
                    "Install playerctl to enable SpotifyHUD on Linux"
            ));
            requested.set(false);
            return;
        }
        while (requested.get() && !Thread.currentThread().isInterrupted()) {
            try {
                String player = findSpotifyPlayer();
                if (player.isBlank()) {
                    clearArtworkState();
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.IDLE,
                            "Spotify not playing",
                            "Open Spotify and play something"
                    ));
                    sleep(POLL_DELAY_MS);
                    continue;
                }
                CommandResult statusResult = runCommand(List.of("playerctl", "-p", player, "status"), 3000L);
                if (!statusResult.success()) {
                    sleep(POLL_DELAY_MS);
                    continue;
                }
                String status = statusResult.output().trim().toLowerCase(Locale.ROOT);
                if (status.equals("stopped")) {
                    clearArtworkState();
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.IDLE,
                            "Spotify not playing",
                            "Spotify is connected"
                    ));
                    sleep(POLL_DELAY_MS);
                    continue;
                }
                String format = "{{xesam:title}}" + LINUX_SEPARATOR
                        + "{{xesam:artist}}" + LINUX_SEPARATOR
                        + "{{mpris:length}}" + LINUX_SEPARATOR
                        + "{{mpris:artUrl}}" + LINUX_SEPARATOR
                        + "{{mpris:trackid}}";
                CommandResult metadataResult = runCommand(
                        List.of("playerctl", "-p", player, "metadata", "--format", format),
                        3000L
                );
                CommandResult positionResult = runCommand(List.of("playerctl", "-p", player, "position"), 3000L);
                if (!metadataResult.success()) {
                    sleep(POLL_DELAY_MS);
                    continue;
                }
                String[] fields = metadataResult.output().stripTrailing().split(LINUX_SEPARATOR, -1);
                String title = fields.length > 0 ? fields[0].trim() : "";
                String artist = fields.length > 1 ? fields[1].trim() : "";
                long duration = fields.length > 2 ? parseLong(fields[2].trim(), 0L) / 1000L : 0L;
                String artworkUrl = fields.length > 3 ? fields[3].trim() : "";
                String trackId = fields.length > 4 ? fields[4].trim() : "";
                long progress = positionResult.success()
                        ? Math.round(parseDouble(positionResult.output().trim(), 0.0) * 1000.0)
                        : 0L;
                boolean playing = status.equals("playing");
                String key = trackId.isBlank() ? player + '|' + title + '|' + artist + '|' + duration : trackId;
                byte[] artwork = cachedArtwork(key);
                applySnapshot(new Snapshot(
                        playing ? "playing" : "paused",
                        title,
                        artist,
                        player,
                        progress,
                        duration,
                        key,
                        artwork
                ));
                if (artwork == null && !artworkUrl.isBlank()) {
                    requestArtwork(key, artworkUrl);
                }
            } catch (Exception exception) {
                if (requested.get()) {
                    clearArtworkState();
                    playback.set(SpotifyPlayback.status(
                            SpotifyPlayback.State.ERROR,
                            "Linux media session error",
                            safeMessage(exception)
                    ));
                }
            }
            sleep(POLL_DELAY_MS);
        }
    }

    private boolean acceptWindowsLine(String line) {
        String[] fields = line.split("\t", -1);
        if (fields.length < 8) {
            return false;
        }
        try {
            String state = fields[0];
            long progress = parseLong(fields[1], 0L);
            long duration = parseLong(fields[2], 0L);
            String title = decodeText(fields[3]);
            String artist = decodeText(fields[4]);
            String source = decodeText(fields[5]);
            String key = decodeText(fields[6]);
            byte[] artwork = fields[7].isBlank() ? null : Base64.getDecoder().decode(fields[7]);
            long updated = fields.length > 8 ? parseLong(fields[8], 0L) : 0L;
            if (state.equals("playing") && updated > 0L) {
                long since = System.currentTimeMillis() - updated;
                if (since >= 0L && since < 3_600_000L) progress = Math.min(duration > 0 ? duration : Long.MAX_VALUE, progress + since);
            }
            if (artwork != null && artwork.length > MAX_ARTWORK_BYTES) {
                artwork = null;
            }
            applySnapshot(new Snapshot(state, title, artist, source, progress, duration, key, artwork));
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void applySnapshot(Snapshot snapshot) {
        String state = snapshot.state().toLowerCase(Locale.ROOT);
        if (state.equals("idle")) {
            clearArtworkState();
            playback.set(SpotifyPlayback.status(
                    SpotifyPlayback.State.IDLE,
                    empty(snapshot.title(), "Spotify not playing"),
                    empty(snapshot.artist(), "Open Spotify and play something")
            ));
            return;
        }
        if (state.equals("error")) {
            clearArtworkState();
            playback.set(SpotifyPlayback.status(
                    SpotifyPlayback.State.ERROR,
                    empty(snapshot.title(), "Spotify listener error"),
                    snapshot.artist()
            ));
            return;
        }
        if (state.equals("advertisement")) {
            clearArtworkState();
            playback.set(SpotifyPlayback.status(
                    SpotifyPlayback.State.ADVERTISEMENT,
                    "Advertisement",
                    "Spotify advertisement is playing"
            ));
            return;
        }
        if (!state.equals("playing") && !state.equals("paused")) {
            clearArtworkState();
            playback.set(SpotifyPlayback.status(
                    SpotifyPlayback.State.UNSUPPORTED,
                    "Unsupported Spotify content",
                    snapshot.artist()
            ));
            return;
        }

        long now = System.nanoTime();
        boolean playingNow = state.equals("playing");
        String key = snapshot.key().isBlank()
                ? snapshot.source() + '|' + snapshot.title() + '|' + snapshot.artist() + '|' + snapshot.durationMs()
                : snapshot.key();
        SpotifyPlayback previous = playback.get();
        boolean sameTrack = key.equals(previous.artworkKey())
                && previous.durationMs() == Math.max(0L, snapshot.durationMs());

        if (!sameTrack) {
            clearArtworkCache();
            artworkRequests.clear();
        }

        long reported = clamp(snapshot.progressMs(), 0L, Math.max(0L, snapshot.durationMs()));
        long stableProgress = reported;

        if (playingNow && sameTrack && previous.playing()) {
            long expected = previous.estimatedProgressMs(now);
            long drift = reported - expected;
            if (Math.abs(drift) > 1500L) {
                stableProgress = reported;
            } else if (Math.abs(drift) > 30L) {
                stableProgress = expected + drift / 2L;
            } else {
                stableProgress = expected;
            }
        }

        byte[] artwork = snapshot.artwork();
        if (artwork != null && artwork.length > 0) {
            putArtwork(key, artwork);
        } else {
            artwork = cachedArtwork(key);
        }
        if (artwork == null && sameTrack) {
            artwork = previous.artworkBytes();
        }

        boolean shouldLookupArtwork = artwork == null
                && !snapshot.title().isBlank()
                && !snapshot.artist().isBlank()
                && !snapshot.title().equalsIgnoreCase("Spotify not playing")
                && !snapshot.title().equalsIgnoreCase("Unknown track");
        if (shouldLookupArtwork) {
            if (!key.equals(artworkMissingKey)) {
                artworkMissingKey = key;
                artworkMissingSinceNanos = now;
            }
            shouldLookupArtwork = now - artworkMissingSinceNanos >= 2_500_000_000L;
        }

        SpotifyPlayback.State playbackState = playingNow
                ? SpotifyPlayback.State.PLAYING
                : SpotifyPlayback.State.PAUSED;
        playback.set(new SpotifyPlayback(
                playbackState,
                empty(snapshot.title(), "Unknown track"),
                empty(snapshot.artist(), "Unknown artist"),
                clamp(stableProgress, 0L, Math.max(0L, snapshot.durationMs())),
                Math.max(0L, snapshot.durationMs()),
                playingNow,
                key,
                artwork,
                now,
                snapshot.source()
        ));

        rawTrackKey = key;
        rawProgressMs = reported;
        rawReceivedAtNanos = now;

        if (shouldLookupArtwork) {
            requestArtworkLookup(key, snapshot.title(), snapshot.artist());
        }
    }

    private void requestArtwork(String key, String location) {
        String requestKey = key + '\u0000' + location;
        if (!artworkRequests.add(requestKey)) {
            return;
        }
        artworkExecutor.execute(() -> {
            try {
                byte[] bytes = loadArtwork(location);
                if (bytes == null || bytes.length == 0 || bytes.length > MAX_ARTWORK_BYTES) {
                    return;
                }
                SpotifyPlayback current = playback.get();
                if (!key.equals(current.artworkKey())) {
                    return;
                }
                putArtwork(key, bytes);
                playback.compareAndSet(current, current.withArtwork(bytes));
            } catch (Exception ignored) {
            } finally {
                artworkRequests.remove(requestKey);
            }
        });
    }

    private void requestArtworkLookup(String key, String title, String artist) {
        String requestKey = key + '\u0000' + ARTWORK_LOOKUP_PREFIX + title + '\u0000' + artist;
        if (artworkLookupsTried.contains(requestKey) || !artworkRequests.add(requestKey)) {
            return;
        }
        if (artworkLookupsTried.size() > 500) {
            artworkLookupsTried.clear();
        }
        artworkLookupsTried.add(requestKey);
        artworkExecutor.execute(() -> {
            try {
                byte[] bytes = findArtworkByMetadata(key, title, artist);
                if (bytes == null || bytes.length == 0 || bytes.length > MAX_ARTWORK_BYTES) {
                    return;
                }
                SpotifyPlayback current = playback.get();
                if (!key.equals(current.artworkKey())) {
                    return;
                }
                if (current.artworkBytes() != null && current.artworkBytes().length > 0) {
                    return;
                }
                putArtwork(key, bytes);
                playback.compareAndSet(current, current.withArtwork(bytes));
            } catch (Exception ignored) {
            } finally {
                artworkRequests.remove(requestKey);
            }
        });
    }

    private byte[] findArtworkByMetadata(String key, String title, String artist) {
        String cleanTitle = normalizeLookupText(title);
        String cleanArtist = normalizeLookupText(artist);
        if (cleanTitle.isBlank()) {
            return null;
        }
        CoverArtLookup.Result result = coverLookup.find(cleanTitle, cleanArtist, albumFromKey(key, title, artist),
                () -> key.equals(playback.get().artworkKey()));
        return result == null ? null : result.bytes();
    }

    private static String albumFromKey(String key, String title, String artist) {
        String marker = "|" + title + "|" + artist + "|";
        int start = key.indexOf(marker);
        if (start < 0) {
            return "";
        }
        int from = start + marker.length();
        int end = key.lastIndexOf('|');
        return end > from ? key.substring(from, end).trim() : "";
    }

    private byte[] loadArtwork(String location) throws Exception {
        if (location == null || location.isBlank()) {
            return null;
        }
        location = location.strip();
        if (location.startsWith("data:image")) {
            int comma = location.indexOf(',');
            if (comma >= 0 && location.substring(0, comma).contains(";base64")) {
                return Base64.getDecoder().decode(location.substring(comma + 1));
            }
            return null;
        }

        byte[] local = loadLocalArtwork(location);
        if (local != null) {
            return local;
        }

        URI uri = createUri(location);
        if (uri == null) {
            return null;
        }
        if (uri.getScheme() == null || uri.getScheme().isBlank()) {
            return loadLocalArtwork(location);
        }
        if (uri.getScheme().equalsIgnoreCase("file")) {
            Path path = Path.of(uri);
            return Files.isRegularFile(path) ? readLimited(path) : null;
        }
        if (!uri.getScheme().equalsIgnoreCase("http") && !uri.getScheme().equalsIgnoreCase("https")) {
            return null;
        }
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(12))
                .header("User-Agent", "AtlasClient/1.0")
                .header("Accept", "image/*")
                .GET()
                .build();
        HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return null;
        }
        String contentType = response.headers()
                .firstValue("Content-Type")
                .orElse("")
                .toLowerCase(Locale.ROOT);
        if (!contentType.isBlank()
                && !contentType.startsWith("image/")
                && !contentType.startsWith("application/octet-stream")) {
            return null;
        }
        byte[] bytes = response.body();
        return bytes != null && bytes.length <= MAX_ARTWORK_BYTES ? bytes : null;
    }

    private byte[] loadLocalArtwork(String location) throws IOException {
        try {
            Path path = Path.of(location);
            return Files.isRegularFile(path) ? readLimited(path) : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static URI createUri(String location) {
        try {
            return URI.create(location);
        } catch (IllegalArgumentException ignored) {
            try {
                return URI.create(location.replace(" ", "%20"));
            } catch (IllegalArgumentException ignoredAgain) {
                return null;
            }
        }
    }

    private static String normalizeLookupText(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .replaceAll("\\p{Cntrl}", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private byte[] readLimited(Path path) throws IOException {
        long size = Files.size(path);
        if (size <= 0L || size > MAX_ARTWORK_BYTES) {
            return null;
        }
        return Files.readAllBytes(path);
    }

    private String findSpotifyPlayer() throws IOException, InterruptedException {
        CommandResult result = runCommand(List.of("playerctl", "-l"), 3000L);
        if (!result.success()) {
            return "";
        }
        String fallback = "";
        for (String line : result.output().lines().toList()) {
            String player = line.trim();
            if (player.isBlank()) {
                continue;
            }
            if (fallback.isBlank()) {
                fallback = player;
            }
            if (player.toLowerCase(Locale.ROOT).contains("spotify")) {
                return player;
            }
        }
        return fallback.toLowerCase(Locale.ROOT).contains("spotify") ? fallback : "";
    }

    private String linuxInstallCommand() {
        if (commandAvailable("apt-get")) {
            return "apt-get update && apt-get install -y playerctl";
        }
        if (commandAvailable("dnf")) {
            return "dnf install -y playerctl";
        }
        if (commandAvailable("pacman")) {
            return "pacman -S --needed --noconfirm playerctl";
        }
        if (commandAvailable("zypper")) {
            return "zypper --non-interactive install playerctl";
        }
        if (commandAvailable("apk")) {
            return "apk add playerctl";
        }
        if (commandAvailable("xbps-install")) {
            return "xbps-install -Sy playerctl";
        }
        return "";
    }

    private boolean commandAvailable(String command) {
        try {
            return runCommand(List.of(command, "--version"), 3000L).success();
        } catch (Exception ignored) {
            return false;
        }
    }

    private CommandResult runCommand(List<String> command, long timeoutMs) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(new ArrayList<>(command))
                .redirectErrorStream(true)
                .start();
        activeProcess.set(process);
        boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        if (!finished) {
            process.destroyForcibly();
            activeProcess.compareAndSet(process, null);
            return new CommandResult(false, "Command timed out");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        activeProcess.compareAndSet(process, null);
        return new CommandResult(process.exitValue() == 0, output);
    }

    private Path writeWindowsScript() throws IOException {
        Path directory = AtlasStorage.runtimeDirectory().resolve("spotify");
        Files.createDirectories(directory);
        Path script = directory.resolve("local-media-session.ps1");
        if (Files.exists(script) && Files.readString(script, StandardCharsets.UTF_8).equals(WINDOWS_SCRIPT)) {
            return script;
        }
        Path temporary = directory.resolve("local-media-session.tmp");
        Files.writeString(temporary, WINDOWS_SCRIPT, StandardCharsets.UTF_8);
        try {
            Files.move(temporary, script, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, script, StandardCopyOption.REPLACE_EXISTING);
        }
        return script;
    }

    private Process launchPowerShell(Path script) throws IOException {
        String systemRoot = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
        Path executable = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        String command = Files.isRegularFile(executable) ? executable.toString() : "powershell.exe";
        Process process = new ProcessBuilder(
                command,
                "-NoLogo",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-WindowStyle",
                "Hidden",
                "-File",
                script.toAbsolutePath().toString()
        ).redirectErrorStream(true).start();
        activeProcess.set(process);
        return process;
    }

    private byte[] cachedArtwork(String key) {
        ArtworkCache cached = artworkCache.get();
        if (key == null || key.isBlank() || !key.equals(cached.key())) {
            return null;
        }
        return cached.bytes();
    }

    private void putArtwork(String key, byte[] bytes) {
        if (key == null || key.isBlank() || bytes == null || bytes.length == 0) {
            return;
        }
        artworkCache.set(new ArtworkCache(key, bytes));
    }

    private void clearArtworkCache() {
        artworkCache.set(ArtworkCache.empty());
    }

    private void clearArtworkState() {
        clearArtworkCache();
        artworkRequests.clear();
        resetRawClock();
    }

    private void resetRawClock() {
        rawTrackKey = "";
        rawProgressMs = 0L;
        rawReceivedAtNanos = 0L;
    }

    private void sleep(long milliseconds) {
        try {
            TimeUnit.MILLISECONDS.sleep(milliseconds);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static String decodeText(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static String extractJsonString(String json, String field) {
        List<String> values = extractJsonStrings(json, field);
        return values.isEmpty() ? "" : values.getFirst();
    }

    private static List<String> extractJsonStrings(String json, String field) {
        List<String> values = new ArrayList<>();
        if (json == null || json.isBlank() || field == null || field.isBlank()) {
            return values;
        }
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(json);
        while (matcher.find()) {
            String value = unescapeJson(matcher.group(1));
            if (!value.isBlank()) {
                values.add(value);
            }
        }
        return values;
    }

    private static String unescapeJson(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current != '\\' || i + 1 >= value.length()) {
                builder.append(current);
                continue;
            }
            char next = value.charAt(++i);
            switch (next) {
                case '"' -> builder.append('"');
                case '\\' -> builder.append('\\');
                case '/' -> builder.append('/');
                case 'b' -> builder.append('\b');
                case 'f' -> builder.append('\f');
                case 'n' -> builder.append('\n');
                case 'r' -> builder.append('\r');
                case 't' -> builder.append('\t');
                case 'u' -> {
                    if (i + 4 < value.length()) {
                        String hex = value.substring(i + 1, i + 5);
                        try {
                            builder.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        } catch (NumberFormatException ignored) {
                            builder.append("\\u").append(hex);
                            i += 4;
                        }
                    } else {
                        builder.append("\\u");
                    }
                }
                default -> builder.append(next);
            }
        }
        return builder.toString();
    }

    private static String empty(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static double parseDouble(String value, double fallback) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }

    private enum Platform {
        WINDOWS,
        LINUX,
        UNSUPPORTED;

        private static Platform detect() {
            String name = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (name.contains("win")) {
                return WINDOWS;
            }
            if (name.contains("linux")) {
                return LINUX;
            }
            return UNSUPPORTED;
        }
    }

    private record Snapshot(
            String state,
            String title,
            String artist,
            String source,
            long progressMs,
            long durationMs,
            String key,
            byte[] artwork
    ) {
    }

    private record ArtworkCache(String key, byte[] bytes) {
        private static ArtworkCache empty() {
            return new ArtworkCache("", null);
        }
    }

    private record CommandResult(boolean success, String output) {
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final String name;

        private NamedThreadFactory(String name) {
            this.name = name;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        }
    }
}
