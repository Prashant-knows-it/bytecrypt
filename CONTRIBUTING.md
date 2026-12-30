# Contributing to BYTECRYPT

Thanks for your interest in contributing to **BYTECRYPT**! We'd love your help making this Java coding cyber-dungeon even more fun, creative, and polished.

## Ways to Contribute

- **Add a new Level or Boss** — craft clever coding challenges, hazard puzzles, or boss fights.
- **Add new Java API Abilities, Potions, or Arena Mechanics** — give players cooler tools to program with.
- **Improve Visuals & UX** — enhance Canvas 2D effects, animations, themes, or IDE ergonomics.
- **Fix Bugs & Optimize Performance** — sharpen enemy pathing, compiler diagnostics, or sandbox edge cases.
- **Share Cool PlayerBrain AI Strategies** — submit awesome community AI presets!

---

## Local Development Setup

### Requirements
- **JDK 21+** (`java`, `javac`)
- **Node.js 18+** (`npm`)

### Running in Dev Mode (Hot Reload)

1. **Terminal 1 — Start the Java 21 Backend** (runs on `http://localhost:8080`):
   ```powershell
   # Windows PowerShell
   New-Item -ItemType Directory -Force -Path "backend/build" | Out-Null
   $files = Get-ChildItem -Path "backend/src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
   javac -d backend/build $files
   java -cp backend/build bytecrypt.server.ByteCryptServer
   ```
   ```bash
   # macOS / Linux
   mkdir -p backend/build
   javac -d backend/build $(find backend/src -name "*.java")
   java -cp backend/build bytecrypt.server.ByteCryptServer
   ```

2. **Terminal 2 — Start the Vite Dev Server** (runs on `http://localhost:5173`, proxies `/api` to `:8080`):
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

### Building for Production
```bash
cd frontend
npm run build
```
The Java backend automatically serves `frontend/dist` at `http://localhost:8080`.

---

## Quick Architecture Guides

### Adding a New Level
1. Open `backend/src/bytecrypt/engine/StageDefinitions.java`.
2. Add a new `StageConfig` entry to `STAGES` with:
   - `floor`, `name`, `conceptTag`, `goalText`, `hintText`
   - `winCondition` (`"PORTAL"`, `"PICKUPS"`, `"ELIMINATE"`, or `"ENDLESS"`)
   - Clean `starterCode` (empty `tick()` skeleton) and verified `solutionCode`
   - `walls`, `hazards`, `switches`, `initialPickups`, and `waves`
3. Verify that `solutionCode` compiles and achieves `VICTORY` cleanly.

### Adding a New Ability or Potion
1. Add the enum entry in `backend/src/bytecrypt/api/Ability.java` (or `PotionType.java`) and declare the method on `Hero.java`.
2. Implement the behavior & visual event in `backend/src/bytecrypt/engine/GameEngine.java`.
3. Render the visual effect in `frontend/src/components/ArenaCanvas.tsx` and document it in `frontend/src/apiDocs.ts`.

### Adding a New Enemy Type
1. Add the enum value to `backend/src/bytecrypt/api/EnemyType.java`.
2. Configure stats in `GameEngine.createEnemy(...)` and AI behavior in `GameEngine.updateEnemies()`.
3. Draw a distinct silhouette in `ArenaCanvas.tsx` (`drawEnemy`).

---

## Submitting a Pull Request

1. Fork the repository and create a feature branch:
   ```bash
   git checkout -b feat/my-awesome-feature
   ```
2. Keep backend compilation warning-free (`javac -Xlint:all`) and frontend type-clean (`npx tsc --noEmit` & `npm run build`).
3. Keep PRs focused with a clear description (and a screenshot or short clip if you changed visuals!).
4. Open a Pull Request — we're excited to review it!
