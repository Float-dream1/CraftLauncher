package com.craftlauncher.launch;

import java.lang.management.ManagementFactory;

/// Recommends a heap size for the game process.
///
/// The recommendation uses a quarter of the physical memory, clamped to a range
/// that is reasonable for Minecraft, and is only applied when the user enabled
/// the "auto memory" option; otherwise the configured value is used verbatim.
public final class MemoryAdvisor {
    /// Lower bound of the recommendation in megabytes.
    private static final int MIN_MB = 2048;

    /// Upper bound of the recommendation in megabytes.
    private static final int MAX_MB = 8192;

    /// Step the recommendation is rounded to.
    private static final int STEP_MB = 512;

    private MemoryAdvisor() {
    }

    /// Total physical memory of the machine.
    ///
    /// @return megabytes, or `0` when the platform does not expose it
    public static long totalPhysicalMb() {
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean extended) {
                long bytes = extended.getTotalMemorySize();
                return bytes / (1024L * 1024L);
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Fall through to the fallback below.
        }
        return 0;
    }

    /// Recommends a heap size for the game.
    ///
    /// @param fallbackMb value returned when the physical memory is unknown
    /// @return recommended heap in megabytes, rounded to 512 MB
    public static int recommendedMb(int fallbackMb) {
        long total = totalPhysicalMb();
        if (total <= 0) {
            return fallbackMb;
        }
        long quarter = total / 4;
        long clamped = Math.max(MIN_MB, Math.min(MAX_MB, quarter));
        return (int) (((clamped + STEP_MB / 2L) / STEP_MB) * STEP_MB);
    }

    /// Human readable recommendation for the settings page.
    ///
    /// @param fallbackMb value used when the physical memory is unknown
    /// @return text such as `8.0 GB（物理内存 32.0 GB）`
    public static String describe(int fallbackMb) {
        int recommended = recommendedMb(fallbackMb);
        long total = totalPhysicalMb();
        String base = String.format(java.util.Locale.ROOT, "%.1f GB", recommended / 1024.0);
        return total > 0
                ? base + String.format(java.util.Locale.ROOT, "（物理内存 %.1f GB）", total / 1024.0)
                : base;
    }
}
