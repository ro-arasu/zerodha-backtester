package com.zerodha.backtester.strategy;

import com.zerodha.backtester.data.Candle;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PlaceholderStrategy implements Strategy {

    @Override
    public String id() {
        return "placeholder";
    }

    @Override
    public String name() {
        return "Strategy workspace";
    }

    @Override
    public String description() {
        return "No trading logic yet. Next step is to add entry/exit rules on these 1-minute candles.";
    }

    @Override
    public BacktestResult run(List<Candle> candles) {
        return new BacktestResult(
                id(),
                candles.size(),
                0,
                "Loaded " + candles.size() + " candles. Strategy rules will go here."
        );
    }
}
