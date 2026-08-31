package com.zerodha.backtester.strategy;

import com.zerodha.backtester.data.Candle;

import java.util.List;

public interface Strategy {

    String id();

    String name();

    String description();

    BacktestResult run(List<Candle> candles);
}
