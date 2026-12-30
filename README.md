# BYTECRYPT — Java 21 Cyber-Dungeon

[![Java 21](https://img.shields.io/badge/Java-21%20LTS-05d9e8?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![React + TypeScript](https://img.shields.io/badge/Frontend-React%20%2B%20TypeScript-00ff9f?style=for-the-badge&logo=react&logoColor=black)](https://react.dev/)
[![License: MIT](https://img.shields.io/badge/License-MIT-f9c80e?style=for-the-badge)](LICENSE)
[![PRs Welcome](https://img.shields.io/badge/PRs-Welcome-ff2a6d?style=for-the-badge)](CONTRIBUTING.md)

**Your Java code *is* the controller.**

Inspired by *Screeps*, *The Farmer Was Replaced*, and *Robocode*, **BYTECRYPT** is a Neon Cyber-Dungeon where there are no arrow keys, no WASD, and no potion hotkeys. Instead, you write a real Java 21 `PlayerBrain` class whose `tick(Hero hero, World world)` method runs every game tick — sensing enemies, lasers, bullets, pickups, and arena pylons, then commanding movement, slashes, dashes, plasma bolts, potions, shields, and EMP shockwaves in real time.

![BYTECRYPT Gameplay Screenshot](docs/screenshot.png)

---

## Features

- **Real In-Memory JDK 21 Compiler (`javax.tools.JavaCompiler`)**: Write genuine Java 21 code with live inline compiler diagnostics (exact line & column), sandboxed API restrictions, and per-tick infinite-loop timeout protection.
- **One-Step-at-a-Time Progression (9 Levels)**:
  - **L1 · First Step** — Move your hero into the Goal Portal (`hero.move(...)`)
  - **L2 · Find & Collect** — Sense & navigate to glowing crystals (`world.nearestPickup()`)
  - **L3 · First Strike** — Cyber-Blade melee combat (`world.nearestEnemy()`, `hero.attack(...)`)
  - **L4 · Drink to Survive** — Potion & health management (`hero.drinkPotion(PotionType.HEALTH)`)
  - **L5 · Phase Dash** — Detect danger (`world.dangerAt(...)`) & blink through high-voltage lasers (`hero.dash(...)`)
  - **L6 · Plasma & Pylons** — Ranged `hero.fireBolt(...)` & interactive arena Shock Pylons (`hero.interact()`)
  - **L7 · Shield & EMP** — Deploy `hero.activateShield()` & blast swarms with `hero.castEmpNova()`
  - **L8 · The Null Warden** — Multi-phase Cyber Boss fight with `hero.castOverdrive()`
  - **L9 · Endless Arena** — Infinite escalating waves to benchmark your best Java AI & push your high score
- **Neon Cyber-Dungeon Cockpit**:
  - 60fps interpolated HTML5 Canvas 2D arena with slash arcs, dash trails, shockwave rings, lightning chains, particles, floating combat numbers, and Web Audio synth SFX.
  - CodeMirror 6 Java IDE with custom `hero.*` / `world.*` autocomplete (`Ctrl+Space`), `Ctrl+Enter` instant compile & run, live Java `hero.log()` console, custom canvas debug drawing (`hero.drawLine(...)`, `hero.drawMarker(...)`), play/pause/step/1x–4x speed controls, and a `From L{N-1}` button to evolve your own previous code.

---

## Quick Start

### Prerequisites
- **JDK 21+** (`java` and `javac` in `PATH`)
- **Node.js 18+** & `npm` (only needed once to build the frontend bundle)

### Windows (One-Command Launch)
```powershell
.\start.ps1
```
Then open **http://localhost:8080** in your browser.

### macOS / Linux (or Manual Launch)
```bash
# 1. Build the frontend once
cd frontend
npm install
npm run build
cd ..

# 2. Compile & start the zero-dependency Java 21 engine + web server
mkdir -p backend/build
javac -d backend/build $(find backend/src -name "*.java")
java -cp backend/build bytecrypt.server.ByteCryptServer
```
Open **http://localhost:8080** and start coding!

---

## Core Java API Overview

Every level runs your `PlayerBrain.tick(Hero hero, World world)` at 20 ticks/sec:

| Category | Key Methods |
| :--- | :--- |
| **Movement** | `hero.move(Direction)`, `hero.move(dx, dy)`, `hero.moveToward(target \| x, y)`, `hero.moveAwayFrom(target \| x, y)`, `hero.stop()` |
| **Combat & Abilities** | `hero.attack(enemy)`, `hero.dash(dir)`, `hero.dashToward(x, y)`, `hero.fireBolt(enemy)`, `hero.activateShield()`, `hero.castEmpNova()`, `hero.castOverdrive()` |
| **Potions & Vitals** | `hero.drinkPotion(PotionType.HEALTH \| ENERGY \| OVERCLOCK)`, `hero.hp()`, `hero.hpPercent()`, `hero.energy()`, `hero.shield()`, `hero.canUse(Ability)` |
| **World Sensors** | `world.nearestEnemy()`, `world.lowestHpEnemy()`, `world.boss()`, `world.nearestPickup()`, `world.dangerAt(x, y)`, `world.isPointSafe(x, y)`, `world.enemyProjectiles()` |
| **Arena & Debug** | `world.readySwitches()`, `hero.interact()`, `hero.log(msg)`, `hero.drawLine(x1, y1, x2, y2, color)`, `hero.drawMarker(x, y, label, color)` |

---

## Project Architecture

```text
bytecrypt/
├── backend/src/bytecrypt/
│   ├── api/            # Public Java interfaces & records exposed to PlayerBrain (Hero, World, Ability, ...)
│   ├── engine/         # Deterministic tick simulation, enemy/boss AI, hazards, 9 level definitions, JSON utils
│   └── server/         # In-memory JDK 21 compiler sandbox, code presets, built-in HttpServer
├── frontend/src/
│   ├── components/     # 60fps ArenaCanvas renderer, CodeMirror 6 JavaEditor, searchable ApiDocsPanel
│   ├── App.tsx         # Cockpit layout, live tick buffering, progressive HUD, level state
│   └── sound.ts        # Zero-asset Web Audio neon synth SFX
├── docs/               # Screenshots & assets
├── start.ps1           # One-command Windows launcher
└── CONTRIBUTING.md     # Guide for contributors
```

---

## Contributing

**Contributions of all sizes are warmly welcomed!** Whether you're a Java developer, game designer, frontend artist, or someone who just loves programming games like *Screeps* and *Robocode*, there is tons of fun stuff to build here:

- **New Dungeon Levels & Puzzles**: Design new arena layouts, laser mazes, and puzzle encounters in `StageDefinitions.java`.
- **New Enemies & Bosses**: Add unique AI archetypes (e.g., Shielded Drones, Teleporters, Summoners, multi-phase Bosses) in `GameEngine.java`.
- **New Abilities, Potions & Power-Ups**: Expand the Java `Hero` API with traps, frost novas, blink strikes, or drones.
- **Bot vs. Bot Arena Mode**: Pit two `HeroBrain` Java classes against each other!
- **Visual & Audio Polish**: New themes, custom sprites, particle shaders, or soundtrack loops.
- **Additional Languages**: Plug in Python, Kotlin, or JavaScript runners alongside Java 21.

Check out **[CONTRIBUTING.md](CONTRIBUTING.md)** for full dev setup instructions and step-by-step guides on adding levels, enemies, and abilities.

If you enjoy **BYTECRYPT**, give the repo a star and open an issue or PR with your ideas!

---

## License

Released under the [MIT License](LICENSE).
