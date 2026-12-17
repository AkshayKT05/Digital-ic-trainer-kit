# Seventy4

A Digital IC Trainer Kit simulator that runs in your browser.

**▶ Try it: https://akshaykt05.github.io/Seventy4/**

![A half adder built from a 7486 and a 7408, with the sum LED lit](docs/screenshots/landscape-half-adder.png)

## What it is

In our digital design lab we wire circuits on a Sastha's "Digital IC Trainer Kit": toggle
switches, LEDs, IC sockets and a set of 74xx chips. Seventy4 is a simulator with the same
layout, so you can practise the same circuits without the kit. The name comes from the 74xx
chips.

## Features

- **The board**: 16 input switches, 16 output LEDs and 4 IC sockets, in portrait or landscape.
- **17 ICs**:

  | Type | ICs |
  |---|---|
  | Gates | 7400, 7402, 7404, 7408, 7432, 7486 |
  | Adder | 7483 |
  | Multiplexers | 74151, 74153 |
  | Decoders | 74138, 74139 |
  | Flip-flops | 7474, 7476 |
  | Shift registers | 7495, 74194 |
  | Counters | 7490, 7493 |

- **Clocks**: manual clock buttons, a 1 Hz pulse generator, and a clock generator you can set
  from 0.5 to 20 Hz (slow enough to watch every LED change).
- **Warnings** for short circuits, unpowered chips, reversed power and wires that nothing drives.
- **Live pin diagram** of the selected IC.
- **Undo, auto-save, and save/load** to a file. Your boards stay on your device.
- **Installable**, and it works offline.

| Portrait, with a 7493 counting | Pin diagram of a 7474 |
|---|---|
| ![The board in portrait with a 7493 counter](docs/screenshots/portrait.png) | ![The pin diagram panel showing a 7474](docs/screenshots/pin-diagram.png) |

## How to use it

1. Pick an IC from a socket's dropdown.
2. Click a terminal, then another one, to connect a wire. Click a wire to delete it.
3. Power the chip. Most 14-pin ICs use pin 14 for +5V and pin 7 for GND; if you get it wrong,
   the warnings panel tells you the right pins.
4. Wire the inputs to the switches and the outputs to the LEDs, then flip the switches.

**Example, a half adder:** put a 7486 in S1 and a 7408 in S2, and power both. Wire IN1 to pin 1
and IN2 to pin 2 of both chips. Pin 3 of the 7486 is the sum (OUT1), and pin 3 of the 7408 is
the carry (OUT2).

## Install it as an app

- **Chrome or Edge on a computer:** open the link and click the **Install** icon in the address bar.
- **iPhone or iPad:** open the link in Safari, then Share → **Add to Home Screen**.

Seventy4 is designed for a computer screen. A touch-friendly version for phones is still to come.

## Built with AI

This project is **vibe coded**. I came up with the idea, designed it from the lab kit, decided the features and tested it. Claude Code wrote most of the code. I'm now working through the codebase to learn how each part works.

## How it works

| Part | Built with |
|---|---|
| Board | HTML, CSS, JavaScript and SVG, with no framework or build step |
| Simulation in the browser | JavaScript modules in `src/main/resources/static/engine/` |
| Reference engine and local server | Java 17, Spring Boot, Maven |
| Tests | JUnit 5 and Node's built-in test runner |

The simulation engine exists twice. The Java version came first, and the JavaScript version is
a port of it that lets the app run without a server. The Java tests export shared test cases,
and the JavaScript engine has to give the same results.

### For developers: run it locally

You don't need this to use Seventy4; just open the link above. This is for working on the code or trying the Java engine.

You need a JDK (17 or newer). On Windows:

```
mvnw.cmd spring-boot:run
```

Then open http://localhost:8080. Add `?engine=remote` to the address to use the Java engine.

### Run the tests

The second command needs [Node.js](https://nodejs.org/). Run the Java tests first, because they
write the shared test cases.

```
mvnw.cmd test
node --test src/test/js/
```

## Next

- Two 7-segment displays, with a 7447 decoder IC
- A touch-friendly layout for phones
