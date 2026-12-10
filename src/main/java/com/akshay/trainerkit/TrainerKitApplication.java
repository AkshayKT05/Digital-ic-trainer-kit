package com.akshay.trainerkit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point. Starts the embedded web server on http://localhost:8080.
 *
 * <p>Spring Boot serves the board (index.html, style.css, app.js) from
 * {@code src/main/resources/static/} and the REST API from
 * {@link com.akshay.trainerkit.api.SimulationController}.
 */
@SpringBootApplication
public class TrainerKitApplication {

    public static void main(String[] args) {
        SpringApplication.run(TrainerKitApplication.class, args);
    }
}
