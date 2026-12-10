package com.akshay.trainerkit.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The simulation engine: turns a board (chips, switches, wires) into the level on
 * every terminal.
 *
 * <p>How it works:
 * <ol>
 *   <li><b>Nets.</b> Wires join terminals. Using union-find, every group of connected
 *       terminals becomes one net. All VCC terminals form one net, and so do all GND terminals.</li>
 *   <li><b>Drivers.</b> Power rails, input switches and chip output pins "drive" their net.
 *       A net without a driver is FLOAT. Two drivers that disagree make it CONFLICT.</li>
 *   <li><b>Propagation.</b> Evaluate every powered chip, recompute the nets, and repeat until
 *       the chip outputs stop changing. If they never settle, the circuit is oscillating.</li>
 * </ol>
 *
 * <p>The simulator is stateless: every call starts from scratch. That keeps the server
 * simple, because the browser holds the board.
 */
public class Simulator {

    /** After this many rounds without settling we give up and warn. */
    public static final int MAX_ITERATIONS = 100;

    private final ChipLibrary library;

    public Simulator(ChipLibrary library) {
        this.library = library;
    }

    /** A chip that has been placed into a socket. */
    private record PlacedChip(String socket, Chip chip) {
    }

    /**
     * Simulates one board.
     *
     * @param sockets  socket name → chip id, e.g. {"S1": "7408", "S2": null}. May be null.
     * @param switches switch positions, index 0 = IN1. Missing entries count as off. May be null.
     * @param wires    each wire is a list of two terminal ids. May be null.
     */
    public SimulationResult simulate(Map<String, String> sockets,
                                     List<Boolean> switches,
                                     List<List<String>> wires) {
        List<String> warnings = new ArrayList<>();

        // ---- 1. Build the nets -------------------------------------------------------
        UnionFind nets = new UnionFind(Terminals.all());
        for (String socket : Terminals.sockets()) {
            nets.union(Terminals.VCC, Terminals.socketVcc(socket));
            nets.union(Terminals.GND, Terminals.socketGnd(socket));
        }
        if (wires != null) {
            for (List<String> wire : wires) {
                addWire(nets, wire, warnings);
            }
        }

        // ---- 2. Fixed drivers: power rails and switches ------------------------------
        Map<String, Level> fixedDrivers = new LinkedHashMap<>();
        fixedDrivers.put(Terminals.VCC, Level.HIGH);
        fixedDrivers.put(Terminals.GND, Level.LOW);
        for (int i = 1; i <= Terminals.SWITCH_COUNT; i++) {
            boolean on = switches != null
                    && i - 1 < switches.size()
                    && Boolean.TRUE.equals(switches.get(i - 1));
            fixedDrivers.put(Terminals.input(i), Level.of(on));
        }

        // ---- 3. Put chips in their sockets --------------------------------------------
        List<PlacedChip> placed = placeChips(sockets, warnings);

        // ---- 4. Propagate until stable --------------------------------------------------
        // chipDrivers: terminal → level that a chip output pin drives onto it.
        Map<String, Level> chipDrivers = new LinkedHashMap<>();
        Map<String, Level> netLevels = computeNetLevels(nets, fixedDrivers, chipDrivers);
        boolean stable = false;

        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            Map<String, Level> newChipDrivers = new LinkedHashMap<>();
            for (PlacedChip p : placed) {
                if (isPowered(p, nets, netLevels)) {
                    evaluateChip(p, nets, netLevels, newChipDrivers);
                }
                // An unpowered chip drives nothing, so its outputs float.
            }

            if (newChipDrivers.equals(chipDrivers)) {
                stable = true;
                break;
            }
            chipDrivers = newChipDrivers;
            netLevels = computeNetLevels(nets, fixedDrivers, chipDrivers);
        }
        if (!stable) {
            warnings.add("The circuit is oscillating (it did not settle after "
                    + MAX_ITERATIONS + " steps). Check for feedback loops.");
        }

        // ---- 5. Warnings about the final state -----------------------------------------
        for (PlacedChip p : placed) {
            if (!isPowered(p, nets, netLevels)) {
                Chip c = p.chip();
                warnings.add(p.socket() + " (" + c.getId() + ") is not powered — connect pin "
                        + c.getVccPin() + " to +5V and pin " + c.getGndPin() + " to GND");
            }
        }
        addConflictWarnings(nets, fixedDrivers, chipDrivers, netLevels, warnings);

