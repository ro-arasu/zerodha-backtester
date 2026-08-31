package com.zerodha.backtester.strategy;

public record BacktestResult(
        String strategyId,
        int candlesUsed,
        int trades,
        String summary
) {
}
