package com.zerodha.backtester.download;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class DownloadProgress {

    public enum Status {
        IDLE, RUNNING, DONE, ERROR
    }

    public enum Level {
        INFO, OK, WARN, ERROR
    }

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_LINES = 4000;

    private volatile Status status = Status.IDLE;
    private volatile String message = "Idle";
    private volatile String currentRange = "";
    private volatile int chunksDone;
    private volatile int chunksTotal;
    private volatile long candlesWritten;
    private final List<String> errors = new ArrayList<>();
    private final Deque<LogLine> lines = new ArrayDeque<>();
    private long sequence;

    public synchronized Snapshot snapshot() {
        int percent = chunksTotal <= 0 ? 0 : Math.min(100, (int) Math.round(chunksDone * 100.0 / chunksTotal));
        return new Snapshot(
                status,
                message,
                currentRange,
                chunksDone,
                chunksTotal,
                candlesWritten,
                percent,
                List.copyOf(errors)
        );
    }

    public synchronized LogBatch logsSince(long since) {
        List<LogLine> pending = new ArrayList<>();
        for (LogLine line : lines) {
            if (line.seq() > since) {
                pending.add(line);
            }
        }
        return new LogBatch(sequence, status, pending);
    }

    public synchronized void log(Level level, String text) {
        sequence++;
        lines.addLast(new LogLine(sequence, LocalTime.now(IST).format(CLOCK), level, text));
        while (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
    }

    public synchronized void markStarting() {
        this.status = Status.RUNNING;
        this.message = "Preparing download";
        this.currentRange = "";
        this.chunksDone = 0;
        this.chunksTotal = 0;
        this.candlesWritten = 0;
        this.errors.clear();
        this.lines.clear();
    }

    public synchronized void plan(int chunksTotal) {
        this.chunksTotal = chunksTotal;
        this.message = "Downloading";
    }

    public synchronized void chunkDone(String range, long candles) {
        this.chunksDone++;
        this.currentRange = range;
        this.candlesWritten += candles;
        this.message = "Downloaded " + range;
    }

    public synchronized void skipChunk() {
        this.chunksDone++;
    }

    public synchronized void error(String detail) {
        errors.add(detail);
        message = detail;
        log(Level.ERROR, detail);
    }

    public synchronized void done(String message) {
        this.status = errors.isEmpty() ? Status.DONE : Status.ERROR;
        this.message = message;
        this.currentRange = "";
        log(errors.isEmpty() ? Level.OK : Level.WARN, message);
    }

    public synchronized void fail(String message) {
        this.status = Status.ERROR;
        this.message = message;
        this.currentRange = "";
        log(Level.ERROR, message);
    }

    public boolean isRunning() {
        return status == Status.RUNNING;
    }

    public record LogLine(long seq, String time, Level level, String text) {
    }

    public record LogBatch(long lastSeq, Status status, List<LogLine> lines) {
    }

    public record Snapshot(
            Status status,
            String message,
            String currentRange,
            int chunksDone,
            int chunksTotal,
            long candlesWritten,
            int percent,
            List<String> errors
    ) {
    }
}
