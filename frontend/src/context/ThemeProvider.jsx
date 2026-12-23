import { useCallback, useEffect, useMemo, useState } from 'react'
import { ThemeContext } from './theme-context'

const CLAVE_TEMA = 'stock-manager-theme'

function preferenciaGuardada() {
  try {
    const valor = localStorage.getItem(CLAVE_TEMA)
    return valor === 'dark' || valor === 'light' ? valor : null
  } catch {
    return null
  }
}

function temaInicial() {
  // index.html ya resolvió el tema antes del render; si no, se calcula igual.
  const delDom = document.documentElement.dataset.theme
  if (delDom === 'dark' || delDom === 'light') return delDom
  return preferenciaGuardada()
    ?? (window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')
}

export function ThemeProvider({ children }) {
  const [tema, setTema] = useState(temaInicial)

  useEffect(() => {
    document.documentElement.dataset.theme = tema
    document.documentElement.style.colorScheme = tema
  }, [tema])

  // Sin preferencia guardada, se sigue el cambio de tema del sistema operativo.
  useEffect(() => {
    const media = window.matchMedia('(prefers-color-scheme: dark)')
    const manejarCambio = (event) => {
      if (!preferenciaGuardada()) setTema(event.matches ? 'dark' : 'light')
    }
    media.addEventListener('change', manejarCambio)
    return () => media.removeEventListener('change', manejarCambio)
  }, [])

  const cambiarTema = useCallback((nuevo) => {
    try {
      localStorage.setItem(CLAVE_TEMA, nuevo)
    } catch {
      // Si el almacenamiento no está disponible, el tema se aplica igual para esta sesión.
    }
    setTema(nuevo)
  }, [])

  const valor = useMemo(
    () => ({
      tema,
      esOscuro: tema === 'dark',
      alternarTema: () => cambiarTema(tema === 'dark' ? 'light' : 'dark'),
    }),
    [tema, cambiarTema],
  )

  return <ThemeContext.Provider value={valor}>{children}</ThemeContext.Provider>
}
