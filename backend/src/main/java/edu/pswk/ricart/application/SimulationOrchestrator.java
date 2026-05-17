package edu.pswk.ricart.application;

import edu.pswk.ricart.application.dto.FaultInjectionCommand;
import edu.pswk.ricart.application.dto.SimulationConfigCommand;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.application.dto.StartSimulationCommand;

/**
 * Application-level interface for managing the Ricart-Agrawala simulation
 * lifecycle. Implementations coordinate node creation, the gRPC transport
 * layer, and fault injection while the REST controllers remain thin.
 */
public interface SimulationOrchestrator {

    /**
     * Returns the current observable state of the simulation.
     *
     * @return snapshot of nodes and in-flight messages
     */
    SimulationSnapshot currentSnapshot();

    /**
     * Starts a new simulation, replacing any previously running one.
     *
     * @param command command carrying the desired node count
     */
    void startSimulation(StartSimulationCommand command);

    /**
     * Triggers the REQUEST phase of the algorithm for the given node.
     *
     * @param nodeId identifier of the node that wants to enter the critical section
     */
    void requestCriticalSection(String nodeId);

    /**
     * Resets the simulation, stopping all nodes and clearing state.
     */
    void reset();

    /**
     * Injects a fault into a specific node.
     *
     * @param command command carrying the node identifier and fault type
     */
    void injectFault(FaultInjectionCommand command);

    /**
     * Updates runtime simulation parameters such as the CS hold duration.
     *
     * @param command command carrying the new configuration values
     */
    void configure(SimulationConfigCommand command);

    /**
     * Recovers a previously faulted node, resetting it to RELEASED state.
     *
     * @param nodeId identifier of the node to recover
     */
    void recoverNode(String nodeId);
}
