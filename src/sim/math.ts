/** Shared numeric helpers from the design book. */

export function clamp(min: number, max: number, value: number): number {
  return Math.min(max, Math.max(min, value));
}

export function floor(n: number): number {
  return Math.floor(n);
}

export function ceil(n: number): number {
  return Math.ceil(n);
}

/** Truncate toward zero. */
export function truncTowardZero(n: number): number {
  return n < 0 ? Math.ceil(n) : Math.floor(n);
}

export function sum(values: number[]): number {
  return values.reduce((a, b) => a + b, 0);
}

export function weightedAverage(
  weights: number[],
  values: number[],
): number {
  const total = sum(weights);
  if (total <= 0) return 0;
  let acc = 0;
  for (let i = 0; i < weights.length; i++) {
    acc += weights[i]! * values[i]!;
  }
  return acc / total;
}
