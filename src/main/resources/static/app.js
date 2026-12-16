// =====================================================================
// Seventy4 — Digital IC Trainer Kit simulator: board UI
//
// The browser owns the board state (chips, switches, wires). After every
// change we ask the simulation engine (see section 5) for the levels and
// colour the board with the answer.
//
// File layout:
//   1. Constants and state
//   2. Small SVG helpers
//   3. Drawing the board (one function per panel, like the real kit)
//   4. Wiring (click-click, Esc, delete by clicking a wire)
//   5. The simulation engine (in the browser, or the Spring Boot server)
//   5b. Clock sources (manual clock, pulse generator, clock generator)
//   6. Toolbar buttons
//   7. Start-up
// =====================================================================

// The JavaScript port of the engine. "as" renames the imports, so they don't clash with
// this file's own simulate() function.
import { listChips as localListChips, simulate as localSimulate } from './engine/local-engine.js';

// ---------- 1. Constants and state ----------

const SVG_NS = 'http://www.w3.org/2000/svg';
const XHTML_NS = 'http://www.w3.org/1999/xhtml';

const SOCKETS = ['S1', 'S2', 'S3', 'S4'];
const SWITCH_COUNT = 16;
const OUTPUT_COUNT = 16;

// Each new wire takes the next colour, like grabbing a different patch cord.
const WIRE_COLOURS = ['#e53935', '#1e88e5', '#fdd835', '#43a047', '#fb8c00', '#8e24aa', '#212121', '#eeeeee'];

// Everything needed to rebuild the board. This is also what Save/Load will store.
const state = {
  sockets: { S1: null, S2: null, S3: null, S4: null }, // socket -> chip id or null
  switches: new Array(SWITCH_COUNT).fill(false),        // index 0 = IN1
  wires: [],                                            // { a: 'IN1', b: 'S1.P1', colour: '#e53935' }
  chipState: {},                                        // socket -> flip-flop memory from the server
  chipOutputs: {},                                      // terminal -> level each chip output drove
                                                        // (lets an SR latch made of gates remember)
  clockGen: { knob: 30, range: 'LOW' },                 // clock generator: knob 0..100, range LOW/HIGH
};

/**
 * Size of the board (the SVG viewBox) in each orientation.
 * Portrait = the photo as it was taken. Landscape = the kit's real upright view
 * (the photo turned 90° anticlockwise, so the printed text reads normally).
 */
const BOARD_SIZES = {
  portrait: { width: 1000, height: 1300 },
  landscape: { width: 1400, height: 875 },
};

let nextColourIndex = 0;
let selectedTerminal = null; // id of the first terminal clicked while making a wire
let selectedSocket = null;   // socket whose IC is shown in the pin diagram
let lastLevels = {};         // levels from the last simulation (to recolour after a redraw)
let orientation = localStorage.getItem('boardOrientation') === 'landscape' ? 'landscape' : 'portrait';
const chipCatalog = new Map(); // chip id -> { id, name, pinCount, vccPin, gndPin, pinLabels, outputPins }

// Things we draw and update later. drawBoard() fills them again after a rotation.
const terminals = new Map(); // id -> { x, y, hole, hit }   (x, y in board coordinates)
const inputLeds = [];        // SVG circles, index 0 = IN1
const outputLeds = [];       // SVG circles, index 0 = OUT1
const clockParts = { leds: {}, buttons: {}, rangeLever: null, knob: null, readout: null }; // see 5b
const switchLevers = [];     // index 0 = switch 1: { lever, onY, offY } (see drawSwitch())
const chipGraphics = {};     // socket -> { group, label }
const socketSelects = {};    // socket -> <select>
const socketPanels = {};     // socket -> panel outline (highlighted when selected)

const board = document.getElementById('board');
const layers = {};           // base, wires, preview, hits (drawn in this order)

// ---------- 2. Small SVG helpers ----------

/** Creates an SVG element with attributes and appends it to parent. */
function svg(tag, attrs, parent) {
  const element = document.createElementNS(SVG_NS, tag);
  for (const [name, value] of Object.entries(attrs)) {
    element.setAttribute(name, value);
  }
  if (parent) {
    parent.appendChild(element);
  }
  return element;
}

/** Draws a text label. */
function label(x, y, content, className, parent = layers.base) {
  const t = svg('text', { x, y, class: `label ${className || ''}` }, parent);
  t.textContent = content;
  return t;
}

/** Draws a white rounded panel outline. "future" panels are dashed (not built yet). */
function panel(x, y, width, height, future = false) {
  return svg('rect', { x, y, width, height, rx: 10, class: future ? 'panel future' : 'panel' }, layers.base);
}

/**
 * Draws one banana-socket terminal and registers it under its id.
 * The hole in the middle is coloured by the simulation result.
 */
function addTerminal(id, x, y, colour) {
  svg('circle', { cx: x, cy: y, r: 14, fill: colour, class: 'terminal-body' }, layers.base);
  const hole = svg('circle', { cx: x, cy: y, r: 6, class: 'terminal-hole level-FLOAT' }, layers.base);

  // A transparent circle in the top layer catches clicks, even when a wire ends on it.
  const hit = svg('circle', { cx: x, cy: y, r: 16, class: 'terminal-hit' }, layers.hits);
  svg('title', {}, hit).textContent = id;
  hit.addEventListener('click', (event) => {
    event.stopPropagation();
    onTerminalClick(id);
  });

  // Remember where it is, so wires can be drawn to it.
  terminals.set(id, { x, y, hole, hit });
}

/**
 * Draws an LED. data-terminal names the terminal it shows (e.g. "OUT1"), which makes the
 * LED easy to find from a test or the browser console:
 * document.querySelector('.led[data-terminal="OUT1"]')
 */
function addLed(x, y, colour, terminal) {
  return svg('circle', { cx: x, cy: y, r: 7, class: `led ${colour}`, 'data-terminal': terminal }, layers.base);
}

// ---------- 3. Drawing the board ----------
// Coordinates are in viewBox units. Each orientation has its own drawing function
// (drawPortraitBoard / drawLandscapeBoard) that decides WHERE each part goes. Both
// use the same small helpers (drawSwitch, addSocketSelect, …) to draw the parts.
// Nothing is drawn rotated, so all text stays upright.

/** Draws (or redraws) the whole board in the current orientation. */
function drawBoard() {
  const { width, height } = BOARD_SIZES[orientation];
  board.setAttribute('viewBox', `0 0 ${width} ${height}`);
  board.replaceChildren();
  terminals.clear();

  layers.base = svg('g', {}, board);
  layers.wires = svg('g', {}, board);
  layers.preview = svg('g', {}, board);
  layers.hits = svg('g', {}, board);

  svg('rect', { x: 5, y: 5, width: width - 10, height: height - 10, rx: 14, class: 'pcb' }, layers.base);

  if (orientation === 'portrait') {
    drawPortraitBoard();
  } else {
    drawLandscapeBoard();
  }
}

// ----- Shared helpers (used by both layouts) -----

/** A dashed panel for parts of the kit that later roadmap steps will build. */
function drawFuturePanel(x, y, width, height, title, note) {
  panel(x, y, width, height, true);
  label(x + width / 2, y + height / 2 - 4, title, 'muted');
  label(x + width / 2, y + height / 2 + 14, `(${note})`, 'small muted');
}

