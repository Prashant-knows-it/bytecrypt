import React, { useEffect, useRef } from 'react';
import { EnemyData, HazardData, PickupData, SwitchData, TickFrame, VisualEvent } from '../types';
import { sound } from '../sound';

interface ArenaCanvasProps {
  frame: TickFrame | null;
  prevFrame: TickFrame | null;
  frameTimestamp: number;
  tickIntervalMs: number;
  showFirstTimeNudge: boolean;
  showRadar: boolean;
  showCodeVisuals: boolean;
  bestEndlessWave?: number;
  onReplay: () => void;
  onNextStage?: () => void;
  nextStageName?: string;
}

interface Particle {
  x: number;
  y: number;
  vx: number;
  vy: number;
  life: number;
  maxLife: number;
  size: number;
  color: string;
}

interface FloatingText {
  x: number;
  y: number;
  vy: number;
  text: string;
  color: string;
  life: number;
  maxLife: number;
  big?: boolean;
}

interface ShockRing {
  x: number;
  y: number;
  maxRadius: number;
  color: string;
  life: number;
  maxLife: number;
}

interface SlashArc {
  x: number;
  y: number;
  angle: number;
  radius: number;
  color: string;
  life: number;
  maxLife: number;
}

interface DashGhost {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  color: string;
  life: number;
  maxLife: number;
}

interface LightningArc {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  color: string;
  life: number;
  maxLife: number;
}

