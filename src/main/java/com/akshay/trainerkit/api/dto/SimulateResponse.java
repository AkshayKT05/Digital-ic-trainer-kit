package com.akshay.trainerkit.api.dto;

import com.akshay.trainerkit.engine.ChipState;
import com.akshay.trainerkit.engine.Level;

import java.util.List;
import java.util.Map;

/**
 * Response of {@code POST /api/simulate}. Jackson writes the enum values as strings,
 * e.g. {@code {"levels": {"S1.P3": "HIGH", "OUT1": "LOW"}, "warnings": [...], "chipState": {...}}}.
 * The browser must send {@code chipState} and {@code chipOutputs} back with its next request.
 */
public record SimulateResponse(Map<String, Level> levels, List<String> warnings,
                               Map<String, ChipState> chipState,
                               Map<String, Level> chipOutputs) {
}
