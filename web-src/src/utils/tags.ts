/** Mirrors backend OrganizationTags normalization (FR-019). */

export const MAX_ORG_TAGS = 10
export const TAG_MIN_LENGTH = 2
export const TAG_MAX_LENGTH = 30
export const TAG_FORMAT_MESSAGE =
  'Тег: 2–30 символів — літери й цифри, між словами пробіл, дефіс або апостроф'

export function normalizeTag(raw: string): string {
  return raw
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase()
    .replace(/[’ʼ]/g, "'")
}

function isLetterOrDigit(codePoint: number): boolean {
  return /\p{L}|\p{N}/u.test(String.fromCodePoint(codePoint))
}

export function isWellFormedTag(tag: string): boolean {
  if (!tag) return false
  let afterSeparator = true
  for (let i = 0; i < tag.length; ) {
    const codePoint = tag.codePointAt(i)!
    const separator = codePoint === 32 || codePoint === 39 || codePoint === 45
    if (separator ? afterSeparator : !isLetterOrDigit(codePoint)) {
      return false
    }
    afterSeparator = separator
    i += codePoint > 0xffff ? 2 : 1
  }
  return !afterSeparator
}

export function validateTag(raw: string): string | null {
  const tag = normalizeTag(raw)
  const length = [...tag].length
  if (length < TAG_MIN_LENGTH || length > TAG_MAX_LENGTH || !isWellFormedTag(tag)) {
    return TAG_FORMAT_MESSAGE
  }
  return null
}

/** Add a tag to the list; returns next list or an error message. */
export function addTag(current: string[], raw: string): { tags: string[]; error: string | null } {
  const error = validateTag(raw)
  if (error) return { tags: current, error }
  const tag = normalizeTag(raw)
  if (current.includes(tag)) return { tags: current, error: null }
  if (current.length >= MAX_ORG_TAGS) {
    return { tags: current, error: `Не більше ${MAX_ORG_TAGS} тегів` }
  }
  return { tags: [...current, tag], error: null }
}
