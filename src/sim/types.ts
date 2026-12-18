export type TroopType =
  | 'cavalry'
  | 'infantry'
  | 'spear'
  | 'archer'
  | 'siege';

export type AptitudeGrade = 'S' | 'A' | 'B' | 'C';

export type FormationTemplate = 'balanced' | 'wedge' | 'guard' | 'crane';

export type SlotId = 'vanguard' | 'center' | 'rear' | 'left' | 'right';

export type Terrain =
  | 'plain'
  | 'forest'
  | 'hill'
  | 'pass'
  | 'wetland'
  | 'city'
  | 'gate'
  | 'camp'
  | 'fort'
  | 'peak'
  | 'water';

export type EdgeKind = 'none' | 'road' | 'bridge' | 'ferry' | 'river';

export type Weather = 'clear' | 'rain';

export type Season = 'spring' | 'summer' | 'autumn' | 'winter';

export type CityTier = 'small' | 'prefecture' | 'province';

export type Specialty =
  | 'farmer'
  | 'merchant'
  | 'drillmaster'
  | 'defender'
  | 'marcher'
  | 'schemer'
  | 'none';

export type OfficerRole =
  | 'governor'
  | 'civil'
  | 'general'
  | 'strategist'
  | 'lieutenant'
  | 'retinue'
  | 'idle';

export interface Hex {
  q: number;
  r: number;
}

export interface Stats5 {
  lead: number;
  war: number;
  intel: number;
  pol: number;
  cha: number;
}

export interface Aptitudes {
  cavalry: AptitudeGrade;
  infantry: AptitudeGrade;
  spear: AptitudeGrade;
  archer: AptitudeGrade;
}

export interface PersonDef {
  id: string;
  name: string;
  stats: Stats5;
  ambition: number;
  aptitudes: Aptitudes;
  specialty: Specialty;
}

export interface TroopPool {
  cavalry: number;
  infantry: number;
  spear: number;
  archer: number;
  siege: number;
  woundedCavalry: number;
  woundedInfantry: number;
  woundedSpear: number;
  woundedArcher: number;
  woundedSiege: number;
}

export interface Engines {
  ram: number;
  tower: number;
  catapult: number;
}

export interface FormationSlot {
  slot: SlotId;
  troop: TroopType;
  men: number;
  wounded: number;
}

export interface Officer {
  id: string;
  personId: string;
  factionId: string;
  cityId: string | null;
  armyId: string | null;
  role: OfficerRole;
  capturedBy: string | null;
}

export interface Army {
  id: string;
  factionId: string;
  hex: Hex;
  payCityId: string;
  formation: FormationTemplate;
  slots: FormationSlot[];
  generalId: string;
  strategistId: string | null;
  lieutenantIds: string[];
  retinueIds: string[];
  training: number;
  morale: number;
  fatigue: number;
  food: number;
  engines: Engines;
  moveLeft: number;
  tacticCooldown: number;
  hungryDays: number;
  ambush: boolean;
  status: 'field' | 'camp' | 'fort' | 'retreating' | 'disbanded';
  path: Hex[];
  pathIndex: number;
}

export interface City {
  id: string;
  name: string;
  hex: Hex;
  factionId: string;
  tier: CityTier;
  population: number;
  agri: number;
  commerce: number;
  loyalty: number;
  gold: number;
  food: number;
  wall: number;
  wallMax: number;
  training: number;
  morale: number;
  pool: TroopPool;
  engines: Engines;
  governorId: string | null;
  workshop: boolean;
}

export interface WorkSite {
  id: string;
  kind: 'camp' | 'fort' | 'ferry' | 'workshop';
  hex: Hex;
  factionId: string;
  durability: number;
  capacity: number;
}

export interface Faction {
  id: string;
  name: string;
  color: string;
  personality: 'steady' | 'aggressive';
  isPlayer: boolean;
}

export interface MapEdge {
  a: Hex;
  b: Hex;
  kind: EdgeKind;
}

export interface WorldMap {
  hexes: Record<string, Terrain>;
  edges: MapEdge[];
  width: number;
  height: number;
}

export interface GameEvent {
  day: number;
  decade: number;
  text: string;
  kind: 'info' | 'battle' | 'economy' | 'system';
}

export interface WorldState {
  seed: number;
  decade: number;
  dayInDecade: number;
  year: number;
  month: number;
  season: Season;
  weather: Weather;
  phase: 'planning' | 'resolving' | 'ended';
  map: WorldMap;
  factions: Faction[];
  cities: City[];
  officers: Officer[];
  people: Record<string, PersonDef>;
  armies: Army[];
  sites: WorkSite[];
  events: GameEvent[];
  winnerId: string | null;
  result: 'ongoing' | 'victory' | 'defeat' | 'draw';
}

export interface StrikeResult {
  attackerId: string;
  defenderId: string;
  rawLoss: number;
  appliedLoss: number;
  wounded: number;
  wallDamage: number;
  notes: string[];
}
