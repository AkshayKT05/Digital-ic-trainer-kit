package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 74151: 8-to-1 line multiplexer (data selector).
 *
 * <p>The select inputs C B A form a number 0..7 (C is worth 4, B 2, A 1) that picks one of
 * the data inputs D0..D7. Y shows the chosen input and W shows its complement.
 * The strobe G̅ is active LOW: when G̅ is HIGH the chip is disabled, Y = 0 and W = 1.
 *
 * <p>Pinout (SN74151A datasheet), Vcc = 16, GND = 8:
 * <pre>
 *   1 D3    2 D2    3 D1    4 D0    5 Y     6 W     7 G̅     8 GND
 *   9 C    10 B    11 A    12 D7   13 D6   14 D5   15 D4   16 Vcc
 * </pre>
 */
public class IC74151 extends Chip {

    /** DATA_PINS[n] is the pin of input Dn. */
    private static final int[] DATA_PINS = {4, 3, 2, 1, 15, 14, 13, 12};
    private static final int SELECT_A = 11;
    private static final int SELECT_B = 10;
    private static final int SELECT_C = 9;
    private static final int STROBE = 7;
    private static final int OUTPUT_Y = 5;
    private static final int OUTPUT_W = 6;

    public IC74151() {
        super("74151", "8-to-1 multiplexer", 16, 16, 8);
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(OUTPUT_Y, OUTPUT_W);
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        boolean disabled = pins[STROBE].readsAsHighTtl(); // active LOW: HIGH means "off"

        boolean y;
        if (disabled) {
            y = false;
        } else {
            int select = 0;
            if (pins[SELECT_A].readsAsHighTtl()) {
                select += 1;
            }
            if (pins[SELECT_B].readsAsHighTtl()) {
                select += 2;
            }
            if (pins[SELECT_C].readsAsHighTtl()) {
                select += 4;
            }
            y = pins[DATA_PINS[select]].readsAsHighTtl();
        }

        Map<Integer, Level> outputs = new HashMap<>();
        outputs.put(OUTPUT_Y, Level.of(y));
        outputs.put(OUTPUT_W, Level.of(!y));
        return outputs;
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "D3", "D2", "D1", "D0", "Y", "W", "/G", "GND",            // pins 1-8
            "C", "B", "A", "D7", "D6", "D5", "D4", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
