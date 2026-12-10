package com.akshay.trainerkit.api.dto;

/** One entry of {@code GET /api/chips}: what the socket dropdown needs to know. */
public record ChipInfo(String id, String name, int pinCount, int vccPin, int gndPin) {
}
