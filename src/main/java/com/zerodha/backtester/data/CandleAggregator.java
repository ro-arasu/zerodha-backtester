package com.zerodha.backtester.data;

import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Rolls 1-minute candles up into a coarser timeframe. */
@Component
public class CandleAggregator {

    /**
     * Folds each bucket into one candle: first open, highest high, lowest low, last close and the
     * summed volume. Expects {@code source} in chronological order, which is how candles are stored.
     */
    public List<Candle> aggregate(List<Candle> source, Timeframe timeframe) {
        if (source.isEmpty() || timeframe == Timeframe.MIN_1) {
            return List.copyOf(source);
        }

        List<Candle> aggregated = new ArrayList<>();
        OffsetDateTime bucket = null;
        double open = 0;
        double high = 0;
        double low = 0;
        double close = 0;
        long volume = 0;

        for (Candle candle : source) {
            OffsetDateTime start = timeframe.bucketStart(candle.timestamp());
            if (bucket == null || !start.isEqual(bucket)) {
                if (bucket != null) {
                    aggregated.add(new Candle(bucket, open, high, low, close, volume));
                }
                bucket = start;
                open = candle.open();
                high = candle.high();
                low = candle.low();
                volume = 0;
            }
            high = Math.max(high, candle.high());
            low = Math.min(low, candle.low());
            close = candle.close();
            volume += candle.volume();
        }
        aggregated.add(new Candle(bucket, open, high, low, close, volume));
        return aggregated;
    }
}
