import { useSyncExternalStore } from 'react'

const CONSULTA = '(max-width: 640px)'

function suscribir(alCambiar) {
  const media = window.matchMedia(CONSULTA)
  media.addEventListener('change', alCambiar)
  return () => media.removeEventListener('change', alCambiar)
}

function obtenerValor() {
  if (typeof window === 'undefined' || !window.matchMedia) return false
  return window.matchMedia(CONSULTA).matches
}

// Indica si la ventana está en ancho de teléfono. Se usa para adaptar
// los gráficos de Recharts, que reciben medidas numéricas por props.
export function useEsPantallaChica() {
  return useSyncExternalStore(suscribir, obtenerValor, () => false)
}
