// =====================================================================
// Digital IC Trainer Kit — board UI
//
// The browser owns the board state (chips, switches, wires). After every
// change we POST it to /api/simulate and colour the board with the answer.
//
// File layout:
//   1. Constants and state
//   2. Small SVG helpers
//   3. Drawing the board (one function per panel, like the real kit)
//   4. Wiring (click-click, Esc, delete by clicking a wire)
//   5. Talking to the server
//   6. Toolbar buttons
//   7. Start-up
// =====================================================================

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
};

let nextColourIndex = 0;
let selectedTerminal = null; // id of the first terminal clicked while making a wire

// Things we draw once and update later.
const terminals = new Map(); // id -> { x, y, hole, hit }
const inputLeds = [];        // SVG circles, index 0 = IN1
const outputLeds = [];       // SVG circles, index 0 = OUT1
const switchLevers = [];     // SVG rects, index 0 = switch 1
const chipGraphics = {};     // socket -> { group, label }
const socketSelects = {};    // socket -> <select>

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
  svg('rect', { x, y, width, height, rx: 10, class: future ? 'panel future' : 'panel' }, layers.base);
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

  terminals.set(id, { x, y, hole, hit });
}

function addLed(x, y, colour) {
  return svg('circle', { cx: x, cy: y, r: 7, class: `led ${colour}` }, layers.base);
}

// ---------- 3. Drawing the board ----------
// Coordinates are in viewBox units (1000 x 1300), laid out like the photo of the kit.

function drawBoard() {
  layers.base = svg('g', {}, board);
  layers.wires = svg('g', {}, board);
  layers.preview = svg('g', {}, board);
  layers.hits = svg('g', {}, board);

  svg('rect', { x: 5, y: 5, width: 990, height: 1290, rx: 14, class: 'pcb' }, layers.base);

  // Left column
  drawFuturePanel(20, 20, 230, 140, 'MANUAL CLOCK', 'phase 3');
  drawDigitalInputs();
  drawFuturePanel(20, 1060, 230, 220, 'CLOCK GENERATOR', 'phase 3');

  // Middle column: the four IC sockets
  SOCKETS.forEach((socket, index) => drawSocket(socket, index));

  // Right side
  drawFuturePanel(715, 20, 140, 230, 'PULSE GEN.', 'phase 3');
  drawPowerSupply();
  drawFuturePanel(715, 260, 140, 740, 'BREADBOARD', 'not in v1');
  drawDigitalOutputs();
  drawSevenSegmentPlaceholder();
  drawTitlePanel();
}

/** A dashed panel for parts of the kit that later roadmap steps will build. */
function drawFuturePanel(x, y, width, height, title, note) {
  panel(x, y, width, height, true);
  label(x + width / 2, y + height / 2 - 4, title, 'muted');
  label(x + width / 2, y + height / 2 + 14, `(${note})`, 'small muted');
}

function drawDigitalInputs() {
  panel(20, 170, 230, 880);
  label(135, 195, 'DIGITAL INPUT', 'title');

  for (let i = 0; i < SWITCH_COUNT; i++) {
    const y = 230 + i * 51;
    label(38, y + 4, String(i + 1), 'small');

    // Toggle switch: a base plate and a red lever that moves up (ON) or down (OFF).
    const group = svg('g', { class: 'switch' }, layers.base);
    svg('rect', { x: 65, y: y - 14, width: 30, height: 28, rx: 5, class: 'switch-base' }, group);
    switchLevers[i] = svg('rect', { x: 74, y: y + 2, width: 12, height: 20, rx: 5, class: 'switch-lever' }, group);
    svg('title', {}, group).textContent = `Switch ${i + 1}`;
    group.addEventListener('click', () => toggleSwitch(i));

    addTerminal(`IN${i + 1}`, 145, y, '#2e9e4f');
    inputLeds[i] = addLed(205, y, 'green');
  }
}

/**
 * One IC socket block. Like the photo: the top row is numbered 8..1 (left to right),
 * the bottom row 9..16, so the pins go round anticlockwise. GND on the left, +5V on the right.
 */
