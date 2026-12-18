import type { WorldState } from './types';

const KEY = 'jianghan-fengyun-save-v02';

export function saveWorld(world: WorldState): void {
  localStorage.setItem(KEY, JSON.stringify(world));
}

export function loadWorld(): WorldState | null {
  const raw = localStorage.getItem(KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as WorldState;
  } catch {
    return null;
  }
}

export function clearSave(): void {
  localStorage.removeItem(KEY);
}

export function exportWorld(world: WorldState): string {
  return JSON.stringify(world, null, 2);
}
