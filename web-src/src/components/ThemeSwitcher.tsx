import { useAppearance } from '../theme/ThemeContext'
import './ThemeSwitcher.css'

function ThemeSwitcher() {
  const { appearance, setTheme } = useAppearance()
  const isLight = appearance.theme === 'light'
  const isDark = appearance.theme === 'dark'

  return (
    <div
      className="theme-switcher"
      role="group"
      aria-label="Швидкий перемикач теми"
    >
      <button
        type="button"
        className={`theme-switcher__swatch theme-switcher__swatch--dark${
          isDark ? ' theme-switcher__swatch--active' : ''
        }`}
        aria-label="Темна тема"
        aria-pressed={isDark}
        title="Темна тема"
        onClick={() => setTheme('dark')}
      />
      <button
        type="button"
        className={`theme-switcher__swatch theme-switcher__swatch--light${
          isLight ? ' theme-switcher__swatch--active' : ''
        }`}
        aria-label="Світла тема"
        aria-pressed={isLight}
        title="Світла тема"
        onClick={() => setTheme('light')}
      />
    </div>
  )
}

export default ThemeSwitcher
