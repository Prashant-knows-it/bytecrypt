export interface ApiDocEntry {
  signature: string;
  snippet: string;
  category: 'Movement' | 'Combat & Abilities' | 'Potions & Buffs' | 'World Sensors' | 'Environment & Debug';
  reqLevel?: number;
  description: string;
}

export const API_DOCS: ApiDocEntry[] = [
  // Movement
  {
    signature: 'hero.move(Direction dir)',
    snippet: 'hero.move(Direction.EAST);',
    category: 'Movement',
    description: 'Move in one of 8 compass directions (NORTH, SOUTH, EAST, WEST, NORTH_EAST, etc.).',
  },
  {
    signature: 'hero.move(double dx, double dy)',
    snippet: 'hero.move(1.0, -0.5);',
    category: 'Movement',
    description: 'Move along a custom 2D steering vector (automatically normalized to hero speed).',
  },
  {
    signature: 'hero.moveToward(Enemy | Pickup | EnvSwitch | x, y)',
    snippet: 'hero.moveToward(target);',
    category: 'Movement',
    description: 'Move directly toward an entity or arena coordinate, sliding smoothly around walls.',
  },
  {
    signature: 'hero.moveAwayFrom(Enemy | x, y)',
    snippet: 'hero.moveAwayFrom(target);',
    category: 'Movement',
    description: 'Retreat directly away from an enemy or hazard point (great for kiting).',
  },
  {
    signature: 'hero.stop()',
    snippet: 'hero.stop();',
    category: 'Movement',
    description: 'Halt movement for the current tick.',
  },

  // Combat & Abilities
  {
    signature: 'hero.attack(Enemy target) / hero.strike()',
    snippet: 'hero.attack(target);',
    category: 'Combat & Abilities',
    reqLevel: 1,
    description: 'Cyber-Blade melee slash (72px arc, 0 energy, 10t cooldown). Can knock back non-boss foes.',
  },
  {
    signature: 'hero.dash(Direction) / hero.dashToward(x, y)',
    snippet: 'if (hero.canUse(Ability.PHASE_DASH)) {\n    hero.dash(Direction.NORTH);\n}',
    category: 'Combat & Abilities',
    reqLevel: 2,
    description: 'Phase Dash 130px through bullets & lasers with 14 ticks of invulnerability (20 EN, 40t CD).',
  },
  {
    signature: 'hero.fireBolt(Enemy | x, y)',
    snippet: 'if (hero.canUse(Ability.PLASMA_BOLT)) {\n    hero.fireBolt(target);\n}',
    category: 'Combat & Abilities',
    reqLevel: 3,
    description: 'Fire a high-speed neon Plasma Bolt at a target (16 EN, 14t CD).',
  },
  {
    signature: 'hero.activateShield()',
    snippet: 'if (hero.canUse(Ability.AEGIS_SHIELD) && hero.shield() < 15) {\n    hero.activateShield();\n}',
    category: 'Combat & Abilities',
    reqLevel: 4,
    description: 'Deploy Aegis Barrier absorbing 72+ incoming damage for 80 ticks (28 EN, 100t CD).',
  },
  {
    signature: 'hero.castEmpNova()',
    snippet: 'if (hero.canUse(Ability.EMP_NOVA)) {\n    hero.castEmpNova();\n}',
    category: 'Combat & Abilities',
    reqLevel: 5,
    description: '175px shockwave dealing AoE damage, stunning enemies, disabling traps & erasing bullets (38 EN).',
  },
  {
    signature: 'hero.castOverdrive()',
    snippet: 'if (hero.canUse(Ability.OVERDRIVE)) {\n    hero.castOverdrive();\n}',
    category: 'Combat & Abilities',
    reqLevel: 6,
    description: '105 ticks of +48% speed, +60% damage, 2x cooldown recovery & boosted energy regen (48 EN).',
  },
  {
    signature: 'hero.canUse(Ability) / hero.isUnlocked(Ability)',
    snippet: 'hero.canUse(Ability.PLASMA_BOLT)',
    category: 'Combat & Abilities',
    description: 'Checks if an ability is unlocked, off cooldown, and you have enough energy.',
  },

  // Potions & Buffs
  {
    signature: 'hero.drinkPotion(PotionType.HEALTH)',
    snippet: 'if (hero.hpPercent() < 55 && hero.potionCount(PotionType.HEALTH) > 0) {\n    hero.drinkPotion(PotionType.HEALTH);\n}',
    category: 'Potions & Buffs',
    description: 'Instantly restores +58 HP without interrupting movement or attacks.',
  },
  {
    signature: 'hero.drinkPotion(PotionType.ENERGY)',
    snippet: 'if (hero.energy() < 25 && hero.potionCount(PotionType.ENERGY) > 0) {\n    hero.drinkPotion(PotionType.ENERGY);\n}',
    category: 'Potions & Buffs',
    description: 'Instantly restores +68 Energy so you can chain abilities.',
  },
  {
    signature: 'hero.drinkPotion(PotionType.OVERCLOCK)',
    snippet: 'if (!hero.isOverclocked() && hero.potionCount(PotionType.OVERCLOCK) > 0) {\n    hero.drinkPotion(PotionType.OVERCLOCK);\n}',
    category: 'Potions & Buffs',
    description: 'Grants +38% move speed & +35% attack damage for 85 ticks.',
  },
  {
    signature: 'hero.hp() / hpPercent() / energy() / shield() / level()',
    snippet: 'hero.hpPercent()',
    category: 'Potions & Buffs',
    description: 'Read live Hero vitals, active shield strength, current level, and potion counts.',
  },

  // World Sensors
  {
    signature: 'world.nearestEnemy() / lowestHpEnemy() / boss() / enemies()',
    snippet: 'Enemy target = world.nearestEnemy();',
    category: 'World Sensors',
    description: 'Inspect active enemies: x(), y(), hp(), type(), stunned(), boss(), distanceToHero().',
  },
  {
    signature: 'world.nearestPickup() / nearestPickup(PickupType)',
    snippet: 'Pickup loot = world.nearestPickup();',
    category: 'World Sensors',
    description: 'Locate dropped Potions, Power Cores (+ATK), Speed Nodes (+SPD), Shield Orbs & XP Shards.',
  },
  {
    signature: 'world.dangerAt(x, y) / world.isPointSafe(x, y)',
    snippet: 'if (world.dangerAt(hero.x(), hero.y()) > 0) {\n    // Evade incoming laser, slam or bullet!\n}',
    category: 'World Sensors',
    description: 'Tactical spatial scanner returning danger score from active/charging hazards & incoming bullets.',
  },
  {
    signature: 'world.hazards() / enemyProjectiles() / isWalkable(x, y)',
    snippet: 'List<Projectile> threats = world.enemyProjectiles();',
    category: 'World Sensors',
    description: 'Query hazards, incoming bullet velocities (vx, vy), and wall collision checks.',
  },

  // Environment & Debug
  {
    signature: 'world.readySwitches() & hero.interact()',
    snippet: 'for (EnvSwitch sw : world.readySwitches()) {\n    if (sw.distanceToHero() < 75) hero.interact();\n}',
    category: 'Environment & Debug',
    description: 'Trigger arena Shock Pylons (zaps enemies), Heal Nodes, or Shield Generators within 75px!',
  },
  {
    signature: 'hero.drawLine(x1, y1, x2, y2, color)',
    snippet: 'hero.drawLine(hero.x(), hero.y(), target.x(), target.y(), "#05d9e8");',
    category: 'Environment & Debug',
    description: 'Render live neon targeting vectors right onto the arena canvas from your Java code!',
  },
  {
    signature: 'hero.drawMarker(x, y, label, color)',
    snippet: 'hero.drawMarker(hero.x(), hero.y() - 28, "DODGE", "#f9c80e");',
    category: 'Environment & Debug',
    description: 'Draw custom tactical tags & waypoints directly on the arena.',
  },
  {
    signature: 'hero.log(String message)',
    snippet: 'hero.log("Target locked: " + target.type());',
    category: 'Environment & Debug',
    description: 'Print timestamped telemetry messages to the live cockpit console.',
  },
];

