package com.zerodha.backtester.data;

import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/**
 * Timeframes that 1-minute candles can be rolled up into. Every bucket is anchored to the IST
 * calendar, so intraday buckets align with the 09:15 session open (15 divides by both 3 and 5).
 */
public enum Timeframe {

    MIN_1("1m", "1 minute"),
    MIN_3("3m", "3 minutes"),
    MIN_5("5m", "5 minutes"),
    MIN_30("30m", "30 minutes"),
    DAY("1d", "1 day"),
    WEEK("1w", "1 week"),
    MONTH("1mo", "1 month"),
    QUARTER("3mo", "3 months"),
    HALF_YEAR("6mo", "6 months"),
    YEAR("1y", "1 year");

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final String id;
    private final String label;

    Timeframe(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public boolean isIntraday() {
        return this == MIN_1 || this == MIN_3 || this == MIN_5 || this == MIN_30;
    }

    public static Timeframe fromId(String id) {
        if (id != null) {
            for (Timeframe timeframe : values()) {
                if (timeframe.id.equalsIgnoreCase(id)) {
                    return timeframe;
                }
            }
        }
        return MIN_1;
    }

    /** The timestamp every candle in the same bucket collapses onto. */
    public OffsetDateTime bucketStart(OffsetDateTime timestamp) {
        ZonedDateTime ist = timestamp.atZoneSameInstant(IST);
        ZonedDateTime start = switch (this) {
            case MIN_1 -> ist.truncatedTo(ChronoUnit.MINUTES);
            case MIN_3 -> floorMinutes(ist, 3);
            case MIN_5 -> floorMinutes(ist, 5);
            case MIN_30 -> floorMinutes(ist, 30);
            case DAY -> ist.truncatedTo(ChronoUnit.DAYS);
            case WEEK -> ist.truncatedTo(ChronoUnit.DAYS)
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> firstDayOf(ist, ist.getMonthValue());
            case QUARTER -> firstDayOf(ist, monthBlockStart(ist.getMonthValue(), 3));
            case HALF_YEAR -> firstDayOf(ist, monthBlockStart(ist.getMonthValue(), 6));
            case YEAR -> firstDayOf(ist, 1);
        };
        return start.toOffsetDateTime();
    }

    private static ZonedDateTime floorMinutes(ZonedDateTime time, int size) {
        return time.truncatedTo(ChronoUnit.HOURS).plusMinutes((time.getMinute() / size) * size);
    }

    private static ZonedDateTime firstDayOf(ZonedDateTime time, int month) {
        return time.truncatedTo(ChronoUnit.DAYS).withDayOfMonth(1).withMonth(month);
    }

    /** First calendar month of the block of {@code size} months that {@code month} falls in. */
    private static int monthBlockStart(int month, int size) {
        return ((month - 1) / size) * size + 1;
    }
}
