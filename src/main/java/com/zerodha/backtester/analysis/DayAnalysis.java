package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;

import java.time.LocalDate;
import java.util.List;

/**
 * Every support/resistance method evaluated for one trading day.
 *
 * @param basedOn     the previous trading day most methods derive from
 * @param previousDay that previous session's daily candle
 * @param session     the trading day's own daily candle, or null when it has not traded yet
 */
public record DayAnalysis(
        LocalDate tradingDate,
        LocalDate basedOn,
        Candle previousDay,
        Candle session,
        List<LevelSet> sets
) {
}
