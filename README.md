# Zerodha Backtester

Local Maven / Spring Boot app that logs into [Kite Connect](https://kite.trade/docs/connect/v3/), downloads **5 years of 1-minute candles for a single instrument** (default: NIFTY BANK, token `260105`), stores them under `src/main/resources/data/candles`, and serves a small UI at [http://localhost:8080](http://localhost:8080).

Strategies are stubbed on purpose. Next step is building entry/exit rules on this data.

## Prerequisites

- Java 21 and Maven
- Kite Connect app with the **historical data add-on**
- Redirect URL in the Kite developer console:

```
http://localhost:8080/kite/callback
```

## Configure credentials

Do not put keys in git or in chat. Copy `.env.example` and export the variables in your shell:

```bash
export KITE_API_KEY=your_key
export KITE_API_SECRET=your_secret
```

A `KITE_REQUEST_TOKEN` is optional. Request tokens expire in a few minutes; the UI login flow is the reliable path. Access tokens last until about 06:00 IST the next day and are stored in gitignored `.kite-session.json`.

## Choose the instrument

The instrument is configured in `src/main/resources/application.yml` and can be overridden with environment variables:

```bash
export INSTRUMENT_TOKEN=260105
export INSTRUMENT_SYMBOL=BANKNIFTY
export INSTRUMENT_NAME="NIFTY BANK"
```

The symbol is only a label used for the file name; the token is what Kite resolves.

## Run

```bash
cd /Users/rohith/zerodha-backtester
mvn spring-boot:run
```

Then open [http://localhost:8080](http://localhost:8080):

1. **Kite login** — browser OAuth, or paste a fresh request token
2. **Download** — 60-day chunks, ~3 requests/second, resumable
3. **Candles** — preview the latest bars
4. **Strategies** — placeholder until we add rules

## Data layout

Candles are written as plain CSV:

```
src/main/resources/data/candles/BANKNIFTY_minute.csv
```

Columns: `timestamp,open,high,low,close,volume`

## Timeframes

Only 1-minute candles are downloaded. Everything coarser is derived on demand by
`CandleAggregator.aggregate(candles, timeframe)`: first open, highest high, lowest low, last close,
summed volume. Pick one from the **Timeframe** dropdown on the Candles page, or pass `?tf=`:

| `tf` | Timeframe | Bucket anchor (IST) |
| --- | --- | --- |
| `1m` | 1 minute | as stored |
| `3m` | 3 minutes | floor to 3 min, aligns with the 09:15 open |
| `5m` | 5 minutes | floor to 5 min, aligns with the 09:15 open |
| `1d` | 1 day | midnight |
| `1w` | 1 week | Monday |
| `1mo` | 1 month | 1st |
| `3mo` | 3 months | calendar quarter (Jan/Apr/Jul/Oct) |
| `6mo` | 6 months | calendar half (Jan/Jul) |
| `1y` | 1 year | Jan 1 |

Series are cached until the CSV changes, so switching timeframes does not re-parse the file.

The **Create CSV** page writes a chosen interval to its own file in the same folder, named after the
interval, and lists what has been generated so far:

```
src/main/resources/data/candles/BANKNIFTY_5m.csv
src/main/resources/data/candles/BANKNIFTY_1d.csv
```

Five years of 1-minute bars is roughly **460k rows / ~29 MB**. Files are gitignored and are not packed into the runnable JAR.

An earlier version gzipped this file. If a `*_minute.csv.gz` is still present it is expanded to CSV on startup and the archive removed, so no re-download is needed.

## Support & resistance

The **Support & resistance** page evaluates seven methods for a trading date you pick. Each one is a
separate `@Component` in `com.zerodha.backtester.analysis` returning the same `LevelSet` shape, so
they can be swapped or compared in a backtest.

| Method | Analyzer | Derived from |
| --- | --- | --- |
| Previous day H/L/C | `PreviousDayAnalyzer` | previous session OHLC |
| Pivot points | `PivotPointAnalyzer` | previous session H/L/C |
| Central Pivot Range | `CprAnalyzer` | previous session H/L/C |
| Fibonacci levels | `FibonacciAnalyzer` | previous session range |
| Opening range | `OpeningRangeAnalyzer` | selected day's first N minutes |
| Consolidation zones | `ConsolidationAnalyzer` | time-at-price over a lookback window |
| Volume-based levels | `VolumeProfileAnalyzer` | previous session volume profile |

"Previous trading day" means the latest date present in the stored candles before the one selected,
so weekends and exchange holidays are skipped without needing a holiday calendar. Pick 2026-01-26
(Republic Day, a Monday) and the levels come from Friday 2026-01-23.

Formulas:

```
Pivots  P = (H+L+C)/3, R1 = 2P-L, R2 = P+(H-L), R3 = H+2(P-L)   (S mirror)
CPR     P as above, BC = (H+L)/2, TC = 2P-BC
Fib     L + ratio*(H-L) for 0/23.6/38.2/50/61.8/78.6/100%, plus 127.2/161.8% extensions
OR      high and low of the first N minutes, with breakout targets one range beyond
Zones   1-minute closes binned 120 ways; bins above mean+1sd merged into areas
Volume  volume binned 60 ways; POC is the heaviest bin, value area grows out to 70%
```

Opening range length and the consolidation lookback are adjustable on the page, or via `?orMinutes=`
and `?lookback=`. When the selected date has already traded, every level and zone is flagged by
whether that session's range reached it.

Volume levels need real volume. Indices such as NIFTY BANK report zero, and the method says so
rather than returning meaningless numbers.

## Notes

- Minute candles are limited to **60 days per request**, so a 5-year pull is ~31 calls and finishes in well under a minute.
- Downloads resume: an existing gzip file is expanded, only newer chunks are fetched, then it is re-compressed.
- Index instruments such as NIFTY BANK report `volume` as `0`. Use OHLC only, or point the token at a futures/equity instrument if you need volume.
