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

    // ---- sequential chips (flip-flops) ------------------------------------------------

    /**
     * Plays the browser's role for sequential circuits: it keeps the chipState and
     * chipOutputs of the last result and sends them back with the next simulation, so
     * flip-flops and gate latches remember.
     */
    private class Bench {
        private final Map<String, String> sockets;
        private final List<List<String>> wires;
        private Map<String, ChipState> chipState = null;
        private Map<String, Level> chipOutputs = null;

        Bench(Map<String, String> sockets, List<List<String>> wires) {
            this.sockets = sockets;
            this.wires = wires;
        }

        SimulationResult step(int... switchesOn) {
            SimulationResult result = simulator.simulate(
                    sockets, switchesOn(switchesOn), wires, chipState, chipOutputs);
            chipState = result.chipState();
            chipOutputs = result.chipOutputs();
            return result;
        }
    }

    @Test
    void nandSrLatchSettlesAndRemembers() {
        // Cross-coupled NAND latch in a 7400 (inputs are active LOW: switch OFF = set/reset).
        // IN1 → S̄ (pin 1), IN2 → R̄ (pin 5). Q = pin 3 → pin 4, Q̄ = pin 6 → pin 2.
        List<List<String>> wires = poweredS1();
        wires.add(wire("IN1", "S1.P1"));
        wires.add(wire("IN2", "S1.P5"));
        wires.add(wire("S1.P3", "S1.P4"));
        wires.add(wire("S1.P6", "S1.P2"));
        wires.add(wire("S1.P3", "OUT1"));
        wires.add(wire("S1.P6", "OUT2"));
        Bench bench = new Bench(sockets("7400"), wires);

        // Both inputs inactive from a cold start: it must settle, not oscillate.
        SimulationResult start = bench.step(1, 2);
        assertTrue(start.warnings().isEmpty(), start.warnings().toString());
        assertTrue(start.levels().get("OUT1") != start.levels().get("OUT2"), "Q and Q̄ differ");

        assertEquals(Level.HIGH, bench.step(2).levels().get("OUT1"), "S̄ = 0 sets Q");
        SimulationResult hold1 = bench.step(1, 2);
        assertEquals(Level.HIGH, hold1.levels().get("OUT1"), "Q = 1 is held");
        assertEquals(Level.LOW, hold1.levels().get("OUT2"));
        assertTrue(hold1.warnings().isEmpty(), hold1.warnings().toString());

        assertEquals(Level.LOW, bench.step(1).levels().get("OUT1"), "R̄ = 0 resets Q");
        SimulationResult hold0 = bench.step(1, 2);
        assertEquals(Level.LOW, hold0.levels().get("OUT1"), "Q = 0 is held");
        assertEquals(Level.HIGH, hold0.levels().get("OUT2"));
    }

    @Test
    void norSrLatchSettles() {
        // Cross-coupled NOR latch in a 7402 (active HIGH). IN1 → S (pin 2), IN2 → R (pin 6).
        // Gate 1: 2,3 → 1 (Q̄).  Gate 2: 5,6 → 4 (Q).  Q̄ → pin 5, Q → pin 3.
        List<List<String>> wires = poweredS1();
        wires.add(wire("IN1", "S1.P2"));
        wires.add(wire("IN2", "S1.P6"));
        wires.add(wire("S1.P1", "S1.P5"));
        wires.add(wire("S1.P4", "S1.P3"));
        wires.add(wire("S1.P4", "OUT1"));
        Bench bench = new Bench(sockets("7402"), wires);

        assertTrue(bench.step().warnings().isEmpty());
        assertEquals(Level.HIGH, bench.step(1).levels().get("OUT1"), "S = 1 sets Q");
        assertEquals(Level.HIGH, bench.step().levels().get("OUT1"), "Q = 1 is held");
        assertEquals(Level.LOW, bench.step(2).levels().get("OUT1"), "R = 1 resets Q");
        assertEquals(Level.LOW, bench.step().levels().get("OUT1"), "Q = 0 is held");
    }

    @Test
    void dFlipFlopRemembersBetweenRequests() {
        // 7474: IN1 → D1 (pin 2), IN2 → CLK1 (pin 3), Q1 (pin 5) → OUT1
        List<List<String>> wires = poweredS1();
        wires.add(wire("IN1", "S1.P2"));
        wires.add(wire("IN2", "S1.P3"));
        wires.add(wire("S1.P5", "OUT1"));
        Bench bench = new Bench(sockets("7474"), wires);

        assertEquals(Level.LOW, bench.step().levels().get("OUT1"));
        assertEquals(Level.LOW, bench.step(1).levels().get("OUT1"), "D alone does nothing");
        assertEquals(Level.HIGH, bench.step(1, 2).levels().get("OUT1"), "rising clock stores D");
        assertEquals(Level.HIGH, bench.step().levels().get("OUT1"), "Q is remembered");

        // Without the saved state, a fresh flip-flop starts at 0 again.
        assertEquals(Level.LOW, simulator.simulate(sockets("7474"), switchesOn(), wires)
                .levels().get("OUT1"));
    }

    @Test
    void sharedClockMakesFlipFlopsSwitchTogether() {
        // Two D flip-flops in a chain with one clock: a 2-bit shift register.
        // IN1 → D1, IN2 → both clocks, Q1 → D2, Q1 → OUT1, Q2 → OUT2.
        List<List<String>> wires = poweredS1();
        wires.add(wire("IN1", "S1.P2"));
        wires.add(wire("IN2", "S1.P3"));
        wires.add(wire("IN2", "S1.P11"));
        wires.add(wire("S1.P5", "S1.P12"));
        wires.add(wire("S1.P5", "OUT1"));
        wires.add(wire("S1.P9", "OUT2"));
        Bench bench = new Bench(sockets("7474"), wires);

        bench.step(1);
        SimulationResult first = bench.step(1, 2);    // clock 1
        assertEquals(Level.HIGH, first.levels().get("OUT1"));
        assertEquals(Level.LOW, first.levels().get("OUT2"), "Q2 must take the OLD Q1");

        bench.step(1);
        SimulationResult second = bench.step(1, 2);   // clock 2
        assertEquals(Level.HIGH, second.levels().get("OUT2"));
    }

    @Test
    void jkFlipFlopsMakeARippleCounter() {
        // 7476 (Vcc = 5, GND = 13). J and K float = 1, so both flip-flops toggle.
        // IN1 → CLK1 (pin 1). Q1 (pin 15) → CLK2 (pin 6). Q1 → OUT1, Q2 (pin 11) → OUT2.
        List<List<String>> wires = new ArrayList<>();
        wires.add(wire("S1.P5", "S1.VCC"));
        wires.add(wire("S1.P13", "S1.GND"));
        wires.add(wire("IN1", "S1.P1"));
        wires.add(wire("S1.P15", "S1.P6"));
        wires.add(wire("S1.P15", "OUT1"));
        wires.add(wire("S1.P11", "OUT2"));
        Bench bench = new Bench(sockets("7476"), wires);
        bench.step();

        int[] expectedCount = {1, 2, 3, 0, 1};
        for (int expected : expectedCount) {
            bench.step(1);                            // clock HIGH
            SimulationResult result = bench.step();   // clock LOW: falling edge
            int count = (result.levels().get("OUT1") == Level.HIGH ? 1 : 0)
                    + (result.levels().get("OUT2") == Level.HIGH ? 2 : 0);
            assertEquals(expected, count);
            assertTrue(result.warnings().isEmpty(), result.warnings().toString());
        }
    }
}
