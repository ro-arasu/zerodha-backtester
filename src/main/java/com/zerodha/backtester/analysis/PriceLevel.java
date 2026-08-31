package com.zerodha.backtester.analysis;

/**
 * A single horizontal price line.
 *
 * @param touched whether the trading day's range reached it, false when the day has not traded yet
 */
public record PriceLevel(String name, LevelKind kind, double value, boolean touched) {
}