export const EDITOR_COMPLETIONS = [
  { label: 'hero.move', type: 'method', detail: '(Direction dir)', info: 'Move in a compass direction' },
  { label: 'hero.moveToward', type: 'method', detail: '(target | x, y)', info: 'Move toward enemy, pickup, pylon, or point' },
  { label: 'hero.moveAwayFrom', type: 'method', detail: '(target | x, y)', info: 'Retreat away from threat' },
  { label: 'hero.stop', type: 'method', detail: '()', info: 'Stop moving this tick' },
  { label: 'hero.attack', type: 'method', detail: '(Enemy target)', info: 'Lv 1 Cyber-Blade melee slash' },
  { label: 'hero.strike', type: 'method', detail: '()', info: 'Lv 1 melee slash in facing direction' },
  { label: 'hero.dash', type: 'method', detail: '(Direction dir)', info: 'Lv 2 Phase Dash with invulnerability' },
  { label: 'hero.dashToward', type: 'method', detail: '(double x, double y)', info: 'Lv 2 Phase Dash toward coordinates' },
  { label: 'hero.dashAwayFrom', type: 'method', detail: '(double x, double y)', info: 'Lv 2 Phase Dash away from point' },
  { label: 'hero.fireBolt', type: 'method', detail: '(Enemy | x, y)', info: 'Lv 3 ranged Plasma Bolt' },
  { label: 'hero.activateShield', type: 'method', detail: '()', info: 'Lv 4 Aegis Shield barrier' },
  { label: 'hero.castEmpNova', type: 'method', detail: '()', info: 'Lv 5 radial EMP stun & bullet clear' },
  { label: 'hero.castOverdrive', type: 'method', detail: '()', info: 'Lv 6 Overdrive speed/damage surge' },
  { label: 'hero.drinkPotion', type: 'method', detail: '(PotionType type)', info: 'Use HEALTH, ENERGY, or OVERCLOCK potion' },
  { label: 'hero.interact', type: 'method', detail: '()', info: 'Activate nearby arena Pylon switch' },
  { label: 'hero.canUse', type: 'method', detail: '(Ability ability)', info: 'True if unlocked, ready & enough energy' },
  { label: 'hero.isUnlocked', type: 'method', detail: '(Ability ability)', info: 'True if hero level unlocked ability' },
  { label: 'hero.cooldown', type: 'method', detail: '(Ability ability)', info: 'Remaining cooldown ticks' },
  { label: 'hero.potionCount', type: 'method', detail: '(PotionType type)', info: 'Count of owned potions' },
  { label: 'hero.hp', type: 'method', detail: '() -> double', info: 'Current HP' },
  { label: 'hero.maxHp', type: 'method', detail: '() -> double', info: 'Maximum HP' },
  { label: 'hero.hpPercent', type: 'method', detail: '() -> double', info: 'Current HP % (0-100)' },
  { label: 'hero.energy', type: 'method', detail: '() -> double', info: 'Current Energy' },
  { label: 'hero.shield', type: 'method', detail: '() -> double', info: 'Current Shield absorption' },
  { label: 'hero.level', type: 'method', detail: '() -> int', info: 'Current Hero level' },
  { label: 'hero.isOverclocked', type: 'method', detail: '() -> boolean', info: 'Overclock buff active' },
  { label: 'hero.isOverdrive', type: 'method', detail: '() -> boolean', info: 'Overdrive buff active' },
  { label: 'hero.log', type: 'method', detail: '(String msg)', info: 'Write message to cockpit console' },
  { label: 'hero.drawLine', type: 'method', detail: '(x1, y1, x2, y2, color)', info: 'Draw debug neon vector on arena' },
  { label: 'hero.drawMarker', type: 'method', detail: '(x, y, label, color)', info: 'Draw tactical label on arena' },
  { label: 'world.nearestEnemy', type: 'method', detail: '() -> Enemy', info: 'Closest living enemy or null' },
  { label: 'world.lowestHpEnemy', type: 'method', detail: '() -> Enemy', info: 'Enemy with lowest HP or null' },
  { label: 'world.boss', type: 'method', detail: '() -> Enemy', info: 'Boss enemy if present, else null' },
  { label: 'world.enemies', type: 'method', detail: '() -> List<Enemy>', info: 'All active enemies' },
  { label: 'world.nearestPickup', type: 'method', detail: '([PickupType])', info: 'Nearest pickup item' },
  { label: 'world.pickups', type: 'method', detail: '() -> List<Pickup>', info: 'All pickups on arena floor' },
  { label: 'world.readySwitches', type: 'method', detail: '() -> List<EnvSwitch>', info: 'Interactable arena pylons ready now' },
  { label: 'world.dangerAt', type: 'method', detail: '(double x, double y)', info: 'Threat score from hazards & bullets' },
  { label: 'world.isPointSafe', type: 'method', detail: '(double x, double y)', info: 'Walkable and zero danger' },
  { label: 'world.isWalkable', type: 'method', detail: '(double x, double y)', info: 'Inside bounds and outside walls' },
  { label: 'world.enemyProjectiles', type: 'method', detail: '() -> List<Projectile>', info: 'Incoming enemy bullets' },
  { label: 'world.hazards', type: 'method', detail: '() -> List<Hazard>', info: 'All traps, lasers, pools & slams' },
  { label: 'Direction.NORTH', type: 'enum', detail: 'Direction', info: 'Up (0, -1)' },
  { label: 'Direction.SOUTH', type: 'enum', detail: 'Direction', info: 'Down (0, 1)' },
  { label: 'Direction.EAST', type: 'enum', detail: 'Direction', info: 'Right (1, 0)' },
  { label: 'Direction.WEST', type: 'enum', detail: 'Direction', info: 'Left (-1, 0)' },
  { label: 'PotionType.HEALTH', type: 'enum', detail: 'PotionType', info: '+58 HP instant' },
  { label: 'PotionType.ENERGY', type: 'enum', detail: 'PotionType', info: '+68 Energy instant' },
  { label: 'PotionType.OVERCLOCK', type: 'enum', detail: 'PotionType', info: '+38% SPD & +35% ATK buff' },
  { label: 'Ability.STRIKE', type: 'enum', detail: 'Lv 1', info: 'Melee cyber-blade slash' },
  { label: 'Ability.PHASE_DASH', type: 'enum', detail: 'Lv 2', info: 'Invulnerable blink dash' },
  { label: 'Ability.PLASMA_BOLT', type: 'enum', detail: 'Lv 3', info: 'Ranged neon bolt' },
  { label: 'Ability.AEGIS_SHIELD', type: 'enum', detail: 'Lv 4', info: 'Damage absorbing shield' },
  { label: 'Ability.EMP_NOVA', type: 'enum', detail: 'Lv 5', info: 'AoE stun + trap disable' },
  { label: 'Ability.OVERDRIVE', type: 'enum', detail: 'Lv 6', info: 'Ultimate speed & damage surge' },
];
