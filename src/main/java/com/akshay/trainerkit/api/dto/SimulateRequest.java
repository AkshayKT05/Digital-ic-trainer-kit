package com.akshay.trainerkit.api.dto;

import com.akshay.trainerkit.engine.ChipState;
import com.akshay.trainerkit.engine.Level;

import java.util.List;
import java.util.Map;

/**
 * Body of {@code POST /api/simulate}. Example:
 * <pre>
 * { "sockets":   {"S1": "7474", "S2": null, "S3": null, "S4": null},
 *   "switches":  [true, false, ...16 values],
 *   "wires":     [["IN1", "S1.P2"], ["S1.P14", "S1.VCC"]],
 *   "chipState": {"S1": {"chipId": "7474", "memory": {"Q1": true, "Q2": false},
 *                        "lastClock": {"3": false, "11": false}}},
 *   "chipOutputs": {"S1.P5": "HIGH", "S1.P6": "LOW"} }
 * </pre>
 * {@code chipState} and {@code chipOutputs} are optional: they are simply copied from the
 * previous response, sent back so flip-flops and gate latches remember their value.
 * {@code clocks} (optional) is the level of each clock source right now, e.g.
 * {@code {"CLK": true, "MCLK.H": false}}; a missing one sits at its idle level.
 */
public record SimulateRequest(Map<String, String> sockets,
                              List<Boolean> switches,
                              List<List<String>> wires,
                              Map<String, ChipState> chipState,
                              Map<String, Level> chipOutputs,
                              Map<String, Boolean> clocks) {
}