/**
 * One toggle switch centred on (cx, cy): a base plate and a red lever that sits
 * up (ON) or down (OFF). We store the lever's two y positions, so renderSwitch()
 * works in any layout without knowing where the switch was drawn.
 */
function drawSwitch(index, cx, cy) {
  switchLevers[index] = drawToggle(cx, cy, `Switch ${index + 1}`, () => toggleSwitch(index));
}

/**
 * Draws a toggle switch (base plate + lever) and calls onClick when it is clicked.
 * @returns {{lever, onY, offY}} the lever and its two y positions (up = on, down = off)
 */
function drawToggle(cx, cy, title, onClick) {
  const group = svg('g', { class: 'switch' }, layers.base);
  svg('rect', { x: cx - 15, y: cy - 14, width: 30, height: 28, rx: 5, class: 'switch-base' }, group);
  const lever = svg('rect', { x: cx - 6, y: cy + 2, width: 12, height: 20, rx: 5, class: 'switch-lever' }, group);
  svg('title', {}, group).textContent = title;
  group.addEventListener('click', onClick);
  return { lever, onY: cy - 22, offY: cy + 2 };
}

/** A yellow push button (like the kit's manual clock buttons). Returns its group. */
function drawPushButton(cx, cy, title, onPress) {
  const group = svg('g', { class: 'push-button' }, layers.base);
  svg('rect', { x: cx - 15, y: cy - 15, width: 30, height: 30, rx: 4, class: 'push-button-base' }, group);
  svg('circle', { cx, cy, r: 9, class: 'push-button-cap' }, group);
  svg('title', {}, group).textContent = title;
  group.addEventListener('click', (event) => {
    event.stopPropagation(); // pressing a button should not cancel a wire you are making
    onPress();
  });
  return group;
}

/** A tiny pulse symbol: a HIGH pulse (_|‾|_), or the same upside down for a LOW pulse. */
function drawPulseSymbol(x, y, high) {
  const d = high
    ? `M ${x - 9} ${y} h 5 v -8 h 8 v 8 h 5`
    : `M ${x - 9} ${y - 8} h 5 v 8 h 8 v -8 h 5`;
  svg('path', { d, class: 'pulse-symbol' }, layers.base);
}

// ----- The three clock panels (both layouts) -----
// Every position is a fraction of the panel's size, so the same function draws the wide
// portrait panel and the tall landscape one. See section 5b for how they behave.

function drawManualClock(x, y, width, height) {
  panel(x, y, width, height);
  label(x + width / 2, y + 22, 'MANUAL CLOCK');
  clockParts.buttons = {};
  const wide = width > height; // portrait: a wide, short panel; landscape: a tall one
  [['MCLK.H', 'HIGH', true, '#1f5fd1'], ['MCLK.L', 'LOW', false, '#2e9e4f']]
    .forEach(([terminal, text, high, colour], i) => {
      // Wide panel: HIGH and LOW side by side. Tall panel: one above the other.
      // Each one is a label with a pulse symbol, and under it a button and a terminal.
      const centreX = wide ? x + width * (i === 0 ? 0.27 : 0.73) : x + width / 2;
      const rowY = wide ? y + 92 : y + height * (i === 0 ? 0.42 : 0.78);
      const gap = wide ? 26 : width * 0.21; // from the centre to the button / terminal
      label(centreX - 8, rowY - 24, text, 'small');
      drawPulseSymbol(centreX + 24, rowY - 24, high);
      clockParts.buttons[terminal] = drawPushButton(centreX - gap, rowY,
        `Manual clock: one ${text} pulse on ${terminal}`, () => pressManualClock(terminal));
      addTerminal(terminal, centreX + gap, rowY, colour);
    });
}

function drawPulseGenerator(x, y, width, height) {
  panel(x, y, width, height);
  label(x + width / 2, y + 22, 'PULSE GEN.');
  label(x + width / 2, y + 38, `${PULSE_GENERATOR_HZ} Hz`, 'small muted');
  clockParts.leds = {};
  [['PULSE.H', 'HIGH', 0.45, 'red', '#1f5fd1'], ['PULSE.L', 'LOW', 0.8, 'green', '#2e9e4f']]
    .forEach(([terminal, text, rowFraction, ledColour, colour]) => {
      const rowY = y + height * rowFraction;
      label(x + width / 2, rowY - 24, text, 'small');
      clockParts.leds[terminal] = addLed(x + width * 0.28, rowY, ledColour, terminal);
      addTerminal(terminal, x + width * 0.68, rowY, colour);
    });
}

function drawClockGenerator(x, y, width, height) {
  panel(x, y, width, height);
  label(x + width / 2, y + 22, width >= 200 ? 'CLOCK GENERATOR' : 'CLOCK GEN.');

  // Range switch: up = HIGH range, down = LOW range.
  const rowY = y + height * 0.36;
  const switchX = x + width * 0.3;
  label(switchX, rowY - 30, 'HIGH', 'small');
  label(switchX, rowY + 36, 'LOW', 'small');
  clockParts.rangeLever = drawToggle(switchX, rowY, 'Clock generator range: LOW / HIGH', toggleClockGenRange);

  // The output terminal.
  addTerminal('CLK', x + width * 0.72, rowY, '#2e9e4f');
  label(x + width * 0.72, rowY + 32, 'CLK', 'small');

  // Frequency knob: a normal HTML slider inside the SVG (like the socket dropdowns).
  const knobY = y + height * 0.64;
  label(x + width / 2, knobY - 6, 'FREQUENCY', 'small muted');
  const holder = svg('foreignObject', { x: x + 15, y: knobY, width: width - 30, height: 24 }, layers.base);
  const knob = document.createElementNS(XHTML_NS, 'input');
  knob.type = 'range';
  knob.min = '0';
  knob.max = '100';
  knob.className = 'clock-knob';
  knob.title = 'Clock generator frequency';
  knob.addEventListener('input', () => setClockGenKnob(Number(knob.value)));
  holder.appendChild(knob);
  clockParts.knob = knob;
  clockParts.readout = label(x + width / 2, knobY + 42, '', 'title');
}

/** A power terminal with its name written under it. */
function drawPowerTerminal(id, x, y, text) {
  addTerminal(id, x, y, id.endsWith('GND') ? '#222' : '#d32f2f');
  label(x, y + 32, text, 'small');
}

/**
 * Makes the (still empty) group for the chip in a socket. It is hidden while the socket
 * is empty, and clicking it shows the chip in the pin diagram. The caller draws the chip
 * body into the group, then registers it with chipGraphics[socket] = { group, label }.
 */
function makeChipGroup(socket) {
  const group = svg('g', { visibility: 'hidden' }, layers.base);
  svg('title', {}, group).textContent = 'Click to show the pin diagram';
  group.addEventListener('click', (event) => {
    event.stopPropagation(); // don't let the board's click handler run too
    selectSocket(socket);
  });
  return group;
}

/**
 * The dropdown to choose a socket's IC. foreignObject lets us put a normal HTML <select>
 * inside the SVG, and it scales together with the board.
 */
