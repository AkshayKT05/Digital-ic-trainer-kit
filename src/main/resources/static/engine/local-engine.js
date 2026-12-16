// =====================================================================
// local-engine.js: port of SimulationController.java
//
// The server's REST controller turns JSON into Java calls and back. Here there is no
// network: app.js calls these two functions directly, and they return exactly the same
// shapes as GET /api/chips and POST /api/simulate. So app.js cannot tell (and does not
// need to know) which engine answered.
// =====================================================================

import { ChipLibrary } from './chip-library.js';
import { Simulator } from './simulator.js';
import { sortedPins } from './wiring-check.js';

const library = ChipLibrary.standard();
const simulator = new Simulator(library);

/** Same as GET /api/chips: every IC, for the socket dropdowns and the pin diagram. */
export function listChips() {
  return library.listAll().map((chip) => ({
    id: chip.getId(),
    name: chip.getName(),
    pinCount: chip.getPinCount(),
    vccPin: chip.getVccPin(),
    gndPin: chip.getGndPin(),
    pinLabels: chip.getPinLabels(),
    outputPins: sortedPins(chip.getOutputPins()),
  }));
}

/**
 * Same as POST /api/simulate.
 * @param request { sockets, switches, wires, chipState?, chipOutputs?, clocks? }
 * @returns { levels, warnings, chipState, chipOutputs }
 */
export function simulate(request) {
  return simulator.simulate(request.sockets, request.switches, request.wires,
    request.chipState, request.chipOutputs, request.clocks);
}
