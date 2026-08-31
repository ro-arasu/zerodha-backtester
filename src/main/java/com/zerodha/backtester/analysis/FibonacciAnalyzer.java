package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.level;

/**
 * Fibonacci retracements and extensions of the previous session's range. Levels are labelled
 * resistance or support by where they sit relative to the previous close.
 */
@Component
public class FibonacciAnalyzer {

    public static final String ID = "fibonacci";

    private static final double[] RETRACEMENTS = {0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0};
    private static final double[] EXTENSIONS = {1.272, 1.618};

    public LevelSet analyze(Candle previousDay, Candle session, String basis) {
        double high = previousDay.high();
        double low = previousDay.low();
        double close = previousDay.close();
        double range = high - low;

        List<PriceLevel> levels = new ArrayList<>();
        // Extensions above the previous high, then retracements from high down to low.
        for (int i = EXTENSIONS.length - 1; i >= 0; i--) {
            double ratio = EXTENSIONS[i];
            levels.add(level(percent(ratio), low + ratio * range, close, session));
        }
        for (int i = RETRACEMENTS.length - 1; i >= 0; i--) {
            double ratio = RETRACEMENTS[i];
            levels.add(level(percent(ratio), low + ratio * range, close, session));
        }
        // Extensions below the previous low.
        for (double ratio : EXTENSIONS) {
            levels.add(level(percent(-(ratio - 1)), high - ratio * range, close, session));
        }
        return LevelSet.of(ID, "Fibonacci levels", basis, levels, List.of());
    }

    private static String percent(double ratio) {
        return String.format("%.1f%%", ratio * 100);
    }
}
