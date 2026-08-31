package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.level;
import static com.zerodha.backtester.analysis.AnalysisSupport.round;
import static com.zerodha.backtester.analysis.AnalysisSupport.zone;

/**
 * Opening range breakout levels. Unlike the other methods this one reads the selected day's own
 * first minutes, so it only exists once that session has traded.
 */
@Component
public class OpeningRangeAnalyzer {

    public static final String ID = "opening-range";
    public static final int DEFAULT_MINUTES = 15;

    /**
     * @param sessionMinutes the selected day's 1-minute candles in chronological order
     * @param minutes        how many opening minutes form the range
     */
    public LevelSet analyze(List<Candle> sessionMinutes, int minutes, Candle session) {
        if (sessionMinutes.isEmpty()) {
            return LevelSet.unavailable(ID, "Opening range",
                    "No 1-minute candles stored for this date, so the opening range cannot be measured.");
        }

        int count = Math.min(minutes, sessionMinutes.size());
        List<Candle> opening = sessionMinutes.subList(0, count);
        double high = Double.NEGATIVE_INFINITY;
        double low = Double.POSITIVE_INFINITY;
        for (Candle candle : opening) {
            high = Math.max(high, candle.high());
            low = Math.min(low, candle.low());
        }
        double range = high - low;
        double open = opening.get(0).open();

        List<PriceLevel> levels = List.of(
                level("Breakout target", LevelKind.RESISTANCE, high + range, session),
                level("ORH", LevelKind.RESISTANCE, high, session),
                level("Open", LevelKind.PIVOT, open, session),
                level("ORL", LevelKind.SUPPORT, low, session),
                level("Breakdown target", LevelKind.SUPPORT, low - range, session)
        );
        List<PriceZone> zones = List.of(
                zone("Opening range", LevelKind.PIVOT, low, high,
                        count + " minutes from " + opening.get(0).timestamp().toLocalTime()
                                + ", " + round(range) + " points wide",
                        session)
        );

        String basis = "First " + count + " minutes of " + sessionMinutes.get(0).timestamp().toLocalDate();
        return LevelSet.of(ID, "Opening range", basis, levels, zones);
    }
}
