export interface AbilityState {
  id: string;
  name: string;
  reqLevel: number;
  unlocked: boolean;
  cooldown: number;
  maxCooldown: number;
  energyCost: number;
}

export interface HeroData {
  x: number;
  y: number;
  vx: number;
  vy: number;
  facing: number;
  hp: number;
  maxHp: number;
  energy: number;
  maxEnergy: number;
  shield: number;
  level: number;
  xp: number;
  xpToNext: number;
  attackPower: number;
  moveSpeed: number;
  overclockTicks: number;
  overdriveTicks: number;
  invulnTicks: number;
  hurtFlash: boolean;
  potions: {
    HEALTH: number;
    ENERGY: number;
    OVERCLOCK: number;
  };
  abilities: AbilityState[];
}

export interface WallRect {
  x: number;
  y: number;
  w: number;
  h: number;
}

export interface EnemyData {
  id: string;
  type: 'SCOUT_DRONE' | 'STALKER' | 'TURRET' | 'HEAVY_GOLEM' | 'NULL_WARDEN';
  x: number;
  y: number;
  hp: number;
  maxHp: number;
  radius: number;
  stunned: boolean;
  boss: boolean;
  phase: number;
  hitFlash: boolean;
}

export interface PickupData {
  id: string;
  type:
    | 'HEALTH_POTION'
    | 'ENERGY_POTION'
    | 'OVERCLOCK_POTION'
    | 'POWER_CORE'
    | 'SPEED_NODE'
    | 'SHIELD_ORB'
    | 'XP_SHARD';
  x: number;
  y: number;
}

export interface HazardData {
  id: string;
  type: 'SPIKE_TRAP' | 'LASER_BEAM' | 'PLASMA_POOL' | 'BOSS_SLAM';
  x: number;
  y: number;
  endX: number;
  endY: number;
  radius: number;
  active: boolean;
  ticksUntilActive: number;
  disabled: boolean;
}

export interface ProjectileData {
  id: string;
  x: number;
  y: number;
  vx: number;
  vy: number;
  fromHero: boolean;
  radius: number;
}

export interface SwitchData {
  id: string;
  label: string;
  effectType: 'SHOCK_GRID' | 'HEAL_STATION' | 'SHIELD_GEN';
  x: number;
  y: number;
  ready: boolean;
  cooldown: number;
  maxCooldown: number;
}

export interface VisualEvent {
  type: string;
  x: number;
  y: number;
  a: number;
  b: number;
  color: string;
  text: string;
}

export interface DebugShape {
  kind: 'line' | 'marker';
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  label: string;
  color: string;
}

export interface RunStats {
  kills: number;
  damageDealt: number;
  damageTaken: number;
  potionsUsed: number;
  abilitiesUsed: number;
  xpEarned: number;
}

export interface TickFrame {
  tick: number;
  status: 'RUNNING' | 'VICTORY' | 'DEFEAT' | 'ERROR';
  error: string | null;
  floor: number;
  stageName: string;
  wave: number;
  totalWaves: number;
  endless: boolean;
  winCondition: 'PORTAL' | 'PICKUPS' | 'ELIMINATE' | 'ENDLESS';
  portal: { x: number; y: number } | null;
  arenaW: number;
  arenaH: number;
  hero: HeroData;
  walls: WallRect[];
  enemies: EnemyData[];
  pickups: PickupData[];
  hazards: HazardData[];
  projectiles: ProjectileData[];
  switches: SwitchData[];
  events: VisualEvent[];
  debug: DebugShape[];
  logs: string[];
  stats: RunStats;
}

export interface CommandTip {
  code: string;
  explain: string;
  topOfTick?: boolean;
}

export interface StageMeta {
  floor: number;
  name: string;
  conceptTag: string;
  goalText: string;
  hintText: string;
  winCondition: 'PORTAL' | 'PICKUPS' | 'ELIMINATE' | 'ENDLESS';
  showHpBar: boolean;
  showEnergyBar: boolean;
  showPotions: boolean;
  showAbilities: boolean;
  unlockedUpToLevel: number;
  endless: boolean;
  totalWaves: number;
  starterCode: string;
  solutionCode: string;
  commands: CommandTip[];
}

export interface AbilityMeta {
  id: string;
  name: string;
  requiredLevel: number;
  energyCost: number;
  cooldownTicks: number;
  description: string;
}

export interface CompileDiagnostic {
  line: number;
  column: number;
  kind: string;
  message: string;
}

export interface PlayerProfile {
  level: number;
  xp: number;
  clearedFloors: number[];
  bestEndlessWave: number;
}
