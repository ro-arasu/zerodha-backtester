package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;

/** Shared helpers for building levels and zones consistently across analyzers. */
public final class AnalysisSupport {

    private AnalysisSupport() {
    }

    public static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** Classifies a price against a reference, so every method labels levels the same way. */
    public static LevelKind kindAgainst(double value, double reference) {
        if (value > reference) {
            return LevelKind.RESISTANCE;
        }
        return value < reference ? LevelKind.SUPPORT : LevelKind.PIVOT;
    }

    public static PriceLevel level(String name, LevelKind kind, double value, Candle session) {
        return new PriceLevel(name, kind, round(value), reached(session, value));
    }

    public static PriceLevel level(String name, double value, double reference, Candle session) {
        return level(name, kindAgainst(value, reference), value, session);
    }

    public static PriceZone zone(String name, LevelKind kind, double low, double high, String detail, Candle session) {
        return new PriceZone(name, kind, round(low), round(high), detail, overlaps(session, low, high));
    }

    /** True when the session's range covered this price. */
    public static boolean reached(Candle session, double value) {
        return session != null && value >= session.low() && value <= session.high();
    }

    /** True when the session's range overlapped the band at all. */
    public static boolean overlaps(Candle session, double low, double high) {
        return session != null && session.high() >= low && session.low() <= high;
    }
}
