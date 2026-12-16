package com.akshay.trainerkit.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests the wiring check through the simulator, the way the browser uses it. */
class WiringCheckTest {

    private final Simulator simulator = new Simulator(ChipLibrary.standard());

    private static Map<String, String> s1(String chipId) {
        Map<String, String> sockets = new HashMap<>();
        sockets.put("S1", chipId);
        return sockets;
    }

    private static List<Boolean> allOff() {
        List<Boolean> switches = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            switches.add(false);
        }
        return switches;
    }

    private static List<String> wire(String a, String b) {
        return List.of(a, b);
    }

    private static List<String> wiringWarnings(SimulationResult result) {
        return result.warnings().stream().filter(w -> w.startsWith("Wiring:")).toList();
    }

    @Test
    void correctlyWiredGateHasNoWiringWarnings() {
        List<List<String>> wires = List.of(
                wire("S1.P14", "VCC"), wire("S1.P7", "GND"),
                wire("IN1", "S1.P1"), wire("IN2", "S1.P2"), wire("S1.P3", "OUT1"));

        SimulationResult result = simulator.simulate(s1("7408"), allOff(), wires);

        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
    }

    @Test
    void twoSwitchesWiredTogetherAreReportedEvenWhileTheyAgree() {
        // Both switches are off, so there is no conflict yet, but there will be one.
        SimulationResult result = simulator.simulate(s1(null), allOff(), List.of(wire("IN1", "IN2")));

        assertEquals(List.of("Wiring: IN1 and IN2 are wired together. Only one output may drive"
                        + " a wire, or it is a short circuit as soon as they disagree."),
                wiringWarnings(result));
    }

    @Test
    void chipOutputWiredToPowerIsReported() {
        List<List<String>> wires = List.of(
                wire("S1.P14", "VCC"), wire("S1.P7", "GND"), wire("S1.P3", "VCC"));

        // Inputs float (read HIGH), so the AND output is HIGH too: no conflict yet.
        SimulationResult result = simulator.simulate(s1("7408"), allOff(), wires);

        assertEquals(1, wiringWarnings(result).size(), result.warnings().toString());
        assertTrue(wiringWarnings(result).get(0).contains("S1.P3 (7408 output) and +5V are wired together"));
    }

    @Test
    void shortThatAlreadyConflictsIsOnlyReportedOnce() {
        SimulationResult result = simulator.simulate(s1(null), allOff(), List.of(wire("VCC", "GND")));

        assertEquals(1, result.warnings().size(), result.warnings().toString());
        assertTrue(result.warnings().get(0).startsWith("Short circuit"));
    }

    @Test
    void reversedPowerIsReported() {
        List<List<String>> wires = List.of(wire("S1.P14", "GND"), wire("S1.P7", "VCC"));

        SimulationResult result = simulator.simulate(s1("7408"), allOff(), wires);

        assertTrue(result.warnings().contains(
                "Wiring: S1 (7408) pin 14 is the +5V pin, but it is wired to GND."));
        assertTrue(result.warnings().contains(
                "Wiring: S1 (7408) pin 7 is the GND pin, but it is wired to +5V."));
    }

    @Test
    void ledWiredOnlyToAChipInputIsReported() {
        List<List<String>> wires = List.of(
                wire("S1.P14", "VCC"), wire("S1.P7", "GND"), wire("S1.P1", "OUT1"));

        SimulationResult result = simulator.simulate(s1("7408"), allOff(), wires);

        assertEquals(List.of("Wiring: nothing drives the wire between OUT1, S1.P1. Connect it to"
                        + " a switch or a chip output (a floating TTL input reads as HIGH)."),
                wiringWarnings(result));
    }

    @Test
    void unwiredTerminalsAreNotReported() {
        SimulationResult result = simulator.simulate(s1(null), allOff(), List.of());

        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
    }
}
