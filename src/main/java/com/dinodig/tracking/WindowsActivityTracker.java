package com.dinodig.tracking;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;

import java.nio.file.Path;

public final class WindowsActivityTracker {

    private static final long IDLE_LIMIT_MILLIS = 5 * 60 * 1000L;

    private final ActiveTimeCounter activeTimeCounter =
            new ActiveTimeCounter();

    public synchronized TrackingSnapshot sample() {

        long idleMillis = getIdleMillis();
        boolean active = idleMillis < IDLE_LIMIT_MILLIS;

        activeTimeCounter.addSample(
                System.nanoTime(),
                active
        );

        return new TrackingSnapshot(
                activeTimeCounter.getActiveSeconds(),
                active,
                getForegroundApplication(),
                idleMillis / 1000
        );
    }

    private long getIdleMillis() {

        try {
            WinUser.LASTINPUTINFO inputInfo =
                    new WinUser.LASTINPUTINFO();

            inputInfo.cbSize = inputInfo.size();

            boolean success =
                    User32.INSTANCE.GetLastInputInfo(inputInfo);

            if (!success) {
                return Long.MAX_VALUE;
            }

            int currentTick = Kernel32.INSTANCE.GetTickCount();

            return Integer.toUnsignedLong(
                    currentTick - inputInfo.dwTime
            );

        } catch (RuntimeException exception) {
            return Long.MAX_VALUE;
        }
    }

    private String getForegroundApplication() {

        try {
            HWND window = User32.INSTANCE.GetForegroundWindow();

            if (window == null) {
                return "Unknown";
            }

            IntByReference processId = new IntByReference();

            User32.INSTANCE.GetWindowThreadProcessId(
                    window,
                    processId
            );

            long pid = Integer.toUnsignedLong(processId.getValue());

            return ProcessHandle.of(pid)
                    .flatMap(handle -> handle.info().command())
                    .map(command -> {
                        Path path = Path.of(command);
                        Path fileName = path.getFileName();
                        return fileName == null
                                ? "Unknown"
                                : fileName.toString();
                    })
                    .orElse("Unknown");

        } catch (RuntimeException exception) {
            return "Unknown";
        }
    }

    public synchronized void reset() {
        activeTimeCounter.reset();
    }
}