import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Play,
  Pause,
  StepForward,
  RotateCcw,
  Terminal,
  BookOpen,
  Award,
  Cpu,
  Zap,
  Shield,
  FlaskConical,
  Volume2,
  VolumeX,
  Lock,
  CheckCircle2,
  Sparkles,
  Lightbulb,
  Wand2,
  Plus,
} from 'lucide-react';
import {
  AbilityMeta,
  CompileDiagnostic,
  PlayerProfile,
  StageMeta,
  TickFrame,
} from './types';
import { ArenaCanvas } from './components/ArenaCanvas';
import { JavaEditor } from './components/JavaEditor';
import { ApiDocsPanel } from './components/ApiDocsPanel';
import { sound } from './sound';

const PROFILE_KEY = 'bytecrypt_profile_v3';
const LEVEL_CODE_PREFIX = 'bytecrypt_level_code_v4_';

const DEFAULT_PROFILE: PlayerProfile = {
  level: 1,
  xp: 0,
  clearedFloors: [],
  bestEndlessWave: 0,
};

interface ConsoleEntry {
  text: string;
  kind: 'info' | 'ok' | 'err' | 'log';
}

/**
 * Safely inserts a Java statement/block inside `public void tick(Hero hero, World world) { ... }`
 * using real brace-depth matching so it never breaks `else` blocks or helper methods.
 */
function insertIntoTickMethod(source: string, snippet: string, topOfTick = false): string {
  const tickMatch = /void\s+tick\s*\([^)]*\)\s*\{/.exec(source);
  const indented = snippet
    .split('\n')
    .map((line) => '        ' + line)
    .join('\n');

  if (!tickMatch) {
    // Fallback if user renamed method
    const lastBrace = source.lastIndexOf('}');
    if (lastBrace > 0) {
      return source.slice(0, lastBrace) + '\n' + indented + '\n' + source.slice(lastBrace);
    }
    return source + '\n' + snippet + '\n';
  }

  const openBraceIdx = tickMatch.index + tickMatch[0].length - 1;

  if (topOfTick) {
    const insertPos = openBraceIdx + 1;
    return source.slice(0, insertPos) + '\n' + indented + '\n' + source.slice(insertPos);
  }

  // Walk brace depth to find the exact closing '}' of tick()
  let depth = 0;
  let closeBraceIdx = -1;
  let inString = false;
  let inLineComment = false;
  for (let i = openBraceIdx; i < source.length; i++) {
    const c = source[i];
    const next = source[i + 1];
    if (inLineComment) {
      if (c === '\n') inLineComment = false;
      continue;
    }
    if (!inString && c === '/' && next === '/') {
      inLineComment = true;
      continue;
    }
    if (c === '"' && source[i - 1] !== '\\') {
      inString = !inString;
      continue;
    }
    if (inString) continue;
    if (c === '{') depth++;
    else if (c === '}') {
      depth--;
      if (depth === 0) {
        closeBraceIdx = i;
        break;
      }
    }
  }

  if (closeBraceIdx > openBraceIdx) {
    return (
      source.slice(0, closeBraceIdx) +
      '\n' +
      indented +
      '\n    ' +
      source.slice(closeBraceIdx)
    );
  }
  return source + '\n' + snippet + '\n';
}

