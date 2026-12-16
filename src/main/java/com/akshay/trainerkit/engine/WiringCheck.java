package com.akshay.trainerkit.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * A simple wiring check: looks at <em>how the board is wired</em> (not at the levels) and
 * explains common lab mistakes before they cause trouble.
 *
 * <p>The simulator only notices a short circuit when two drivers disagree <em>right now</em>.
 * Wiring IN1 to IN2 is fine while both switches are off, and only breaks when one is flipped.
 * This check spots it straight away. It looks for three things:
 * <ol>
 *   <li><b>Two drivers on one net</b>: two switches, two chip outputs, a switch and a chip
 *       output, or anything joined to +5V or GND. On real hardware that is a short as soon
 *       as they disagree.</li>
 *   <li><b>Reversed power</b>: a chip's Vcc pin wired to GND, or its GND pin wired to +5V.</li>
 *   <li><b>Wires that nothing drives</b>: e.g. an LED wired only to a chip input. The net
 *       floats, so the LED stays dark and the chip input reads as HIGH.</li>
 * </ol>
 *
 * <p>Nets that are already in CONFLICT are skipped in check 1: the simulator has already
 * reported them as a short circuit.
 */
public final class WiringCheck {

    private WiringCheck() {
        // Only a static method; no objects needed.
    }

    /**
     * Checks the wiring of one board.
     *
     * @param nets      the nets, built from the wires (all VCC terminals are already one net,
     *                  and so are all GND terminals)
     * @param chips     socket → the chip placed in it (empty sockets are missing)
     * @param netLevels net representative → final level, to skip nets already in CONFLICT
     * @return the warnings, in a stable order (empty if the wiring looks fine)
     */
    public static List<String> check(UnionFind nets, Map<String, Chip> chips,
                                     Map<String, Level> netLevels) {
        List<String> warnings = new ArrayList<>();

        // ---- Collect every "driver" terminal, with a readable name ---------------------
        // A driver is anything that sets a level: the power rails, the input switches and
        // the output pins of placed chips. (Even an unpowered chip's output counts: once
        // it is powered it WILL drive.)
        Map<String, String> drivers = new LinkedHashMap<>(); // terminal → name for messages
        drivers.put(Terminals.VCC, "+5V");
        drivers.put(Terminals.GND, "GND");
        for (int i = 1; i <= Terminals.SWITCH_COUNT; i++) {
            drivers.put(Terminals.input(i), Terminals.input(i));
        }
        for (String clock : Terminals.clockSources()) {
            drivers.put(clock, clock + " (" + clockSourceName(clock) + ")");
        }
        for (Map.Entry<String, Chip> entry : chips.entrySet()) {
            Chip chip = entry.getValue();
            for (int pin : new TreeSet<>(chip.getOutputPins())) {
                String terminal = Terminals.terminalForChipPin(entry.getKey(), pin);
                drivers.put(terminal, terminal + " (" + chip.getId() + " output)");
            }
        }

        // ---- Group the terminals by net -------------------------------------------------
        // net representative → its terminals, in the order of Terminals.all().
        Map<String, List<String>> members = new LinkedHashMap<>();
        for (String terminal : Terminals.all()) {
            members.computeIfAbsent(nets.find(terminal), k -> new ArrayList<>()).add(terminal);
        }

        // ---- Check 1 and 3: count the drivers on every net --------------------------------
        for (Map.Entry<String, List<String>> net : members.entrySet()) {
            List<String> terminals = net.getValue();
            List<String> netDrivers = new ArrayList<>();
            for (String terminal : terminals) {
                if (drivers.containsKey(terminal)) {
                    netDrivers.add(drivers.get(terminal));
                }
            }

            if (netDrivers.size() >= 2 && netLevels.get(net.getKey()) != Level.CONFLICT) {
                warnings.add("Wiring: " + String.join(" and ", netDrivers)
                        + " are wired together. Only one output may drive a wire, or it is a"
                        + " short circuit as soon as they disagree.");
            }

            // A single terminal on its own is just "not wired", which is fine.
            if (netDrivers.isEmpty() && terminals.size() >= 2) {
                warnings.add("Wiring: nothing drives the wire between " + String.join(", ", terminals)
                        + ". Connect it to a switch or a chip output (a floating TTL input reads"
                        + " as HIGH).");
            }
        }

        // ---- Check 2: reversed power ----------------------------------------------------
        String vccNet = nets.find(Terminals.VCC);
        String gndNet = nets.find(Terminals.GND);
        for (Map.Entry<String, Chip> entry : chips.entrySet()) {
            String socket = entry.getKey();
            Chip chip = entry.getValue();
            String vccPin = Terminals.terminalForChipPin(socket, chip.getVccPin());
            String gndPin = Terminals.terminalForChipPin(socket, chip.getGndPin());
            if (nets.find(vccPin).equals(gndNet)) {
                warnings.add("Wiring: " + socket + " (" + chip.getId() + ") pin " + chip.getVccPin()
                        + " is the +5V pin, but it is wired to GND.");
            }
            if (nets.find(gndPin).equals(vccNet)) {
                warnings.add("Wiring: " + socket + " (" + chip.getId() + ") pin " + chip.getGndPin()
                        + " is the GND pin, but it is wired to +5V.");
            }
        }
        return warnings;
    }

    /** Which panel of the kit a clock source terminal belongs to, for the messages. */
    private static String clockSourceName(String clock) {
        if (clock.equals(Terminals.CLOCK_GENERATOR)) {
            return "clock generator";
        }
        return clock.startsWith("MCLK") ? "manual clock" : "pulse generator";
    }
}
