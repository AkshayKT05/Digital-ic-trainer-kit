package com.akshay.trainerkit.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Checks that every IC in the library has a sensible pin diagram. */
class ChipLibraryTest {

    @Test
    void everyChipHasOneLabelPerPinWithPowerInTheRightPlace() {
        for (Chip chip : ChipLibrary.standard().listAll()) {
            String id = chip.getId();
            List<String> labels = chip.getPinLabels();

            assertEquals(chip.getPinCount(), labels.size(), id + ": one label per pin");
            for (int pin = 1; pin <= chip.getPinCount(); pin++) {
                String label = labels.get(pin - 1);
                assertNotNull(label, id + " pin " + pin + " has no label");
                assertFalse(label.isBlank(), id + " pin " + pin + " has a blank label");

                // "VCC" and "GND" must be exactly on the power pins, and nowhere else.
                boolean isVcc = pin == chip.getVccPin();
                boolean isGnd = pin == chip.getGndPin();
                assertEquals(isVcc, label.equals("VCC"), id + " pin " + pin + " VCC label");
                assertEquals(isGnd, label.equals("GND"), id + " pin " + pin + " GND label");
            }
        }
    }
}
