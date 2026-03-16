package edu.pswk.ricart;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot entry point for the Ricart-Agrawala simulator backend.
 * <p>
 * This class exists to provide a single, discoverable main method for the
 * {@code spring-boot-maven-plugin} and to enable component scanning for the
 * {@code edu.pswk.ricart} package hierarchy.
 * </p>
 */
@SpringBootApplication
public class RicartAgrawalaBackendApplication {

    /**
     * Starts the Spring Boot application.
     *
     * @param args command line arguments
     */
    public static void main(final String[] args) {
        SpringApplication.run(RicartAgrawalaBackendApplication.class, args);
    }
}

