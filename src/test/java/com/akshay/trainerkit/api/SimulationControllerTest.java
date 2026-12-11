package com.akshay.trainerkit.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks the JSON shape of the two endpoints (the engine itself is tested elsewhere). */
@WebMvcTest(SimulationController.class)
class SimulationControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void listsChips() throws Exception {
        mvc.perform(get("/api/chips"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("7400"))
                .andExpect(jsonPath("$[0].pinCount").value(14))
                .andExpect(jsonPath("$[0].vccPin").value(14))
                .andExpect(jsonPath("$[0].gndPin").value(7))
                .andExpect(jsonPath("$[0].pinLabels[0]").value("1A"))
                .andExpect(jsonPath("$[0].pinLabels[2]").value("1Y"))
                .andExpect(jsonPath("$[0].pinLabels[13]").value("VCC"))
                .andExpect(jsonPath("$[0].outputPins[0]").value(3))
                .andExpect(jsonPath("$[0].outputPins[3]").value(11));
    }

    @Test
    void simulatesAPoweredAndGate() throws Exception {
        String body = """
                {
                  "sockets": {"S1": "7408", "S2": null, "S3": null, "S4": null},
                  "switches": [true, true],
                  "wires": [["S1.P14", "S1.VCC"], ["S1.P7", "S1.GND"],
                            ["IN1", "S1.P1"], ["IN2", "S1.P2"], ["S1.P3", "OUT1"]]
                }
                """;
        mvc.perform(post("/api/simulate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.levels.OUT1").value("HIGH"))
                .andExpect(jsonPath("$.levels['S1.P3']").value("HIGH"))
                .andExpect(jsonPath("$.warnings").isEmpty());
    }

    @Test
    void returnsFlipFlopMemoryAndAcceptsItBack() throws Exception {
        // D1 = 1 and the clock is HIGH, and the saved state says the clock was LOW:
        // that is a rising edge, so Q1 must become 1.
        String body = """
                {
                  "sockets": {"S1": "7474"},
                  "switches": [true, true],
                  "wires": [["S1.P14", "S1.VCC"], ["S1.P7", "S1.GND"],
                            ["IN1", "S1.P2"], ["IN2", "S1.P3"], ["S1.P5", "OUT1"]],
                  "chipState": {"S1": {"chipId": "7474",
                                       "memory": {"Q1": false, "Q2": false},
                                       "lastClock": {"3": false, "11": true}}}
                }
                """;
        mvc.perform(post("/api/simulate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.levels.OUT1").value("HIGH"))
                .andExpect(jsonPath("$.chipState.S1.chipId").value("7474"))
                .andExpect(jsonPath("$.chipState.S1.memory.Q1").value(true))
                .andExpect(jsonPath("$.chipState.S1.lastClock['3']").value(true));
    }

    @Test
    void returnsChipOutputsAndStartsFromThem() throws Exception {
        // A NAND SR latch holding Q = 1 (S̄ = R̄ = 1). The saved chipOutputs say Q (pin 3)
        // was HIGH, so the latch must keep Q = 1 instead of starting over.
        String body = """
                {
                  "sockets": {"S1": "7400"},
                  "switches": [true, true],
                  "wires": [["S1.P14", "S1.VCC"], ["S1.P7", "S1.GND"],
                            ["IN1", "S1.P1"], ["IN2", "S1.P5"],
                            ["S1.P3", "S1.P4"], ["S1.P6", "S1.P2"], ["S1.P3", "OUT1"]],
                  "chipOutputs": {"S1.P3": "HIGH", "S1.P6": "LOW"}
                }
                """;
        mvc.perform(post("/api/simulate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.levels.OUT1").value("HIGH"))
                .andExpect(jsonPath("$.chipOutputs['S1.P3']").value("HIGH"))
                .andExpect(jsonPath("$.chipOutputs['S1.P6']").value("LOW"))
                .andExpect(jsonPath("$.warnings").isEmpty());
    }
}
