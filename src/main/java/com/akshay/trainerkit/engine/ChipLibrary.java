package com.akshay.trainerkit.engine;

import com.akshay.trainerkit.engine.chips.IC7400;
import com.akshay.trainerkit.engine.chips.IC7402;
import com.akshay.trainerkit.engine.chips.IC7404;
import com.akshay.trainerkit.engine.chips.IC7408;
import com.akshay.trainerkit.engine.chips.IC7432;
import com.akshay.trainerkit.engine.chips.IC7474;
import com.akshay.trainerkit.engine.chips.IC7476;
import com.akshay.trainerkit.engine.chips.IC7483;
import com.akshay.trainerkit.engine.chips.IC7486;
import com.akshay.trainerkit.engine.chips.IC7490;
import com.akshay.trainerkit.engine.chips.IC7493;
import com.akshay.trainerkit.engine.chips.IC7495;
import com.akshay.trainerkit.engine.chips.IC74138;
import com.akshay.trainerkit.engine.chips.IC74139;
import com.akshay.trainerkit.engine.chips.IC74151;
import com.akshay.trainerkit.engine.chips.IC74153;
import com.akshay.trainerkit.engine.chips.IC74194;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Registry of every IC the simulator knows, keyed by part number ("7408").
 *
 * <p>We store a <em>factory</em> ({@code Supplier<Chip>}, e.g. {@code IC7408::new}) rather
 * than one shared chip object, so each socket gets its own instance. That will matter
 * once chips keep internal state (flip-flops, counters).
 *
 * <p>To add a new IC: write its class in {@code engine/chips}, add one line to
 * {@link #standard()}, and add a truth-table test.
 */
public class ChipLibrary {

    // LinkedHashMap keeps insertion order, so the dropdown lists chips in a stable order.
    private final Map<String, Supplier<Chip>> factories = new LinkedHashMap<>();

    /** Creates the library with all the ICs that are implemented so far. */
    public static ChipLibrary standard() {
        ChipLibrary library = new ChipLibrary();
        library.register(IC7400::new);
        library.register(IC7402::new);
        library.register(IC7404::new);
        library.register(IC7408::new);
        library.register(IC7432::new);
        library.register(IC7486::new);
        // Arithmetic
        library.register(IC7483::new);
        // Multiplexers and decoders
        library.register(IC74151::new);
        library.register(IC74153::new);
        library.register(IC74138::new);
        library.register(IC74139::new);
        // Flip-flops (sequential: they remember, see SequentialChip)
        library.register(IC7474::new);
        library.register(IC7476::new);
        // Shift registers
        library.register(IC7495::new);
        library.register(IC74194::new);
        // Counters
        library.register(IC7490::new);
        library.register(IC7493::new);
        return library;
    }

    /** Adds a chip type. Its id is read from a sample instance. */
    public void register(Supplier<Chip> factory) {
        String id = factory.get().getId();
        factories.put(id, factory);
    }

    /** Returns true if a chip with this id exists. */
    public boolean contains(String id) {
        return factories.containsKey(id);
    }

    /**
     * Creates a new chip instance.
     *
     * @throws IllegalArgumentException if the id is unknown
     */
    public Chip create(String id) {
        Supplier<Chip> factory = factories.get(id);
        if (factory == null) {
            throw new IllegalArgumentException("Unknown chip: " + id);
        }
        return factory.get();
    }

    /** One sample instance of every chip, for listing in the UI. */
    public List<Chip> listAll() {
        List<Chip> chips = new ArrayList<>();
        for (Supplier<Chip> factory : factories.values()) {
            chips.add(factory.get());
        }
        return chips;
    }
}
