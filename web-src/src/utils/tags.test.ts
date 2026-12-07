import { describe, expect, it } from 'vitest'
import { addTag, normalizeTag, validateTag } from './tags'

describe('normalizeTag', () => {
  it('lowercases, trims, collapses spaces and apostrophes', () => {
    expect(normalizeTag('  Дебати  ')).toBe('дебати')
    expect(normalizeTag('IT  клуб')).toBe('it клуб')
    expect(normalizeTag("студент’ський")).toBe("студент'ський")
  })
})

describe('validateTag', () => {
  it('accepts valid tags', () => {
    expect(validateTag('дебати')).toBeNull()
    expect(validateTag('it-club')).toBeNull()
  })

  it('rejects short or malformed tags', () => {
    expect(validateTag('а')).not.toBeNull()
    expect(validateTag('-дебати')).not.toBeNull()
    expect(validateTag('дебати-')).not.toBeNull()
  })
})

describe('addTag', () => {
  it('adds unique tags and blocks duplicates/overflow', () => {
    expect(addTag([], 'Дебати').tags).toEqual(['дебати'])
    expect(addTag(['дебати'], 'дебати').tags).toEqual(['дебати'])
    const ten = Array.from({ length: 10 }, (_, i) => `tag${i}`)
    expect(addTag(ten, 'extra').error).toMatch(/Не більше/)
  })
})