export const ArenaCanvas: React.FC<ArenaCanvasProps> = ({
  frame,
  prevFrame,
  frameTimestamp,
  tickIntervalMs,
  showFirstTimeNudge,
  showRadar,
  showCodeVisuals,
  bestEndlessWave,
  onReplay,
  onNextStage,
  nextStageName,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const stateRef = useRef({
    frame,
    prevFrame,
    frameTimestamp,
    tickIntervalMs,
    showRadar,
    showCodeVisuals,
    lastProcessedTick: -1,
  });

  const fxRef = useRef({
    particles: [] as Particle[],
    texts: [] as FloatingText[],
    rings: [] as ShockRing[],
    slashes: [] as SlashArc[],
    dashes: [] as DashGhost[],
    lightnings: [] as LightningArc[],
    shake: 0,
  });

  // Sync props and ingest new visual events once per tick
  useEffect(() => {
    stateRef.current.frame = frame;
    stateRef.current.prevFrame = prevFrame;
    stateRef.current.frameTimestamp = frameTimestamp;
    stateRef.current.tickIntervalMs = tickIntervalMs;
    stateRef.current.showRadar = showRadar;
    stateRef.current.showCodeVisuals = showCodeVisuals;

    if (!frame) return;
    if (frame.tick === 0) {
      fxRef.current = {
        particles: [],
        texts: [],
        rings: [],
        slashes: [],
        dashes: [],
        lightnings: [],
        shake: 0,
      };
      stateRef.current.lastProcessedTick = 0;
      return;
    }

    if (frame.tick !== stateRef.current.lastProcessedTick) {
      stateRef.current.lastProcessedTick = frame.tick;
      for (const ev of frame.events) {
        ingestEvent(ev);
      }
      // Hero movement thruster spark
      if (Math.hypot(frame.hero.vx, frame.hero.vy) > 1.5) {
        fxRef.current.particles.push({
          x: frame.hero.x - Math.cos(frame.hero.facing) * 14,
          y: frame.hero.y - Math.sin(frame.hero.facing) * 14,
          vx: -Math.cos(frame.hero.facing) * 1.4 + (Math.random() - 0.5) * 0.8,
          vy: -Math.sin(frame.hero.facing) * 1.4 + (Math.random() - 0.5) * 0.8,
          life: 14,
          maxLife: 14,
          size: 2.6,
          color: frame.hero.overdriveTicks > 0 ? '#ff2a6d' : '#05d9e8',
        });
      }
    }
  }, [frame, prevFrame, frameTimestamp, tickIntervalMs, showRadar, showCodeVisuals]);

  function spawnBurst(x: number, y: number, color: string, count: number, speed = 3.6) {
    const arr = fxRef.current.particles;
    const allowed = Math.min(count, 20);
    for (let i = 0; i < allowed; i++) {
      if (arr.length >= 85) arr.shift();
      const ang = Math.random() * Math.PI * 2;
      const spd = (0.4 + Math.random() * 0.9) * speed;
      arr.push({
        x,
        y,
        vx: Math.cos(ang) * spd,
        vy: Math.sin(ang) * spd,
        life: 14 + Math.random() * 14,
        maxLife: 28,
        size: 1.8 + Math.random() * 2.2,
        color,
      });
    }
  }

  function ingestEvent(ev: VisualEvent) {
    const fx = fxRef.current;
    sound.playEvent(ev.type);

    switch (ev.type) {
      case 'SLASH':
        fx.slashes.push({ x: ev.x, y: ev.y, angle: ev.a, radius: ev.b, color: ev.color, life: 10, maxLife: 10 });
        break;
      case 'DASH':
        fx.dashes.push({ x1: ev.x, y1: ev.y, x2: ev.a, y2: ev.b, color: ev.color, life: 16, maxLife: 16 });
        spawnBurst(ev.x, ev.y, '#00f5d4', 10, 2.8);
        spawnBurst(ev.a, ev.b, '#00f5d4', 12, 3.4);
        break;
      case 'EMP_NOVA':
      case 'PYLON_SHOCK':
      case 'EXPLOSION':
        fx.rings.push({ x: ev.x, y: ev.y, maxRadius: Math.max(60, ev.a), color: ev.color, life: 22, maxLife: 22 });
        spawnBurst(ev.x, ev.y, ev.color, 24, 5.2);
        fx.shake = Math.max(fx.shake, 7);
        break;
      case 'LIGHTNING':
        fx.lightnings.push({ x1: ev.x, y1: ev.y, x2: ev.a, y2: ev.b, color: ev.color, life: 14, maxLife: 14 });
        break;
      case 'KILL':
        spawnBurst(ev.x, ev.y, ev.color, ev.b > 0 ? 45 : 22, ev.b > 0 ? 6.2 : 4.2);
        fx.rings.push({ x: ev.x, y: ev.y, maxRadius: ev.a * 2.6, color: ev.color, life: 18, maxLife: 18 });
        fx.shake = Math.max(fx.shake, ev.b > 0 ? 11 : 4);
        break;
      case 'LEVEL_UP':
      case 'OVERDRIVE':
      case 'VICTORY':
        fx.rings.push({ x: ev.x, y: ev.y, maxRadius: 150, color: ev.color, life: 28, maxLife: 28 });
        spawnBurst(ev.x, ev.y, ev.color, 34, 5.0);
        fx.shake = Math.max(fx.shake, 6);
        break;
      case 'POTION':
      case 'PICKUP':
      case 'SHIELD':
      case 'BUFF':
        spawnBurst(ev.x, ev.y, ev.color, 14, 2.8);
        fx.rings.push({ x: ev.x, y: ev.y, maxRadius: 48, color: ev.color, life: 14, maxLife: 14 });
        break;
      case 'HERO_HURT':
        spawnBurst(ev.x, ev.y, '#ff2a6d', 12, 3.6);
        fx.shake = Math.max(fx.shake, 6);
        break;
      case 'DAMAGE':
        spawnBurst(ev.x, ev.y, ev.b > 0 ? '#f9c80e' : '#05d9e8', ev.b > 0 ? 12 : 6, 3.0);
        if (ev.b > 0) fx.shake = Math.max(fx.shake, 3.5);
        break;
      case 'SPARK':
        spawnBurst(ev.x, ev.y, ev.color, 5, 2.2);
        break;
      default:
        break;
    }

    if (ev.text) {
      const isBig = ['LEVEL_UP', 'VICTORY', 'WAVE_CLEAR', 'BOSS_PHASE', 'OVERDRIVE', 'HERO_DEATH'].includes(ev.type);
      if (fx.texts.length >= 22) fx.texts.shift();
      fx.texts.push({
        x: ev.x + (Math.random() - 0.5) * 14,
        y: ev.y - (isBig ? 24 : 8),
        vy: isBig ? -0.75 : -1.15,
        text: ev.text,
        color: ev.color || '#ffffff',
        life: isBig ? 60 : 32,
        maxLife: isBig ? 60 : 32,
        big: isBig,
      });
    }
    if (fx.rings.length > 12) fx.rings.splice(0, fx.rings.length - 12);
    if (fx.slashes.length > 8) fx.slashes.splice(0, fx.slashes.length - 8);
    if (fx.lightnings.length > 16) fx.lightnings.splice(0, fx.lightnings.length - 16);
  }

  useEffect(() => {
    let rafId = 0;

    const render = (now: number) => {
      rafId = requestAnimationFrame(render);
      const canvas = canvasRef.current;
      const s = stateRef.current;
      if (!canvas) return;
      const ctx = canvas.getContext('2d');
      if (!ctx) return;

      const dpr = window.devicePixelRatio || 1;
      const rect = canvas.getBoundingClientRect();
      const cw = Math.max(1, Math.floor(rect.width * dpr));
      const ch = Math.max(1, Math.floor(rect.height * dpr));
      if (canvas.width !== cw || canvas.height !== ch) {
        canvas.width = cw;
        canvas.height = ch;
      }

      ctx.save();
      ctx.scale(dpr, dpr);
      const vw = rect.width;
      const vh = rect.height;

      // Clear void
      ctx.fillStyle = '#040710';
      ctx.fillRect(0, 0, vw, vh);

      const f = s.frame;
      if (!f) {
        ctx.fillStyle = '#64748b';
        ctx.font = '600 14px "JetBrains Mono", monospace';
        ctx.textAlign = 'center';
        ctx.fillText('Press COMPILE & RUN (Ctrl+Enter) to deploy your Java HeroBrain', vw / 2, vh / 2);
        ctx.restore();
        return;
      }

      const scale = Math.min(vw / f.arenaW, vh / f.arenaH);
      const offsetX = (vw - f.arenaW * scale) / 2;
      const offsetY = (vh - f.arenaH * scale) / 2;

      const fx = fxRef.current;
      const shakeX = fx.shake > 0.2 ? (Math.random() - 0.5) * fx.shake : 0;
      const shakeY = fx.shake > 0.2 ? (Math.random() - 0.5) * fx.shake : 0;
      fx.shake *= 0.85;

      ctx.translate(offsetX + shakeX, offsetY + shakeY);
      ctx.scale(scale, scale);

      const elapsed = Math.max(0, now - s.frameTimestamp);
      const alpha = s.prevFrame && s.prevFrame.tick === f.tick - 1
        ? Math.min(1, elapsed / Math.max(16, s.tickIntervalMs))
        : 1;
      const timeSec = now * 0.001;

      // 1. Cyber Floor Grid
      drawArenaFloor(ctx, f.arenaW, f.arenaH, timeSec);

      // 1b. Goal Portal (for navigation levels like Level 1)
      if (f.portal) {
        drawGoalPortal(ctx, f.portal.x, f.portal.y, f.hero.x, f.hero.y, timeSec);
      }

      // 2. Hazards (under entities)
      for (const h of f.hazards) {
        drawHazard(ctx, h, timeSec);
      }

      // 3. Switches / Pylons
      for (const sw of f.switches) {
        drawSwitch(ctx, sw, timeSec);
      }

      // 4. Walls / Cyber Pillars
      for (const w of f.walls) {
        drawWall(ctx, w.x, w.y, w.w, w.h);
      }

      // 5. Pickups
      for (const p of f.pickups) {
        drawPickup(ctx, p, timeSec);
      }

      // 6. Optional Radar Ranges
      const heroX = s.prevFrame && s.prevFrame.tick === f.tick - 1
        ? lerp(s.prevFrame.hero.x, f.hero.x, alpha)
        : f.hero.x;
      const heroY = s.prevFrame && s.prevFrame.tick === f.tick - 1
        ? lerp(s.prevFrame.hero.y, f.hero.y, alpha)
        : f.hero.y;

      if (s.showRadar) {
        ctx.save();
        ctx.setLineDash([5, 6]);
        ctx.strokeStyle = 'rgba(5, 217, 232, 0.22)';
        ctx.lineWidth = 1.2;
        ctx.beginPath();
        ctx.arc(heroX, heroY, 72, 0, Math.PI * 2);
        ctx.stroke();

        ctx.strokeStyle = 'rgba(168, 85, 247, 0.16)';
        ctx.beginPath();
        ctx.arc(heroX, heroY, 175, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }

      // 7. Dash afterimage trails
      for (let i = fx.dashes.length - 1; i >= 0; i--) {
        const d = fx.dashes[i];
        const ratio = d.life / d.maxLife;
        ctx.save();
        ctx.strokeStyle = d.color;
        ctx.globalAlpha = ratio * 0.7;
        ctx.lineWidth = 12 * ratio;
        ctx.lineCap = 'round';
        ctx.beginPath();
        ctx.moveTo(d.x1, d.y1);
        ctx.lineTo(d.x2, d.y2);
        ctx.stroke();
        ctx.restore();
        d.life--;
        if (d.life <= 0) fx.dashes.splice(i, 1);
      }

      // 8. Enemies (interpolated by id)
      const prevEnemyMap = new Map<string, EnemyData>();
      if (s.prevFrame) {
        for (const pe of s.prevFrame.enemies) prevEnemyMap.set(pe.id, pe);
      }
      for (const e of f.enemies) {
        const pe = prevEnemyMap.get(e.id);
        const ex = pe ? lerp(pe.x, e.x, alpha) : e.x;
        const ey = pe ? lerp(pe.y, e.y, alpha) : e.y;
        drawEnemy(ctx, e, ex, ey, heroX, heroY, timeSec);
      }

      // 9. Hero
      drawHero(ctx, f, heroX, heroY, timeSec);

      // 10. Projectiles (fast layered neon glow without heavy shadowBlur)
      const prevProjMap = new Map<string, { x: number; y: number }>();
      if (s.prevFrame) {
        for (const pp of s.prevFrame.projectiles) prevProjMap.set(pp.id, pp);
      }
      for (const pr of f.projectiles) {
        const pp = prevProjMap.get(pr.id);
        const px = pp ? lerp(pp.x, pr.x, alpha) : pr.x;
        const py = pp ? lerp(pp.y, pr.y, alpha) : pr.y;
        const color = pr.fromHero ? '#e879f9' : '#ff2a6d';
        ctx.strokeStyle = pr.fromHero ? 'rgba(232, 121, 249, 0.35)' : 'rgba(255, 42, 109, 0.35)';
        ctx.lineWidth = pr.fromHero ? 9 : 7.5;
        ctx.beginPath();
        ctx.moveTo(px - pr.vx * 1.15, py - pr.vy * 1.15);
        ctx.lineTo(px, py);
        ctx.stroke();

        ctx.strokeStyle = color;
        ctx.lineWidth = pr.fromHero ? 4 : 3.2;
        ctx.beginPath();
        ctx.moveTo(px - pr.vx * 1.1, py - pr.vy * 1.1);
        ctx.lineTo(px, py);
        ctx.stroke();

        ctx.fillStyle = '#ffffff';
        ctx.beginPath();
        ctx.arc(px, py, pr.radius * 0.6, 0, Math.PI * 2);
        ctx.fill();
      }

      // 11. Slash Arcs
      for (let i = fx.slashes.length - 1; i >= 0; i--) {
        const sl = fx.slashes[i];
        const ratio = sl.life / sl.maxLife;
        ctx.save();
        ctx.strokeStyle = sl.color;
        ctx.shadowColor = sl.color;
        ctx.shadowBlur = 18;
        ctx.globalAlpha = ratio;
        ctx.lineWidth = 7 * ratio + 2;
        ctx.beginPath();
        ctx.arc(sl.x, sl.y, sl.radius * (1.06 - ratio * 0.14), sl.angle - 0.95, sl.angle + 0.95);
        ctx.stroke();
        ctx.restore();
        sl.life--;
        if (sl.life <= 0) fx.slashes.splice(i, 1);
      }

      // 12. Shockwave Rings
      for (let i = fx.rings.length - 1; i >= 0; i--) {
        const r = fx.rings[i];
        const progress = 1 - r.life / r.maxLife;
        const rad = Math.max(8, r.maxRadius * progress);
        ctx.save();
        ctx.strokeStyle = r.color;
        ctx.shadowColor = r.color;
        ctx.shadowBlur = 16;
        ctx.globalAlpha = (1 - progress) * 0.9;
        ctx.lineWidth = 4.5 * (1 - progress) + 1;
        ctx.beginPath();
        ctx.arc(r.x, r.y, rad, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        r.life--;
        if (r.life <= 0) fx.rings.splice(i, 1);
      }

      // 13. Lightning Bolts
      for (let i = fx.lightnings.length - 1; i >= 0; i--) {
        const l = fx.lightnings[i];
        const ratio = l.life / l.maxLife;
        ctx.save();
        ctx.strokeStyle = l.color;
        ctx.shadowColor = l.color;
        ctx.shadowBlur = 14;
        ctx.globalAlpha = ratio;
        ctx.lineWidth = 2.6;
        ctx.beginPath();
        ctx.moveTo(l.x1, l.y1);
        const segs = 6;
        for (let k = 1; k < segs; k++) {
          const t = k / segs;
          const jx = lerp(l.x1, l.x2, t) + (Math.random() - 0.5) * 18;
          const jy = lerp(l.y1, l.y2, t) + (Math.random() - 0.5) * 18;
          ctx.lineTo(jx, jy);
        }
        ctx.lineTo(l.x2, l.y2);
        ctx.stroke();
        ctx.restore();
        l.life--;
        if (l.life <= 0) fx.lightnings.splice(i, 1);
      }

      // 14. Particles (zero shadowBlur for locked 60fps in Endless waves)
      for (let i = fx.particles.length - 1; i >= 0; i--) {
        const pt = fx.particles[i];
        pt.x += pt.vx;
        pt.y += pt.vy;
        pt.vx *= 0.94;
        pt.vy *= 0.94;
        const ratio = pt.life / pt.maxLife;
        ctx.globalAlpha = Math.max(0, ratio);
        ctx.fillStyle = pt.color;
        ctx.beginPath();
        ctx.arc(pt.x, pt.y, pt.size * ratio + 0.6, 0, Math.PI * 2);
        ctx.fill();
        pt.life--;
        if (pt.life <= 0) fx.particles.splice(i, 1);
      }
      ctx.globalAlpha = 1;

      // 15. Player Java Debug Visuals (hero.drawLine & hero.drawMarker)
      if (s.showCodeVisuals && f.debug.length > 0) {
        for (const d of f.debug) {
          ctx.save();
          ctx.strokeStyle = d.color;
          ctx.fillStyle = d.color;
          if (d.kind === 'line') {
            ctx.setLineDash([4, 4]);
            ctx.lineWidth = 1.6;
            ctx.globalAlpha = 0.72;
            ctx.beginPath();
            ctx.moveTo(d.x1, d.y1);
            ctx.lineTo(d.x2, d.y2);
            ctx.stroke();
          } else {
            ctx.globalAlpha = 0.92;
            ctx.beginPath();
            ctx.arc(d.x1, d.y1, 5, 0, Math.PI * 2);
            ctx.stroke();
            if (d.label) {
              ctx.font = '700 10px "JetBrains Mono", monospace';
              ctx.textAlign = 'center';
              ctx.fillText(d.label, d.x1, d.y1 - 9);
            }
          }
          ctx.restore();
        }
      }

      // 16. Floating Combat Text (fast outlined text without heavy shadowBlur)
      ctx.textAlign = 'center';
      for (let i = fx.texts.length - 1; i >= 0; i--) {
        const t = fx.texts[i];
        t.y += t.vy;
        const ratio = t.life / t.maxLife;
        ctx.globalAlpha = Math.min(1, ratio * 1.4);
        ctx.font = t.big
          ? '800 15px "Orbitron", sans-serif'
          : '700 12px "JetBrains Mono", monospace';
        ctx.fillStyle = '#040710';
        ctx.fillText(t.text, t.x + 1, t.y + 1);
        ctx.fillStyle = t.color;
        ctx.fillText(t.text, t.x, t.y);
        t.life--;
        if (t.life <= 0) fx.texts.splice(i, 1);
      }
      ctx.globalAlpha = 1;

      ctx.restore();
    };

    rafId = requestAnimationFrame(render);
    return () => cancelAnimationFrame(rafId);
  }, []);

  const boss = frame?.enemies.find((e) => e.boss);

  return (
    <div className="canvas-shell">
      <canvas ref={canvasRef} className="arena-canvas" />

      {frame && (
        <div className="canvas-overlay-top">
          <div className="wave-pill">
            LEVEL {frame.floor}: {frame.stageName.toUpperCase()}
            {frame.winCondition === 'PICKUPS' && `  ·  CRYSTALS LEFT: ${frame.pickups.length}`}
            {frame.winCondition === 'ELIMINATE' && `  ·  ENEMIES: ${frame.enemies.length}`}
            {frame.endless && `  ·  WAVE ${frame.wave}${bestEndlessWave ? ` (BEST ${bestEndlessWave})` : ''}`}
            {frame.tick > 0 && `  ·  TICK ${frame.tick}`}
          </div>

          {boss && (
            <div className="boss-bar-wrap">
              <div className="boss-bar-header">
                <span>NULL WARDEN // PHASE {boss.phase}</span>
                <span>
                  {Math.ceil(boss.hp)} / {Math.ceil(boss.maxHp)}
                </span>
              </div>
              <div className="boss-bar-track">
                <div
                  className="boss-bar-fill"
                  style={{ width: `${Math.max(0, (boss.hp / boss.maxHp) * 100)}%` }}
                />
              </div>
            </div>
          )}
        </div>
      )}

      {frame && showFirstTimeNudge && frame.status === 'RUNNING' && (
        <div className="ready-banner">
          Add <code>hero.move(Direction.EAST);</code> on the right, then press <strong>RUN</strong>
        </div>
      )}

      {frame && frame.status !== 'RUNNING' && (
        <div className="result-overlay">
          <div className={`result-card ${frame.status !== 'VICTORY' ? 'defeat' : ''}`}>
            <div
              className="result-title"
              style={{
                color:
                  frame.status === 'VICTORY'
                    ? '#00ff9f'
                    : frame.status === 'ERROR'
                      ? '#f9c80e'
                      : '#ff2a6d',
              }}
            >
              {frame.status === 'VICTORY'
                ? `LEVEL ${frame.floor} CLEARED!`
                : frame.status === 'ERROR'
                  ? 'CODE RUNTIME ERROR'
                  : 'TRY AGAIN'}
            </div>
            <p style={{ fontSize: 13, color: '#cbd5e1', lineHeight: 1.5 }}>
              {frame.status === 'VICTORY'
                ? `Nice work! Your Java code beat "${frame.stageName}" in ${frame.tick} ticks.`
                : frame.status === 'ERROR'
                  ? frame.error || 'Runtime exception occurred in PlayerBrain.'
                  : 'Your hero was defeated! Check the Mission Hint or tweak your Java code and run again.'}
            </p>
            <div className="result-stats">
              <div className="stat-box">
                <div className="stat-box-val">{frame.tick}</div>
                <div className="stat-box-lbl">Ticks</div>
              </div>
              <div className="stat-box">
                <div className="stat-box-val" style={{ color: '#00ff9f' }}>
                  {frame.stats.kills}
                </div>
                <div className="stat-box-lbl">Enemies</div>
              </div>
              <div className="stat-box">
                <div className="stat-box-val" style={{ color: '#f9c80e' }}>
                  +{frame.stats.xpEarned}
                </div>
                <div className="stat-box-lbl">XP</div>
              </div>
            </div>
            <div style={{ display: 'flex', justifyContent: 'center', gap: 10 }}>
              <button className="secondary-btn" onClick={onReplay}>
                Run Again
              </button>
              {frame.status === 'VICTORY' && nextStageName && onNextStage && (
                <button className="primary-btn" onClick={onNextStage}>
                  Next: {nextStageName} →
                </button>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

function lerp(a: number, b: number, t: number) {
  return a + (b - a) * t;
}

function drawArenaFloor(ctx: CanvasRenderingContext2D, w: number, h: number, timeSec: number) {
  const grad = ctx.createRadialGradient(w / 2, h / 2, 40, w / 2, h / 2, w * 0.65);
  grad.addColorStop(0, '#0a1326');
  grad.addColorStop(1, '#040710');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, w, h);

  // Grid lines
  ctx.strokeStyle = 'rgba(56, 189, 248, 0.065)';
  ctx.lineWidth = 1;
  const step = 48;
  ctx.beginPath();
  for (let x = 0; x <= w; x += step) {
    ctx.moveTo(x, 0);
    ctx.lineTo(x, h);
  }
  for (let y = 0; y <= h; y += step) {
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
  }
  ctx.stroke();

  // Subtle circuit intersections
  ctx.fillStyle = `rgba(5, 217, 232, ${0.14 + Math.sin(timeSec * 2) * 0.04})`;
  for (let x = step; x < w; x += step * 2) {
    for (let y = step; y < h; y += step * 2) {
      ctx.fillRect(x - 1.5, y - 1.5, 3, 3);
    }
  }

  // Glowing neon arena border
  ctx.save();
  ctx.strokeStyle = 'rgba(5, 217, 232, 0.42)';
  ctx.lineWidth = 2.5;
  ctx.shadowColor = '#05d9e8';
  ctx.shadowBlur = 12;
  ctx.strokeRect(10, 10, w - 20, h - 20);
  ctx.restore();
}

function drawWall(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number) {
  ctx.fillStyle = '#0e1933';
  ctx.strokeStyle = 'rgba(5, 217, 232, 0.55)';
  ctx.lineWidth = 2;
  ctx.fillRect(x, y, w, h);
  ctx.strokeRect(x, y, w, h);

  // Inner cyber accent
  ctx.strokeStyle = 'rgba(56, 189, 248, 0.16)';
  ctx.lineWidth = 1;
  ctx.strokeRect(x + 6, y + 6, w - 12, h - 12);
}

function drawHazard(ctx: CanvasRenderingContext2D, h: HazardData, timeSec: number) {
  ctx.save();
  if (h.disabled) {
    ctx.globalAlpha = 0.25;
  }

  if (h.type === 'LASER_BEAM') {
    // Emitter pads
    for (const [ex, ey] of [[h.x, h.y], [h.endX, h.endY]]) {
      ctx.fillStyle = '#1e293b';
      ctx.strokeStyle = h.active ? '#ff2a6d' : '#64748b';
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.arc(ex, ey, 9, 0, Math.PI * 2);
      ctx.fill();
      ctx.stroke();
    }
    if (h.active) {
      ctx.strokeStyle = '#ff2a6d';
      ctx.shadowColor = '#ff2a6d';
      ctx.shadowBlur = 20;
      ctx.lineWidth = 11 + Math.sin(timeSec * 25) * 2;
      ctx.beginPath();
      ctx.moveTo(h.x, h.y);
      ctx.lineTo(h.endX, h.endY);
      ctx.stroke();

      ctx.strokeStyle = '#ffffff';
      ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.moveTo(h.x, h.y);
      ctx.lineTo(h.endX, h.endY);
      ctx.stroke();
    } else if (!h.disabled && h.ticksUntilActive <= 28) {
      ctx.strokeStyle = `rgba(249, 200, 14, ${0.4 + Math.sin(timeSec * 24) * 0.3})`;
      ctx.setLineDash([7, 7]);
      ctx.lineWidth = 2.5;
      ctx.beginPath();
      ctx.moveTo(h.x, h.y);
      ctx.lineTo(h.endX, h.endY);
      ctx.stroke();
    }
  } else if (h.type === 'SPIKE_TRAP') {
    ctx.beginPath();
    ctx.arc(h.x, h.y, h.radius, 0, Math.PI * 2);
    ctx.fillStyle = h.active
      ? 'rgba(255, 42, 109, 0.28)'
      : h.ticksUntilActive <= 22 && !h.disabled
        ? 'rgba(249, 200, 14, 0.16)'
        : 'rgba(30, 41, 59, 0.42)';
    ctx.fill();
    ctx.strokeStyle = h.active ? '#ff2a6d' : h.ticksUntilActive <= 22 && !h.disabled ? '#f9c80e' : 'rgba(148,163,184,0.22)';
    ctx.lineWidth = 2;
    ctx.stroke();

    if (h.active) {
      ctx.fillStyle = '#ff2a6d';
      ctx.shadowColor = '#ff2a6d';
      ctx.shadowBlur = 10;
      for (let i = 0; i < 6; i++) {
        const a = (Math.PI * 2 * i) / 6 + timeSec * 1.2;
        const sx = h.x + Math.cos(a) * (h.radius * 0.55);
        const sy = h.y + Math.sin(a) * (h.radius * 0.55);
        ctx.beginPath();
        ctx.arc(sx, sy, 4.5, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  } else if (h.type === 'PLASMA_POOL') {
    const grad = ctx.createRadialGradient(h.x, h.y, 4, h.x, h.y, h.radius);
    grad.addColorStop(0, 'rgba(168, 85, 247, 0.46)');
    grad.addColorStop(0.7, 'rgba(255, 42, 109, 0.22)');
    grad.addColorStop(1, 'rgba(168, 85, 247, 0)');
    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.arc(h.x, h.y, h.radius, 0, Math.PI * 2);
    ctx.fill();

    ctx.strokeStyle = 'rgba(217, 70, 239, 0.55)';
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.arc(h.x, h.y, h.radius * (0.88 + Math.sin(timeSec * 4) * 0.06), 0, Math.PI * 2);
    ctx.stroke();
  } else if (h.type === 'BOSS_SLAM') {
    ctx.beginPath();
    ctx.arc(h.x, h.y, h.radius, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 42, 109, 0.16)';
    ctx.fill();
    ctx.strokeStyle = '#ff2a6d';
    ctx.lineWidth = 2.5;
    ctx.stroke();

    // Inner contracting danger indicator
    const pct = Math.max(0, Math.min(1, 1 - h.ticksUntilActive / 26));
    ctx.beginPath();
    ctx.arc(h.x, h.y, h.radius * pct, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 42, 109, 0.34)';
    ctx.fill();
  }
  ctx.restore();
}

function drawSwitch(ctx: CanvasRenderingContext2D, sw: SwitchData, timeSec: number) {
  ctx.save();
  const color =
    sw.effectType === 'SHOCK_GRID'
      ? '#05d9e8'
      : sw.effectType === 'HEAL_STATION'
        ? '#00ff9f'
        : '#38bdf8';

  ctx.translate(sw.x, sw.y);
  ctx.strokeStyle = sw.ready ? color : 'rgba(148, 163, 184, 0.32)';
  ctx.fillStyle = sw.ready ? `${color}22` : 'rgba(15, 23, 42, 0.5)';
  ctx.lineWidth = 2;
  if (sw.ready) {
    ctx.shadowColor = color;
    ctx.shadowBlur = 14;
  }

  // Hexagon pylon base
  ctx.beginPath();
  for (let i = 0; i < 6; i++) {
    const a = (Math.PI / 3) * i + timeSec * (sw.ready ? 0.6 : 0);
    const px = Math.cos(a) * 20;
    const py = Math.sin(a) * 20;
    if (i === 0) ctx.moveTo(px, py);
    else ctx.lineTo(px, py);
  }
  ctx.closePath();
  ctx.fill();
  ctx.stroke();

  // Center core
  ctx.fillStyle = sw.ready ? color : '#475569';
  ctx.beginPath();
  ctx.arc(0, 0, 5.5, 0, Math.PI * 2);
  ctx.fill();

  // Label
  ctx.shadowBlur = 0;
  ctx.font = '700 9px "JetBrains Mono", monospace';
  ctx.textAlign = 'center';
  ctx.fillStyle = sw.ready ? color : '#64748b';
  ctx.fillText(sw.ready ? sw.label : `${sw.cooldown}t`, 0, 31);
  ctx.restore();
}

function drawPickup(ctx: CanvasRenderingContext2D, p: PickupData, timeSec: number) {
  const bob = Math.sin(timeSec * 4.5 + p.x) * 3.5;
  ctx.save();
  ctx.translate(p.x, p.y + bob);

  const colorMap: Record<PickupData['type'], string> = {
    HEALTH_POTION: '#00ff9f',
    ENERGY_POTION: '#05d9e8',
    OVERCLOCK_POTION: '#f9c80e',
    POWER_CORE: '#ff2a6d',
    SPEED_NODE: '#00f5d4',
    SHIELD_ORB: '#38bdf8',
    XP_SHARD: '#c084fc',
  };
  const labelMap: Record<PickupData['type'], string> = {
    HEALTH_POTION: 'HP',
    ENERGY_POTION: 'EN',
    OVERCLOCK_POTION: 'OC',
    POWER_CORE: '+ATK',
    SPEED_NODE: '+SPD',
    SHIELD_ORB: 'SHD',
    XP_SHARD: 'XP',
  };

  const color = colorMap[p.type];
  ctx.shadowColor = color;
  ctx.shadowBlur = 14;

  // Outer aura ring
  ctx.strokeStyle = `${color}66`;
  ctx.lineWidth = 1.5;
  ctx.beginPath();
  ctx.arc(0, 0, 14, 0, Math.PI * 2);
  ctx.stroke();

  if (p.type.includes('POTION')) {
    // Stylized cyber potion flask
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(0, 2, 7.5, 0, Math.PI * 2);
    ctx.fill();
    ctx.fillStyle = '#e2e8f0';
    ctx.fillRect(-3, -9, 6, 4);
  } else {
    // Glowing diamond crystal
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.moveTo(0, -10);
    ctx.lineTo(9, 0);
    ctx.lineTo(0, 10);
    ctx.lineTo(-9, 0);
    ctx.closePath();
    ctx.fill();
  }

  ctx.shadowBlur = 0;
  ctx.font = '700 8.5px "JetBrains Mono", monospace';
  ctx.textAlign = 'center';
  ctx.fillStyle = color;
  ctx.fillText(labelMap[p.type], 0, 23);
  ctx.restore();
}

function drawEnemy(
  ctx: CanvasRenderingContext2D,
  e: EnemyData,
  x: number,
  y: number,
  heroX: number,
  heroY: number,
  timeSec: number
) {
  ctx.save();
  ctx.translate(x, y);

  const angleToHero = Math.atan2(heroY - y, heroX - x);

  if (e.type === 'NULL_WARDEN') {
    // Multi-ring Boss sprite
    const mainColor = e.hitFlash ? '#ffffff' : e.phase >= 3 ? '#ff0055' : '#ff2a6d';
    ctx.shadowColor = mainColor;
    ctx.shadowBlur = 24;

    // Outer spinning segments
    ctx.save();
    ctx.rotate(timeSec * (e.phase >= 3 ? 2.4 : 1.3));
    ctx.strokeStyle = mainColor;
    ctx.lineWidth = 4;
    for (let i = 0; i < 4; i++) {
      ctx.beginPath();
      ctx.arc(0, 0, e.radius + 5, i * (Math.PI / 2) + 0.2, i * (Math.PI / 2) + 1.15);
      ctx.stroke();
    }
    ctx.restore();

    // Inner armored octagon
    ctx.fillStyle = '#190b24';
    ctx.strokeStyle = mainColor;
    ctx.lineWidth = 3;
    ctx.beginPath();
    for (let i = 0; i < 8; i++) {
      const a = (Math.PI / 4) * i - timeSec * 0.5;
      const px = Math.cos(a) * e.radius;
      const py = Math.sin(a) * e.radius;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Glowing eye visor
    ctx.fillStyle = '#f9c80e';
    ctx.beginPath();
    ctx.arc(Math.cos(angleToHero) * 10, Math.sin(angleToHero) * 10, 8, 0, Math.PI * 2);
    ctx.fill();
  } else if (e.type === 'TURRET') {
    const color = e.hitFlash ? '#ffffff' : '#a855f7';
    ctx.shadowColor = color;
    ctx.shadowBlur = 14;
    ctx.fillStyle = '#17122b';
    ctx.strokeStyle = color;
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    for (let i = 0; i < 8; i++) {
      const a = (Math.PI / 4) * i;
      const px = Math.cos(a) * e.radius;
      const py = Math.sin(a) * e.radius;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Rotating cannon
    ctx.rotate(angleToHero);
    ctx.fillStyle = color;
    ctx.fillRect(0, -4, e.radius + 7, 8);
  } else if (e.type === 'STALKER') {
    const color = e.hitFlash ? '#ffffff' : '#ff2a6d';
    ctx.shadowColor = color;
    ctx.shadowBlur = 14;
    ctx.rotate(angleToHero);
    ctx.fillStyle = '#250c19';
    ctx.strokeStyle = color;
    ctx.lineWidth = 2.2;
    ctx.beginPath();
    ctx.moveTo(e.radius + 5, 0);
    ctx.lineTo(-e.radius, -e.radius * 0.85);
    ctx.lineTo(-e.radius * 0.45, 0);
    ctx.lineTo(-e.radius, e.radius * 0.85);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();
  } else if (e.type === 'HEAVY_GOLEM') {
    const color = e.hitFlash ? '#ffffff' : '#fb923c';
    ctx.shadowColor = color;
    ctx.shadowBlur = 16;
    ctx.fillStyle = '#231309';
    ctx.strokeStyle = color;
    ctx.lineWidth = 3;
    ctx.beginPath();
    for (let i = 0; i < 6; i++) {
      const a = (Math.PI / 3) * i;
      const px = Math.cos(a) * e.radius;
      const py = Math.sin(a) * e.radius;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(0, 0, 8, 0, Math.PI * 2);
    ctx.fill();
  } else {
    // SCOUT_DRONE
    const color = e.hitFlash ? '#ffffff' : '#f9c80e';
    ctx.shadowColor = color;
    ctx.shadowBlur = 12;
    ctx.rotate(timeSec * 2.1);
    ctx.fillStyle = '#211a08';
    ctx.strokeStyle = color;
    ctx.lineWidth = 2.2;
    ctx.beginPath();
    ctx.moveTo(0, -e.radius);
    ctx.lineTo(e.radius, 0);
    ctx.lineTo(0, e.radius);
    ctx.lineTo(-e.radius, 0);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(0, 0, 4.5, 0, Math.PI * 2);
    ctx.fill();
  }

  ctx.restore();

  // Stun indicator
  if (e.stunned) {
    ctx.save();
    ctx.strokeStyle = '#05d9e8';
    ctx.lineWidth = 2;
    ctx.setLineDash([4, 4]);
    ctx.beginPath();
    ctx.arc(x, y, e.radius + 7, timeSec * 5, timeSec * 5 + Math.PI * 1.5);
    ctx.stroke();
    ctx.font = '700 9px "JetBrains Mono", monospace';
    ctx.textAlign = 'center';
    ctx.fillStyle = '#05d9e8';
    ctx.fillText('STUN', x, y - e.radius - 13);
    ctx.restore();
  }

  // Enemy HP Bar (for non-bosses)
  if (!e.boss && e.hp < e.maxHp) {
    const bw = Math.max(28, e.radius * 2);
    const bx = x - bw / 2;
    const by = y - e.radius - 10;
    ctx.fillStyle = 'rgba(5, 8, 18, 0.85)';
    ctx.fillRect(bx, by, bw, 4.5);
    ctx.fillStyle = '#ff2a6d';
    ctx.fillRect(bx, by, bw * Math.max(0, e.hp / e.maxHp), 4.5);
  }
}

function drawHero(ctx: CanvasRenderingContext2D, f: TickFrame, x: number, y: number, timeSec: number) {
  const h = f.hero;
  ctx.save();
  ctx.translate(x, y);

  // Overdrive / Overclock aura
  if (h.overdriveTicks > 0 || h.overclockTicks > 0) {
    const auraColor = h.overdriveTicks > 0 ? '#ff2a6d' : '#f9c80e';
    ctx.save();
    ctx.strokeStyle = auraColor;
    ctx.shadowColor = auraColor;
    ctx.shadowBlur = 18;
    ctx.lineWidth = 2;
    ctx.globalAlpha = 0.65 + Math.sin(timeSec * 14) * 0.25;
    ctx.beginPath();
    ctx.arc(0, 0, 26 + Math.sin(timeSec * 10) * 2.5, 0, Math.PI * 2);
    ctx.stroke();
    ctx.restore();
  }

  // Aegis Shield hex ring
  if (h.shield > 0) {
    ctx.save();
    ctx.rotate(timeSec * 1.6);
    ctx.strokeStyle = '#38bdf8';
    ctx.fillStyle = 'rgba(56, 189, 248, 0.14)';
    ctx.shadowColor = '#38bdf8';
    ctx.shadowBlur = 16;
    ctx.lineWidth = 2.4;
    ctx.beginPath();
    for (let i = 0; i < 6; i++) {
      const a = (Math.PI / 3) * i;
      const px = Math.cos(a) * 27;
      const py = Math.sin(a) * 27;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
    ctx.fill();
    ctx.stroke();
    ctx.restore();
  }

  // Main Hero Cyber-Runner Chassis
  ctx.rotate(h.facing);
  const coreColor = h.hurtFlash ? '#ff2a6d' : h.invulnTicks > 0 ? '#00f5d4' : '#05d9e8';
  ctx.shadowColor = coreColor;
  ctx.shadowBlur = 18;
  ctx.fillStyle = '#071b2e';
  ctx.strokeStyle = coreColor;
  ctx.lineWidth = 2.6;

  ctx.beginPath();
  ctx.moveTo(20, 0);
  ctx.lineTo(4, -14);
  ctx.lineTo(-16, -11);
  ctx.lineTo(-11, 0);
  ctx.lineTo(-16, 11);
  ctx.lineTo(4, 14);
  ctx.closePath();
  ctx.fill();
  ctx.stroke();

  // Visor & core glow
  ctx.fillStyle = '#ffffff';
  ctx.beginPath();
  ctx.moveTo(13, 0);
  ctx.lineTo(3, -5.5);
  ctx.lineTo(3, 5.5);
  ctx.closePath();
  ctx.fill();

  ctx.restore();

  // Clear "YOU" tag underneath Hero so beginners immediately spot their character
  ctx.save();
  ctx.font = '700 10px "JetBrains Mono", monospace';
  ctx.textAlign = 'center';
  ctx.fillStyle = '#05d9e8';
  ctx.fillText('YOU', x, y + 32);
  ctx.restore();
}

function drawGoalPortal(
  ctx: CanvasRenderingContext2D,
  px: number,
  py: number,
  heroX: number,
  heroY: number,
  timeSec: number
) {
  ctx.save();

  // Animated dashed guide arrow from Hero toward Portal
  const dist = Math.hypot(px - heroX, py - heroY);
  if (dist > 70) {
    ctx.strokeStyle = 'rgba(0, 255, 159, 0.28)';
    ctx.lineWidth = 2;
    ctx.setLineDash([8, 10]);
    ctx.lineDashOffset = -timeSec * 36;
    ctx.beginPath();
    ctx.moveTo(heroX + 26, heroY);
    ctx.lineTo(px - 44, py);
    ctx.stroke();
    ctx.setLineDash([]);
  }

  ctx.translate(px, py);

  // Pulsing outer glow
  const pulse = 36 + Math.sin(timeSec * 4) * 4;
  const grad = ctx.createRadialGradient(0, 0, 6, 0, 0, pulse + 14);
  grad.addColorStop(0, 'rgba(0, 255, 159, 0.45)');
  grad.addColorStop(0.65, 'rgba(5, 217, 232, 0.18)');
  grad.addColorStop(1, 'rgba(0, 255, 159, 0)');
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.arc(0, 0, pulse + 14, 0, Math.PI * 2);
  ctx.fill();

  // Spinning portal rings
  ctx.strokeStyle = '#00ff9f';
  ctx.shadowColor = '#00ff9f';
  ctx.shadowBlur = 18;
  ctx.lineWidth = 3;
  ctx.beginPath();
  ctx.arc(0, 0, pulse, timeSec * 1.4, timeSec * 1.4 + Math.PI * 1.45);
  ctx.stroke();

  ctx.strokeStyle = '#05d9e8';
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.arc(0, 0, pulse - 10, -timeSec * 2, -timeSec * 2 + Math.PI * 1.3);
  ctx.stroke();

  // Clear GOAL PORTAL label
  ctx.shadowBlur = 0;
  ctx.font = '800 11px "Orbitron", sans-serif';
  ctx.textAlign = 'center';
  ctx.fillStyle = '#00ff9f';
  ctx.fillText('GOAL PORTAL', 0, pulse + 20);

  ctx.restore();
}
