package com.zerodha.backtester.data;

import com.zerodha.backtester.config.AppProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Stores candles as a plain CSV file per symbol. */
@Component
public class CandleStore {

    private static final Logger log = LoggerFactory.getLogger(CandleStore.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final DateTimeFormatter CREATED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String HEADER = "timestamp,open,high,low,close,volume";

    private final Path dataDir;
    private final String defaultSymbol;

    public CandleStore(AppProperties properties) {
        this.dataDir = Path.of(properties.getDataDir());
        this.defaultSymbol = properties.getInstrumentSymbol();
    }

    /** Converts any archive left behind by the old gzip format so the CSV is the only file on disk. */
    @PostConstruct
    public void migrateLegacyArchive() {
        migrateLegacyArchive(defaultSymbol);
    }

    public Path dataDir() {
        return dataDir;
    }

    public Path fileFor(String symbol) {
        return dataDir.resolve(symbol + "_minute.csv");
    }

    /** Path used by earlier versions that gzipped the finished file. */
    public Path legacyArchiveFor(String symbol) {
        return dataDir.resolve(symbol + "_minute.csv.gz");
    }

    public void ensureDirectory() {
        try {
            Files.createDirectories(dataDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create data directory " + dataDir, e);
        }
    }

    public boolean hasData(String symbol) {
        return sourceFile(symbol) != null;
    }

    public void migrateLegacyArchive(String symbol) {
        Path csv = fileFor(symbol);
        Path archive = legacyArchiveFor(symbol);
        if (Files.exists(csv) || !Files.exists(archive)) {
            return;
        }
        ensureDirectory();
        try (BufferedReader reader = open(archive, true);
             BufferedWriter writer = Files.newBufferedWriter(csv, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                writer.write(line);
                writer.newLine();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not expand legacy archive " + archive, e);
        }
        try {
            Files.delete(archive);
        } catch (IOException e) {
            throw new IllegalStateException("Could not remove legacy archive " + archive, e);
        }
        log.info("Converted {} to plain CSV at {}", archive.getFileName(), csv.getFileName());
    }

    /** Prefers the CSV, falling back to a legacy gzip archive that has not been converted yet. */
    private Path sourceFile(String symbol) {
        Path csv = fileFor(symbol);
        if (Files.exists(csv)) {
            return csv;
        }
        Path archive = legacyArchiveFor(symbol);
        return Files.exists(archive) ? archive : null;
    }

    public OffsetDateTime lastTimestamp(String symbol) {
        Path source = sourceFile(symbol);
        if (source == null) {
            return null;
        }
        return lastLineTimestamp(source, isArchive(symbol, source));
    }

    public void append(String symbol, List<Candle> candles) {
        if (candles.isEmpty()) {
            return;
        }
        ensureDirectory();
        Path csv = fileFor(symbol);
        boolean writeHeader = !Files.exists(csv) || fileSize(csv) == 0;
        try (BufferedWriter writer = Files.newBufferedWriter(csv, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            if (writeHeader) {
                writer.write(HEADER);
                writer.newLine();
            }
            for (Candle candle : candles) {
                writer.write(toCsv(candle));
                writer.newLine();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not append candles for " + symbol, e);
        }
    }

    public List<Candle> read(String symbol, int limit) {
        Path source = sourceFile(symbol);
        if (source == null) {
            return List.of();
        }
        List<Candle> candles = new ArrayList<>();
        try (BufferedReader reader = open(source, isArchive(symbol, source))) {
            String line;
            boolean header = true;
            while ((line = reader.readLine()) != null) {
                if (header) {
                    header = false;
                    continue;
                }
                if (line.isBlank()) {
                    continue;
                }
                candles.add(fromCsv(line));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read candles for " + symbol, e);
        }
        if (limit <= 0 || candles.size() <= limit) {
            return candles;
        }
        return candles.subList(candles.size() - limit, candles.size());
    }

    public long candleCount(String symbol) {
        Path source = sourceFile(symbol);
        if (source == null) {
            return 0;
        }
        long count = 0;
        try (BufferedReader reader = open(source, isArchive(symbol, source))) {
            String line;
            boolean header = true;
            while ((line = reader.readLine()) != null) {
                if (header) {
                    header = false;
                    continue;
                }
                if (!line.isBlank()) {
                    count++;
                }
            }
        } catch (IOException e) {
            return 0;
        }
        return count;
    }

    /** Where a generated series for {@code timeframe} is written, e.g. BANKNIFTY_5m.csv. */
    public Path generatedFileFor(String symbol, Timeframe timeframe) {
        return dataDir.resolve(symbol + "_" + timeframe.getId() + ".csv");
    }

    /** Writes an aggregated series to its own CSV and returns the path. */
    public Path writeSeries(String symbol, Timeframe timeframe, List<Candle> candles) {
        ensureDirectory();
        Path target = generatedFileFor(symbol, timeframe);
        try (BufferedWriter writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            writer.write(HEADER);
            writer.newLine();
            for (Candle candle : candles) {
                writer.write(toCsv(candle));
                writer.newLine();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not write " + target, e);
        }
        return target;
    }

    /** Generated series files currently on disk, newest first. */
    public List<GeneratedCsv> generatedFiles(String symbol) {
        List<GeneratedCsv> files = new ArrayList<>();
        for (Timeframe timeframe : Timeframe.values()) {
            Path path = generatedFileFor(symbol, timeframe);
            if (!Files.exists(path)) {
                continue;
            }
            try {
                Instant modified = Files.getLastModifiedTime(path).toInstant();
                files.add(new GeneratedCsv(
                        path.getFileName().toString(),
                        path.toAbsolutePath().toString(),
                        timeframe.getLabel(),
                        humanSize(Files.size(path)),
                        modified,
                        CREATED_AT.format(modified.atZone(Timeframe.IST))
                ));
            } catch (IOException ignored) {
                // File vanished between the check and the read; leave it out of the listing.
            }
        }
        files.sort(Comparator.comparing(GeneratedCsv::modified).reversed());
        return files;
    }

    public record GeneratedCsv(
            String name,
            String path,
            String timeframe,
            String size,
            Instant modified,
            String created
    ) {
    }

    private static String humanSize(long bytes) {
        if (bytes >= 1048576) {
            return String.format("%.2f MB", bytes / 1048576.0);
        }
        if (bytes >= 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        return bytes + " B";
    }

    /** Changes whenever the stored file changes, so callers can tell when a cache is stale. */
    public String fingerprint(String symbol) {
        Path source = sourceFile(symbol);
        if (source == null) {
            return "none";
        }
        try {
            return source.getFileName() + ":" + Files.size(source) + ":" + Files.getLastModifiedTime(source).toMillis();
        } catch (IOException e) {
            return "unknown";
        }
    }

    public long directorySizeBytes() {
        if (!Files.exists(dataDir)) {
            return 0;
        }
        try (var stream = Files.walk(dataDir)) {
            return stream.filter(Files::isRegularFile)
                    .mapToLong(path -> {
                        try {
                            return Files.size(path);
                        } catch (IOException e) {
                            return 0L;
                        }
                    })
                    .sum();
        } catch (IOException e) {
            return 0;
        }
    }

    private boolean isArchive(String symbol, Path source) {
        return source.equals(legacyArchiveFor(symbol));
    }

    private OffsetDateTime lastLineTimestamp(Path path, boolean gzip) {
        String last = null;
        try (BufferedReader reader = open(path, gzip)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank() && !line.startsWith("timestamp")) {
                    last = line;
                }
            }
        } catch (IOException e) {
            return null;
        }
        if (last == null) {
            return null;
        }
        return fromCsv(last).timestamp();
    }

    private BufferedReader open(Path path, boolean gzip) throws IOException {
        if (gzip) {
            return new BufferedReader(new InputStreamReader(
                    new GZIPInputStream(Files.newInputStream(path)), StandardCharsets.UTF_8));
        }
        return Files.newBufferedReader(path, StandardCharsets.UTF_8);
    }

    private static String toCsv(Candle candle) {
        return ISO.format(candle.timestamp()) + ","
                + candle.open() + ","
                + candle.high() + ","
                + candle.low() + ","
                + candle.close() + ","
                + candle.volume();
    }

    private static Candle fromCsv(String line) {
        String[] parts = line.split(",", -1);
        return new Candle(
                OffsetDateTime.parse(parts[0], ISO),
                Double.parseDouble(parts[1]),
                Double.parseDouble(parts[2]),
                Double.parseDouble(parts[3]),
                Double.parseDouble(parts[4]),
                Long.parseLong(parts[5])
        );
    }

    private static long fileSize(Path path) {
        try {
            return Files.size(path);
        } catch (IOException e) {
            return 0;
        }
    }
}
