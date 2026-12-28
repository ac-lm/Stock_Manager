export const formatoNumero = (valor, decimales = 2) =>
  Number(valor ?? 0).toLocaleString('es-AR', {
    minimumFractionDigits: decimales,
    maximumFractionDigits: decimales,
  })

export const recortarTexto = (texto, maximo) => {
  const valor = String(texto ?? '')
  if (valor.length <= maximo) return valor
  return `${valor.slice(0, maximo - 1)}…`
}
