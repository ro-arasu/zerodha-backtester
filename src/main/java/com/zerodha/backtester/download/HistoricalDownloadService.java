package com.zerodha.backtester.download;

import com.zerodha.backtester.config.AppProperties;
import com.zerodha.backtester.data.Candle;
import com.zerodha.backtester.data.CandleStore;
import com.zerodha.backtester.download.DownloadProgress.Level;
import com.zerodha.backtester.kite.KiteAuthException;
import com.zerodha.backtester.kite.KiteAuthService;
import com.zerodha.backtester.kite.KiteGateway;
import com.zerodhatech.models.HistoricalData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class HistoricalDownloadService {

    private static final Logger log = LoggerFactory.getLogger(HistoricalDownloadService.class);
    private static final DateTimeFormatter KITE_TS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssX");

    private final AppProperties properties;
    private final KiteAuthService authService;
    private final KiteGateway kiteGateway;
    private final CandleStore candleStore;
    private final DownloadProgress progress = new DownloadProgress();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "kite-download");
        thread.setDaemon(true);
        return thread;
    });

    public HistoricalDownloadService(
            AppProperties properties,
            KiteAuthService authService,
            KiteGateway kiteGateway,
            CandleStore candleStore
    ) {
        this.properties = properties;
        this.authService = authService;
        this.kiteGateway = kiteGateway;
        this.candleStore = candleStore;
    }

    public DownloadProgress.Snapshot progress() {
        return progress.snapshot();
    }

    public DownloadProgress.LogBatch logs(long since) {
        return progress.logsSince(since);
    }

    public synchronized void start() {
        if (progress.isRunning()) {
            throw new IllegalStateException("A download is already running");
        }
        if (!authService.hasCredentials()) {
            throw new IllegalStateException("Set KITE_API_KEY and KITE_API_SECRET before downloading candles");
        }
        if (!authService.isLoggedIn()) {
            throw new IllegalStateException("Log in to Zerodha before downloading candles");
        }
        progress.markStarting();
        progress.log(Level.INFO, "Download requested");
        executor.submit(this::runDownload);
    }

    private void runDownload() {
        long startedAt = System.currentTimeMillis();
        String symbol = properties.getInstrumentSymbol();
        String token = properties.getInstrumentToken();
        LocalDate to = LocalDate.now(KiteGateway.IST);
        LocalDate from = to.minusYears(properties.getYears());
        int chunkDays = properties.getChunkDays();

        progress.log(Level.INFO, properties.getInstrumentName() + " · token " + token);
        progress.log(Level.INFO, "Interval " + properties.getInterval()
                + " · window " + from + " to " + to
                + " · chunks of " + chunkDays + " days");

        try {
            candleStore.ensureDirectory();
            candleStore.migrateLegacyArchive(symbol);
            progress.plan(chunkCount(from, to, chunkDays));
            progress.log(Level.INFO, "Writing to " + candleStore.fileFor(symbol).toAbsolutePath());

            long written = download(symbol, token, from, to, chunkDays);
            long seconds = (System.currentTimeMillis() - startedAt) / 1000;
            progress.log(Level.INFO, "Total candles written this run: " + format(written));
            progress.log(Level.INFO, "Candles on disk: " + format(candleStore.candleCount(symbol)));
            progress.done("Download finished in " + seconds / 60 + "m " + seconds % 60 + "s");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            progress.fail("Download interrupted");
        } catch (RuntimeException e) {
            log.warn("Download failed for {}", symbol, e);
            progress.fail(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private long download(String symbol, String token, LocalDate from, LocalDate to, int chunkDays)
            throws InterruptedException {
        OffsetDateTime last = candleStore.lastTimestamp(symbol);
        LocalDate cursor = from;
        if (last != null) {
            cursor = last.toLocalDate();
            progress.log(Level.INFO, "Resuming after " + last.toLocalDate());
        } else {
            progress.log(Level.INFO, "No existing data, starting fresh");
        }

        long written = 0;
        while (!cursor.isAfter(to)) {
            LocalDate chunkEnd = cursor.plusDays(chunkDays - 1L);
            if (chunkEnd.isAfter(to)) {
                chunkEnd = to;
            }
            String range = cursor + " to " + chunkEnd;
            if (last != null && !chunkEnd.isAfter(last.toLocalDate())) {
                progress.skipChunk();
                cursor = chunkEnd.plusDays(1);
                continue;
            }

            HistoricalData data = fetchWithRetry(token, cursor, chunkEnd);
            List<Candle> candles = toCandles(data, last);
            if (!candles.isEmpty()) {
                candleStore.append(symbol, candles);
                last = candles.get(candles.size() - 1).timestamp();
                written += candles.size();
            }
            progress.log(candles.isEmpty() ? Level.WARN : Level.INFO,
                    range + " · " + format(candles.size()) + " candles");
            progress.chunkDone(range, candles.size());
            Thread.sleep(properties.getRequestDelayMs());
            cursor = chunkEnd.plusDays(1);
        }

        if (!candleStore.hasData(symbol)) {
            progress.log(Level.WARN, "Kite returned no candles for token " + token);
        }
        return written;
    }

    private HistoricalData fetchWithRetry(String token, LocalDate from, LocalDate to) throws InterruptedException {
        int attempts = 0;
        while (true) {
            attempts++;
            try {
                return kiteGateway.historical(token, from, to, properties.getInterval());
            } catch (KiteAuthException e) {
                throw e;
            } catch (RuntimeException e) {
                if (attempts >= 4) {
                    throw e;
                }
                progress.log(Level.WARN, from + " to " + to
                        + " · attempt " + attempts + " failed (" + e.getMessage() + "), retrying");
                Thread.sleep(1000L * attempts);
            }
        }
    }

    private static String format(long value) {
        return String.format("%,d", value);
    }

    private List<Candle> toCandles(HistoricalData data, OffsetDateTime after) {
        List<Candle> candles = new ArrayList<>();
        if (data == null || data.dataArrayList == null) {
            return candles;
        }
        for (HistoricalData row : data.dataArrayList) {
            OffsetDateTime ts = parseTimestamp(row.timeStamp);
            if (after != null && !ts.isAfter(after)) {
                continue;
            }
            candles.add(new Candle(ts, row.open, row.high, row.low, row.close, row.volume));
        }
        return candles;
    }

    private static OffsetDateTime parseTimestamp(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Candle timestamp missing");
        }
        try {
            return OffsetDateTime.parse(raw, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (DateTimeParseException ignored) {
            try {
                return OffsetDateTime.parse(raw, KITE_TS);
            } catch (DateTimeParseException e) {
                return OffsetDateTime.parse(raw.replace(" ", "T"));
            }
        }
    }

    private static int chunkCount(LocalDate from, LocalDate to, int chunkDays) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return (int) Math.ceil(days / (double) chunkDays);
    }
}