function addSocketSelect(socket, x, y, width) {
  const holder = svg('foreignObject', { x, y, width, height: 30 }, layers.base);
  const select = document.createElementNS(XHTML_NS, 'select');
  select.className = 'socket-select';
  select.addEventListener('change', () => {
    rememberForUndo();
    state.sockets[socket] = select.value || null;
    forgetChipMemory(socket); // a new chip starts with empty memory
    updateChipGraphic(socket);
    selectSocket(socket);
    simulate();
  });
  select.addEventListener('focus', () => selectSocket(socket));
  holder.appendChild(select);
  socketSelects[socket] = select;
}

/** Sockets S2 and S3 are yellow on the real kit, S1 and S4 blue. */
function socketColour(index) {
  return index === 1 || index === 2 ? '#f2c500' : '#1f5fd1';
}

/** Forgets the flip-flop memory and the last output levels of the chip in a socket. */
function forgetChipMemory(socket) {
  delete state.chipState[socket];
  for (const terminal of Object.keys(state.chipOutputs)) {
    if (terminal.startsWith(`${socket}.`)) {
      delete state.chipOutputs[terminal];
    }
  }
}

function drawSevenSegmentPlaceholder(x, y, width, height) {
  panel(x, y, width, height, true);
  const cx = x + width / 2;
  label(cx, y + 25, '7 SEGMENT', 'small muted');
  label(cx, y + 40, 'DISPLAY', 'small muted');
  // Two dim "8" digits as a preview of roadmap step 4.
  for (const digitX of [cx - 45, cx + 5]) {
    svg('rect', { x: digitX, y: y + 70, width: 40, height: 64, rx: 3, fill: '#333' }, layers.base);
    label(digitX + 20, y + 116, '8', 'title muted');
  }
  label(cx, y + 170, '(phase 4)', 'small muted');
}

function drawTitlePanel(x, y, width, height) {
  panel(x, y, width, height);
  const cx = x + width / 2;
  const middle = y + height / 2;
  // The app's name, then what it is (the words printed on the real kit).
  label(cx, middle - 30, 'SEVENTY4', 'title app-name');
  ['DIGITAL IC', 'TRAINER KIT'].forEach((words, i) => {
    label(cx, middle + 2 + i * 18, words, 'small');
  });
  label(cx, middle + 50, 'simulator', 'small muted');
}

// ----- Portrait layout (1000 x 1300): the photo as it was taken -----

function drawPortraitBoard() {
  // Left column
  drawManualClock(20, 20, 230, 140);
  drawPortraitInputs();
  drawClockGenerator(20, 1060, 230, 220);

  // The four IC sockets, one under the other
  SOCKETS.forEach((socket, index) => drawSocket(socket, index));

  // Right side
  drawPulseGenerator(715, 20, 140, 230);
  drawPortraitPowerSupply();
  drawFuturePanel(715, 260, 140, 740, 'BREADBOARD', 'not in v1');
  drawPortraitOutputs();
  drawSevenSegmentPlaceholder(715, 1010, 140, 270);
  drawTitlePanel(865, 1010, 115, 270);
}

/** DIGITAL INPUT: 16 rows, each: number, switch, terminal, LED. */
function drawPortraitInputs() {
  panel(20, 170, 230, 880);
  label(135, 195, 'DIGITAL INPUT', 'title');

  for (let i = 0; i < SWITCH_COUNT; i++) {
    const y = 230 + i * 51;
    label(38, y + 4, String(i + 1), 'small');
    drawSwitch(i, 80, y);
    addTerminal(`IN${i + 1}`, 145, y, '#2e9e4f');
    inputLeds[i] = addLed(205, y, 'green', `IN${i + 1}`);
  }
}

/**
 * One IC socket block, as in the photo: the top row is numbered 8..1 (left to right),
 * the bottom row 9..16, so the pins go round anticlockwise. GND on the left, +5V on the right.
 */
function drawSocket(socket, index) {
  const top = 20 + index * 315;
  const colour = socketColour(index);
  socketPanels[socket] = panel(265, top, 435, 305);

  for (let j = 0; j < 8; j++) {
    const x = 300 + j * 52;
    const topPin = 8 - j;    // 8, 7, ..., 1
    const bottomPin = 9 + j; // 9, 10, ..., 16
    label(x, top + 22, String(topPin), 'small');
    addTerminal(`${socket}.P${topPin}`, x, top + 45, colour);
    addTerminal(`${socket}.P${bottomPin}`, x, top + 262, colour);
    label(x, top + 293, String(bottomPin), 'small');
  }

  addTerminal(`${socket}.GND`, 305, top + 140, '#222');
  label(305, top + 172, 'GND', 'small');
  addTerminal(`${socket}.VCC`, 660, top + 140, '#d32f2f');
  label(660, top + 172, '+5V', 'small');

  label(482, top + 95, socket, 'title');

  // The ZIF socket with two rows of holes.
  svg('rect', { x: 402, y: top + 105, width: 160, height: 70, rx: 4, class: 'zif' }, layers.base);
  for (let h = 0; h < 8; h++) {
    svg('rect', { x: 413 + h * 18, y: top + 112, width: 8, height: 8, class: 'zif-hole' }, layers.base);
    svg('rect', { x: 413 + h * 18, y: top + 160, width: 8, height: 8, class: 'zif-hole' }, layers.base);
  }

  // The chip, lying on its side. The notch is on the pin-1 side (right).
  const group = makeChipGroup(socket);
  svg('rect', { x: 408, y: top + 115, width: 148, height: 50, rx: 3, class: 'chip-body' }, group);
  svg('circle', { cx: 556, cy: top + 140, r: 8, fill: '#7fd3c8' }, group);
  svg('circle', { cx: 540, cy: top + 124, r: 3, fill: '#888' }, group); // pin-1 dot
  const chipLabel = svg('text', { x: 478, y: top + 146, class: 'chip-label' }, group);
  chipGraphics[socket] = { group, label: chipLabel };

  addSocketSelect(socket, 412, top + 185, 140);
}

function drawPortraitPowerSupply() {
  panel(865, 20, 115, 230);
  label(922, 45, 'FIXED POWER', 'small');
  label(922, 60, 'SUPPLY', 'small');
  drawPowerTerminal('VCC', 922, 105, '+5V');
  drawPowerTerminal('GND', 922, 185, 'GND');
}

/** DIGITAL O/P: 16 rows, each: number, terminal, LED. */
function drawPortraitOutputs() {
  panel(865, 260, 115, 740);
  label(922, 285, 'DIGITAL O/P', 'title');
  for (let i = 0; i < OUTPUT_COUNT; i++) {
    const y = 318 + i * 42.5;
    label(880, y + 4, String(i + 1), 'small');
    addTerminal(`OUT${i + 1}`, 915, y, '#c62828');
    outputLeds[i] = addLed(956, y, 'red', `OUT${i + 1}`);
  }
}

// ----- Landscape layout (1400 x 875): the kit's upright view -----
// The photo turned 90° anticlockwise: outputs along the top, inputs along the bottom,
// S1..S4 side by side in the middle, each socket standing upright (notch at the top).
//
//   x:   20 ... 150 | 162 ...................................... 1238 | 1250 ... 1380
//   y  20..185      | power    | DIGITAL O/P (16 columns)              | title
//   y 197..632      | pulse /  | S1 | S2 | S3 | S4  (upright sockets)  | 7-segment /
//   y 644..854      | manual   | DIGITAL INPUT (16 columns)            | clock gen.
//                   | clock    |                                       |

