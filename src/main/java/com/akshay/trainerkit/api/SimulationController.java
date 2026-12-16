package com.akshay.trainerkit.api;

import com.akshay.trainerkit.api.dto.ChipInfo;
import com.akshay.trainerkit.api.dto.SimulateRequest;
import com.akshay.trainerkit.api.dto.SimulateResponse;
import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.ChipLibrary;
import com.akshay.trainerkit.engine.SimulationResult;
import com.akshay.trainerkit.engine.Simulator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * REST API used by the browser. It is a thin layer: it converts JSON to plain Java
 * and hands the real work to the engine, which knows nothing about Spring.
 */
@RestController
@RequestMapping("/api")
public class SimulationController {

    private final ChipLibrary library = ChipLibrary.standard();
    private final Simulator simulator = new Simulator(library);

    /** Lists every IC, for the socket dropdowns. */
    @GetMapping("/chips")
    public List<ChipInfo> listChips() {
        List<ChipInfo> result = new ArrayList<>();
        for (Chip chip : library.listAll()) {
            result.add(new ChipInfo(chip.getId(), chip.getName(), chip.getPinCount(),
                    chip.getVccPin(), chip.getGndPin(), chip.getPinLabels(),
                    new ArrayList<>(new TreeSet<>(chip.getOutputPins()))));
        }
        return result;
    }

    /** Simulates the board the browser sends and returns every terminal's level. */
    @PostMapping("/simulate")
    public SimulateResponse simulate(@RequestBody SimulateRequest request) {
        SimulationResult result = simulator.simulate(
                request.sockets(), request.switches(), request.wires(),
                request.chipState(), request.chipOutputs(), request.clocks());
        return new SimulateResponse(result.levels(), result.warnings(),
                result.chipState(), result.chipOutputs());
    }
}
