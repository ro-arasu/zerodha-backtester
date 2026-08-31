package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.level;
import static com.zerodha.backtester.analysis.AnalysisSupport.zone;

/**
 * Volume profile of the previous session: point of control plus the value area that holds most of
 * the traded volume. Indices report no volume, in which case the method reports why it cannot run.
 */
@Component
public class VolumeProfileAnalyzer {

    public static final String ID = "volume-profile";

    private static final int BINS = 60;
    /** Share of volume that defines the value area, the long-standing market profile convention. */
    private static final double VALUE_AREA_SHARE = 0.70;

    /** @param previousDayMinutes the previous session's 1-minute candles */
    public LevelSet analyze(List<Candle> previousDayMinutes, Candle session, String basis) {
        if (previousDayMinutes.isEmpty()) {
            return LevelSet.unavailable(ID, "Volume-based levels",
                    "No 1-minute candles stored for the previous session.");
        }

        long totalVolume = 0;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Candle candle : previousDayMinutes) {
            totalVolume += candle.volume();
            min = Math.min(min, candle.low());
            max = Math.max(max, candle.high());
        }
        if (totalVolume <= 0) {
            return LevelSet.unavailable(ID, "Volume-based levels",
                    "This instrument reports zero volume on every candle, which is normal for an index. "
                            + "Point down INSTRUMENT_TOKEN at a futures or equity instrument to use volume levels.");
        }
        double span = max - min;
        if (span <= 0) {
            return LevelSet.unavailable(ID, "Volume-based levels",
                    "Price did not move during the previous session.");
        }

        double binSize = span / BINS;
        long[] volumeAt = new long[BINS];
        for (Candle candle : previousDayMinutes) {
            int index = (int) ((candle.close() - min) / binSize);
            volumeAt[Math.clamp(index, 0, BINS - 1)] += candle.volume();
        }

        int poc = 0;
        for (int i = 1; i < BINS; i++) {
            if (volumeAt[i] > volumeAt[poc]) {
                poc = i;
            }
        }

        // Grow outward from the point of control, always taking the heavier neighbour.
        int lowBin = poc;
        int highBin = poc;
        long covered = volumeAt[poc];
        long target = (long) Math.ceil(totalVolume * VALUE_AREA_SHARE);
        while (covered < target && (lowBin > 0 || highBin < BINS - 1)) {
            long below = lowBin > 0 ? volumeAt[lowBin - 1] : -1;
            long above = highBin < BINS - 1 ? volumeAt[highBin + 1] : -1;
            if (above >= below) {
                covered += volumeAt[++highBin];
            } else {
                covered += volumeAt[--lowBin];
            }
        }

        double pointOfControl = min + (poc + 0.5) * binSize;
        double valueAreaLow = min + lowBin * binSize;
        double valueAreaHigh = min + (highBin + 1) * binSize;

        List<PriceLevel> levels = List.of(
                level("VAH", LevelKind.RESISTANCE, valueAreaHigh, session),
                level("POC", LevelKind.PIVOT, pointOfControl, session),
                level("VAL", LevelKind.SUPPORT, valueAreaLow, session)
        );
        List<PriceZone> zones = List.of(
                zone("Value area", LevelKind.PIVOT, valueAreaLow, valueAreaHigh,
                        String.format("%.0f%% of %,d traded volume", VALUE_AREA_SHARE * 100, totalVolume),
                        session)
        );
        return LevelSet.of(ID, "Volume-based levels", basis, levels, zones);
    }
}