function drawSocket(socket, index) {
  const top = 20 + index * 315;
  const colour = index === 1 || index === 2 ? '#f2c500' : '#1f5fd1'; // yellow / blue, like the kit
  panel(265, top, 435, 305);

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

  // The chip (hidden while the socket is empty). The notch is on the pin-1 side (right).
  const group = svg('g', { visibility: 'hidden' }, layers.base);
  svg('rect', { x: 408, y: top + 115, width: 148, height: 50, rx: 3, class: 'chip-body' }, group);
  svg('circle', { cx: 556, cy: top + 140, r: 8, fill: '#7fd3c8' }, group);
  svg('circle', { cx: 540, cy: top + 124, r: 3, fill: '#888' }, group); // pin-1 dot
  const chipLabel = svg('text', { x: 478, y: top + 146, class: 'chip-label' }, group);
  chipGraphics[socket] = { group, label: chipLabel };

  // Dropdown to choose the IC. foreignObject lets us put a normal HTML <select> inside the SVG,
  // and it scales together with the board.
  const holder = svg('foreignObject', { x: 412, y: top + 185, width: 140, height: 30 }, layers.base);
  const select = document.createElementNS(XHTML_NS, 'select');
  select.className = 'socket-select';
  select.addEventListener('change', () => {
    state.sockets[socket] = select.value || null;
    delete state.chipState[socket]; // a new chip starts with empty memory
    updateChipGraphic(socket);
    simulate();
  });
  holder.appendChild(select);
  socketSelects[socket] = select;
}

function drawPowerSupply() {
  panel(865, 20, 115, 230);
  label(922, 45, 'FIXED POWER', 'small');
  label(922, 60, 'SUPPLY', 'small');
  addTerminal('VCC', 922, 105, '#d32f2f');
  label(922, 137, '+5V', 'small');
  addTerminal('GND', 922, 185, '#222');
  label(922, 217, 'GND', 'small');
}

function drawDigitalOutputs() {
  panel(865, 260, 115, 740);
  label(922, 285, 'DIGITAL O/P', 'title');
  for (let i = 0; i < OUTPUT_COUNT; i++) {
    const y = 318 + i * 42.5;
    label(880, y + 4, String(i + 1), 'small');
    addTerminal(`OUT${i + 1}`, 915, y, '#c62828');
    outputLeds[i] = addLed(956, y, 'red');
  }
}

function drawSevenSegmentPlaceholder() {
  panel(715, 1010, 140, 270, true);
  label(785, 1035, '7 SEGMENT', 'small muted');
  label(785, 1050, 'DISPLAY', 'small muted');
  // Two dim "8" digits as a preview of roadmap step 4.
  for (const x of [740, 790]) {
    svg('rect', { x, y: 1080, width: 40, height: 64, rx: 3, fill: '#333' }, layers.base);
    label(x + 20, 1126, '8', 'title muted');
  }
  label(785, 1180, '(phase 4)', 'small muted');
}

function drawTitlePanel() {
  panel(865, 1010, 115, 270);
  ['DIGITAL', 'IC', 'TRAINER', 'KIT'].forEach((word, i) => {
    label(922, 1090 + i * 24, word, 'title');
  });
  label(922, 1210, 'simulator', 'small muted');
}

// ---------- Updating drawn parts ----------

function toggleSwitch(index) {
  state.switches[index] = !state.switches[index];
  renderSwitch(index);
  simulate();
}

function renderSwitch(index) {
  const lever = switchLevers[index];
  const rowY = 230 + index * 51;
  // ON = lever up, OFF = lever down.
  lever.setAttribute('y', state.switches[index] ? rowY - 22 : rowY + 2);
}

