package com.zerodha.backtester.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String dataDir = "src/main/resources/data/candles";
    private int years = 5;
    private String interval = "minute";
    private int chunkDays = 60;
    private long requestDelayMs = 350;

    /** Kite instrument token to download. Defaults to NIFTY BANK. */
    private String instrumentToken = "260105";
    /** Short name used for the candle file on disk. */
    private String instrumentSymbol = "BANKNIFTY";
    /** Display name shown in the UI. */
    private String instrumentName = "NIFTY BANK";

    public String getDataDir() {
        return dataDir;
    }

    public void setDataDir(String dataDir) {
        this.dataDir = dataDir;
    }

    public int getYears() {
        return years;
    }

    public void setYears(int years) {
        this.years = years;
    }

    public String getInterval() {
        return interval;
    }

    public void setInterval(String interval) {
        this.interval = interval;
    }

    public int getChunkDays() {
        return chunkDays;
    }

    public void setChunkDays(int chunkDays) {
        this.chunkDays = chunkDays;
    }

    public long getRequestDelayMs() {
        return requestDelayMs;
    }

    public void setRequestDelayMs(long requestDelayMs) {
        this.requestDelayMs = requestDelayMs;
    }

    public String getInstrumentToken() {
        return instrumentToken;
    }

    public void setInstrumentToken(String instrumentToken) {
        this.instrumentToken = instrumentToken;
    }

    public String getInstrumentSymbol() {
        return instrumentSymbol;
    }

    public void setInstrumentSymbol(String instrumentSymbol) {
        this.instrumentSymbol = instrumentSymbol;
    }

    public String getInstrumentName() {
        return instrumentName;
    }

    public void setInstrumentName(String instrumentName) {
        this.instrumentName = instrumentName;
    }
}