const LANDSCAPE_CENTRE_X = 700;     // the input and output rows are centred on this
const LANDSCAPE_COLUMN_STEP = 64;   // distance between two input (or output) columns

/** x of input/output column i (0 = IN1 / OUT1, on the left). */
function landscapeColumnX(i) {
  return LANDSCAPE_CENTRE_X + (i - 7.5) * LANDSCAPE_COLUMN_STEP;
}

function drawLandscapeBoard() {
  // Top row
  drawLandscapePowerSupply(20, 20);
  drawLandscapeOutputs(162, 20);
  drawTitlePanel(1250, 20, 130, 165);

  // Left column
  drawPulseGenerator(20, 197, 130, 323);
  drawManualClock(20, 532, 130, 322);

  // The four sockets side by side
  SOCKETS.forEach((socket, index) => drawUprightSocket(socket, index, 162 + index * 272, 197));

  // Right column
  drawSevenSegmentPlaceholder(1250, 197, 130, 323);
  drawClockGenerator(1250, 532, 130, 322);

  // Bottom row
  drawLandscapeInputs(162, 644);
}

function drawLandscapePowerSupply(x, y) {
  panel(x, y, 130, 165);
  label(x + 65, y + 22, 'FIXED POWER', 'small');
  label(x + 65, y + 36, 'SUPPLY', 'small');
  drawPowerTerminal('VCC', x + 35, y + 85, '+5V');
  drawPowerTerminal('GND', x + 95, y + 85, 'GND');
}

/** DIGITAL O/P along the top. Each column, from the top: LED, terminal, number. */
function drawLandscapeOutputs(x, y) {
  panel(x, y, 1076, 165);
  label(LANDSCAPE_CENTRE_X, y + 22, 'DIGITAL O/P', 'title');
  for (let i = 0; i < OUTPUT_COUNT; i++) {
    const cx = landscapeColumnX(i);
    outputLeds[i] = addLed(cx, y + 50, 'red', `OUT${i + 1}`);
    addTerminal(`OUT${i + 1}`, cx, y + 92, '#c62828');
    label(cx, y + 135, String(i + 1), 'small');
  }
}

/** DIGITAL INPUT along the bottom. Each column, from the top: LED, terminal, switch, number. */
function drawLandscapeInputs(x, y) {
  panel(x, y, 1076, 210);
  label(LANDSCAPE_CENTRE_X, y + 22, 'DIGITAL INPUT', 'title');
  for (let i = 0; i < SWITCH_COUNT; i++) {
    const cx = landscapeColumnX(i);
    inputLeds[i] = addLed(cx, y + 46, 'green', `IN${i + 1}`);
    addTerminal(`IN${i + 1}`, cx, y + 84, '#2e9e4f');
    drawSwitch(i, cx, y + 146);
    label(cx, y + 196, String(i + 1), 'small');
  }
}

/**
 * One IC socket standing upright, like a chip in a datasheet ("portrait IC"): this is the
 * portrait socket turned anticlockwise. Notch and +5V at the top, GND at the bottom,
 * pins 1..8 down the left column and 16..9 down the right column (pin 9 bottom right).
 * Pin numbers are written outside the columns. The panel is 260 wide and 435 high.
 */
function drawUprightSocket(socket, index, x, y) {
  const colour = socketColour(index);
  const cx = x + 130; // middle of the panel
  socketPanels[socket] = panel(x, y, 260, 435);

  // Row r (0 = top) is 52 units below the row above it.
  const rowY = (r) => y + 36 + r * 52;
  for (let r = 0; r < 8; r++) {
    const leftPin = r + 1;   // 1, 2, ..., 8   (top to bottom)
    const rightPin = 16 - r; // 16, 15, ..., 9 (top to bottom)
    label(x + 14, rowY(r) + 4, String(leftPin), 'small');
    addTerminal(`${socket}.P${leftPin}`, x + 40, rowY(r), colour);
    addTerminal(`${socket}.P${rightPin}`, x + 220, rowY(r), colour);
    label(x + 248, rowY(r) + 4, String(rightPin), 'small');
  }

  // +5V at the top (level with pin 1), GND at the bottom (level with pin 8).
  addTerminal(`${socket}.VCC`, cx, rowY(0), '#d32f2f');
  label(cx, rowY(0) + 32, '+5V', 'small');
  addTerminal(`${socket}.GND`, cx, rowY(7), '#222');
  label(cx, rowY(7) - 24, 'GND', 'small');

  // The ZIF socket, standing up, with two columns of holes.
  const zifX = cx - 35;
  const zifY = y + 85;
  svg('rect', { x: zifX, y: zifY, width: 70, height: 160, rx: 4, class: 'zif' }, layers.base);
  for (let h = 0; h < 8; h++) {
    svg('rect', { x: zifX + 7, y: zifY + 11 + h * 18, width: 8, height: 8, class: 'zif-hole' }, layers.base);
    svg('rect', { x: zifX + 55, y: zifY + 11 + h * 18, width: 8, height: 8, class: 'zif-hole' }, layers.base);
  }

  // The chip, standing up: notch at the top, pin-1 dot at the top left.
  const group = makeChipGroup(socket);
  svg('rect', { x: cx - 30, y: zifY + 5, width: 60, height: 150, rx: 3, class: 'chip-body' }, group);
  svg('circle', { cx, cy: zifY + 5, r: 8, fill: '#7fd3c8' }, group);
  svg('circle', { cx: cx - 21, cy: zifY + 19, r: 3, fill: '#888' }, group); // pin-1 dot
  const chipLabel = svg('text', { x: cx, y: zifY + 86, class: 'chip-label' }, group);
  chipGraphics[socket] = { group, label: chipLabel };

  addSocketSelect(socket, cx - 70, y + 258, 140);
  label(cx, y + 318, socket, 'title');
}

// ---------- Updating drawn parts ----------

function toggleSwitch(index) {
  rememberForUndo();
  state.switches[index] = !state.switches[index];
  renderSwitch(index);
  simulate();
}

function renderSwitch(index) {
  // drawSwitch() remembered where the lever goes for ON (up) and OFF (down).
  const { lever, onY, offY } = switchLevers[index];
  lever.setAttribute('y', state.switches[index] ? onY : offY);
}

function updateChipGraphic(socket) {
  const chipId = state.sockets[socket];
  const graphic = chipGraphics[socket];
  graphic.group.setAttribute('visibility', chipId ? 'visible' : 'hidden');
  graphic.label.textContent = chipId || '';
}

/** Makes a socket "selected": its outline is highlighted and its IC goes in the pin diagram. */
function selectSocket(socket) {
  selectedSocket = socket;
  highlightSelectedSocket();
  renderPinDiagram();
}

function highlightSelectedSocket() {
  for (const socket of SOCKETS) {
    socketPanels[socket].classList.toggle('selected', socket === selectedSocket);
  }
}

/** Puts every chip in the socket dropdowns and shows the chip each socket holds. */
function fillSocketSelects() {
  for (const socket of SOCKETS) {
    const select = socketSelects[socket];
    select.replaceChildren(new Option('— empty —', ''));
    for (const chip of chipCatalog.values()) {
      select.appendChild(new Option(`${chip.id}  ${chip.name}`, chip.id));
    }
    select.value = state.sockets[socket] || '';
  }
}

