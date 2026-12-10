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
                .andExpect(jsonPath("$[0].gndPin").value(7));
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
}
