import test from 'node:test'
import assert from 'node:assert/strict'
import { compareShakes, syntheticShake } from '../src/matching.js'
import { analyze } from '../src/sentiment.js'

test('similar shakes match strongly', () => {
  const a = syntheticShake({ seed: 3 })
  const b = syntheticShake({ seed: 11 })
  const result = compareShakes(a, b)
  assert.equal(result.ok, true)
  assert.ok(result.score > 0.8, `score ${result.score}`)
})

test('a still phone does not match', () => {
  const a = syntheticShake({ seed: 5 })
  const still = new Array(120).fill(1)
  const result = compareShakes(a, still)
  assert.equal(result.ok, false)
  assert.equal(result.reason, 'no_motion')
})

test('different motions do not match', () => {
  const a = syntheticShake({ seed: 2, freq: 3 })
  const b = syntheticShake({ seed: 2, freq: 15 })
  const result = compareShakes(a, b)
  assert.equal(result.ok, false)
})

test('sentiment: warm invitation is positive', () => {
  const result = analyze('го гулять, я тебя уважаю')
  assert.ok(result.score > 0.4, `score ${result.score}`)
})

test('sentiment: insult is negative', () => {
  const result = analyze('ты дурак и идиот')
  assert.ok(result.score < -0.4, `score ${result.score}`)
})

test('sentiment: hard abuse is marked', () => {
  const result = analyze('иди нахуй')
  assert.ok(result.score < 0)
  assert.equal(result.hard, true)
})

test('sentiment: neutral text stays neutral', () => {
  assert.equal(analyze('').score, 0)
  assert.equal(analyze('сегодня вторник').score, 0)
})
