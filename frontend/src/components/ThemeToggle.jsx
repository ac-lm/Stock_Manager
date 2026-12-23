import { useTheme } from '../context/theme-context'

function ThemeToggle() {
  const { esOscuro, alternarTema } = useTheme()
  const etiqueta = esOscuro ? 'Activar modo claro' : 'Activar modo oscuro'

  return (
    <button
      type="button"
      className="btn btn-secondary btn-sm theme-toggle"
      onClick={alternarTema}
      aria-label={etiqueta}
      aria-pressed={esOscuro}
      title={etiqueta}
    >
      <span aria-hidden="true">{esOscuro ? '☀' : '☾'}</span>
      <span>{esOscuro ? 'Claro' : 'Oscuro'}</span>
    </button>
  )
}

export default ThemeToggle
