package com.zerodha.backtester.analysis;

/**
 * A price band rather than a single line, such as the CPR or a consolidation area.
 *
 * @param detail short human-readable context, e.g. how wide the band is
 * @param touched whether the trading day's range overlapped the band
 */
public record PriceZone(
        String name,
        LevelKind kind,
        double low,
        double high,
        String detail,
        boolean touched
) {

    public double width() {
        return high - low;
    }
}
