package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.ChipState;
import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7474Test {

    // Flip-flop 1: CLR̅ 1, D 2, CLK 3, PR̅ 4, Q 5, Q̅ 6
    @Test
    void storesDOnRisingEdgeOnly() {
        IC7474 chip = new IC7474();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        ChipTestSupport.setClock(chip, pins, 3, Level.LOW);

        pins[2] = Level.HIGH;                                 // D = 1, no edge yet
        assertEquals(Level.LOW, chip.evaluate(pins).get(5));

        ChipTestSupport.setClock(chip, pins, 3, Level.HIGH);  // rising edge
        assertEquals(Level.HIGH, chip.evaluate(pins).get(5));
        assertEquals(Level.LOW, chip.evaluate(pins).get(6));

        pins[2] = Level.LOW;                                  // D changes, clock stays HIGH
        chip.update(pins);
        assertEquals(Level.HIGH, chip.evaluate(pins).get(5), "D must not pass while clock is steady");

        ChipTestSupport.setClock(chip, pins, 3, Level.LOW);   // falling edge is ignored
        assertEquals(Level.HIGH, chip.evaluate(pins).get(5));

        ChipTestSupport.setClock(chip, pins, 3, Level.HIGH);  // next rising edge stores D = 0
        assertEquals(Level.LOW, chip.evaluate(pins).get(5));
    }

    @Test
    void theTwoFlipFlopsAreIndependent() {
        IC7474 chip = new IC7474();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        ChipTestSupport.setClock(chip, pins, 11, Level.LOW);
        pins[12] = Level.HIGH;                                // D2 = 1
        ChipTestSupport.setClock(chip, pins, 11, Level.HIGH);

        Map<Integer, Level> out = chip.evaluate(pins);
        assertEquals(Level.HIGH, out.get(9));  // Q2
        assertEquals(Level.LOW, out.get(8));   // Q̅2
        assertEquals(Level.LOW, out.get(5));   // Q1 untouched
    }

    @Test
    void presetAndClearWorkWithoutClock() {
        IC7474 chip = new IC7474();
        Level[] pins = ChipTestSupport.floatingPins(chip);

        pins[4] = Level.LOW;                                  // PR̅ active
        chip.update(pins);
        pins[4] = Level.HIGH;
        chip.update(pins);
        assertEquals(Level.HIGH, chip.evaluate(pins).get(5), "preset must be remembered");

        pins[1] = Level.LOW;                                  // CLR̅ active
        chip.update(pins);
        assertEquals(Level.LOW, chip.evaluate(pins).get(5));

        pins[4] = Level.LOW;                                  // both active: both outputs HIGH
        Map<Integer, Level> out = chip.evaluate(pins);
        assertEquals(Level.HIGH, out.get(5));
        assertEquals(Level.HIGH, out.get(6));
    }

    @Test
    void stateSurvivesSaveAndLoad() {
        IC7474 chip = new IC7474();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        ChipTestSupport.setClock(chip, pins, 3, Level.LOW);
        pins[2] = Level.HIGH;
        ChipTestSupport.setClock(chip, pins, 3, Level.HIGH);
        ChipState saved = chip.saveState();

        IC7474 copy = new IC7474();
        copy.loadState(saved);
        assertEquals(Level.HIGH, copy.evaluate(pins).get(5));

        // The copy also remembers the clock was HIGH, so HIGH again is not an edge.
        pins[2] = Level.LOW;
        copy.update(pins);
        assertEquals(Level.HIGH, copy.evaluate(pins).get(5));

        // State saved by a different chip type is ignored.
        IC7474 other = new IC7474();
        other.loadState(new ChipState("7476", Map.of("Q1", true), Map.of()));
        assertEquals(Level.LOW, other.evaluate(pins).get(5));
    }
}
