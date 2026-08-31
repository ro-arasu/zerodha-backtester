package com.zerodha.backtester.analysis;

import java.util.List;

/**
 * The output of one support/resistance method.
 *
 * @param id    stable identifier, handy for tests and for picking a method in a backtest
 * @param name  display name
 * @param basis what the numbers were derived from, e.g. "Previous session 2026-08-14"
 * @param note  set when the method could not produce levels, explaining why
 */
public record LevelSet(
        String id,
        String name,
        String basis,
        List<PriceLevel> levels,
        List<PriceZone> zones,
        String note
) {

    public static LevelSet of(String id, String name, String basis, List<PriceLevel> levels, List<PriceZone> zones) {
        return new LevelSet(id, name, basis, levels, zones, null);
    }

    public static LevelSet unavailable(String id, String name, String note) {
        return new LevelSet(id, name, "", List.of(), List.of(), note);
    }

    public boolean isEmpty() {
        return levels.isEmpty() && zones.isEmpty();
    }
}
