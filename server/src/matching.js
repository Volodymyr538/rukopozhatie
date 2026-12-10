/**
 * Pure signal matching for the handshake.
 * No DB / network imports so it can be unit-tested in isolation.
 */

export const MIN_ENERGY = 0.02
export const MIN_MATCH = 0.3

export function resample(values, size = 96) {
  const n = values.length
  if (n === 0) return new Array(size).fill(0)
  if (n === 1) return new Array(size).fill(values[0])
  const out = new Array(size)
  for (let i = 0; i < size; i++) {
    const pos = (i * (n - 1)) / (size - 1)
    const left = Math.floor(pos)
    const right = Math.min(n - 1, left + 1)
    const frac = pos - left
    out[i] = values[left] * (1 - frac) + values[right] * frac
  }
  return out
}

export function variance(values) {
  const n = values.length
  if (n === 0) return 0
  const mean = values.reduce((s, v) => s + v, 0) / n
  return values.reduce((s, v) => s + (v - mean) * (v - mean), 0) / n
}

export function zscore(values) {
  const n = values.length || 1
  const mean = values.reduce((s, v) => s + v, 0) / n
  const sd = Math.sqrt(variance(values))
  if (sd < 1e-6) return values.map(() => 0)
  return values.map((v) => (v - mean) / sd)
}

/**
 * Compares two accelerometer magnitude traces (values around 1g).
 * Both phones start on the same server GO signal, so only a small lag search is needed.
 * Returns score in [0, 1] where 1 is an identical motion.
 */
export function compareShakes(rawA, rawB) {
  const a = resample(rawA.filter(Number.isFinite), 96)
  const b = resample(rawB.filter(Number.isFinite), 96)
  const energyA = variance(a)
  const energyB = variance(b)
  if (energyA < MIN_ENERGY || energyB < MIN_ENERGY) {
    return {
      score: 0,
      energyA: Math.round(energyA * 10) / 10,
      energyB: Math.round(energyB * 10) / 10,
      ok: false,
      reason: 'no_motion',
    }
  }
  const za = zscore(a)
  const zb = zscore(b)
  let best = -1
  for (let lag = -12; lag <= 12; lag++) {
    let sum = 0
    let count = 0
    for (let i = 0; i < za.length; i++) {
      const j = i + lag
      if (j < 0 || j >= zb.length) continue
      sum += za[i] * zb[j]
      count++
    }
    if (count > 24) best = Math.max(best, sum / count)
  }
  const score = Math.max(0, Math.min(1, best))
  return {
    score: Math.round(score * 1000) / 1000,
    energyA: Math.round(energyA * 10) / 10,
    energyB: Math.round(energyB * 10) / 10,
    ok: score >= MIN_MATCH,
    reason: score >= MIN_MATCH ? 'ok' : 'mismatch',
  }
}

/** Synthetic shake trace, handy for demos and tests. */
export function syntheticShake({ length = 120, seed = 1, noise = 0.08, freq = 7 } = {}) {
  const out = new Array(length)
  let state = seed * 9301 + 49297
  const rand = () => {
    state = (state * 9301 + 49297) % 233280
    return state / 233280
  }
  for (let i = 0; i < length; i++) {
    const t = i / length
    out[i] = 1 + 0.55 * Math.sin(t * Math.PI * 2 * freq) + (rand() - 0.5) * noise
  }
  return out
}
