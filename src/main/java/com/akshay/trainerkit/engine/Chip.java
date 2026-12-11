package com.akshay.trainerkit.engine;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Base class for every IC that can sit in a socket.
 *
 * <p>A chip knows its pinout (how many pins, where Vcc and GND are, which pins are
 * outputs) and how to compute its outputs from its inputs. It does <b>not</b> know
 * about sockets, wires or nets; that is the {@link Simulator}'s job.
 *
 * <p>The simulator creates a fresh chip object for each socket (see {@link ChipLibrary}).
 * Phase 1 chips are purely combinational, but sequential chips (7474, 7490, ...) will
 * keep internal state in their own fields later, so one object per socket matters.
 */
public abstract class Chip {

    private final String id;
    private final String name;
    private final int pinCount;
    private final int vccPin;
    private final int gndPin;

    protected Chip(String id, String name, int pinCount, int vccPin, int gndPin) {
        this.id = id;
        this.name = name;
        this.pinCount = pinCount;
        this.vccPin = vccPin;
        this.gndPin = gndPin;
    }

    /** Part number, e.g. "7408". Used in the API and in the socket dropdown. */
    public String getId() {
        return id;
    }

    /** Human readable name, e.g. "Quad 2-input AND". */
    public String getName() {
        return name;
    }

    public int getPinCount() {
        return pinCount;
    }

    public int getVccPin() {
        return vccPin;
    }

    public int getGndPin() {
        return gndPin;
    }

    /** The pin numbers this chip drives. Every other pin (except Vcc/GND) is an input. */
    public abstract Set<Integer> getOutputPins();

    /**
     * Computes the chip's outputs.
     *
     * <p>Only called when the chip is powered.
     *
     * @param pins the level on every pin; {@code pins[n]} is pin n, and index 0 is unused
     *             so that pin numbers match the datasheet.
     * @return the level each output pin drives, keyed by pin number
     */
    public abstract Map<Integer, Level> evaluate(Level[] pins);

    /**
     * The datasheet name of every pin, for the pin diagram in the browser.
     *
     * <p>Element 0 is pin 1, element 1 is pin 2, and so on ({@link #getPinCount()} entries).
     * The Vcc pin is called "VCC" and the GND pin "GND". A leading "/" marks an active-LOW
     * pin, e.g. "/1CLR" is drawn as 1CLR with a bar over it.
     */
    public abstract List<String> getPinLabels();
}
