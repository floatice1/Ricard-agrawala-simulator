package edu.pswk.ricart.integration;

import edu.pswk.ricart.application.SimulationOrchestrator;
import edu.pswk.ricart.application.dto.SimulationConfigCommand;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.infrastructure.persistence.UserCredentials;
import edu.pswk.ricart.infrastructure.persistence.UserCredentialsRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test that loads the full Spring application context and
 * exercises the core simulation and admin-initialisation flows without
 * starting a real gRPC simulation.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public class SimulationContextTest {

    @Autowired
    private SimulationOrchestrator simulationOrchestrator;

    @Autowired
    private UserCredentialsRepository userCredentialsRepository;

    @Test
    @DisplayName("currentSnapshot returns empty snapshot when no simulation is running")
    public void currentSnapshot_returnsEmptyWhenIdle() {
        final SimulationSnapshot snapshot = simulationOrchestrator.currentSnapshot();
        assertNotNull(snapshot);
        assertTrue(snapshot.nodes().isEmpty());
    }

    @Test
    @DisplayName("configure does not throw with valid timing parameters")
    public void configure_acceptsValidParameters() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                simulationOrchestrator.configure(new SimulationConfigCommand(2000L, 60000L)));
    }

    @Test
    @DisplayName("reset does not throw when no simulation is running")
    public void reset_doesNotThrowWhenIdle() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                simulationOrchestrator.reset());
    }

    @Test
    @DisplayName("AdminAccountInitializer seeds admin user at startup")
    public void adminAccountInitializer_seedsAdmin() {
        final Optional<UserCredentials> admin = userCredentialsRepository.findByUsername("admin");
        assertTrue(admin.isPresent());
        assertEquals("ADMIN", admin.get().getRole());
        assertTrue(admin.get().isEmailVerified());
    }
}
