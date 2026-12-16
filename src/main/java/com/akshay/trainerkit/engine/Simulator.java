package com.akshay.trainerkit.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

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
 *   <li><b>Propagation ("settling").</b> Visit every output pin of every powered chip, one
 *       at a time. If the pin's new value differs, update the nets <em>immediately</em>, so
 *       the next gate already sees it. Repeat whole passes until nothing changes. If it never
 *       settles, the circuit is oscillating. (Updating one gate at a time is what lets a
 *       cross-coupled SR latch settle; updating all gates at once made it flip forever.)</li>
 *   <li><b>Clock edges.</b> Once settled, every {@link SequentialChip} checks its clock pins
 *       for an edge and may store new bits. If any memory changed, settle again and check
 *       again. This is how a ripple counter works: flip-flop 1 changes, its Q output is the
 *       clock of flip-flop 2, so the next round flip-flop 2 sees an edge.</li>
 * </ol>
 *
 * <p>The simulator is stateless: every call starts from scratch. Flip-flop memory arrives
 * with the request as {@link ChipState} and is returned in the result, so the browser holds it.
 * The same goes for the chip output levels ({@code chipOutputs}): a latch built from gates
 * remembers its value only through them, so settling starts from the previous outputs.
 */
public class Simulator {

    /** After this many rounds without settling we give up and warn. */
    public static final int MAX_ITERATIONS = 100;

    /** After this many rounds of clock edges we give up and warn. */
    public static final int MAX_CLOCK_ROUNDS = 100;

    private final ChipLibrary library;

    public Simulator(ChipLibrary library) {
        this.library = library;
    }

    /** A chip that has been placed into a socket. */
    private record PlacedChip(String socket, Chip chip) {
    }

    /**
     * Result of one settling pass.
     *
     * @param chipDrivers terminal → level a chip output pin drives onto it
     * @param netLevels   net representative → level
     * @param stable      false if the circuit did not settle (oscillating)
     */
    private record Settled(Map<String, Level> chipDrivers, Map<String, Level> netLevels,
                           boolean stable) {
    }

    /** Simulates a board without any saved flip-flop memory (fine for gate-only circuits). */
    public SimulationResult simulate(Map<String, String> sockets,
                                     List<Boolean> switches,
                                     List<List<String>> wires) {
        return simulate(sockets, switches, wires, null, null);
    }

    /** Simulates a board with saved flip-flop memory but no previous chip outputs. */
    public SimulationResult simulate(Map<String, String> sockets,
                                     List<Boolean> switches,
                                     List<List<String>> wires,
                                     Map<String, ChipState> chipState) {
        return simulate(sockets, switches, wires, chipState, null);
    }

    /**
     * Simulates one board, with every clock source at its idle level.
     * See {@link #simulate(Map, List, List, Map, Map, Map)}.
     */
    public SimulationResult simulate(Map<String, String> sockets,
                                     List<Boolean> switches,
                                     List<List<String>> wires,
                                     Map<String, ChipState> chipState,
                                     Map<String, Level> chipOutputs) {
        return simulate(sockets, switches, wires, chipState, chipOutputs, null);
    }

