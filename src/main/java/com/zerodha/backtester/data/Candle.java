package com.zerodha.backtester.data;

import java.time.OffsetDateTime;

public record Candle(
        OffsetDateTime timestamp,
        double open,
        double high,
        double low,
        double close,
        long volume
) {
}