// ---------- Pin diagram (side panel) ----------
// Drawn like a datasheet: the chip seen from above, notch at the top, pin 1 at the
// top left, counting down the left side and back up the right side.

const PIN_ROW_HEIGHT = 26;
const PIN_BODY_TOP = 14;

function renderPinDiagram() {
  const title = document.getElementById('pin-title');
  const diagram = document.getElementById('pin-diagram');
  diagram.replaceChildren();

  const chipId = selectedSocket ? state.sockets[selectedSocket] : null;
  const chip = chipId ? chipCatalog.get(chipId) : null;
  if (!chip) {
    title.textContent = 'Choose an IC in a socket, or click a chip, to see its pins.';
    diagram.style.display = 'none';
    return;
  }
  title.textContent = `${selectedSocket}: ${chip.id} — ${chip.name}`;
  diagram.style.display = ''; // must be visible before we measure text below

  const rows = chip.pinCount / 2;
  const bodyHeight = rows * PIN_ROW_HEIGHT + 12;
  diagram.setAttribute('viewBox', `0 0 270 ${PIN_BODY_TOP + bodyHeight + 10}`);

  // Chip body with the notch (a half circle cut out at the top).
  svg('rect', { x: 80, y: PIN_BODY_TOP, width: 110, height: bodyHeight, rx: 4, class: 'pin-body' }, diagram);
  svg('path', { d: `M 125 ${PIN_BODY_TOP} A 10 10 0 0 0 145 ${PIN_BODY_TOP}`, class: 'pin-notch' }, diagram);

  for (let pin = 1; pin <= chip.pinCount; pin++) {
    drawPin(diagram, chip, pin, rows);
  }
}

/** One pin: a coloured stub (live level), the pin number outside, the pin name inside. */
function drawPin(diagram, chip, pin, rows) {
  const leftSide = pin <= rows;
  const row = leftSide ? pin - 1 : chip.pinCount - pin; // right side counts upwards
  const y = PIN_BODY_TOP + 6 + (row + 0.5) * PIN_ROW_HEIGHT;

  // Chip pin n sits on socket terminal n (the same rule as Terminals.java on the server).
  const level = lastLevels[`${selectedSocket}.P${pin}`] || 'FLOAT';
  const name = chip.pinLabels[pin - 1];
  const isOutput = chip.outputPins.includes(pin);

  const group = svg('g', {}, diagram);
  const kind = isOutput ? 'output' : (pin === chip.vccPin || pin === chip.gndPin ? 'power' : 'input');
  svg('title', {}, group).textContent = `Pin ${pin}: ${name.replace('/', 'not ')} (${kind}) — ${level}`;

  svg('rect', { x: leftSide ? 62 : 190, y: y - 6, width: 18, height: 12, class: `pin-stub level-${level}` }, group);
  const number = svg('text', { x: leftSide ? 56 : 214, y: y + 4, class: 'pin-number' }, group);
  number.setAttribute('text-anchor', leftSide ? 'end' : 'start');
  number.textContent = String(pin);

  let nameClass = 'pin-name';
  if (pin === chip.vccPin) {
    nameClass += ' vcc';
  } else if (pin === chip.gndPin) {
    nameClass += ' gnd';
  } else if (isOutput) {
    nameClass += ' output';
  }
  drawPinName(group, name, leftSide ? 86 : 184, y + 4, leftSide ? 'start' : 'end', nameClass);
}

/**
 * Writes a pin name. A leading "/" means active LOW: we drop the "/" and draw a bar
 * over the name instead, like the datasheet does (e.g. "/CLR" becomes CLR with a bar).
 */
function drawPinName(parent, name, x, y, anchor, className) {
  const activeLow = name.startsWith('/');
  const text = svg('text', { x, y, class: className, 'text-anchor': anchor }, parent);
  text.textContent = activeLow ? name.slice(1) : name;
  if (activeLow) {
    const width = text.getComputedTextLength(); // how wide the name is on screen
    const startX = anchor === 'start' ? x : x - width;
    svg('line', { x1: startX, y1: y - 12, x2: startX + width, y2: y - 12, class: 'pin-bar' }, parent);
  }
}

// ---------- Rotating the board ----------

/** Switches between portrait and landscape by redrawing the board, then restores everything. */
function rotateBoard() {
  orientation = orientation === 'portrait' ? 'landscape' : 'portrait';
  localStorage.setItem('boardOrientation', orientation); // remember it for next time
  clearSelection();

  drawBoard();
  fillSocketSelects();
  for (const socket of SOCKETS) {
    updateChipGraphic(socket);
  }
  for (let i = 0; i < SWITCH_COUNT; i++) {
    renderSwitch(i);
  }
  renderWires();
  showLevels(lastLevels);
  renderClocks();
  highlightSelectedSocket();
  updateRotateButton();
}

function updateRotateButton() {
  document.getElementById('btn-rotate').textContent =
    orientation === 'portrait' ? 'Rotate to landscape' : 'Rotate to portrait';
}

// ---------- 4. Wiring ----------

function onTerminalClick(id) {
  if (selectedTerminal === null) {
    selectTerminal(id);
  } else if (selectedTerminal === id) {
    clearSelection(); // clicking the same terminal again cancels
  } else {
    addWire(selectedTerminal, id);
    clearSelection();
  }
}

function selectTerminal(id) {
  selectedTerminal = id;
  terminals.get(id).hit.classList.add('selected');
}

function clearSelection() {
  if (selectedTerminal !== null) {
    terminals.get(selectedTerminal).hit.classList.remove('selected');
  }
  selectedTerminal = null;
  layers.preview.replaceChildren();
}

function addWire(a, b) {
  const exists = state.wires.some(
    (w) => (w.a === a && w.b === b) || (w.a === b && w.b === a));
  if (exists) {
    return;
  }
  rememberForUndo();
  const colour = WIRE_COLOURS[nextColourIndex % WIRE_COLOURS.length];
  nextColourIndex++;
  state.wires.push({ a, b, colour });
  renderWires();
  simulate();
}

function deleteWire(wire) {
  rememberForUndo();
  state.wires = state.wires.filter((w) => w !== wire);
  renderWires();
  simulate();
}

/**
 * Path for a wire that sags a little under its own weight: a cubic Bézier curve whose
 * two control points are pulled downwards. Longer wires sag more.
 */
function sagPath(x1, y1, x2, y2) {
  const dx = x2 - x1;
  const dy = y2 - y1;
  const sag = 15 + Math.hypot(dx, dy) * 0.15;
  const c1x = x1 + dx / 3;
  const c1y = y1 + dy / 3 + sag;
  const c2x = x1 + (2 * dx) / 3;
  const c2y = y1 + (2 * dy) / 3 + sag;
  return `M ${x1} ${y1} C ${c1x} ${c1y}, ${c2x} ${c2y}, ${x2} ${y2}`;
}

function renderWires() {
  layers.wires.replaceChildren();
  for (const wire of state.wires) {
    const a = terminals.get(wire.a);
    const b = terminals.get(wire.b);
    const path = svg('path', { d: sagPath(a.x, a.y, b.x, b.y), stroke: wire.colour, class: 'wire' }, layers.wires);
    svg('title', {}, path).textContent = `${wire.a} — ${wire.b} (click to delete)`;
    path.addEventListener('click', (event) => {
      event.stopPropagation();
      deleteWire(wire);
    });
  }
}