    /**
     * Simulates one board.
     *
     * @param sockets  socket name → chip id, e.g. {"S1": "7408", "S2": null}. May be null.
     * @param switches switch positions, index 0 = IN1. Missing entries count as off. May be null.
     * @param wires    each wire is a list of two terminal ids. May be null.
     * @param chipState socket → memory of the sequential chip in it, from the previous
     *                  result. May be null (all flip-flops then start at 0).
     * @param chipOutputs terminal → level a chip output drove in the previous result.
     *                  Settling starts from these, so a latch made of gates keeps its
     *                  value. May be null (outputs then start undriven).
     * @param clocks   clock source terminal → is it HIGH right now? e.g. {"CLK": true}.
     *                  A clock source that is missing sits at its idle level (see
     *                  {@link #clockIdleLevel(String)}). Unknown names are ignored. May be null.
     */
    public SimulationResult simulate(Map<String, String> sockets,
                                     List<Boolean> switches,
                                     List<List<String>> wires,
                                     Map<String, ChipState> chipState,
                                     Map<String, Level> chipOutputs,
                                     Map<String, Boolean> clocks) {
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

        // ---- 2. Fixed drivers: power rails, switches and clock sources ---------------
        Map<String, Level> fixedDrivers = new LinkedHashMap<>();
        fixedDrivers.put(Terminals.VCC, Level.HIGH);
        fixedDrivers.put(Terminals.GND, Level.LOW);
        for (int i = 1; i <= Terminals.SWITCH_COUNT; i++) {
            boolean on = switches != null
                    && i - 1 < switches.size()
                    && Boolean.TRUE.equals(switches.get(i - 1));
            fixedDrivers.put(Terminals.input(i), Level.of(on));
        }
        // The clock sources drive their net too, at the level the browser sent (or idle).
        for (String clock : Terminals.clockSources()) {
            Boolean high = clocks == null ? null : clocks.get(clock);
            fixedDrivers.put(clock, high == null ? clockIdleLevel(clock) : Level.of(high));
        }

        // ---- 3. Put chips in their sockets (and restore flip-flop memory) ---------------
        List<PlacedChip> placed = placeChips(sockets, chipState, warnings);

        // ---- 4. Settle the circuit -------------------------------------------------------
        Settled settled = settle(placed, nets, fixedDrivers, startingDrivers(placed, chipOutputs));
        boolean everOscillated = !settled.stable();

        // ---- 5. Clock edges: let flip-flops react, then settle again, until quiet ---------
        boolean clocksQuiet = false;
        for (int round = 0; round < MAX_CLOCK_ROUNDS; round++) {
            // Every chip reads the same settled levels before any of them changes, so
            // flip-flops that share a clock all switch at the same moment, like real
            // hardware. A shift register needs this: each stage must copy the OLD value
            // of the stage before it.
            boolean anyMemoryChanged = false;
            for (PlacedChip p : placed) {
                if (p.chip() instanceof SequentialChip sequential
                        && isPowered(p, nets, settled.netLevels())) {
                    boolean changed = sequential.update(readPins(p, nets, settled.netLevels()));
                    anyMemoryChanged = anyMemoryChanged || changed;
                }
            }
            if (!anyMemoryChanged) {
                clocksQuiet = true;
                break;
            }
            settled = settle(placed, nets, fixedDrivers, settled.chipDrivers());
            everOscillated = everOscillated || !settled.stable();
        }
        if (everOscillated) {
            warnings.add("The circuit is oscillating (it did not settle after "
                    + MAX_ITERATIONS + " steps). Check for feedback loops.");
        }
        if (!clocksQuiet) {
            warnings.add("The flip-flops kept changing after " + MAX_CLOCK_ROUNDS
                    + " clock rounds. Is a flip-flop clocking itself?");
        }
        Map<String, Level> chipDrivers = settled.chipDrivers();
        Map<String, Level> netLevels = settled.netLevels();

        // ---- 6. Warnings about the final state -----------------------------------------
        for (PlacedChip p : placed) {
            if (!isPowered(p, nets, netLevels)) {
                Chip c = p.chip();
                warnings.add(p.socket() + " (" + c.getId() + ") is not powered — connect pin "
                        + c.getVccPin() + " to +5V and pin " + c.getGndPin() + " to GND");
            }
        }
        addConflictWarnings(nets, fixedDrivers, chipDrivers, netLevels, warnings);

        // The wiring check looks at how things are wired, not at the levels, so it also
        // catches mistakes that only cause trouble after the next switch flip.
        Map<String, Chip> chipsBySocket = new LinkedHashMap<>();
        for (PlacedChip p : placed) {
            chipsBySocket.put(p.socket(), p.chip());
        }
        warnings.addAll(WiringCheck.check(nets, chipsBySocket, netLevels));

        // ---- 7. Level of every terminal = level of its net -----------------------------
        Map<String, Level> levels = new LinkedHashMap<>();
        for (String terminal : Terminals.all()) {
            levels.put(terminal, netLevels.getOrDefault(nets.find(terminal), Level.FLOAT));
        }

        // ---- 8. Hand the flip-flop memory back to the browser ---------------------------
        Map<String, ChipState> newChipState = new LinkedHashMap<>();
        for (PlacedChip p : placed) {
            if (p.chip() instanceof SequentialChip sequential) {
                newChipState.put(p.socket(), sequential.saveState());
            }
        }
        return new SimulationResult(levels, warnings, newChipState, chipDrivers);
    }

    /**
     * The level of a clock source when nobody is using it: the ".L" outputs (MCLK.L,
     * PULSE.L) are the inverted ones and rest HIGH; CLK, MCLK.H and PULSE.H rest LOW.
     */
    static Level clockIdleLevel(String clock) {
        return clock.endsWith(".L") ? Level.HIGH : Level.LOW;
    }

