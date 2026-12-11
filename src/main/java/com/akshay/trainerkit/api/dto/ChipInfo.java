package com.akshay.trainerkit.api.dto;

import java.util.List;

/**
 * One entry of {@code GET /api/chips}: what the socket dropdown and the pin diagram need.
 *
 * @param pinLabels  datasheet name of every pin, pin 1 first ("/" = active LOW)
 * @param outputPins the pins the chip drives, in ascending order
 */
public record ChipInfo(String id, String name, int pinCount, int vccPin, int gndPin,
                       List<String> pinLabels, List<Integer> outputPins) {
}
