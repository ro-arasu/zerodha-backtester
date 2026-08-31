package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.level;
import static com.zerodha.backtester.analysis.AnalysisSupport.round;
import static com.zerodha.backtester.analysis.AnalysisSupport.zone;

/** The previous session's own high, low and close treated as levels in their own right. */
@Component
public class PreviousDayAnalyzer {

    public static final String ID = "previous-day";

    public LevelSet analyze(Candle previousDay, Candle session, String basis) {
        double high = previousDay.high();
        double low = previousDay.low();
        double close = previousDay.close();
        double open = previousDay.open();

        List<PriceLevel> levels = List.of(
                level("PDH", LevelKind.RESISTANCE, high, session),
                level("PDC", LevelKind.PIVOT, close, session),
                level("PDO", LevelKind.PIVOT, open, session),
                level("PDL", LevelKind.SUPPORT, low, session)
        );
        List<PriceZone> zones = List.of(
                zone("Previous range", LevelKind.PIVOT, low, high,
                        round(high - low) + " points", session)
        );
        return LevelSet.of(ID, "Previous day high/low/close", basis, levels, zones);
    }
}
