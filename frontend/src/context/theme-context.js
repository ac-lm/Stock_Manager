import { createContext, useContext } from 'react'

export const ThemeContext = createContext(null)

export function useTheme() {
  const contexto = useContext(ThemeContext)
  if (!contexto) {
    throw new Error('useTheme debe usarse dentro de ThemeProvider')
  }
  return contexto
}
