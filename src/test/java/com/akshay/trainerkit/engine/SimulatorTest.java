package com.akshay.trainerkit.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests the simulation rules from CLAUDE.md on small boards. */
class SimulatorTest {

    private final Simulator simulator = new Simulator(ChipLibrary.standard());

    // ---- small helpers to build boards ----------------------------------------------

    private static Map<String, String> sockets(String s1Chip) {
        Map<String, String> sockets = new HashMap<>();
        sockets.put("S1", s1Chip);
        return sockets;
    }

    /** 16 switches; the given switch numbers (1-based) are ON. */
    private static List<Boolean> switchesOn(int... on) {
        List<Boolean> switches = new ArrayList<>(Arrays.asList(new Boolean[16]));
        switches.replaceAll(x -> false);
        for (int n : on) {
            switches.set(n - 1, true);
        }
        return switches;
    }

    private static List<String> wire(String a, String b) {
        return List.of(a, b);
    }

    /** Power wires for a 14-pin chip in S1. */
    private static List<List<String>> poweredS1() {
        List<List<String>> wires = new ArrayList<>();
        wires.add(wire("S1.P14", "S1.VCC"));
        wires.add(wire("S1.P7", "S1.GND"));
        return wires;
    }

    /** IN1 → pin 1, IN2 → pin 2, pin 3 → OUT1. */
    private static List<List<String>> andGateWiring() {
        List<List<String>> wires = poweredS1();
        wires.add(wire("IN1", "S1.P1"));
        wires.add(wire("IN2", "S1.P2"));
        wires.add(wire("S1.P3", "OUT1"));
        return wires;
    }

    // ---- tests ----------------------------------------------------------------------

    @Test
    void poweredAndGateLightsLedOnlyWhenBothSwitchesOn() {
        assertEquals(Level.LOW, simulator.simulate(sockets("7408"), switchesOn(), andGateWiring())
                .levels().get("OUT1"));
        assertEquals(Level.LOW, simulator.simulate(sockets("7408"), switchesOn(1), andGateWiring())
                .levels().get("OUT1"));
        SimulationResult both = simulator.simulate(sockets("7408"), switchesOn(1, 2), andGateWiring());
        assertEquals(Level.HIGH, both.levels().get("OUT1"));
        assertTrue(both.warnings().isEmpty(), "unexpected warnings: " + both.warnings());
    }

    @Test
    void unpoweredChipDoesNotDriveAndWarns() {
        List<List<String>> wires = List.of(
                wire("IN1", "S1.P1"), wire("IN2", "S1.P2"), wire("S1.P3", "OUT1"));

        SimulationResult result = simulator.simulate(sockets("7408"), switchesOn(1, 2), wires);

        assertEquals(Level.FLOAT, result.levels().get("OUT1"));
        assertTrue(result.warnings().contains(
                "S1 (7408) is not powered — connect pin 14 to +5V and pin 7 to GND"));
    }

    @Test
    void unconnectedTerminalFloatsAndPowerRailsAreFixed() {
        SimulationResult result = simulator.simulate(null, null, null);
        assertEquals(Level.FLOAT, result.levels().get("OUT5"));
        assertEquals(Level.HIGH, result.levels().get("S3.VCC"));
        assertEquals(Level.LOW, result.levels().get("S2.GND"));
    }

    @Test
    void floatingInputReadsHigh() {
        // NAND with both inputs unconnected: 1 NAND 1 = 0.
        List<List<String>> wires = poweredS1();
        wires.add(wire("S1.P3", "OUT1"));
        assertEquals(Level.LOW, simulator.simulate(sockets("7400"), switchesOn(), wires)
                .levels().get("OUT1"));
    }

    @Test
    void twoDisagreeingDriversConflict() {
        List<List<String>> wires = List.of(wire("IN1", "IN2"), wire("IN1", "OUT1"));
        SimulationResult result = simulator.simulate(null, switchesOn(1), wires);

        assertEquals(Level.CONFLICT, result.levels().get("OUT1"));
        assertEquals(1, result.warnings().size());
        assertTrue(result.warnings().get(0).startsWith("Short circuit"));
    }

    @Test
    void chainedChipsPropagate() {
        // AND in S1 feeds a NOT in S2: OUT1 = NOT(IN1 AND IN2).
        Map<String, String> sockets = sockets("7408");
        sockets.put("S2", "7404");
        List<List<String>> wires = andGateWiring();
        wires.add(wire("S2.P14", "VCC"));
        wires.add(wire("S2.P7", "GND"));
        wires.add(wire("S1.P3", "S2.P1"));
        wires.add(wire("S2.P2", "OUT2"));

        SimulationResult result = simulator.simulate(sockets, switchesOn(1, 2), wires);
        assertEquals(Level.HIGH, result.levels().get("OUT1"));
        assertEquals(Level.LOW, result.levels().get("OUT2"));
    }

    @Test
    void inverterFeedingItselfOscillates() {
        // Output of a NOT gate wired back to its own input never settles.
        List<List<String>> wires = poweredS1();
        wires.add(wire("S1.P2", "S1.P1"));

        SimulationResult result = simulator.simulate(sockets("7404"), switchesOn(), wires);
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("oscillating")));
    }

    @Test
    void badWiresAndChipsAreIgnoredWithWarnings() {
        List<List<String>> wires = List.of(wire("IN1", "NOPE"), List.of("IN1"));
        SimulationResult result = simulator.simulate(sockets("9999"), switchesOn(), wires);
        assertEquals(3, result.warnings().size(), result.warnings().toString());
    }
}