export const App: React.FC = () => {
  const [stages, setStages] = useState<StageMeta[]>([]);
  const [abilitiesMeta, setAbilitiesMeta] = useState<AbilityMeta[]>([]);
  const [selectedFloor, setSelectedFloor] = useState<number>(1);
  const [code, setCode] = useState<string>('');
  const [showHint, setShowHint] = useState<boolean>(false);

  const [profile, setProfile] = useState<PlayerProfile>(() => {
    try {
      const raw = localStorage.getItem(PROFILE_KEY);
      return raw ? { ...DEFAULT_PROFILE, ...JSON.parse(raw) } : DEFAULT_PROFILE;
    } catch {
      return DEFAULT_PROFILE;
    }
  });
  const [sandboxUnlock, setSandboxUnlock] = useState<boolean>(false);

  // Simulation playback state
  const [frame, setFrame] = useState<TickFrame | null>(null);
  const [prevFrame, setPrevFrame] = useState<TickFrame | null>(null);
  const [frameTimestamp, setFrameTimestamp] = useState<number>(performance.now());
  const [playing, setPlaying] = useState<boolean>(false);
  const [hasEverRun, setHasEverRun] = useState<boolean>(false);
  const [hasRunCurrentLevel, setHasRunCurrentLevel] = useState<boolean>(false);
  const [speed, setSpeed] = useState<number>(1);
  const [compiling, setCompiling] = useState<boolean>(false);
  const [compileMs, setCompileMs] = useState<number | null>(null);
  const [diagnostics, setDiagnostics] = useState<CompileDiagnostic[]>([]);
  const [consoleLogs, setConsoleLogs] = useState<ConsoleEntry[]>([]);

  // UI controls
  const [rightTab, setRightTab] = useState<'code' | 'docs' | 'progress'>('code');
  const [audioOn, setAudioOn] = useState<boolean>(true);

  // Session & buffer refs
  const sessionIdRef = useRef<string | null>(null);
  const bufferRef = useRef<TickFrame[]>([]);
  const fetchingRef = useRef<boolean>(false);
  const endedRef = useRef<boolean>(false);
  const frameRef = useRef<TickFrame | null>(null);

  frameRef.current = frame;

  useEffect(() => {
    localStorage.setItem(PROFILE_KEY, JSON.stringify(profile));
  }, [profile]);

  useEffect(() => {
    sound.enabled = audioOn;
  }, [audioOn]);

  const appendLogs = useCallback((entries: ConsoleEntry[]) => {
    if (entries.length === 0) return;
    setConsoleLogs((prev) => [...prev, ...entries].slice(-50));
  }, []);

  const loadLevelPreview = useCallback(
    async (stage: StageMeta, resetCode = false) => {
      setPlaying(false);
      setHasRunCurrentLevel(false);
      setShowHint(false);
      setDiagnostics([]);
      setCompileMs(null);
      sessionIdRef.current = null;
      bufferRef.current = [];
      endedRef.current = false;

      const savedCode = !resetCode ? localStorage.getItem(LEVEL_CODE_PREFIX + stage.floor) : null;
      setCode(savedCode || stage.starterCode);

      try {
        const res = await fetch(
          `/api/stage-preview?floor=${stage.floor}&level=${Math.max(profile.level, stage.unlockedUpToLevel)}`
        );
        const previewFrame: TickFrame = await res.json();
        setPrevFrame(null);
        setFrame(previewFrame);
        setFrameTimestamp(performance.now());
      } catch (err) {
        appendLogs([{ text: `Connection error: ${err instanceof Error ? err.message : String(err)}`, kind: 'err' }]);
      }
    },
    [profile.level, appendLogs]
  );

  // Load stage definitions & show clean Level 1 preview on startup
  useEffect(() => {
    let mounted = true;
    fetch('/api/stages')
      .then((r) => r.json())
      .then((stageData) => {
        if (!mounted) return;
        const list: StageMeta[] = stageData.stages || [];
        setStages(list);
        setAbilitiesMeta(stageData.abilities || []);
        if (list.length > 0) {
          loadLevelPreview(list[0], false);
        }
      })
      .catch((err) => {
        appendLogs([{ text: `Backend offline: ${err.message}`, kind: 'err' }]);
      });
    return () => {
      mounted = false;
    };
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const handleCodeChange = useCallback((nextCode: string) => {
    setCode(nextCode);
    localStorage.setItem(LEVEL_CODE_PREFIX + selectedFloor, nextCode);
  }, [selectedFloor]);

  const syncProfileFromFrame = useCallback((f: TickFrame) => {
    setProfile((prev) => {
      let changed = false;
      let level = prev.level;
      let xp = prev.xp;
      let clearedFloors = prev.clearedFloors;
      let bestEndlessWave = prev.bestEndlessWave;

      if (f.hero.level > prev.level || (f.hero.level === prev.level && f.hero.xp > prev.xp)) {
        level = f.hero.level;
        xp = f.hero.xp;
        changed = true;
      }
      if (f.status === 'VICTORY' && !f.endless && !prev.clearedFloors.includes(f.floor)) {
        clearedFloors = [...prev.clearedFloors, f.floor].sort((a, b) => a - b);
        changed = true;
      }
      if (f.endless && f.wave > prev.bestEndlessWave) {
        bestEndlessWave = f.wave;
        changed = true;
      }
      return changed ? { level, xp, clearedFloors, bestEndlessWave } : prev;
    });
  }, []);

  const compileAndRun = useCallback(
    async (overrideFloor?: number, overrideCode?: string) => {
      const targetFloor = overrideFloor ?? selectedFloor;
      const targetCode = overrideCode ?? code;
      if (!targetCode.trim()) return;

      setCompiling(true);
      setPlaying(false);
      bufferRef.current = [];
      endedRef.current = false;

      try {
        const res = await fetch('/api/session/start', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            code: targetCode,
            floor: targetFloor,
            startLevel: profile.level,
            startXp: profile.xp,
            unlockAll: sandboxUnlock,
          }),
        });
        const data = await res.json();
        setCompileMs(data.compileMs ?? null);
        setDiagnostics(data.diagnostics || []);

        if (!data.compiled) {
          sessionIdRef.current = null;
          appendLogs(
            (data.diagnostics || []).map((d: CompileDiagnostic) => ({
              text: `Line ${d.line}: ${d.message}`,
              kind: 'err' as const,
            }))
          );
          return;
        }

        sessionIdRef.current = data.sessionId;
        const initFrame: TickFrame = data.frame;
        setPrevFrame(null);
        setFrame(initFrame);
        setFrameTimestamp(performance.now());
        setHasEverRun(true);
        setHasRunCurrentLevel(true);
        setPlaying(true);

        if (initFrame.logs.length > 0) {
          appendLogs(initFrame.logs.map((l) => ({ text: l, kind: 'log' as const })));
        }
      } catch (err) {
        appendLogs([{ text: `Run error: ${err instanceof Error ? err.message : String(err)}`, kind: 'err' }]);
      } finally {
        setCompiling(false);
      }
    },
    [selectedFloor, code, sandboxUnlock, profile.level, profile.xp, appendLogs]
  );

  const fetchMoreTicks = useCallback(async (count: number) => {
    const sid = sessionIdRef.current;
    if (!sid || fetchingRef.current || endedRef.current) return;
    fetchingRef.current = true;
    try {
      const res = await fetch('/api/session/step', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sessionId: sid, count }),
      });
      if (!res.ok) return;
      const data = await res.json();
      const newFrames: TickFrame[] = data.frames || [];
      if (newFrames.length > 0) {
        bufferRef.current.push(...newFrames);
      }
      if (data.status !== 'RUNNING') {
        endedRef.current = true;
      }
    } catch {
      // Ignore transient errors
    } finally {
      fetchingRef.current = false;
    }
  }, []);

  const advanceOneFrame = useCallback(() => {
    const next = bufferRef.current.shift();
    if (!next) return false;
    setPrevFrame(frameRef.current);
    setFrame(next);
    setFrameTimestamp(performance.now());

    if (next.logs.length > 0) {
      appendLogs(
        next.logs.map((l) => ({
          text: l,
          kind: l.includes('ERROR') ? 'err' : 'log',
        }))
      );
    }
    syncProfileFromFrame(next);
    if (next.status !== 'RUNNING') {
      setPlaying(false);
    }
    return true;
  }, [appendLogs, syncProfileFromFrame]);

  const tickIntervalMs = Math.max(12, Math.round(50 / speed));

  useEffect(() => {
    if (!playing) return;
    const timer = window.setInterval(() => {
      if (bufferRef.current.length < 8 && !endedRef.current) {
        fetchMoreTicks(speed >= 2 ? 12 : 6);
      }
      advanceOneFrame();
    }, tickIntervalMs);

    if (bufferRef.current.length < 6 && !endedRef.current) {
      fetchMoreTicks(6);
    }

    return () => window.clearInterval(timer);
  }, [playing, speed, tickIntervalMs, fetchMoreTicks, advanceOneFrame]);

  const handleStep = async () => {
    if (!sessionIdRef.current) {
      await compileAndRun();
      setPlaying(false);
      return;
    }
    setPlaying(false);
    if (bufferRef.current.length === 0 && !endedRef.current) {
      await fetchMoreTicks(1);
    }
    advanceOneFrame();
  };

  const handleStageSelect = (floorNum: number) => {
    const st = stages.find((s) => s.floor === floorNum);
    setSelectedFloor(floorNum);
    setRightTab('code');
    if (st) {
      loadLevelPreview(st, false);
    }
  };

  const handleInsertCommand = (snippet: string, topOfTick = false) => {
    const nextCode = insertIntoTickMethod(code, snippet, topOfTick);
    handleCodeChange(nextCode);
    setRightTab('code');
  };

  const currentStage = stages.find((s) => s.floor === selectedFloor);
  const nextStage = stages.find((s) => s.floor === selectedFloor + 1);
  const hero = frame?.hero;

  const showAnyHudBar =
    currentStage && (currentStage.showHpBar || currentStage.showEnergyBar || currentStage.showPotions);

  const hpPct = hero ? Math.max(0, Math.min(100, (hero.hp / hero.maxHp) * 100)) : 100;
  const enPct = hero ? Math.max(0, Math.min(100, (hero.energy / hero.maxEnergy) * 100)) : 100;
  const visibleAbilities = (hero?.abilities || []).filter((ab) => ab.unlocked);

  return (
    <div className="app-shell">
      {/* Compact Top Navbar */}
      <header className="topbar">
        <div className="brand">
          <div className="brand-logo">
            <Cpu size={17} />
          </div>
          <div className="brand-title">BYTECRYPT</div>
        </div>

        <nav className="stage-strip" aria-label="Game Levels">
          {stages.map((st) => {
            const active = selectedFloor === st.floor;
            const cleared = profile.clearedFloors.includes(st.floor);
            const tag = st.endless ? '∞' : `L${st.floor}`;
            return (
              <button
                key={st.floor}
                className={`stage-pill ${active ? 'active' : ''} ${cleared ? 'cleared' : ''}`}
                onClick={() => handleStageSelect(st.floor)}
                title={`Level ${st.floor}: ${st.name} (${st.conceptTag})`}
              >
                {cleared && <CheckCircle2 size={12} color="#00ff9f" />}
                <span>{active ? `${tag} · ${st.name}` : tag}</span>
              </button>
            );
          })}
        </nav>

        <div className="topbar-right">
          <div className="level-badge">
            <Sparkles size={12} />
            {profile.clearedFloors.length}/8
          </div>
        </div>
      </header>

      {/* Main Split Workspace */}
      <main className="workspace">
        {/* LEFT PANE: Progressive HUD + Arena + Unlocked Abilities + Controls */}
        <section className="arena-pane">
          {showAnyHudBar && (
            <div className="hud-bar">
              <div className="vitals-group">
                {currentStage.showHpBar && (
                  <div className="bar-row">
                    <span className="bar-label">HP</span>
                    <div className="bar-track">
                      <div
                        className={`bar-fill ${hpPct < 35 ? 'hp-low' : 'hp'}`}
                        style={{ width: `${hpPct}%` }}
                      />
                    </div>
                    <span className="bar-val">
                      {hero ? `${Math.ceil(hero.hp)}/${Math.ceil(hero.maxHp)}` : '--'}
                    </span>
                  </div>
                )}

                {currentStage.showEnergyBar && (
                  <div className="bar-row">
                    <span className="bar-label">EN</span>
                    <div className="bar-track">
                      <div className="bar-fill energy" style={{ width: `${enPct}%` }} />
                    </div>
                    <span className="bar-val">
                      {hero ? `${Math.floor(hero.energy)}/${Math.floor(hero.maxEnergy)}` : '--'}
                    </span>
                  </div>
                )}
              </div>

              {currentStage.showPotions && (
                <div className="potions-row" title="Potions">
                  <div className="potion-chip" style={{ borderColor: 'rgba(0,255,159,0.35)', color: '#00ff9f' }}>
                    <FlaskConical size={13} />
                    ×{hero?.potions.HEALTH ?? 0}
                  </div>
                  {(hero?.potions.ENERGY ?? 0) > 0 && (
                    <div className="potion-chip" style={{ borderColor: 'rgba(5,217,232,0.35)', color: '#05d9e8' }}>
                      <Zap size={13} />
                      ×{hero?.potions.ENERGY}
                    </div>
                  )}
                  {(hero?.potions.OVERCLOCK ?? 0) > 0 && (
                    <div className="potion-chip" style={{ borderColor: 'rgba(249,200,14,0.35)', color: '#f9c80e' }}>
                      <Sparkles size={13} />
                      ×{hero?.potions.OVERCLOCK}
                    </div>
                  )}
                </div>
              )}

              <div className="buff-pills">
                {hero && hero.shield > 0 && (
                  <span className="buff-tag" style={{ background: 'rgba(56,189,248,0.2)', color: '#38bdf8' }}>
                    <Shield size={10} style={{ verticalAlign: -1, marginRight: 3 }} />
                    {Math.ceil(hero.shield)}
                  </span>
                )}
                {hero && hero.overdriveTicks > 0 && (
                  <span className="buff-tag" style={{ background: 'rgba(255,42,109,0.22)', color: '#ff2a6d' }}>
                    OVERDRIVE
                  </span>
                )}
                {hero && hero.overclockTicks > 0 && (
                  <span className="buff-tag" style={{ background: 'rgba(249,200,14,0.2)', color: '#f9c80e' }}>
                    OVERCLOCK
                  </span>
                )}
              </div>
            </div>
          )}

          <ArenaCanvas
            frame={frame}
            prevFrame={prevFrame}
            frameTimestamp={frameTimestamp}
            tickIntervalMs={tickIntervalMs}
            showFirstTimeNudge={selectedFloor === 1 && !hasEverRun && !playing}
            showRadar={selectedFloor >= 3}
            showCodeVisuals={true}
            bestEndlessWave={profile.bestEndlessWave}
            onReplay={() => compileAndRun()}
            nextStageName={nextStage?.name}
            onNextStage={() => nextStage && handleStageSelect(nextStage.floor)}
          />

          {currentStage?.showAbilities && visibleAbilities.length > 0 && (
            <div
              className="ability-dock"
              style={{ gridTemplateColumns: `repeat(${Math.min(6, visibleAbilities.length)}, minmax(0, 1fr))` }}
            >
              {visibleAbilities.map((ab) => {
                const cdPct = ab.maxCooldown > 0 ? (ab.cooldown / ab.maxCooldown) * 100 : 0;
                return (
                  <div
                    key={ab.id}
                    className={`ability-card ${ab.cooldown > 0 ? 'on-cd' : ''}`}
                    title={`${ab.name} (${ab.energyCost} EN)`}
                  >
                    <div className="ability-top">
                      <span style={{ color: '#05d9e8' }}>{ab.energyCost > 0 ? `${ab.energyCost} EN` : 'FREE'}</span>
                      <span style={{ color: ab.cooldown > 0 ? '#f9c80e' : '#00ff9f' }}>
                        {ab.cooldown > 0 ? `${ab.cooldown}t` : 'RDY'}
                      </span>
                    </div>
                    <div className="ability-name">{ab.name}</div>
                    {ab.cooldown > 0 && <div className="ability-cd-bar" style={{ width: `${cdPct}%` }} />}
                  </div>
                );
              })}
            </div>
          )}

          <div className="controls-console">
            <div className="playback-bar">
              <button
                className={`icon-btn ${playing ? 'active' : ''}`}
                onClick={() => {
                  if (!hasRunCurrentLevel || !frame || frame.status !== 'RUNNING') {
                    compileAndRun();
                  } else {
                    setPlaying((p) => !p);
                  }
                }}
              >
                {playing ? <Pause size={14} /> : <Play size={14} />}
              </button>

              <button className="icon-btn" onClick={handleStep} title="Step 1 tick">
                <StepForward size={14} />
              </button>

              <button
                className="icon-btn"
                onClick={() => currentStage && loadLevelPreview(currentStage, false)}
                title="Reset arena"
              >
                <RotateCcw size={14} />
              </button>

              {[1, 2, 4].map((sp) => (
                <button
                  key={sp}
                  className={`icon-btn ${speed === sp ? 'active' : ''}`}
                  onClick={() => setSpeed(sp)}
                  style={{ padding: '0 7px', fontFamily: 'var(--font-mono)', fontSize: 11 }}
                >
                  {sp}x
                </button>
              ))}

              <button
                className={`icon-btn ${audioOn ? 'active' : ''}`}
                onClick={() => setAudioOn((a) => !a)}
                title="Sound"
              >
                {audioOn ? <Volume2 size={14} /> : <VolumeX size={14} />}
              </button>
            </div>

            <div className={`console-box ${consoleLogs.length > 0 ? 'has-logs' : ''}`} aria-label="Console">
              {consoleLogs.length === 0 ? (
                <div className="console-empty">
                  <span className="console-badge">CONSOLE</span>
                  <span>hero.log() &amp; errors</span>
                </div>
              ) : (
                consoleLogs.map((entry, idx) => (
                  <div key={idx} className={`console-line ${entry.kind}`}>
                    {entry.text}
                  </div>
                ))
              )}
            </div>
          </div>
        </section>

        {/* RIGHT PANE: Compact Mission Card + Real Java PlayerBrain IDE */}
        <section className="ide-pane">
          <div className="ide-header">
            <div className="ide-tabs">
              <button
                className={`ide-tab ${rightTab === 'code' ? 'active' : ''}`}
                onClick={() => setRightTab('code')}
              >
                <Terminal size={13} />
                PlayerBrain.java
              </button>
              <button
                className={`ide-tab ${rightTab === 'docs' ? 'active' : ''}`}
                onClick={() => setRightTab('docs')}
              >
                <BookOpen size={13} />
                API
              </button>
              <button
                className={`ide-tab ${rightTab === 'progress' ? 'active' : ''}`}
                onClick={() => setRightTab('progress')}
              >
                <Award size={13} />
                Unlocks
              </button>
            </div>

            <button
              className="deploy-btn"
              onClick={() => compileAndRun()}
              disabled={compiling}
            >
              <Play size={13} fill="#04101c" />
              {compiling ? 'COMPILING...' : 'RUN'}
            </button>
          </div>

          <div className="ide-body">
            {rightTab === 'code' && (
              <>
                {currentStage && (
                  <div className="mission-card">
                    <div className="mission-header">
                      <div style={{ display: 'flex', alignItems: 'center', gap: 7 }}>
                        <span className="mission-badge">
                          L{currentStage.floor} · {currentStage.name.toUpperCase()}
                        </span>
                        <span className="mission-tag">{currentStage.conceptTag}</span>
                      </div>

                      <div className="mission-actions">
                        {currentStage.floor > 1 && localStorage.getItem(LEVEL_CODE_PREFIX + (currentStage.floor - 1)) && (
                          <button
                            className="mini-btn"
                            onClick={() => {
                              const prev = localStorage.getItem(LEVEL_CODE_PREFIX + (currentStage.floor - 1));
                              if (prev) handleCodeChange(prev);
                            }}
                            title={`Copy your saved code from Level ${currentStage.floor - 1}`}
                          >
                            From L{currentStage.floor - 1}
                          </button>
                        )}
                        <button
                          className="mini-btn gold"
                          onClick={() => setShowHint((h) => !h)}
                          title="Toggle hint"
                        >
                          <Lightbulb size={12} />
                          Hint
                        </button>
                        <button
                          className="mini-btn"
                          onClick={() => handleCodeChange(currentStage.solutionCode)}
                          title="Load working solution"
                        >
                          <Wand2 size={12} />
                          Solve
                        </button>
                        <button
                          className="mini-btn"
                          onClick={() => loadLevelPreview(currentStage, true)}
                          title="Reset to empty template"
                        >
                          <RotateCcw size={12} />
                        </button>
                      </div>
                    </div>

                    <div className="mission-goal">{currentStage.goalText}</div>

                    <div className="cmd-chip-list">
                      {currentStage.commands.map((cmd) => (
                        <button
                          key={cmd.code}
                          className="cmd-chip"
                          onClick={() => handleInsertCommand(cmd.code, cmd.topOfTick)}
                        >
                          <div>
                            <div className="cmd-chip-code">{cmd.code}</div>
                            <div className="cmd-chip-desc">{cmd.explain}</div>
                          </div>
                          <Plus size={14} color="#00ff9f" style={{ flexShrink: 0 }} />
                        </button>
                      ))}
                    </div>

                    {showHint && <div className="mission-hint">{currentStage.hintText}</div>}
                  </div>
                )}

                <JavaEditor
                  value={code}
                  onChange={handleCodeChange}
                  onRunShortcut={compileAndRun}
                  diagnostics={diagnostics}
                />

                {diagnostics.length > 0 && (
                  <div className="diagnostics-drawer">
                    {diagnostics.map((d, i) => (
                      <div key={i} className="diag-item">
                        Line {d.line}: {d.message}
                      </div>
                    ))}
                  </div>
                )}
              </>
            )}

            {rightTab === 'docs' && (
              <ApiDocsPanel
                heroLevel={hero?.level ?? profile.level}
                sandboxUnlock={sandboxUnlock}
                onInsertSnippet={(snippet) => handleInsertCommand(snippet, false)}
              />
            )}

            {rightTab === 'progress' && (
              <div className="docs-scroll">
                <div className="doc-card" style={{ borderColor: 'rgba(5, 217, 232, 0.35)' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10 }}>
                    <div>
                      <div style={{ fontFamily: 'var(--font-display)', fontSize: 14, color: '#05d9e8' }}>
                        {profile.clearedFloors.length} / 8 LEVELS CLEARED
                      </div>
                      <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 3 }}>
                        Best Endless Wave: {profile.bestEndlessWave}
                      </div>
                    </div>
                    <button
                      className={`toggle-btn ${sandboxUnlock ? 'on' : ''}`}
                      onClick={() => setSandboxUnlock((s) => !s)}
                    >
                      {sandboxUnlock ? 'Sandbox: ON' : 'Unlock All APIs'}
                    </button>
                  </div>
                </div>

                {abilitiesMeta.map((ab) => {
                  const unlocked =
                    sandboxUnlock || (hero?.level ?? profile.level) >= ab.requiredLevel;
                  return (
                    <div
                      key={ab.id}
                      className="doc-card"
                      style={{
                        borderColor: unlocked ? 'rgba(0, 255, 159, 0.32)' : 'rgba(148, 163, 184, 0.14)',
                        opacity: unlocked ? 1 : 0.72,
                      }}
                    >
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                        <span className="doc-sig" style={{ color: unlocked ? '#00ff9f' : '#94a3b8' }}>
                          {ab.name}
                        </span>
                        <span style={{ fontSize: 11, fontFamily: 'var(--font-mono)', color: unlocked ? '#00ff9f' : '#f9c80e' }}>
                          {unlocked ? 'UNLOCKED' : <><Lock size={10} /> LV {ab.requiredLevel}</>}
                        </span>
                      </div>
                      <div className="doc-desc">{ab.description}</div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {compileMs !== null && (
            <div className="ide-footer">
              <span>
                {diagnostics.length === 0
                  ? `✓ Compiled (${compileMs}ms)`
                  : `✗ ${diagnostics.length} error(s)`}
              </span>
              <span style={{ color: '#475569' }}>Java 21</span>
            </div>
          )}
        </section>
      </main>
    </div>
  );
};