    /**
     * Brings the circuit to a steady state, one output pin at a time.
     *
     * <p>One <em>pass</em> visits every output pin of every chip in order (S1 first, lowest
     * pin first). For each pin it evaluates the chip with the <b>current</b> net levels and,
     * if the pin's value changed, updates the nets straight away. So when gate 2 is
     * evaluated, it already sees the new output of gate 1. Passes repeat until one pass
     * changes nothing (settled) or {@link #MAX_ITERATIONS} passes are used up (oscillating).
     *
     * <p>Why not evaluate all gates at once? In a cross-coupled NAND latch with S = R = 1,
     * both outputs start undriven (read as HIGH), so both gates would compute LOW together,
     * then HIGH together, and so on forever. Real gates never switch at exactly the same
     * instant: one wins, and the latch settles. Going one gate at a time copies that.
     *
     * <p>Sequential chips only <em>show</em> their memory here; they do not change it.
     *
     * @param startDrivers chip outputs to start from (the previous settled state, or empty)
     */
    private Settled settle(List<PlacedChip> placed, UnionFind nets,
                           Map<String, Level> fixedDrivers, Map<String, Level> startDrivers) {
        Map<String, Level> chipDrivers = new LinkedHashMap<>(startDrivers);
        Map<String, Level> netLevels = computeNetLevels(nets, fixedDrivers, chipDrivers);

        for (int pass = 0; pass < MAX_ITERATIONS; pass++) {
            boolean anyChange = false;
            for (PlacedChip p : placed) {
                // TreeSet sorts the pins, so the order (and the result) is always the same.
                for (int pin : new TreeSet<>(p.chip().getOutputPins())) {
                    String terminal = Terminals.terminalForChipPin(p.socket(), pin);

                    // What should this pin drive right now? An unpowered chip drives nothing.
                    Level newLevel = null;
                    if (isPowered(p, nets, netLevels)) {
                        newLevel = p.chip().evaluate(readPins(p, nets, netLevels)).get(pin);
                    }

                    if (!Objects.equals(newLevel, chipDrivers.get(terminal))) {
                        if (newLevel == null) {
                            chipDrivers.remove(terminal);
                        } else {
                            chipDrivers.put(terminal, newLevel);
                        }
                        // Update the nets now, so the next gate sees this change.
                        netLevels = computeNetLevels(nets, fixedDrivers, chipDrivers);
                        anyChange = true;
                    }
                }
            }
            if (!anyChange) {
                return new Settled(chipDrivers, netLevels, true);
            }
        }
        return new Settled(chipDrivers, netLevels, false);
    }

    /**
     * The chip outputs to start settling from: the previous result's outputs, but only for
     * pins that are outputs of the chips placed now (the user may have swapped a chip), and
     * only real logic levels.
     */
    private Map<String, Level> startingDrivers(List<PlacedChip> placed,
                                               Map<String, Level> chipOutputs) {
        Map<String, Level> start = new LinkedHashMap<>();
        if (chipOutputs == null) {
            return start;
        }
        for (PlacedChip p : placed) {
            // Sorted (TreeSet), because Set.of(...) iterates in a different order on every
            // JVM start, and this order shows up in "Short circuit" warnings.
            for (int pin : new TreeSet<>(p.chip().getOutputPins())) {
                String terminal = Terminals.terminalForChipPin(p.socket(), pin);
                Level previous = chipOutputs.get(terminal);
                if (previous == Level.HIGH || previous == Level.LOW) {
                    start.put(terminal, previous);
                }
            }
        }
        return start;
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

    /** Creates a chip object for every filled socket and restores any saved memory. */
    private List<PlacedChip> placeChips(Map<String, String> sockets,
                                        Map<String, ChipState> chipState,
                                        List<String> warnings) {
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
            if (chip instanceof SequentialChip sequential && chipState != null) {
                sequential.loadState(chipState.get(socket));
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

    /** The level on every pin of a placed chip. {@code pins[n]} is pin n; index 0 is unused. */
    private Level[] readPins(PlacedChip p, UnionFind nets, Map<String, Level> netLevels) {
        Chip chip = p.chip();
        Level[] pins = new Level[chip.getPinCount() + 1];
        pins[0] = Level.FLOAT;
        for (int pin = 1; pin <= chip.getPinCount(); pin++) {
            pins[pin] = levelOf(Terminals.terminalForChipPin(p.socket(), pin), nets, netLevels);
        }
        return pins;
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