/** Converts a mouse position on screen into viewBox coordinates. */
function toBoardPoint(event) {
  const point = board.createSVGPoint();
  point.x = event.clientX;
  point.y = event.clientY;
  return point.matrixTransform(board.getScreenCTM().inverse());
}

/** While a terminal is selected, a dashed wire follows the mouse. */
function onMouseMove(event) {
  if (selectedTerminal === null) {
    return;
  }
  const start = terminals.get(selectedTerminal);
  const end = toBoardPoint(event);
  layers.preview.replaceChildren();
  svg('path', { d: sagPath(start.x, start.y, end.x, end.y), class: 'wire-preview' }, layers.preview);
}

// ---------- 5. The simulation engine ----------
//
// Two engines give exactly the same answers (the shared test vectors check that):
//   - localEngine:  the JavaScript port in ./engine/, running right here in the browser.
//                   The default: no server needed (standalone mode).
//   - remoteEngine: the Java engine in Spring Boot, over HTTP (GET /api/chips,
//                   POST /api/simulate). Add ?engine=remote to the URL to use it, e.g. to
//                   compare the two while working on the engines.
// The rest of app.js only calls engine.listChips() and engine.simulate(request), so it does
// not know (or care) which one answers. Both return promises, so the code is the same.

const localEngine = {
  label: 'engine: in the browser',
  async listChips() {
    return localListChips();
  },
  async simulate(request) {
    // structuredClone() gives the engine its own copy, just as sending JSON over the
    // network would. So the engine can never change our `state` by accident.
    return localSimulate(structuredClone(request));
  },
};

const remoteEngine = {
  label: 'engine: Spring Boot server',
  async listChips() {
    const response = await fetch('/api/chips');
    if (!response.ok) {
      throw new Error(`server replied ${response.status}`);
    }
    return response.json();
  },
  async simulate(request) {
    const response = await fetch('/api/simulate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(request),
    });
    if (!response.ok) {
      throw new Error(`server replied ${response.status}`);
    }
    return response.json();
  },
};

const engine = new URLSearchParams(location.search).get('engine') === 'remote' ? remoteEngine : localEngine;

// Requests are run one at a time, in order, through a queue (a chain of promises).
// Order matters for flip-flops: each request must carry the chipState (memory) returned
// by the previous one. If two requests overlapped, both would carry the same old memory,
// and a quick clock ON/OFF could be lost. (With the local engine nothing can overlap, but
// keeping the queue means both engines behave the same, and Undo relies on it too.)
let simulationQueue = Promise.resolve();

function simulate() {
  // Take a snapshot of the board NOW, so every click is simulated even if the user
  // clicks again before the answer arrives (each clock toggle is an edge).
  const board = {
    sockets: { ...state.sockets },
    switches: [...state.switches],
    wires: state.wires.map((w) => [w.a, w.b]),
    clocks: { ...clockLevels }, // the clock outputs' levels at this moment (see 5b)
  };
  simulationQueue = simulationQueue.then(() => runSimulation(board));
  return simulationQueue;
}

async function runSimulation(board) {
  // chipState and chipOutputs are read here, not in simulate(), so they are the reply to
  // the previous request.
  const request = { ...board, chipState: state.chipState, chipOutputs: state.chipOutputs };
  try {
    const result = await engine.simulate(request);
    state.chipState = result.chipState || {};
    state.chipOutputs = result.chipOutputs || {};
    lastLevels = result.levels;
    showLevels(result.levels);
    showWarnings(result.warnings);
    renderPinDiagram(); // the pin colours show the live levels
    // Every change ends up here (with the new chip memory), so this is the one place
    // that keeps the auto-save up to date.
    scheduleAutoSave();
  } catch (error) {
    // Catch everything, otherwise one failure would break the queue for good.
    const hint = engine === remoteEngine ? ' Is the server running?' : '';
    showWarnings([`The simulation failed (${error.message}).${hint}`]);
  }
}

function showLevels(levels) {
  for (const [id, terminal] of terminals) {
    const level = levels[id] || 'FLOAT';
    terminal.hole.setAttribute('class', `terminal-hole level-${level}`);
  }
  for (let i = 0; i < SWITCH_COUNT; i++) {
    inputLeds[i].classList.toggle('on', levels[`IN${i + 1}`] === 'HIGH');
  }
  for (let i = 0; i < OUTPUT_COUNT; i++) {
    outputLeds[i].classList.toggle('on', levels[`OUT${i + 1}`] === 'HIGH');
  }
}

function showWarnings(warnings) {
  const list = document.getElementById('warnings');
  list.replaceChildren();
  if (warnings.length === 0) {
    const ok = document.createElement('li');
    ok.className = 'ok';
    ok.textContent = 'No problems found.';
    list.appendChild(ok);
    return;
  }
  for (const text of warnings) {
    const item = document.createElement('li');
    item.textContent = text;
    list.appendChild(item);
  }
}

/** Asks the engine which chips exist, keeps them in chipCatalog, and fills the dropdowns. */
async function loadChips() {
  try {
    const chips = await engine.listChips();
    chipCatalog.clear();
    for (const chip of chips) {
      chipCatalog.set(chip.id, chip);
    }
    fillSocketSelects();
  } catch (error) {
    showWarnings([`Could not load the IC list (${error.message}).`]);
  }
}

// ---------- 5b. Clock sources ----------
//
// The kit's three clock panels. Their outputs (CLK, MCLK.H, MCLK.L, PULSE.H, PULSE.L) are
// driven by the browser: the levels live in `clockLevels`, timers change them, and every
// simulation request carries them in its `clocks` field. The engine treats each one like
// an input switch.
//
// Simplification: real clock generators run at kHz. Here the clock generator goes up to
// 20 Hz, so you can still watch every LED change (and every change is simulated).

const PULSE_GENERATOR_HZ = 1;      // the pulse generator's fixed frequency
const MANUAL_PULSE_MS = 250;       // how long one manual clock pulse lasts
const CLOCK_RANGES = {             // range switch → [lowest, highest] frequency in Hz
  LOW: [0.5, 5],
  HIGH: [5, 20],
};

/** The level of every clock output right now (true = HIGH). The ".L" outputs rest HIGH. */
const clockLevels = { CLK: false, 'MCLK.H': false, 'MCLK.L': true, 'PULSE.H': false, 'PULSE.L': true };
const manualPulseActive = { 'MCLK.H': false, 'MCLK.L': false }; // true while a pulse is running
let clockGenTimer = null;

/** The clock generator's frequency, from the range switch and the knob (0..100). */
function clockGenFrequency() {
  const [lowest, highest] = CLOCK_RANGES[state.clockGen.range];
  // The knob works on a logarithmic scale (like a real frequency knob): every step
  // multiplies the frequency by the same amount, so slow speeds are easy to set too.
  return lowest * (highest / lowest) ** (state.clockGen.knob / 100);
}

function formatHz(hz) {
  return `${hz < 10 ? hz.toFixed(1) : hz.toFixed(0)} Hz`;
}

/** Is a wire plugged into this terminal? */
function isWired(terminal) {
  return state.wires.some((w) => w.a === terminal || w.b === terminal);
}

/**
 * A clock output changed level. Its LED and button are redrawn at once. If it is wired,
 * the whole board is simulated (the queue keeps every edge in order); if not, only its
 * own terminal is recoloured, which saves work while nothing listens.
 */
