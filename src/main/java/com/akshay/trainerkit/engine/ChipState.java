package com.akshay.trainerkit.engine;

import java.util.Map;

/**
 * The memory of one sequential chip (flip-flop, register, counter), as it travels
 * between the server and the browser.
 *
 * <p>The server is stateless, so after every simulation it hands each sequential chip's
 * memory back to the browser, and the browser sends it again with the next request.
 * Example JSON for a 7474 in socket S1:
 * <pre>
 * "chipState": { "S1": { "chipId": "7474",
 *                        "memory": {"Q1": true, "Q2": false},
 *                        "lastClock": {"3": false, "11": false} } }
 * </pre>
 *
 * @param chipId    which chip this memory belongs to; if the socket now holds a different
 *                  chip, the saved state is ignored
 * @param memory    the stored bits, named by the chip (e.g. "Q1", "QA")
 * @param lastClock clock pin number → was it HIGH last time? Needed to spot clock
 *                  <em>edges</em> (a change from LOW to HIGH or HIGH to LOW)
 */
public record ChipState(String chipId, Map<String, Boolean> memory, Map<Integer, Boolean> lastClock) {
}
