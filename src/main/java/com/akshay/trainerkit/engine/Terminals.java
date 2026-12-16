package com.akshay.trainerkit.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Names of every terminal on the board. The frontend uses exactly the same ids.
 *
 * <ul>
 *   <li>{@code IN1..IN16}: input switch terminals</li>
 *   <li>{@code OUT1..OUT16}: output LED terminals</li>
 *   <li>{@code S1.P1..S4.P16}: IC socket terminals</li>
 *   <li>{@code S1.VCC..S4.VCC}, {@code S1.GND..S4.GND}, {@code VCC}, {@code GND}: power rails</li>
 *   <li>{@code CLK}, {@code MCLK.H}, {@code MCLK.L}, {@code PULSE.H}, {@code PULSE.L}: clock sources</li>
 * </ul>
 */
public final class Terminals {

    public static final int SWITCH_COUNT = 16;
    public static final int OUTPUT_COUNT = 16;
    public static final int SOCKET_COUNT = 4;
    public static final int TERMINALS_PER_SOCKET = 16;

    public static final String VCC = "VCC";
    public static final String GND = "GND";

    // Clock sources. They drive their net like an input switch; the browser decides their
    // level over time and sends it with every request (the "clocks" field).
    /** Clock generator output (adjustable frequency). */
    public static final String CLOCK_GENERATOR = "CLK";
    /** Manual clock, HIGH terminal: normally LOW, gives a HIGH pulse when its button is pressed. */
    public static final String MANUAL_CLOCK_HIGH = "MCLK.H";
    /** Manual clock, LOW terminal: normally HIGH, gives a LOW pulse when its button is pressed. */
    public static final String MANUAL_CLOCK_LOW = "MCLK.L";
    /** Pulse generator, HIGH output (Q). */
    public static final String PULSE_HIGH = "PULSE.H";
    /** Pulse generator, LOW output (the inverse of PULSE.H). */
    public static final String PULSE_LOW = "PULSE.L";

    private Terminals() {
        // Only static helpers; no objects needed.
    }

    public static String input(int n) {
        return "IN" + n;
    }

    public static String output(int n) {
        return "OUT" + n;
    }

    /** "S1".."S4". */
    public static String socket(int n) {
        return "S" + n;
    }

    /** Socket terminal number {@code n} (1..16), e.g. "S2.P5". */
    public static String socketPin(String socket, int n) {
        return socket + ".P" + n;
    }

    public static String socketVcc(String socket) {
        return socket + ".VCC";
    }

    public static String socketGnd(String socket) {
        return socket + ".GND";
    }

    /**
     * Which socket terminal a chip pin sits on.
     *
     * <p>This is the <b>only</b> place that decides it. Right now chip pin n sits on
     * terminal n, so a 14-pin chip uses terminals 1–14 and 15–16 stay unused.
     * TODO(Akshay): check this on the real kit in the lab. If a 14-pin chip actually
     * uses e.g. terminals 1–7 and 10–16, change only this method.
     */
    public static String terminalForChipPin(String socket, int chipPin) {
        return socketPin(socket, chipPin);
    }

    /** All socket names, "S1".."S4". */
    public static List<String> sockets() {
        List<String> list = new ArrayList<>();
        for (int s = 1; s <= SOCKET_COUNT; s++) {
            list.add(socket(s));
        }
        return list;
    }

    /** The five clock source terminals, in a fixed order. */
    public static List<String> clockSources() {
        return List.of(CLOCK_GENERATOR, MANUAL_CLOCK_HIGH, MANUAL_CLOCK_LOW, PULSE_HIGH, PULSE_LOW);
    }

    /** Every terminal on the board, in a stable, readable order. */
    public static List<String> all() {
        List<String> list = new ArrayList<>();
        for (int i = 1; i <= SWITCH_COUNT; i++) {
            list.add(input(i));
        }
        for (int i = 1; i <= OUTPUT_COUNT; i++) {
            list.add(output(i));
        }
        for (String s : sockets()) {
            for (int p = 1; p <= TERMINALS_PER_SOCKET; p++) {
                list.add(socketPin(s, p));
            }
            list.add(socketVcc(s));
            list.add(socketGnd(s));
        }
        list.add(VCC);
        list.add(GND);
        list.addAll(clockSources()); // added last, so the order of the others stays the same
        return list;
    }
}
