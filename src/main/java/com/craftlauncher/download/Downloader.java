package com.craftlauncher.download;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/// Multithreaded file downloader that verifies SHA-1 hashes.
public final class Downloader {
    /// Number of attempts per candidate URL.
    private static final int ATTEMPTS_PER_URL = 2;

    /// Minimum delay between two progress notifications.
    private static final long REPORT_INTERVAL_NANOS = 120_000_000L;

    private final MirrorSource primary;
    private final int threads;

    /// Creates a downloader.
    ///
    /// @param primary preferred mirror; the official source is always used as fallback
    /// @param threads worker count, clamped to `1..64`
    public Downloader(MirrorSource primary, int threads) {
        this.primary = primary;
        this.threads = Math.max(1, Math.min(64, threads));
    }

    /// Downloads every file that is missing or fails its hash check.
    ///
    /// @param stage stage description reported to the listener
    /// @param tasks files that should exist afterwards
    /// @param listener progress receiver
    /// @param cancelled polled before every file to support cancellation
    /// @return transfer statistics
    /// @throws Exception when a file cannot be downloaded from any source
    public DownloadResult execute(String stage, List<FileTask> tasks,
                                  ProgressListener listener, java.util.function.BooleanSupplier cancelled) throws Exception {
        List<FileTask> pending = new ArrayList<>();
        for (FileTask task : tasks) {
            if (!Sha1.matches(task.target(), task.sha1())) {
                pending.add(task);
            }
        }
        if (pending.isEmpty()) {
            return new DownloadResult(0, 0);
        }

        long totalBytes = 0;
        for (FileTask task : pending) {
            if (task.size() > 0) {
                totalBytes += task.size();
            }
        }
        final long expectedBytes = totalBytes;

        AtomicInteger done = new AtomicInteger();
        AtomicLong bytesDone = new AtomicLong();
        AtomicLong lastReport = new AtomicLong(System.nanoTime());
        AtomicReference<Exception> failure = new AtomicReference<>();
        long startedAt = System.nanoTime();

        ExecutorService pool = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "craft-download");
            thread.setDaemon(true);
            return thread;
        });
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (FileTask task : pending) {
                futures.add(pool.submit(() -> {
                    if (cancelled.getAsBoolean()) {
                        throw new CancellationException("已取消");
                    }
                    try {
                        long written = fetch(task);
                        bytesDone.addAndGet(written);
                        int finished = done.incrementAndGet();
                        report(stage, pending.size(), finished, bytesDone.get(), expectedBytes, startedAt, lastReport, listener, task.label());
                    } catch (Exception exception) {
                        failure.compareAndSet(null, exception);
                    }
                }));
            }
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (CancellationException ignored) {
                    // The task observed cancellation and exited early.
                } catch (Exception ignored) {
                    // Individual failures are recorded through `failure`.
                }
            }
            if (cancelled.getAsBoolean()) {
                throw new CancellationException("已取消");
            }
            Exception error = failure.get();
            if (error != null) {
                throw error;
            }
            report(stage, pending.size(), pending.size(), bytesDone.get(), expectedBytes, startedAt, new AtomicLong(0), listener, null);
            return new DownloadResult(pending.size(), bytesDone.get());
        } finally {
            pool.shutdownNow();
        }
    }

    /// Downloads one file, trying every mirror and retrying failures.
    private long fetch(FileTask task) throws Exception {
        Exception last = null;
        List<String> candidates = candidates(task.officialUrl());
        for (String candidate : candidates) {
            for (int attempt = 0; attempt < ATTEMPTS_PER_URL; attempt++) {
                try {
                    Http.download(candidate, task.target());
                    if (task.sha1() != null && !task.sha1().isBlank()
                            && !Sha1.matches(task.target(), task.sha1())) {
                        Files.deleteIfExists(task.target());
                        throw new IllegalStateException("哈希校验失败: " + task.label());
                    }
                    return Files.exists(task.target()) ? Files.size(task.target()) : Math.max(0, task.size());
                } catch (Exception exception) {
                    last = exception;
                }
            }
        }
        throw new IllegalStateException("下载失败: " + task.label() + (last == null ? "" : " (" + last.getMessage() + ")"),
                last);
    }

    /// Builds the mirror chain for one URL.
    private List<String> candidates(String officialUrl) {
        List<String> urls = new ArrayList<>(2);
        String mirrored = primary.resolve(officialUrl);
        if (mirrored != null && !mirrored.isBlank()) {
            urls.add(mirrored);
        }
        if (MirrorSource.OFFICIAL.resolve(officialUrl) != null
                && !urls.contains(MirrorSource.OFFICIAL.resolve(officialUrl))) {
            urls.add(MirrorSource.OFFICIAL.resolve(officialUrl));
        }
        return urls;
    }

    /// Emits a throttled progress snapshot.
    private static void report(String stage, int total, int done, long bytesDone, long totalBytes,
                               long startedAt, AtomicLong lastReport, ProgressListener listener, String current) {
        long now = System.nanoTime();
        if (lastReport.get() != 0 && now - lastReport.get() < REPORT_INTERVAL_NANOS) {
            return;
        }
        lastReport.set(now);
        double seconds = Math.max(0.001, (now - startedAt) / 1_000_000_000.0);
        long speed = Math.round(bytesDone / seconds);
        listener.onProgress(new DownloadProgress(stage, done, total, bytesDone, totalBytes, speed, current));
    }
}
