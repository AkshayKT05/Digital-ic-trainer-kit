package com.akshay.trainerkit.api.dto;

import com.akshay.trainerkit.engine.ChipState;

import java.util.List;
import java.util.Map;

/**
 * Body of {@code POST /api/simulate}. Example:
 * <pre>
 * { "sockets":   {"S1": "7474", "S2": null, "S3": null, "S4": null},
 *   "switches":  [true, false, ...16 values],
 *   "wires":     [["IN1", "S1.P2"], ["S1.P14", "S1.VCC"]],
 *   "chipState": {"S1": {"chipId": "7474", "memory": {"Q1": true, "Q2": false},
 *                        "lastClock": {"3": false, "11": false}}} }
 * </pre>
 * {@code chipState} is optional: it is simply the {@code chipState} of the previous response,
 * sent back so flip-flops remember their value.
 */
public record SimulateRequest(Map<String, String> sockets,
                              List<Boolean> switches,
                              List<List<String>> wires,
                              Map<String, ChipState> chipState) {
}