function clockChanged(terminal) {
  renderClocks();
  if (isWired(terminal)) {
    simulate();
  } else {
    const level = clockLevels[terminal] ? 'HIGH' : 'LOW';
    lastLevels[terminal] = level;
    terminals.get(terminal).hole.setAttribute('class', `terminal-hole level-${level}`);
  }
}

/**
 * A manual clock button: one clean ("debounced") pulse per click. MCLK.H goes HIGH for
 * MANUAL_PULSE_MS, MCLK.L goes LOW. Clicks during a pulse are ignored, so a click can
 * never give two pulses (on the real kit, that is what the debounce circuit is for).
 */
function pressManualClock(terminal) {
  if (manualPulseActive[terminal]) {
    return;
  }
  const idle = terminal === 'MCLK.L'; // MCLK.L rests HIGH, MCLK.H rests LOW
  manualPulseActive[terminal] = true;
  clockLevels[terminal] = !idle;
  clockChanged(terminal);
  setTimeout(() => {
    clockLevels[terminal] = idle;
    manualPulseActive[terminal] = false;
    clockChanged(terminal);
  }, MANUAL_PULSE_MS);
}

/** The pulse generator: a square wave at PULSE_GENERATOR_HZ, on PULSE.H and (inverted) PULSE.L. */
function startPulseGenerator() {
  setInterval(() => {
    clockLevels['PULSE.H'] = !clockLevels['PULSE.H'];
    clockLevels['PULSE.L'] = !clockLevels['PULSE.H'];
    renderClocks();
    if (isWired('PULSE.H') || isWired('PULSE.L')) {
      simulate();
    } else {
      clockChanged('PULSE.H'); // just recolour the two terminals
      clockChanged('PULSE.L');
    }
  }, 1000 / PULSE_GENERATOR_HZ / 2);
}

/**
 * The clock generator: toggles CLK every half period. It uses setTimeout (not setInterval),
 * so each tick reads the CURRENT frequency: turning the knob takes effect at once.
 */
function scheduleClockGenerator() {
  clearTimeout(clockGenTimer);
  const halfPeriodMs = 1000 / clockGenFrequency() / 2;
  clockGenTimer = setTimeout(() => {
    clockLevels.CLK = !clockLevels.CLK;
    clockChanged('CLK');
    scheduleClockGenerator();
  }, halfPeriodMs);
}

function setClockGenKnob(value) {
  state.clockGen.knob = value;
  renderClocks();
  scheduleClockGenerator();
  scheduleAutoSave();
}

function toggleClockGenRange() {
  state.clockGen.range = state.clockGen.range === 'LOW' ? 'HIGH' : 'LOW';
  renderClocks();
  scheduleClockGenerator();
  scheduleAutoSave();
}

/** Redraws the clock panels' moving parts: LEDs, pressed buttons, range lever, knob, Hz. */
function renderClocks() {
  for (const [terminal, led] of Object.entries(clockParts.leds)) {
    led.classList.toggle('on', clockLevels[terminal]);
  }
  for (const [terminal, button] of Object.entries(clockParts.buttons)) {
    button.classList.toggle('pressed', manualPulseActive[terminal]);
  }
  if (clockParts.rangeLever) {
    const { lever, onY, offY } = clockParts.rangeLever;
    lever.setAttribute('y', state.clockGen.range === 'HIGH' ? onY : offY);
    clockParts.knob.value = String(state.clockGen.knob);
    clockParts.readout.textContent = formatHz(clockGenFrequency());
  }
}

// ---------- 6. Toolbar buttons ----------

function clearWires() {
  if (state.wires.length === 0) {
    return; // nothing to clear, so nothing to undo either
  }
  rememberForUndo();
  state.wires = [];
  clearSelection();
  renderWires();
  simulate();
}

/**
 * Downloads the whole board as "board.json": the chips in the sockets, the switch
 * positions, the wires (with their colours) and the chip memory (chipState and
 * chipOutputs), so flip-flops and latches come back with the same values.
 * LED colours and warnings are not saved: the server recalculates them after a Load.
 */
function saveBoard() {
  // 1. The board as JSON text. "null, 2" indents it by 2 spaces, so the file is readable.
  const text = JSON.stringify(state, null, 2);

  // 2. Wrap the text as an in-memory file (a Blob).
  const blob = new Blob([text], { type: 'application/json' });

  // 3. Browsers only download through links, so make a hidden link to the Blob and click it.
  //    The "download" attribute makes the browser save the file instead of opening it.
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'board.json';
  link.click();

  // 4. Free the temporary URL. We wait one tick so the download has surely started.
  setTimeout(() => URL.revokeObjectURL(url), 0);
}

// ----- Load -----

const fileInput = document.getElementById('file-load');

/** The Load button opens the browser's file picker (the hidden <input type="file">). */
function loadBoard() {
  fileInput.value = ''; // so picking the same file twice still fires 'change'
  fileInput.click();
}

/** Runs when a file was picked: read it, check it, and put it on the board. */
async function onFileChosen() {
  const file = fileInput.files[0];
  if (!file) {
    return; // the user closed the picker without choosing
  }
  try {
    const text = await file.text();     // the file's contents as a string
    const saved = JSON.parse(text);     // throws if it is not valid JSON
    const board = checkSavedBoard(saved); // throws if it is not a board
    rememberForUndo();                  // a Load can be undone too
    applyBoard(board);
  } catch (error) {
    alert(`Could not load "${file.name}": ${error.message}`);
  }
}

/**
 * Checks that a loaded object really is a board, and returns a clean copy of it.
 * A file can contain anything, so we never copy it into `state` unchecked: one bad
 * wire (e.g. to a terminal that doesn't exist) would break renderWires().
 * Throws an Error with a readable message if something is wrong.
 */
function checkSavedBoard(saved) {
  if (typeof saved !== 'object' || saved === null) {
    throw new Error('the file does not contain a board');
  }

  // Sockets: each one empty (null) or a chip we know.
  const sockets = {};
  const savedSockets = saved.sockets || {};
  for (const socket of SOCKETS) {
    const chipId = savedSockets[socket] || null;
    if (chipId !== null && !chipCatalog.has(chipId)) {
      throw new Error(`${socket} holds an unknown IC "${chipId}"`);
    }
    sockets[socket] = chipId;
  }

  // Switches: 16 true/false values. A missing one counts as off.
  const savedSwitches = Array.isArray(saved.switches) ? saved.switches : [];
  const switches = [];
  for (let i = 0; i < SWITCH_COUNT; i++) {
    switches.push(savedSwitches[i] === true);
  }

  // Wires: both ends must be terminals that exist on the board.
  const savedWires = Array.isArray(saved.wires) ? saved.wires : [];
  const wires = [];
  for (const wire of savedWires) {
    if (!wire || !terminals.has(wire.a) || !terminals.has(wire.b)) {
      throw new Error(`it has a wire to an unknown terminal: ${JSON.stringify(wire)}`);
    }
    const colour = typeof wire.colour === 'string' ? wire.colour : WIRE_COLOURS[0];
    wires.push({ a: wire.a, b: wire.b, colour });
  }

  // Memory is optional: old files (or hand-written ones) may not have it.
  const chipState = typeof saved.chipState === 'object' && saved.chipState !== null ? saved.chipState : {};
  const chipOutputs = typeof saved.chipOutputs === 'object' && saved.chipOutputs !== null ? saved.chipOutputs : {};

  // Clock generator knob and range (optional; older files have none).
  const savedGen = typeof saved.clockGen === 'object' && saved.clockGen !== null ? saved.clockGen : {};
  const knob = Number.isFinite(savedGen.knob) ? Math.min(100, Math.max(0, savedGen.knob)) : 30;
  const range = savedGen.range === 'HIGH' ? 'HIGH' : 'LOW';
  const clockGen = { knob, range };

  return { sockets, switches, wires, chipState, chipOutputs, clockGen };
}

