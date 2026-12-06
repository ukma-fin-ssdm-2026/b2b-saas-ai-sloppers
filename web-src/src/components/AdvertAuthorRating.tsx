import { useState } from 'react'
import { rateAdvertAuthor } from '../api/ratings'
import type { Advert } from '../types/advert'
import { RATING_SCORES } from '../types/rating'
import { apiErrorMessage } from '../utils/apiErrorMessage'
import { formatRating } from '../utils/rating'
import './OrganizationRatingPanel.css'

interface Props {
  advert: Advert
  onRated: (next: Advert) => void
}

/**
 * Shows author rating; confirmed participants of a closed advert can rate once (FR-061).
 */
function AdvertAuthorRating({ advert, onRated }: Props) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const canRate =
    !advert.own &&
    advert.status === 'CLOSED' &&
    advert.myReplyStatus === 'CONFIRMED' &&
    advert.myRating == null

  const rate = async (score: number) => {
    setBusy(true)
    setError(null)
    try {
      const result = await rateAdvertAuthor(advert.id, score)
      onRated({
        ...advert,
        myRating: result.score,
        authorRating: result.authorRating,
      })
    } catch (err) {
      setError(apiErrorMessage(err, 'Не вдалося зберегти оцінку'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="org-rating" aria-label="Рейтинг автора">
      <p className="org-rating__summary">
        Автор: {formatRating(advert.authorRating)}
        {advert.myRating != null ? ` · ваша оцінка ${advert.myRating}` : ''}
      </p>
      {canRate ? (
        <div className="org-rating__mine">
          <span className="org-rating__label">Оцінити автора:</span>
          <div className="org-rating__stars" role="group" aria-label="Оцінка 1–5">
            {RATING_SCORES.map((score) => (
              <button
                key={score}
                type="button"
                className="org-rating__star"
                disabled={busy}
                onClick={() => void rate(score)}
                aria-label={`${score}`}
              >
                ★
              </button>
            ))}
          </div>
        </div>
      ) : null}
      {error ? <p className="panel-error">{error}</p> : null}
    </section>
  )
}

export default AdvertAuthorRating
