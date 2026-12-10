package com.akshay.trainerkit.api.dto;

import java.util.List;
import java.util.Map;

/**
 * Body of {@code POST /api/simulate}. Example:
 * <pre>
 * { "sockets":  {"S1": "7408", "S2": null, "S3": null, "S4": null},
 *   "switches": [true, false, ...16 values],
 *   "wires":    [["IN1", "S1.P1"], ["S1.P14", "S1.VCC"]] }
 * </pre>
 */
public record SimulateRequest(Map<String, String> sockets,
                              List<Boolean> switches,
                              List<List<String>> wires) {
}
