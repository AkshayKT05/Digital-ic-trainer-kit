package com.akshay.trainerkit.engine;

import java.util.List;
import java.util.Map;

/**
 * Output of one {@link Simulator#simulate} call.
 *
 * @param levels    the level of every terminal, keyed by terminal id ("S1.P3", "OUT1", ...)
 * @param warnings  human readable problems (unpowered chip, short circuit, ...)
 * @param chipState socket → memory of each sequential chip; send it back with the next request
 * @param chipOutputs terminal → level each chip output pin drives; send it back with the next
 *                  request so latches built from gates remember their value
 */
public record SimulationResult(Map<String, Level> levels, List<String> warnings,
                               Map<String, ChipState> chipState,
                               Map<String, Level> chipOutputs) {
}
