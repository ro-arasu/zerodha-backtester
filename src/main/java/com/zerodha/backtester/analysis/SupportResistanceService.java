package com.zerodha.backtester.analysis;

import com.zerodha.backtester.data.Candle;
import com.zerodha.backtester.data.CandleSeriesService;
import com.zerodha.backtester.data.Timeframe;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Runs every support/resistance method for a chosen trading day. All methods except the opening
 * range derive from the previous trading day, which is simply the latest date present in the stored
 * candles before the one selected, so weekends and exchange holidays fall out naturally.
 */
@Service
public class SupportResistanceService {

    private final CandleSeriesService seriesService;
    private final PreviousDayAnalyzer previousDayAnalyzer;
    private final PivotPointAnalyzer pivotPointAnalyzer;
    private final CprAnalyzer cprAnalyzer;
    private final FibonacciAnalyzer fibonacciAnalyzer;
    private final OpeningRangeAnalyzer openingRangeAnalyzer;
    private final ConsolidationAnalyzer consolidationAnalyzer;
    private final VolumeProfileAnalyzer volumeProfileAnalyzer;

    public SupportResistanceService(
            CandleSeriesService seriesService,
            PreviousDayAnalyzer previousDayAnalyzer,
            PivotPointAnalyzer pivotPointAnalyzer,
            CprAnalyzer cprAnalyzer,
            FibonacciAnalyzer fibonacciAnalyzer,
            OpeningRangeAnalyzer openingRangeAnalyzer,
            ConsolidationAnalyzer consolidationAnalyzer,
            VolumeProfileAnalyzer volumeProfileAnalyzer
    ) {
        this.seriesService = seriesService;
        this.previousDayAnalyzer = previousDayAnalyzer;
        this.pivotPointAnalyzer = pivotPointAnalyzer;
        this.cprAnalyzer = cprAnalyzer;
        this.fibonacciAnalyzer = fibonacciAnalyzer;
        this.openingRangeAnalyzer = openingRangeAnalyzer;
        this.consolidationAnalyzer = consolidationAnalyzer;
        this.volumeProfileAnalyzer = volumeProfileAnalyzer;
    }

    /** Every date that actually traded, oldest first. */
    public List<LocalDate> tradingDates(String symbol) {
        List<Candle> daily = seriesService.series(symbol, Timeframe.DAY);
        List<LocalDate> dates = new ArrayList<>(daily.size());
        for (Candle candle : daily) {
            dates.add(dateOf(candle));
        }
        return dates;
    }

    public Optional<LocalDate> latestTradingDate(String symbol) {
        List<Candle> daily = seriesService.series(symbol, Timeframe.DAY);
        return daily.isEmpty() ? Optional.empty() : Optional.of(dateOf(daily.get(daily.size() - 1)));
    }

    public Optional<DayAnalysis> analyze(String symbol, LocalDate tradingDate) {
        return analyze(symbol, tradingDate, OpeningRangeAnalyzer.DEFAULT_MINUTES, ConsolidationAnalyzer.DEFAULT_SESSIONS);
    }

    public Optional<DayAnalysis> analyze(
            String symbol,
            LocalDate tradingDate,
            int openingRangeMinutes,
            int lookbackSessions
    ) {
        List<Candle> daily = seriesService.series(symbol, Timeframe.DAY);

        Candle previous = null;
        Candle session = null;
        int previousIndex = -1;
        for (int i = 0; i < daily.size(); i++) {
            LocalDate date = dateOf(daily.get(i));
            if (date.isBefore(tradingDate)) {
                previous = daily.get(i);
                previousIndex = i;
            } else {
                if (date.isEqual(tradingDate)) {
                    session = daily.get(i);
                }
                break;
            }
        }
        if (previous == null) {
            return Optional.empty();
        }

        LocalDate previousDate = dateOf(previous);
        String previousBasis = "Previous session " + previousDate;

        List<Candle> previousMinutes = seriesService.minutesOn(symbol, previousDate);
        List<Candle> sessionMinutes = seriesService.minutesOn(symbol, tradingDate);

        int firstIndex = Math.max(0, previousIndex - lookbackSessions + 1);
        LocalDate lookbackFrom = dateOf(daily.get(firstIndex));
        int sessionsCovered = previousIndex - firstIndex + 1;
        List<Candle> lookbackMinutes = seriesService.minutesBetween(symbol, lookbackFrom, tradingDate);

        List<LevelSet> sets = List.of(
                previousDayAnalyzer.analyze(previous, session, previousBasis),
                pivotPointAnalyzer.analyze(previous, session, previousBasis),
                cprAnalyzer.analyze(previous, session, previousBasis),
                fibonacciAnalyzer.analyze(previous, session, previousBasis),
                openingRangeAnalyzer.analyze(sessionMinutes, openingRangeMinutes, session),
                consolidationAnalyzer.analyze(lookbackMinutes, sessionsCovered, previous.close(), session),
                volumeProfileAnalyzer.analyze(previousMinutes, session, previousBasis)
        );

        return Optional.of(new DayAnalysis(tradingDate, previousDate, previous, session, sets));
    }

    private static LocalDate dateOf(Candle candle) {
        return candle.timestamp().atZoneSameInstant(Timeframe.IST).toLocalDate();
    }
}
