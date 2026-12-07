import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MAX_ORG_TAGS, TAG_FORMAT_MESSAGE } from '../utils/tags'
import TagInput from './TagInput'

afterEach(() => {
  cleanup()
})

describe('TagInput', () => {
  it('adds a tag via the button and clears the draft', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    render(<TagInput value={[]} onChange={onChange} />)

    await user.type(screen.getByRole('textbox'), 'Дебати')
    await user.click(screen.getByRole('button', { name: 'Додати' }))

    expect(onChange).toHaveBeenCalledWith(['дебати'])
    expect(screen.getByRole('textbox')).toHaveValue('')
  })

  it('adds a tag on Enter and on comma', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    const { rerender } = render(<TagInput value={[]} onChange={onChange} />)

    await user.type(screen.getByRole('textbox'), 'it{Enter}')
    expect(onChange).toHaveBeenCalledWith(['it'])

    onChange.mockClear()
    rerender(<TagInput value={['it']} onChange={onChange} />)
    await user.type(screen.getByRole('textbox'), 'club,')
    expect(onChange).toHaveBeenCalledWith(['it', 'club'])
  })

  it('removes the last tag with Backspace when the draft is empty', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    render(<TagInput value={['alpha', 'beta']} onChange={onChange} />)

    await user.click(screen.getByRole('textbox'))
    await user.keyboard('{Backspace}')

    expect(onChange).toHaveBeenCalledWith(['alpha'])
  })

  it('removes a tag via its chip button', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    render(<TagInput value={['alpha', 'beta']} onChange={onChange} />)

    await user.click(screen.getByRole('button', { name: 'Прибрати тег alpha' }))
    expect(onChange).toHaveBeenCalledWith(['beta'])
  })

  it('shows a validation error for a short tag and keeps the draft', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    render(<TagInput value={[]} onChange={onChange} />)

    await user.type(screen.getByRole('textbox'), 'a')
    await user.click(screen.getByRole('button', { name: 'Додати' }))

    expect(screen.getByText(TAG_FORMAT_MESSAGE)).toBeInTheDocument()
    expect(onChange).not.toHaveBeenCalled()
    expect(screen.getByRole('textbox')).toHaveValue('a')
  })

  it('ignores empty submit and clears the error while typing', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    render(<TagInput value={[]} onChange={onChange} />)

    await user.type(screen.getByRole('textbox'), 'x')
    await user.click(screen.getByRole('button', { name: 'Додати' }))
    expect(screen.getByText(TAG_FORMAT_MESSAGE)).toBeInTheDocument()

    await user.type(screen.getByRole('textbox'), 'y')
    expect(screen.queryByText(TAG_FORMAT_MESSAGE)).not.toBeInTheDocument()

    await user.clear(screen.getByRole('textbox'))
    await user.click(screen.getByRole('button', { name: 'Додати' }))
    expect(onChange).not.toHaveBeenCalled()
  })

  it('adds from suggestions and hides already selected ones', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    render(
      <TagInput
        value={['дебати']}
        onChange={onChange}
        suggestions={['дебати', 'it', 'club']}
      />,
    )

    expect(screen.queryByRole('button', { name: 'дебати' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'it' }))
    expect(onChange).toHaveBeenCalledWith(['дебати', 'it'])
  })

  it('disables input and actions at the tag limit', () => {
    const tags = Array.from({ length: MAX_ORG_TAGS }, (_, i) => `tag${i}`)
    render(
      <TagInput
        value={tags}
        onChange={vi.fn()}
        suggestions={['extra']}
        disabled={false}
      />,
    )

    expect(screen.getByRole('textbox')).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Додати' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'extra' })).toBeDisabled()
  })

  it('respects the disabled prop for chips and suggestions', () => {
    render(
      <TagInput
        value={['alpha']}
        onChange={vi.fn()}
        suggestions={['beta']}
        disabled
      />,
    )

    expect(screen.getByRole('textbox')).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Прибрати тег alpha' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'beta' })).toBeDisabled()
  })
})
