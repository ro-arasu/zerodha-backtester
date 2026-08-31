package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.kindAgainst;
import static com.zerodha.backtester.analysis.AnalysisSupport.zone;

/**
 * Finds price areas the market kept returning to over a lookback window, using a time-at-price
 * histogram of 1-minute closes. Bins holding unusually much time are merged into consolidation
 * zones, which tend to act as support or resistance on later sessions.
 */
@Component
public class ConsolidationAnalyzer {

    public static final String ID = "consolidation";
    public static final int DEFAULT_SESSIONS = 30;

    private static final int BINS = 120;
    private static final int MAX_ZONES = 4;

    /**
     * @param lookbackMinutes 1-minute candles from the lookback window, ending before the trading day
     * @param sessions        how many sessions that window covers, for labelling
     */
    public LevelSet analyze(List<Candle> lookbackMinutes, int sessions, double reference, Candle session) {
        if (lookbackMinutes.size() < BINS) {
            return LevelSet.unavailable(ID, "Consolidation zones",
                    "Not enough 1-minute history before this date to build a time-at-price profile.");
        }

        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Candle candle : lookbackMinutes) {
            min = Math.min(min, candle.low());
            max = Math.max(max, candle.high());
        }
        double span = max - min;
        if (span <= 0) {
            return LevelSet.unavailable(ID, "Consolidation zones",
                    "Price did not move over the lookback window.");
        }

        double binSize = span / BINS;
        int[] minutesAt = new int[BINS];
        for (Candle candle : lookbackMinutes) {
            int index = (int) ((candle.close() - min) / binSize);
            minutesAt[Math.clamp(index, 0, BINS - 1)]++;
        }

        // A bin is "busy" when it holds materially more time than an average bin would.
        double mean = lookbackMinutes.size() / (double) BINS;
        double variance = 0;
        for (int count : minutesAt) {
            variance += Math.pow(count - mean, 2);
        }
        double threshold = mean + Math.sqrt(variance / BINS);

        List<Zone> found = new ArrayList<>();
        int start = -1;
        long minutes = 0;
        for (int i = 0; i < BINS; i++) {
            if (minutesAt[i] >= threshold) {
                if (start < 0) {
                    start = i;
                    minutes = 0;
                }
                minutes += minutesAt[i];
            } else if (start >= 0) {
                found.add(new Zone(start, i - 1, minutes));
                start = -1;
            }
        }
        if (start >= 0) {
            found.add(new Zone(start, BINS - 1, minutes));
        }
        if (found.isEmpty()) {
            return LevelSet.unavailable(ID, "Consolidation zones",
                    "No area stood out over the last " + sessions + " sessions; price kept trending.");
        }

        found.sort(Comparator.comparingLong(Zone::minutes).reversed());
        List<Zone> top = new ArrayList<>(found.subList(0, Math.min(MAX_ZONES, found.size())));
        top.sort(Comparator.comparingInt(Zone::fromBin).reversed());

        List<PriceZone> zones = new ArrayList<>();
        int rank = 1;
        for (Zone candidate : top) {
            double low = min + candidate.fromBin() * binSize;
            double high = min + (candidate.toBin() + 1) * binSize;
            double share = candidate.minutes() * 100.0 / lookbackMinutes.size();
            zones.add(zone("Zone " + rank++, kindAgainst((low + high) / 2, reference), low, high,
                    String.format("%.1f%% of the window's minutes", share), session));
        }

        String basis = "Last " + sessions + " sessions before the trading date";
        return LevelSet.of(ID, "Consolidation zones", basis, List.of(), zones);
    }

    private record Zone(int fromBin, int toBin, long minutes) {
    }
}
