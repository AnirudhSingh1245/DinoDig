package com.dinodig.tracking;

import com.dinodig.event.ActivityEvent;
import com.dinodig.filesystem.FileWindowCorrelator;
import com.dinodig.filesystem.FolderNavigationSessions;
import com.dinodig.privacy.PrivacyFilter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Windows-only activity source. Uses Windows Shell COM automation to observe
 * Explorer locations and Recent Items. Full paths and window titles are
 * transient and never emitted as event labels.
 *
 * File close is an inference: it is emitted only after a previously matched
 * document window disappears from two complete consecutive snapshots.
 */
public final class WindowsShellActivitySource implements AutoCloseable {
    private static final String POWERSHELL_SCRIPT = """
            $ErrorActionPreference = 'SilentlyContinue'
            $shell = New-Object -ComObject Shell.Application
            $wsh = New-Object -ComObject WScript.Shell
            $recent = [Environment]::GetFolderPath('Recent')
            $seen = @{}
            function Emit([string]$kind, [string]$value) {
              $bytes = [Text.Encoding]::UTF8.GetBytes($value)
              [Console]::Out.WriteLine($kind + '|' + [Convert]::ToBase64String($bytes))
            }
            while ($true) {
              foreach ($window in $shell.Windows()) {
                try {
                  if ([IO.Path]::GetFileName($window.FullName) -ieq 'explorer.exe') {
                    $folder = $window.Document.Folder.Self.Path
                    if ($folder) { Emit 'D' ($window.HWND.ToString() + [char]9 + $folder) }
                  }
                } catch {}
              }
              $visible = Get-Process | Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle }
              foreach ($p in $visible) {
                Emit 'W' ($p.Id.ToString() + [char]9 + $p.MainWindowTitle)
              }
              Emit 'B' 'windows-end'
              $recentLinks = @(Get-ChildItem -LiteralPath $recent -Filter '*.lnk' -File | Where-Object { $_.LastWriteTimeUtc -gt [DateTime]::UtcNow.AddMinutes(-5) })
              $activeRecent = @{}
              foreach ($item in $recentLinks) {
                $activeRecent[$item.FullName] = $true
                try {
                  $stamp = $item.LastWriteTimeUtc.Ticks
                  if (!$seen.ContainsKey($item.FullName) -or $seen[$item.FullName] -ne $stamp) {
                    $shortcut = $wsh.CreateShortcut($item.FullName)
                    $target = $shortcut.TargetPath
                    if ($target -and (Test-Path -LiteralPath $target -PathType Leaf)) {
                      Emit 'R' ($target + [char]9 + ([DateTimeOffset]$item.LastWriteTimeUtc).ToUnixTimeMilliseconds().ToString())
                    }
                    $seen[$item.FullName] = $stamp
                  }
                } catch {}
              }
              foreach ($key in @($seen.Keys)) {
                if (!$activeRecent.ContainsKey($key)) { $seen.Remove($key) }
              }
              Start-Sleep -Milliseconds 1000
            }
            """;

    private final PrivacyFilter privacy;
    private final Consumer<ActivityEvent> sink;
    private final FolderNavigationSessions folders = new FolderNavigationSessions();
    private final FileWindowCorrelator files = new FileWindowCorrelator();
    private final Map<Long, String> windowSnapshot = new HashMap<>();
    private volatile boolean running;
    private volatile Process process;
    private Thread worker;

    public WindowsShellActivitySource(PrivacyFilter privacy, Consumer<ActivityEvent> sink) {
        this.privacy = privacy;
        this.sink = sink;
    }

    public synchronized void start() {
        if (running || !isWindows()) return;
        running = true;
        worker = new Thread(this::runLoop, "DinoDig-Windows-Shell-Activity");
        worker.setDaemon(true);
        worker.start();
    }

    private void runLoop() {
        while (running) {
            try {
                ProcessBuilder builder = new ProcessBuilder(
                        "powershell.exe", "-NoLogo", "-NoProfile",
                        "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", POWERSHELL_SCRIPT);
                builder.redirectErrorStream(true);
                process = builder.start();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (running && (line = reader.readLine()) != null) handleLine(line);
                }
                process.waitFor();
            } catch (IOException exception) {
                if (running) System.err.println("DinoDig Windows activity source unavailable: "
                        + exception.getClass().getSimpleName());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            } finally {
                Process current = process;
                process = null;
                if (current != null) current.destroyForcibly();
                resetTransientState();
            }
            if (running) {
                try { Thread.sleep(3000); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); break; }
            }
        }
    }

    private synchronized void handleLine(String line) {
        if (!privacy.collectingEvents()) {
            resetTransientState();
            return;
        }
        if (line == null) return;
        int separator = line.indexOf('|');
        if (separator != 1) return;
        String kind = line.substring(0, 1);
        String decoded;
        try {
            decoded = new String(java.util.Base64.getDecoder().decode(line.substring(2)), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException invalid) { return; }

        long now = System.currentTimeMillis();
        if ("D".equals(kind)) {
            int tab = decoded.indexOf('\\t');
            if (tab > 0) {
                try {
                    long windowId = Long.parseLong(decoded.substring(0, tab));
                    String folderPath = decoded.substring(tab + 1);
                    if (privacy.allowsFolder(folderPath)) {
                        folders.observe(windowId, folderPath, now).ifPresent(sink);
                    } else {
                        folders.forgetWindow(windowId);
                    }
                } catch (NumberFormatException ignored) { }
            }
        } else if ("R".equals(kind)) {
            if (!privacy.allowsFiles()) {
                files.reset();
                windowSnapshot.clear();
                return;
            }
            int tab = decoded.lastIndexOf('\\t');
            if (tab > 0) {
                try { files.observeRecentFile(decoded.substring(0, tab), Long.parseLong(decoded.substring(tab + 1))); }
                catch (NumberFormatException ignored) { }
            }
        } else if ("W".equals(kind)) {
            if (!privacy.allowsFiles()) {
                files.reset();
                windowSnapshot.clear();
                return;
            }
            int tab = decoded.indexOf('\\t');
            if (tab > 0) {
                try {
                    long pid = Long.parseLong(decoded.substring(0, tab));
                    String executable = ProcessHandle.of(pid).flatMap(handle ->
                            handle.info().command()).map(command -> {
                                String normalized = command.replace('\\\\', '/');
                                return normalized.substring(normalized.lastIndexOf('/') + 1);
                            }).orElse("");
                    if (executable.isBlank() || privacy.allowsApp(executable)) {
                        windowSnapshot.put(pid, decoded.substring(tab + 1));
                    } else {
                        files.forgetProcess(pid);
                    }
                } catch (NumberFormatException ignored) { }
            }
        } else if ("B".equals(kind)) {
            if (privacy.allowsFiles()) {
                files.observeWindows(Map.copyOf(windowSnapshot), now).forEach(sink);
            } else {
                files.reset();
            }
            windowSnapshot.clear();
        }
    }

    private synchronized void resetTransientState() {
        folders.reset();
        files.reset();
        windowSnapshot.clear();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    }

    @Override public synchronized void close() {
        running = false;
        Process current = process;
        if (current != null) current.destroyForcibly();
        if (worker != null) worker.interrupt();
        resetTransientState();
    }
}