        // ---- 6. Level of every terminal = level of its net -----------------------------
        Map<String, Level> levels = new LinkedHashMap<>();
        for (String terminal : Terminals.all()) {
            levels.put(terminal, netLevels.getOrDefault(nets.find(terminal), Level.FLOAT));
        }
        return new SimulationResult(levels, warnings);
    }

    /** Validates one wire and joins its two terminals into the same net. */
    private void addWire(UnionFind nets, List<String> wire, List<String> warnings) {
        if (wire == null || wire.size() != 2 || wire.get(0) == null || wire.get(1) == null) {
            warnings.add("Ignored a malformed wire: " + wire);
            return;
        }
        String a = wire.get(0);
        String b = wire.get(1);
        if (!nets.contains(a) || !nets.contains(b)) {
            String unknown = nets.contains(a) ? b : a;
            warnings.add("Ignored wire " + a + " – " + b + ": unknown terminal '" + unknown + "'");
            return;
        }
        nets.union(a, b);
    }

    /** Creates a chip object for every filled socket. */
    private List<PlacedChip> placeChips(Map<String, String> sockets, List<String> warnings) {
        List<PlacedChip> placed = new ArrayList<>();
        if (sockets == null) {
            return placed;
        }
        for (Map.Entry<String, String> entry : sockets.entrySet()) {
            String socket = entry.getKey();
            String chipId = entry.getValue();
            if (chipId == null || chipId.isBlank()) {
                continue; // empty socket
            }
            if (!Terminals.sockets().contains(socket)) {
                warnings.add("Unknown socket '" + socket + "' was ignored");
                continue;
            }
            if (!library.contains(chipId)) {
                warnings.add(socket + ": unknown chip '" + chipId + "' was ignored");
                continue;
            }
            Chip chip = library.create(chipId);
            if (chip.getPinCount() > Terminals.TERMINALS_PER_SOCKET) {
                warnings.add(socket + ": chip " + chipId + " has too many pins for this socket");
                continue;
            }
            placed.add(new PlacedChip(socket, chip));
        }
        return placed;
    }

    /**
     * Works out the level of every net from its drivers.
     *
     * @return net representative → level. Nets with no driver are missing (= FLOAT).
     */
    private Map<String, Level> computeNetLevels(UnionFind nets,
                                                Map<String, Level> fixedDrivers,
                                                Map<String, Level> chipDrivers) {
        Map<String, Level> netLevels = new HashMap<>();
        addDrivers(nets, fixedDrivers, netLevels);
        addDrivers(nets, chipDrivers, netLevels);
        return netLevels;
    }

    private void addDrivers(UnionFind nets, Map<String, Level> drivers, Map<String, Level> netLevels) {
        for (Map.Entry<String, Level> driver : drivers.entrySet()) {
            String net = nets.find(driver.getKey());
            Level existing = netLevels.get(net);
            if (existing == null) {
                netLevels.put(net, driver.getValue());       // first driver on this net
            } else if (existing != driver.getValue()) {
                netLevels.put(net, Level.CONFLICT);          // two drivers disagree
            }
        }
    }

    /** Level on the net that a terminal belongs to. */
    private Level levelOf(String terminal, UnionFind nets, Map<String, Level> netLevels) {
        return netLevels.getOrDefault(nets.find(terminal), Level.FLOAT);
    }

    /** A chip works only if its Vcc pin is HIGH and its GND pin is LOW. */
    private boolean isPowered(PlacedChip p, UnionFind nets, Map<String, Level> netLevels) {
        String vcc = Terminals.terminalForChipPin(p.socket(), p.chip().getVccPin());
        String gnd = Terminals.terminalForChipPin(p.socket(), p.chip().getGndPin());
        return levelOf(vcc, nets, netLevels) == Level.HIGH
                && levelOf(gnd, nets, netLevels) == Level.LOW;
    }

    /** Reads the chip's pins, evaluates it, and records what its outputs drive. */
    private void evaluateChip(PlacedChip p, UnionFind nets, Map<String, Level> netLevels,
                              Map<String, Level> chipDrivers) {
        Chip chip = p.chip();
        Level[] pins = new Level[chip.getPinCount() + 1]; // index 0 unused
        pins[0] = Level.FLOAT;
        for (int pin = 1; pin <= chip.getPinCount(); pin++) {
            pins[pin] = levelOf(Terminals.terminalForChipPin(p.socket(), pin), nets, netLevels);
        }
        Map<Integer, Level> outputs = chip.evaluate(pins);
        for (Map.Entry<Integer, Level> out : outputs.entrySet()) {
            String terminal = Terminals.terminalForChipPin(p.socket(), out.getKey());
            chipDrivers.put(terminal, out.getValue());
        }
    }

    /** Adds one "short circuit" warning per net in CONFLICT, naming its drivers. */
    private void addConflictWarnings(UnionFind nets,
                                     Map<String, Level> fixedDrivers,
                                     Map<String, Level> chipDrivers,
                                     Map<String, Level> netLevels,
                                     List<String> warnings) {
        // Group the drivers of every conflicted net, e.g. "IN1=HIGH", "S1.P3=LOW".
        Map<String, List<String>> driversByNet = new LinkedHashMap<>();
        List<Map<String, Level>> allDrivers = List.of(fixedDrivers, chipDrivers);
        for (Map<String, Level> drivers : allDrivers) {
            for (Map.Entry<String, Level> d : drivers.entrySet()) {
                String net = nets.find(d.getKey());
                if (netLevels.get(net) == Level.CONFLICT) {
                    driversByNet.computeIfAbsent(net, k -> new ArrayList<>())
                            .add(d.getKey() + "=" + d.getValue());
                }
            }
        }
        for (List<String> drivers : driversByNet.values()) {
            warnings.add("Short circuit: " + String.join(", ", drivers)
                    + " are wired together but drive different levels");
        }
    }
}
