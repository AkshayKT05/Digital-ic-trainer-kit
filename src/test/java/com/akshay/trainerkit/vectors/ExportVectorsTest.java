package com.akshay.trainerkit.vectors;

import com.akshay.trainerkit.api.SimulationController;
import com.akshay.trainerkit.api.dto.ChipInfo;
import com.akshay.trainerkit.api.dto.SimulateRequest;
import com.akshay.trainerkit.api.dto.SimulateResponse;
import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.ChipLibrary;
import com.akshay.trainerkit.engine.ChipState;
import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;
import com.akshay.trainerkit.engine.Terminals;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Writes the <b>shared test vectors</b>: what the Java engine answers for many inputs, as
 * JSON files in {@code src/test/resources/vectors/}. The JavaScript engine (standalone
 * mode) is tested against the same files with {@code node --test src/test/js}, so both
 * engines must give exactly the same answers. See {@code vectors/README.md} for the format.
 *
 * <p>The files are rewritten on every {@code mvnw.cmd test}. Everything here is
 * deterministic (the random scenarios use a fixed seed), so the files only change when
 * the Java engine's behaviour changes, and then {@code git diff} shows exactly what changed.
 *
 * <p>The vectors go through the REST controller, so they also pin down the JSON shape that
 * the JavaScript engine's {@code simulate()} must return.
 */
class ExportVectorsTest {

    private static final Path VECTOR_DIR = Path.of("src", "test", "resources", "vectors");

    private final ObjectMapper json = new ObjectMapper();
    private final ChipLibrary library = ChipLibrary.standard();
    private final SimulationController api = new SimulationController();

    @Test
    void exportVectors() throws IOException {
        Files.createDirectories(VECTOR_DIR);
        exportTerminals();
        exportChips();
        exportTruthTables();
        exportSimulatorScenarios();
        assertTrue(Files.exists(VECTOR_DIR.resolve("simulator.json")));
    }

    // ---- terminals.json ------------------------------------------------------------------