/**
 * Puts a whole board (from a file, or from the undo history) into `state` and redraws
 * everything that depends on it. Load and Undo both use this.
 */
function applyBoard(board) {
  clearSelection(); // a half-made wire makes no sense on a different board

  state.sockets = { ...board.sockets };
  state.switches = [...board.switches];
  state.wires = board.wires.map((w) => ({ ...w }));
  // Undo snapshots have no clockGen (turning a knob is not undone); files and auto-saves do.
  if (board.clockGen) {
    state.clockGen = { ...board.clockGen };
    renderClocks();
    scheduleClockGenerator();
  }

  for (const socket of SOCKETS) {
    socketSelects[socket].value = state.sockets[socket] || '';
    updateChipGraphic(socket);
  }
  for (let i = 0; i < SWITCH_COUNT; i++) {
    renderSwitch(i);
  }
  renderWires();
  renderPinDiagram();

  // The chip memory must be set INSIDE the simulation queue. A request that is still
  // on its way would otherwise overwrite it with its reply when it arrives.
  simulationQueue = simulationQueue.then(() => {
    state.chipState = board.chipState;
    state.chipOutputs = board.chipOutputs;
  });
  simulate();
}

// ----- Undo -----
// Before every change we push a copy of the board onto a stack. Undo pops the last copy
// and puts it back with applyBoard(). (Rotating, selecting and Save change nothing on
// the board, so they are not undone.)

const UNDO_LIMIT = 50;   // keep at most this many steps
const undoStack = [];

/** Call this just BEFORE changing the board. */
function rememberForUndo() {
  // structuredClone() makes a deep copy, so later changes to `state` don't change it.
  const snapshot = {
    sockets: structuredClone(state.sockets),
    switches: structuredClone(state.switches),
    wires: structuredClone(state.wires),
  };
  // The chip memory (flip-flops, latches) that belongs to THIS board is the reply to the
  // requests that are already queued. So we copy it when the queue gets to this point.
  simulationQueue = simulationQueue.then(() => {
    snapshot.chipState = structuredClone(state.chipState);
    snapshot.chipOutputs = structuredClone(state.chipOutputs);
  });

  undoStack.push(snapshot);
  if (undoStack.length > UNDO_LIMIT) {
    undoStack.shift(); // forget the oldest step
  }
  updateUndoButton();
}

function undo() {
  const previous = undoStack.pop();
  if (previous === undefined) {
    return; // nothing to undo
  }
  applyBoard(previous);
  updateUndoButton();
}

function updateUndoButton() {
  document.getElementById('btn-undo').disabled = undoStack.length === 0;
}

// ----- Auto-save -----
// The board is kept in the browser's localStorage, so it is still there when Seventy4 is
// opened again. Like the Overloadlog app, the data never leaves this device.
// localStorage stores only text, so we store `state` as JSON. The version number in the
// key lets a later version of the app change the format without reading old data wrongly.

const AUTOSAVE_KEY = 'seventy4.board.v1';
let autoSaveTimer = null;

/**
 * Saves soon, not right away: a running clock can change the board many times a second,
 * and writing to localStorage each time would be wasteful. Every new call restarts the
 * 500 ms wait, so we save once things are quiet (or at least twice a second while busy).
 */
function scheduleAutoSave() {
  if (autoSaveTimer === null) {
    autoSaveTimer = setTimeout(autoSave, 500);
  }
}

function autoSave() {
  autoSaveTimer = null;
  try {
    localStorage.setItem(AUTOSAVE_KEY, JSON.stringify(state));
  } catch (error) {
    // E.g. storage is full or switched off (private browsing). The app still works.
    console.warn('Auto-save failed:', error);
  }
}

/**
 * Puts the auto-saved board back, if there is one.
 * @returns {boolean} true if a board was restored (applyBoard() then also simulates it)
 */
function restoreAutoSave() {
  let text = null;
  try {
    text = localStorage.getItem(AUTOSAVE_KEY);
  } catch (error) {
    return false; // storage not available: start with an empty board
  }
  if (text === null) {
    return false; // first start: nothing saved yet
  }
  try {
    // The same checks as Load: a broken or outdated save must not break the app.
    applyBoard(checkSavedBoard(JSON.parse(text)));
    return true;
  } catch (error) {
    console.warn('The auto-saved board could not be restored; starting with an empty board.', error);
    return false;
  }
}

/** "New board": asks first, then clears everything. Undo can bring the old board back. */
function newBoard() {
  if (!confirm('Start a new, empty board?\n(Ctrl+Z or Undo brings the old one back.)')) {
    return;
  }
  rememberForUndo();
  applyBoard({
    sockets: { S1: null, S2: null, S3: null, S4: null },
    switches: new Array(SWITCH_COUNT).fill(false),
    wires: [],
    chipState: {},
    chipOutputs: {},
  });
  // applyBoard() simulates the empty board, and that auto-saves it, replacing the old save.
}

// ---------- 7. Start-up ----------

drawBoard();
updateRotateButton();
renderPinDiagram();
document.getElementById('btn-rotate').addEventListener('click', rotateBoard);
document.getElementById('btn-clear').addEventListener('click', clearWires);
document.getElementById('btn-save').addEventListener('click', saveBoard);
document.getElementById('btn-load').addEventListener('click', loadBoard);
document.getElementById('btn-undo').addEventListener('click', undo);
document.getElementById('btn-new').addEventListener('click', newBoard);
fileInput.addEventListener('change', onFileChosen);
updateUndoButton();
board.addEventListener('mousemove', onMouseMove);
board.addEventListener('click', clearSelection); // clicking empty board cancels a wire
document.addEventListener('keydown', (event) => {
  if (event.key === 'Escape') {
    clearSelection();
  }
  // Ctrl+Z = Undo, like in every editor.
  if (event.ctrlKey && event.key.toLowerCase() === 'z') {
    event.preventDefault();
    undo();
  }
});

document.getElementById('status').textContent = engine.label; // which engine is answering

// Offline support (PWA): register the service worker, which keeps a copy of every file.
// Browsers only allow this on https:// or on localhost, so it is skipped elsewhere.
// A failure here must not stop the app, so we only log it.
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('./service-worker.js')
    .catch((error) => console.warn('Offline support is not available:', error));
}

// If the page is closed within the 500 ms auto-save wait, save right away.
window.addEventListener('pagehide', () => {
  if (autoSaveTimer !== null) {
    clearTimeout(autoSaveTimer);
    autoSave();
  }
});

await loadChips();
renderClocks();
startPulseGenerator();
scheduleClockGenerator();
// The chip list must be loaded first: checking the saved board needs it.
if (!restoreAutoSave()) {
  simulate(); // nothing restored: show the empty board
}
