package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.zerodha.backtester.analysis.AnalysisSupport.level;
import static com.zerodha.backtester.analysis.AnalysisSupport.round;
import static com.zerodha.backtester.analysis.AnalysisSupport.zone;

/**
 * Central Pivot Range: the pivot plus the two levels bracketing it. A narrow CPR relative to price
 * is the classic hint of a trending day, a wide one of a rangebound day.
 */
@Component
public class CprAnalyzer {

    public static final String ID = "cpr";

    /** CPR width as a percentage of the pivot, below which the range counts as narrow. */
    private static final double NARROW_PERCENT = 0.25;
    private static final double WIDE_PERCENT = 0.75;

    public LevelSet analyze(Candle previousDay, Candle session, String basis) {
        double high = previousDay.high();
        double low = previousDay.low();
        double close = previousDay.close();

        double pivot = (high + low + close) / 3;
        double bottomCentral = (high + low) / 2;
        double topCentral = 2 * pivot - bottomCentral;
        // The formula does not guarantee which of the two lands on top.
        double top = Math.max(topCentral, bottomCentral);
        double bottom = Math.min(topCentral, bottomCentral);

        double widthPercent = pivot == 0 ? 0 : (top - bottom) * 100.0 / pivot;

        List<PriceLevel> levels = List.of(
                level("TC", LevelKind.RESISTANCE, top, session),
                level("P", LevelKind.PIVOT, pivot, session),
                level("BC", LevelKind.SUPPORT, bottom, session)
        );
        List<PriceZone> zones = List.of(
                zone("CPR", LevelKind.PIVOT, bottom, top,
                        String.format("%.2f wide (%.2f%% of pivot) — %s",
                                round(top - bottom), widthPercent, describe(widthPercent)),
                        session)
        );
        return LevelSet.of(ID, "Central Pivot Range", basis, levels, zones);
    }

    private static String describe(double widthPercent) {
        if (widthPercent <= NARROW_PERCENT) {
            return "narrow, trending day favoured";
        }
        if (widthPercent >= WIDE_PERCENT) {
            return "wide, rangebound day favoured";
        }
        return "average width";
    }
}
