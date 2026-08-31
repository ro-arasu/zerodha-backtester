package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.level;

/** Classic floor-trader pivot points from the previous session's high, low and close. */
@Component
public class PivotPointAnalyzer {

    public static final String ID = "pivots";

    public LevelSet analyze(Candle previousDay, Candle session, String basis) {
        double high = previousDay.high();
        double low = previousDay.low();
        double close = previousDay.close();
        double pivot = (high + low + close) / 3;
        double range = high - low;

        List<PriceLevel> levels = List.of(
                level("R3", LevelKind.RESISTANCE, high + 2 * (pivot - low), session),
                level("R2", LevelKind.RESISTANCE, pivot + range, session),
                level("R1", LevelKind.RESISTANCE, 2 * pivot - low, session),
                level("P", LevelKind.PIVOT, pivot, session),
                level("S1", LevelKind.SUPPORT, 2 * pivot - high, session),
                level("S2", LevelKind.SUPPORT, pivot - range, session),
                level("S3", LevelKind.SUPPORT, low - 2 * (high - pivot), session)
        );
        return LevelSet.of(ID, "Pivot points", basis, levels, List.of());
    }
}