    private void exportTerminals() throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("all", Terminals.all());
        out.put("sockets", Terminals.sockets());
        // Where chip pin n of a chip in S1 sits (the pin → terminal rule).
        List<String> s1Pins = new ArrayList<>();
        for (int pin = 1; pin <= Terminals.TERMINALS_PER_SOCKET; pin++) {
            s1Pins.add(Terminals.terminalForChipPin("S1", pin));
        }
        out.put("s1ChipPins", s1Pins);
        write("terminals.json", json.writerWithDefaultPrettyPrinter().writeValueAsString(out));
    }

    // ---- chips.json: exactly what GET /api/chips returns ---------------------------------

    private void exportChips() throws IOException {
        List<String> lines = new ArrayList<>();
        for (ChipInfo info : api.listChips()) {
            lines.add(json.writeValueAsString(info));
        }
        write("chips.json", "[\n" + String.join(",\n", lines) + "\n]\n");
    }

    // ---- truth-tables.json: every combinational chip, every input combination -----------

    /**
     * For every chip that is not sequential: every HIGH/LOW combination of its input pins,
     * plus one row with all inputs FLOAT and one with all inputs CONFLICT.
     * A row is ["pins", "outputs"]: one letter per pin (pin 1 first) and one letter per
     * output pin (in the order of outputPins). H = HIGH, L = LOW, F = FLOAT, C = CONFLICT.
     */
    private void exportTruthTables() throws IOException {
        List<String> chipBlocks = new ArrayList<>();
        for (Chip sample : library.listAll()) {
            if (sample instanceof SequentialChip) {
                continue; // they remember things: tested through the simulator scenarios
            }
            List<Integer> outputs = new ArrayList<>(new TreeSet<>(sample.getOutputPins()));
            List<Integer> inputs = new ArrayList<>();
            for (int pin = 1; pin <= sample.getPinCount(); pin++) {
                if (!outputs.contains(pin) && pin != sample.getVccPin() && pin != sample.getGndPin()) {
                    inputs.add(pin);
                }
            }

            List<String> rows = new ArrayList<>();
            int combinations = 1 << inputs.size();
            for (int bits = 0; bits < combinations; bits++) {
                Level[] pins = basePins(sample);
                for (int i = 0; i < inputs.size(); i++) {
                    boolean high = (bits >> i & 1) == 1;
                    pins[inputs.get(i)] = Level.of(high);
                }
                rows.add(truthRow(library.create(sample.getId()), pins, outputs));
            }
            for (Level special : List.of(Level.FLOAT, Level.CONFLICT)) {
                Level[] pins = basePins(sample);
                for (int pin : inputs) {
                    pins[pin] = special;
                }
                rows.add(truthRow(library.create(sample.getId()), pins, outputs));
            }

            chipBlocks.add("{\"chipId\":" + json.writeValueAsString(sample.getId())
                    + ",\"outputPins\":" + json.writeValueAsString(outputs)
                    + ",\"rows\":[\n" + String.join(",\n", rows) + "\n]}");
        }
        write("truth-tables.json", "[\n" + String.join(",\n", chipBlocks) + "\n]\n");
    }

    /** Pins of a powered chip: Vcc HIGH, GND LOW, everything else FLOAT for now. */
    private static Level[] basePins(Chip chip) {
        Level[] pins = new Level[chip.getPinCount() + 1];
        Arrays.fill(pins, Level.FLOAT);
        pins[chip.getVccPin()] = Level.HIGH;
        pins[chip.getGndPin()] = Level.LOW;
        return pins;
    }

    private String truthRow(Chip chip, Level[] pins, List<Integer> outputs) throws IOException {
        Map<Integer, Level> result = chip.evaluate(pins);
        StringBuilder in = new StringBuilder();
        for (int pin = 1; pin < pins.length; pin++) {
            in.append(letter(pins[pin]));
        }
        StringBuilder out = new StringBuilder();
        for (int pin : outputs) {
            out.append(letter(result.get(pin)));
        }
        return json.writeValueAsString(List.of(in.toString(), out.toString()));
    }

    private static char letter(Level level) {
        return switch (level) {
            case HIGH -> 'H';
            case LOW -> 'L';
            case FLOAT -> 'F';
            case CONFLICT -> 'C';
        };
    }

    // ---- simulator.json: whole boards, step by step ----------------------------------------

    /**
     * A scenario is a list of steps. Each step is one POST /api/simulate: the request
     * (which carries the memory from the previous step's response, like the browser does)
     * and the response the Java engine gave.
     */
    private void exportSimulatorScenarios() throws IOException {
        List<String> scenarios = new ArrayList<>();
        for (Scenario s : handWrittenScenarios()) {
            scenarios.add(run(s));
        }
        Random random = new Random(20261216); // fixed seed: same "random" boards every time
        for (int i = 1; i <= 25; i++) {
            scenarios.add(run(randomScenario(random, "random board " + i)));
        }
        write("simulator.json", "[\n" + String.join(",\n", scenarios) + "\n]\n");
    }

    /** One board, and how it changes from step to step. */
    private static final class Scenario {
        final String name;
        final List<Board> steps = new ArrayList<>();

        Scenario(String name) {
            this.name = name;
        }

        /** Adds a step: a copy of the board as it is now. */
        Scenario step(Board board) {
            steps.add(board.copy());
            return this;
        }
    }

    /** The part of the board the user changes: chips, switches, wires. */
    private static final class Board {
        Map<String, String> sockets = new LinkedHashMap<>();
        List<Boolean> switches = new ArrayList<>();
        List<List<String>> wires = new ArrayList<>();
        Map<String, Boolean> clocks = new LinkedHashMap<>(); // clock source → HIGH?

        Board() {
            for (String socket : Terminals.sockets()) {
                sockets.put(socket, null);
            }
            for (int i = 0; i < Terminals.SWITCH_COUNT; i++) {
                switches.add(false);
            }
        }

        Board chip(String socket, String chipId) {
            sockets.put(socket, chipId);
            return this;
        }

        Board wire(String a, String b) {
            wires.add(List.of(a, b));
            return this;
        }

        /** Wires a chip's Vcc and GND pins to the power rails. */
        Board power(String socket, Chip chip) {
            wire(Terminals.terminalForChipPin(socket, chip.getVccPin()), Terminals.VCC);
            return wire(Terminals.terminalForChipPin(socket, chip.getGndPin()), Terminals.GND);
        }

        Board set(int switchNumber, boolean on) {
            switches.set(switchNumber - 1, on);
            return this;
        }

        /** Sets a clock source terminal (CLK, MCLK.H, ...) HIGH or LOW. */
        Board clock(String terminal, boolean high) {
            clocks.put(terminal, high);
            return this;
        }

        Board copy() {
            Board b = new Board();
            b.sockets = new LinkedHashMap<>(sockets);
            b.switches = new ArrayList<>(switches);
            b.wires = new ArrayList<>(wires);
            b.clocks = new LinkedHashMap<>(clocks);
            return b;
        }
    }

    /** Runs every step through the API, passing the memory on, and returns the JSON. */
    private String run(Scenario scenario) throws IOException {
        Map<String, ChipState> chipState = null;
        Map<String, Level> chipOutputs = null;
        List<String> steps = new ArrayList<>();
        for (Board board : scenario.steps) {
            SimulateRequest request = new SimulateRequest(board.sockets, board.switches,
                    board.wires, chipState, chipOutputs, board.clocks);
            SimulateResponse response = api.simulate(request);
            Map<String, Object> step = new LinkedHashMap<>();
            step.put("request", request);
            step.put("response", response);
            steps.add(json.writeValueAsString(step));
            chipState = response.chipState();
            chipOutputs = response.chipOutputs();
        }
        return "{\"name\":" + json.writeValueAsString(scenario.name) + ",\"steps\":[\n"
                + String.join(",\n", steps) + "\n]}";
    }

    private Chip chip(String id) {
        return library.create(id);
    }

    /** The cases from SimulatorTest and WiringCheckTest, plus each sequential chip in use. */
    private List<Scenario> handWrittenScenarios() {
        List<Scenario> list = new ArrayList<>();

        Board b = new Board();
        list.add(new Scenario("empty board").step(b));

        // AND gate through all four switch combinations.
        b = new Board().chip("S1", "7408").power("S1", chip("7408"))
                .wire("IN1", "S1.P1").wire("IN2", "S1.P2").wire("S1.P3", "OUT1");
        Scenario and = new Scenario("7408 AND gate truth table");
        and.step(b).step(b.set(1, true)).step(b.set(2, true)).step(b.set(1, false));
        list.add(and);

        b = new Board().chip("S1", "7408")
                .wire("IN1", "S1.P1").wire("IN2", "S1.P2").wire("S1.P3", "OUT1").set(1, true);
        list.add(new Scenario("unpowered chip").step(b));

        b = new Board().wire("IN1", "OUT1").wire("OUT1", "IN2").set(1, true);
        list.add(new Scenario("short circuit between two switches").step(b));

        b = new Board().wire("VCC", "GND");
        list.add(new Scenario("+5V wired to GND").step(b));

        // Two chips in a chain: NAND (S1) feeds an inverter (S2) = AND.
        b = new Board().chip("S1", "7400").chip("S2", "7404")
                .power("S1", chip("7400")).power("S2", chip("7404"))
                .wire("IN1", "S1.P1").wire("IN2", "S1.P2").wire("S1.P3", "S2.P1").wire("S2.P2", "OUT1");
        Scenario chain = new Scenario("7400 into 7404 chain");
        chain.step(b).step(b.set(1, true)).step(b.set(2, true));
        list.add(chain);

        b = new Board().chip("S1", "7404").power("S1", chip("7404")).wire("S1.P1", "S1.P2");
        list.add(new Scenario("inverter feeding itself oscillates").step(b));

        b = new Board().chip("S1", "9999").chip("S2", "7408")
                .wire("IN1", "NOPE").wire("IN2", "S9.P1");
        list.add(new Scenario("unknown chip and bad wires").step(b));

        // Wiring-check cases.
        b = new Board().wire("IN3", "IN4");
        list.add(new Scenario("wiring check: two switches joined").step(b));
        b = new Board().chip("S1", "7408").wire("S1.P14", "GND").wire("S1.P7", "VCC");
        list.add(new Scenario("wiring check: reversed power").step(b));
        b = new Board().chip("S1", "7408").power("S1", chip("7408")).wire("S1.P1", "OUT1");
        list.add(new Scenario("wiring check: undriven wire").step(b));

        // NAND SR latch: /S = IN1, /R = IN2, Q = OUT1, /Q = OUT2. Must remember.
        b = new Board().chip("S1", "7400").power("S1", chip("7400"))
                .wire("IN1", "S1.P1").wire("S1.P3", "S1.P4").wire("IN2", "S1.P5")
                .wire("S1.P6", "S1.P2").wire("S1.P3", "OUT1").wire("S1.P6", "OUT2")
                .set(1, true).set(2, true);
        Scenario latch = new Scenario("7400 NAND SR latch remembers");
        latch.step(b).step(b.set(1, false)).step(b.set(1, true))
                .step(b.set(2, false)).step(b.set(2, true));
        list.add(latch);

        // 7474 D flip-flop: D = IN1, CLK = IN2, Q = OUT1.
        b = new Board().chip("S1", "7474").power("S1", chip("7474"))
                .wire("IN1", "S1.P2").wire("IN2", "S1.P3").wire("S1.P5", "OUT1").wire("S1.P6", "OUT2");
        Scenario dff = new Scenario("7474 D flip-flop");
        dff.step(b).step(b.set(1, true)).step(b.set(2, true)).step(b.set(2, false))
                .step(b.set(1, false)).step(b.set(2, true)).step(b.set(2, false));
        list.add(dff);

        // Two 7474s in different sockets share one clock (IN2) and form a 2-stage shift
        // register: S1's Q feeds S2's D. On each edge S2 must copy S1's OLD value.
        b = new Board().chip("S1", "7474").chip("S2", "7474")
                .power("S1", chip("7474")).power("S2", chip("7474"))
                .wire("IN1", "S1.P2").wire("IN2", "S1.P3").wire("IN2", "S2.P3")
                .wire("S1.P5", "S2.P2").wire("S1.P5", "OUT1").wire("S2.P5", "OUT2");
        Scenario shared = new Scenario("two 7474s share a clock");
        shared.step(b).step(b.set(1, true)).step(b.set(2, true)).step(b.set(2, false))
                .step(b.set(1, false)).step(b.set(2, true)).step(b.set(2, false))
                .step(b.set(2, true));
        list.add(shared);

        // ---- Clock sources -------------------------------------------------------------
        // Every clock output wired to an LED, at idle and then each one switched.
        b = new Board().wire("CLK", "OUT1").wire("MCLK.H", "OUT2").wire("MCLK.L", "OUT3")
                .wire("PULSE.H", "OUT4").wire("PULSE.L", "OUT5");
        Scenario sources = new Scenario("clock sources: idle levels and switching");
        sources.step(b).step(b.clock("CLK", true)).step(b.clock("MCLK.H", true).clock("MCLK.L", false))
                .step(b.clock("PULSE.H", true).clock("PULSE.L", false)).step(b.clock("CLK", false));
        list.add(sources);

        b = new Board().wire("CLK", "IN1").wire("MCLK.L", "VCC");
        list.add(new Scenario("wiring check: clock wired to a switch and to +5V").step(b));

        // 7490 decade counter (Vcc 5, GND 10) clocked by the manual clock's HIGH pulses:
        // MCLK.H -> CKA (14), QA (12) -> CKB (1), R0 and R9 to GND, QA..QD -> OUT1..OUT4.
        b = new Board().chip("S1", "7490").power("S1", chip("7490"))
                .wire("MCLK.H", "S1.P14").wire("S1.P12", "S1.P1")
                .wire("S1.P2", "GND").wire("S1.P3", "GND").wire("S1.P6", "GND").wire("S1.P7", "GND")
                .wire("S1.P12", "OUT1").wire("S1.P9", "OUT2").wire("S1.P8", "OUT3").wire("S1.P11", "OUT4");
        Scenario decade = new Scenario("7490 BCD counter on the manual clock");
        decade.step(b);
        for (int i = 0; i < 11; i++) {
            decade.step(b.clock("MCLK.H", true)).step(b.clock("MCLK.H", false));
        }
        list.add(decade);

        // 7490 resets driven by switches: R0 = IN1 (both pins), R9 = IN2 (both pins).
        b = new Board().chip("S2", "7490").power("S2", chip("7490"))
                .wire("CLK", "S2.P14").wire("IN1", "S2.P2").wire("IN1", "S2.P3")
                .wire("IN2", "S2.P6").wire("IN2", "S2.P7")
                .wire("S2.P12", "OUT1").wire("S2.P9", "OUT2").wire("S2.P8", "OUT3").wire("S2.P11", "OUT4");
        Scenario resets = new Scenario("7490 reset to 0 and set to 9");
        resets.step(b).step(b.clock("CLK", true)).step(b.clock("CLK", false))
                .step(b.set(2, true)).step(b.set(1, true)).step(b.set(2, false))
                .step(b.set(1, false)).step(b.clock("CLK", true)).step(b.clock("CLK", false));
        list.add(resets);

        // 7493 4-bit counter on the clock generator: CLK -> CKA, QA -> CKB, R0 to GND.
        b = new Board().chip("S3", "7493").power("S3", chip("7493"))
                .wire("CLK", "S3.P14").wire("S3.P12", "S3.P1").wire("S3.P2", "GND").wire("S3.P3", "GND")
                .wire("S3.P12", "OUT1").wire("S3.P9", "OUT2").wire("S3.P8", "OUT3").wire("S3.P11", "OUT4");
        Scenario binary = new Scenario("7493 binary counter on the clock generator");
        binary.step(b);
        for (int i = 0; i < 17; i++) {
            binary.step(b.clock("CLK", true)).step(b.clock("CLK", false));
        }
        list.add(binary);

        // 7476 ripple counter: CLK = IN1, 1Q (15) clocks flip-flop 2 (pin 6). J, K float = HIGH.
        b = new Board().chip("S1", "7476").power("S1", chip("7476"))
                .wire("IN1", "S1.P1").wire("S1.P15", "S1.P6")
                .wire("S1.P15", "OUT1").wire("S1.P11", "OUT2");
        Scenario counter = new Scenario("7476 ripple counter");
        counter.step(b);
        for (int i = 0; i < 4; i++) {
            counter.step(b.set(1, true)).step(b.set(1, false));
        }
        list.add(counter);

        // 74194 shift right: S0 (9) = HIGH, S1 (10) = LOW, SR (2) = IN1, CLK (11) = IN2.
        b = new Board().chip("S1", "74194").power("S1", chip("74194"))
                .wire("S1.P9", "VCC").wire("S1.P10", "GND")
                .wire("IN1", "S1.P2").wire("IN2", "S1.P11")
                .wire("S1.P15", "OUT1").wire("S1.P14", "OUT2").wire("S1.P13", "OUT3").wire("S1.P12", "OUT4");
        Scenario shift = new Scenario("74194 shift right");
        shift.step(b.set(1, true));
        for (int i = 0; i < 3; i++) {
            shift.step(b.set(2, true)).step(b.set(2, false));
            b.set(1, i % 2 == 1);
        }
        list.add(shift);

        // 7495 in its two modes, clocked by switches.
        b = new Board().chip("S2", "7495").power("S2", chip("7495"))
                .wire("IN1", "S2.P1").wire("IN2", "S2.P6").wire("IN3", "S2.P9").wire("IN4", "S2.P8")
                .wire("IN5", "S2.P2").wire("S2.P13", "OUT1").wire("S2.P12", "OUT2")
                .wire("S2.P11", "OUT3").wire("S2.P10", "OUT4");
        Scenario sr95 = new Scenario("7495 shift and load");
        sr95.step(b.set(1, true)).step(b.set(3, true)).step(b.set(3, false))
                .step(b.set(2, true).set(5, true)).step(b.set(4, true)).step(b.set(4, false));
        list.add(sr95);

        // Memory sent for another chip must be ignored.
        b = new Board().chip("S1", "7474").power("S1", chip("7474")).wire("S1.P5", "OUT1");
        Scenario swap = new Scenario("swapping a chip forgets memory");
        Board withFlipFlop = b.copy().wire("IN1", "S1.P2").wire("IN2", "S1.P3");
        swap.step(withFlipFlop.set(1, true)).step(withFlipFlop.set(2, true))
                .step(withFlipFlop.copy().chip("S1", "7476"));
        list.add(swap);

        return list;
    }

    /**
     * A random but mostly sensible board: chips (usually powered), switches wired to chip
     * inputs, chip outputs wired to other inputs and LEDs, and now and then a wild wire.
     * Then a few steps that flip switches (and sometimes add a wire).
     */
    private Scenario randomScenario(Random random, String name) {
        List<Chip> all = library.listAll();
        Board b = new Board();
        List<String> drivers = new ArrayList<>();   // switches and chip outputs
        List<String> receivers = new ArrayList<>(); // chip inputs and output LEDs
        for (int i = 1; i <= Terminals.SWITCH_COUNT; i++) {
            drivers.add(Terminals.input(i));
            if (i <= Terminals.clockSources().size()) {
                drivers.add(Terminals.clockSources().get(i - 1)); // the clock sources too
            }
            receivers.add(Terminals.output(i));
        }
        for (String socket : Terminals.sockets()) {
            if (random.nextInt(3) == 0) {
                continue; // leave this socket empty
            }
            Chip c = all.get(random.nextInt(all.size()));
            b.chip(socket, c.getId());
            if (random.nextInt(10) != 0) {
                b.power(socket, c);
            }
            for (int pin = 1; pin <= c.getPinCount(); pin++) {
                if (pin == c.getVccPin() || pin == c.getGndPin()) {
                    continue;
                }
                String terminal = Terminals.terminalForChipPin(socket, pin);
                (c.getOutputPins().contains(pin) ? drivers : receivers).add(terminal);
            }
        }
        List<String> terminals = Terminals.all();
        int wireCount = 4 + random.nextInt(14);
        for (int i = 0; i < wireCount; i++) {
            if (random.nextInt(8) == 0) {
                b.wire(pick(random, terminals), pick(random, terminals)); // a wild wire
            } else {
                b.wire(pick(random, drivers), pick(random, receivers));
            }
        }
        for (int i = 1; i <= Terminals.SWITCH_COUNT; i++) {
            b.set(i, random.nextBoolean());
        }

        Scenario scenario = new Scenario(name);
        scenario.step(b);
        for (int step = 0; step < 5; step++) {
            int flips = 1 + random.nextInt(3);
            for (int f = 0; f < flips; f++) {
                int n = 1 + random.nextInt(Terminals.SWITCH_COUNT);
                b.set(n, !b.switches.get(n - 1));
            }
            for (String clock : Terminals.clockSources()) {
                if (random.nextInt(3) == 0) {
                    b.clock(clock, random.nextBoolean());
                }
            }
            if (random.nextInt(4) == 0) {
                b.wire(pick(random, drivers), pick(random, receivers));
            }
            scenario.step(b);
        }
        return scenario;
    }

    private static String pick(Random random, List<String> list) {
        return list.get(random.nextInt(list.size()));
    }

    private static void write(String fileName, String content) throws IOException {
        Files.writeString(VECTOR_DIR.resolve(fileName), content, StandardCharsets.UTF_8);
    }
}