function updateChipGraphic(socket) {
  const chipId = state.sockets[socket];
  const graphic = chipGraphics[socket];
  graphic.group.setAttribute('visibility', chipId ? 'visible' : 'hidden');
  graphic.label.textContent = chipId || '';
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
  const colour = WIRE_COLOURS[nextColourIndex % WIRE_COLOURS.length];
  nextColourIndex++;
  state.wires.push({ a, b, colour });
  renderWires();
  simulate();
}

function deleteWire(wire) {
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

// ---------- 5. Talking to the server ----------

// Requests are sent one at a time, in order, through a queue (a chain of promises).
// Order matters for flip-flops: each request must carry the chipState (memory) returned
// by the previous one. If two requests overlapped, both would carry the same old memory,
// and a quick clock ON/OFF could be lost.
let simulationQueue = Promise.resolve();

function simulate() {
  // Take a snapshot of the board NOW, so every click is simulated even if the user
  // clicks again before the server answers (each clock toggle is an edge).
  const board = {
    sockets: { ...state.sockets },
    switches: [...state.switches],
    wires: state.wires.map((w) => [w.a, w.b]),
  };
  simulationQueue = simulationQueue.then(() => runSimulation(board));
  return simulationQueue;
}

async function runSimulation(board) {
  // chipState is read here, not in simulate(), so it is the reply to the previous request.
  const body = { ...board, chipState: state.chipState };
  try {
    const response = await fetch('/api/simulate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    if (!response.ok) {
      throw new Error(`server replied ${response.status}`);
    }
    const result = await response.json();
    state.chipState = result.chipState || {};
    showLevels(result.levels);
    showWarnings(result.warnings);
  } catch (error) {
    // Catch everything, otherwise one failure would break the queue for good.
    showWarnings([`Cannot reach the simulator (${error.message}). Is the server running?`]);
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

/** Fills every socket dropdown with the chips the server knows. */
async function loadChips() {
  try {
    const response = await fetch('/api/chips');
    const chips = await response.json();
    for (const socket of SOCKETS) {
      const select = socketSelects[socket];
      select.replaceChildren(new Option('— empty —', ''));
      for (const chip of chips) {
        select.appendChild(new Option(`${chip.id}  ${chip.name}`, chip.id));
      }
    }
  } catch (error) {
    showWarnings([`Could not load the IC list (${error.message}).`]);
  }
}

// ---------- 6. Toolbar buttons ----------

function clearWires() {
  state.wires = [];
  clearSelection();
  renderWires();
  simulate();
}

// TODO(Akshay) — roadmap step 2: Save the board as a JSON file.
// Hints:
//   - JSON.stringify(state, null, 2) gives you the text.
//   - new Blob([text], { type: 'application/json' }) wraps it as a file.
//   - Create an <a> element, set a.href = URL.createObjectURL(blob) and
//     a.download = 'board.json', then call a.click().
function saveBoard() {
  alert('Save is not implemented yet. See the TODO in app.js.');
}

// TODO(Akshay) — roadmap step 2: Load a board from a JSON file.
// Hints:
//   - The hidden <input id="file-load" type="file"> is already in index.html.
//     Call fileInput.click() here, and listen for its 'change' event.
//   - await file.text() gives you the contents; JSON.parse() turns it into an object.
//   - Copy sockets / switches / wires into `state` (check they look valid first!).
//     Set state.chipState to the saved one, or to {} if the file has none.
//     Then set each socketSelects[s].value, then call renderSwitch(i) for every switch,
//     updateChipGraphic(s) for every socket, renderWires() and simulate().
function loadBoard() {
  alert('Load is not implemented yet. See the TODO in app.js.');
}

// ---------- 7. Start-up ----------

drawBoard();
document.getElementById('btn-clear').addEventListener('click', clearWires);
document.getElementById('btn-save').addEventListener('click', saveBoard);
document.getElementById('btn-load').addEventListener('click', loadBoard);
board.addEventListener('mousemove', onMouseMove);
board.addEventListener('click', clearSelection); // clicking empty board cancels a wire
document.addEventListener('keydown', (event) => {
  if (event.key === 'Escape') {
    clearSelection();
  }
});

await loadChips();
simulate();
