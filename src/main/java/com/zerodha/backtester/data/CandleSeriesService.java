package com.zerodha.backtester.data;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Serves candles at any {@link Timeframe}. Re-parsing the ~460k row CSV on every page view is slow,
 * so both the 1-minute series and each rolled-up series are cached until the file changes.
 */
@Service
public class CandleSeriesService {

    private final CandleStore store;
    private final CandleAggregator aggregator;

    private final Map<Timeframe, List<Candle>> cache = new EnumMap<>(Timeframe.class);
    private String cachedFingerprint = "";
    private List<Candle> minuteCandles = List.of();

    public CandleSeriesService(CandleStore store, CandleAggregator aggregator) {
        this.store = store;
        this.aggregator = aggregator;
    }

    public synchronized List<Candle> series(String symbol, Timeframe timeframe) {
        String fingerprint = store.fingerprint(symbol);
        if (!fingerprint.equals(cachedFingerprint)) {
            cachedFingerprint = fingerprint;
            minuteCandles = store.read(symbol, 0);
            cache.clear();
        }
        if (timeframe == Timeframe.MIN_1) {
            return minuteCandles;
        }
        return cache.computeIfAbsent(timeframe, tf -> aggregator.aggregate(minuteCandles, tf));
    }

    /** The 1-minute candles belonging to a single IST calendar date. */
    public List<Candle> minutesOn(String symbol, LocalDate date) {
        return minutesBetween(symbol, date, date.plusDays(1));
    }

    /**
     * The 1-minute candles from {@code fromInclusive} up to but excluding {@code toExclusive}.
     * Binary searches the cached series rather than rescanning it.
     */
    public synchronized List<Candle> minutesBetween(String symbol, LocalDate fromInclusive, LocalDate toExclusive) {
        List<Candle> minutes = series(symbol, Timeframe.MIN_1);
        int start = lowerBound(minutes, fromInclusive.atStartOfDay(Timeframe.IST).toInstant());
        int end = lowerBound(minutes, toExclusive.atStartOfDay(Timeframe.IST).toInstant());
        return start >= end ? List.of() : minutes.subList(start, end);
    }

    /** Index of the first candle at or after {@code instant}. */
    private static int lowerBound(List<Candle> candles, Instant instant) {
        int low = 0;
        int high = candles.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (candles.get(mid).timestamp().toInstant().isBefore(instant)) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    /** The last {@code limit} candles of the series, oldest first. */
    public List<Candle> tail(String symbol, Timeframe timeframe, int limit) {
        List<Candle> series = series(symbol, timeframe);
        if (limit <= 0 || series.size() <= limit) {
            return series;
        }
        return series.subList(series.size() - limit, series.size());
    }

    public synchronized int count(String symbol, Timeframe timeframe) {
        return series(symbol, timeframe).size();
    }
}
