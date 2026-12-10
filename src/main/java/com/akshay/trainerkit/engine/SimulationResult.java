package com.akshay.trainerkit.engine;

import java.util.List;
import java.util.Map;

/**
 * Output of one {@link Simulator#simulate} call.
 *
 * @param levels   the level of every terminal, keyed by terminal id ("S1.P3", "OUT1", ...)
 * @param warnings human readable problems (unpowered chip, short circuit, ...)
 */
public record SimulationResult(Map<String, Level> levels, List<String> warnings) {
}
