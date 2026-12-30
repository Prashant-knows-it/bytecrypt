class SynthAudio {
  private ctx: AudioContext | null = null;
  private lastPlayed: Record<string, number> = {};
  public enabled = true;

  private ensure(): AudioContext | null {
    if (!this.enabled) return null;
    if (!this.ctx && typeof window !== 'undefined') {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (AudioCtx) this.ctx = new AudioCtx();
    }
    if (this.ctx && this.ctx.state === 'suspended') {
      this.ctx.resume().catch(() => {});
    }
    return this.ctx;
  }

  public playTone(freq: number, endFreq: number, duration: number, type: OscillatorType = 'triangle', volume = 0.08) {
    const ctx = this.ensure();
    if (!ctx) return;
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = type;
    osc.frequency.setValueAtTime(freq, now);
    osc.frequency.exponentialRampToValueAtTime(Math.max(30, endFreq), now + duration);
    gain.gain.setValueAtTime(volume, now);
    gain.gain.exponentialRampToValueAtTime(0.001, now + duration);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now);
    osc.stop(now + duration);
  }

  public playEvent(type: string) {
    if (!this.enabled) return;
    const nowMs = performance.now();
    const prev = this.lastPlayed[type] || 0;
    if (nowMs - prev < 55) return; // Throttle burst events during AoE/Endless waves
    this.lastPlayed[type] = nowMs;

    switch (type) {
      case 'SLASH':
        this.playTone(460, 140, 0.08, 'sawtooth', 0.045);
        break;
      case 'BOLT_FIRE':
        this.playTone(880, 320, 0.07, 'square', 0.04);
        break;
      case 'DASH':
        this.playTone(260, 920, 0.12, 'sine', 0.065);
        break;
      case 'POTION':
        this.playTone(440, 880, 0.16, 'sine', 0.065);
        break;
      case 'PICKUP':
        this.playTone(620, 1040, 0.1, 'triangle', 0.05);
        break;
      case 'KILL':
        this.playTone(240, 75, 0.13, 'sawtooth', 0.055);
        break;
      case 'EMP_NOVA':
      case 'PYLON_SHOCK':
        this.playTone(180, 48, 0.28, 'sawtooth', 0.08);
        break;
      case 'LEVEL_UP':
      case 'VICTORY':
        this.playTone(523, 784, 0.15, 'triangle', 0.075);
        setTimeout(() => this.playTone(784, 1046, 0.22, 'triangle', 0.075), 110);
        break;
      case 'HERO_HURT':
        this.playTone(150, 65, 0.1, 'square', 0.055);
        break;
      default:
        break;
    }
  }
}

export const sound = new SynthAudio();
