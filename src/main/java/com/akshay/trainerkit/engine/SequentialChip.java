package com.akshay.trainerkit.engine;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Base class for chips that remember something: flip-flops, shift registers, counters.
 *
 * <p>The idea, in two parts:
 * <ol>
 *   <li>{@link #evaluate(Level[])} (from {@link Chip}) only <b>reads</b> the memory and
 *       shows it on the output pins. It must never change the memory, because the
 *       simulator calls it many times while the circuit settles.</li>
 *   <li>{@link #update(Level[])} is called by the simulator once the circuit has settled.
 *       It compares each clock pin with its level last time. If the clock changed, that is
 *       an <em>edge</em>, and the subclass's {@link #onClockEdge} decides what to store.
 *       Then {@link #applyAsyncInputs} handles inputs like CLEAR that work without a clock.</li>
 * </ol>
 *
 * <p>Subclasses name their stored bits ("Q1", "QA", ...) and must give every bit a starting
 * value in their constructor with {@link #setBit}, so a fresh chip starts with Q = 0.
 */
public abstract class SequentialChip extends Chip {

    /** Stored bits, by name. LinkedHashMap keeps them in a readable order in the JSON. */
    private final Map<String, Boolean> memory = new LinkedHashMap<>();

    /** Clock pin → was it HIGH at the last update? Missing = not seen yet. */
    private final Map<Integer, Boolean> lastClock = new HashMap<>();

    private final int[] clockPins;

    protected SequentialChip(String id, String name, int pinCount, int vccPin, int gndPin,
                             int... clockPins) {
        super(id, name, pinCount, vccPin, gndPin);
        this.clockPins = clockPins;
    }

    // ---- what subclasses implement ----------------------------------------------------

    /**
     * Called when a clock pin changes level.
     *
     * @param clockPin which clock pin changed
     * @param rising   true for LOW→HIGH (positive edge), false for HIGH→LOW (negative edge).
     *                 A chip ignores the edge it does not react to.
     * @param pins     the settled level on every pin just after the edge
     */
    protected abstract void onClockEdge(int clockPin, boolean rising, Level[] pins);

    /**
     * Handles inputs that act without a clock, such as an active-LOW CLEAR.
     * Called after the clock edges, so it wins over them, as on the real chip.
     * The default does nothing.
     */
    protected void applyAsyncInputs(Level[] pins) {
    }

    // ---- helpers for subclasses --------------------------------------------------------

    protected boolean getBit(String name) {
        Boolean value = memory.get(name);
        if (value == null) {
            throw new IllegalStateException(getId() + ": memory bit '" + name
                    + "' was never set. Give it a starting value in the constructor.");
        }
        return value;
    }

    protected void setBit(String name, boolean value) {
        memory.put(name, value);
    }

    // ---- used by the simulator ---------------------------------------------------------

    /**
     * Looks for clock edges and updates the memory.
     *
     * @param pins the settled level on every pin (index 0 unused)
     * @return true if any stored bit changed, so the simulator must settle the circuit again
     */
    public final boolean update(Level[] pins) {
        Map<String, Boolean> before = new HashMap<>(memory);

        for (int clockPin : clockPins) {
            boolean isHigh = pins[clockPin].readsAsHighTtl();
            Boolean wasHigh = lastClock.get(clockPin);
            // The very first time we see a clock there is no "before", so no edge.
            if (wasHigh != null && wasHigh != isHigh) {
                onClockEdge(clockPin, isHigh, pins);
            }
            lastClock.put(clockPin, isHigh);
        }
        applyAsyncInputs(pins);

        return !memory.equals(before);
    }

    /** Copies the memory out, so the browser can send it back next time. */
    public ChipState saveState() {
        return new ChipState(getId(), new LinkedHashMap<>(memory), new HashMap<>(lastClock));
    }

    /**
     * Restores memory saved by {@link #saveState()}. Anything that does not fit this chip
     * (another chip's state, unknown bit names, non-clock pins) is ignored.
     */
    public void loadState(ChipState state) {
        if (state == null || !getId().equals(state.chipId())) {
            return;
        }
        if (state.memory() != null) {
            for (Map.Entry<String, Boolean> bit : state.memory().entrySet()) {
                if (memory.containsKey(bit.getKey()) && bit.getValue() != null) {
                    memory.put(bit.getKey(), bit.getValue());
                }
            }
        }
        if (state.lastClock() != null) {
            for (int clockPin : clockPins) {
                Boolean wasHigh = state.lastClock().get(clockPin);
                if (wasHigh != null) {
                    lastClock.put(clockPin, wasHigh);
                }
            }
        }
    }
}
