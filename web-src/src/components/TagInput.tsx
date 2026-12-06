import { useState, type FormEvent, type KeyboardEvent } from 'react'
import { MAX_ORG_TAGS, addTag } from '../utils/tags'
import './TagInput.css'

interface Props {
  id?: string
  label?: string
  value: string[]
  onChange: (tags: string[]) => void
  disabled?: boolean
  suggestions?: string[]
}

function TagInput({
  id = 'org-tags',
  label = 'Теги',
  value,
  onChange,
  disabled = false,
  suggestions = [],
}: Props) {
  const [draft, setDraft] = useState('')
  const [error, setError] = useState<string | null>(null)

  const commit = (raw: string) => {
    const result = addTag(value, raw)
    setError(result.error)
    if (!result.error || result.tags !== value) {
      onChange(result.tags)
    }
    if (!result.error) setDraft('')
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    if (!draft.trim()) return
    commit(draft)
  }

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Enter' || event.key === ',') {
      event.preventDefault()
      if (draft.trim()) commit(draft)
    }
    if (event.key === 'Backspace' && !draft && value.length > 0) {
      onChange(value.slice(0, -1))
    }
  }

  const unusedSuggestions = suggestions.filter((s) => !value.includes(s))

  return (
    <div className="tag-input">
      <label htmlFor={id}>{label}</label>
      <p className="panel-hint">
        До {MAX_ORG_TAGS} тегів. Enter або кома — додати. На бекенді теги
        нормалізуються до нижнього регістру.
      </p>
      <div className="tag-input__chips" aria-live="polite">
        {value.map((tag) => (
          <button
            key={tag}
            type="button"
            className="tag-chip tag-chip--removable"
            disabled={disabled}
            onClick={() => onChange(value.filter((t) => t !== tag))}
            aria-label={`Прибрати тег ${tag}`}
          >
            {tag} ×
          </button>
        ))}
      </div>
      <div className="tag-input__row">
        <input
          id={id}
          value={draft}
          disabled={disabled || value.length >= MAX_ORG_TAGS}
          onChange={(e) => {
            setDraft(e.target.value)
            setError(null)
          }}
          onKeyDown={onKeyDown}
          placeholder="наприклад: дебати"
          autoComplete="off"
        />
        <button
          type="button"
          className="orgs-btn"
          disabled={disabled || !draft.trim() || value.length >= MAX_ORG_TAGS}
          onClick={(e) => onSubmit(e as unknown as FormEvent)}
        >
          Додати
        </button>
      </div>
      {error ? <p className="panel-error">{error}</p> : null}
      {unusedSuggestions.length > 0 ? (
        <div className="tag-input__suggestions" aria-label="Існуючі теги">
          {unusedSuggestions.slice(0, 12).map((tag) => (
            <button
              key={tag}
              type="button"
              className="tag-chip"
              disabled={disabled || value.length >= MAX_ORG_TAGS}
              onClick={() => commit(tag)}
            >
              {tag}
            </button>
          ))}
        </div>
      ) : null}
    </div>
  )
}

export default TagInput
