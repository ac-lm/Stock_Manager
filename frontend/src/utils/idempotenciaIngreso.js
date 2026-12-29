// Reglas de idempotencia del envío de ingresos de mercadería.
// Un resultado ambiguo (red, timeout, 5xx, 408 o 409 sin código conocido) NO confirma
// si el servidor guardó el ingreso: hay que repetir exactamente la misma solicitud
// (misma Idempotency-Key y mismo payload) hasta obtener una respuesta definitiva.

const CODIGOS_RECHAZO_CONFIRMADO = new Set(['COMPROBANTE_DUPLICADO'])
const CLAVE_ENVIO_PENDIENTE = 'stock-manager:ingreso-mercaderia-pendiente'

export function leerEnvioPendiente(storage = globalThis.sessionStorage) {
  const valor = storage.getItem(CLAVE_ENVIO_PENDIENTE)
  return valor ? JSON.parse(valor) : null
}

export function guardarEnvioPendiente(envio, storage = globalThis.sessionStorage) {
  if (envio) {
    storage.setItem(CLAVE_ENVIO_PENDIENTE, JSON.stringify(envio))
  } else {
    storage.removeItem(CLAVE_ENVIO_PENDIENTE)
  }
}

export function nuevaClaveIdempotencia(generarUuid = () => globalThis.crypto?.randomUUID?.()) {
  const uuid = generarUuid?.()
  if (typeof uuid === 'string' && uuid) return uuid
  return `ingreso-${Date.now()}-${Math.random().toString(36).slice(2)}`
}

/**
 * 'ambiguo': el servidor pudo haber guardado el ingreso; conservar clave y contenido.
 * 'rechazado': el servidor confirmó que no se guardó; se puede corregir con clave nueva.
 */
export function clasificarFalloConfirmar(error) {
  const status = error?.status
  if (status == null || status === 408 || status >= 500) return 'ambiguo'
  if (status === 409) {
    if (error?.codigo === 'IDEMPOTENCY_KEY_EN_USO') return 'conflicto'
    return CODIGOS_RECHAZO_CONFIRMADO.has(error?.codigo) ? 'rechazado' : 'ambiguo'
  }
  return 'rechazado'
}

/** Estado: null | { clave, payload, estado: 'editando' | 'ambiguo' | 'rechazado' } */
export function iniciarEnvio(clave = nuevaClaveIdempotencia()) {
  return { clave, payload: null, estado: 'editando' }
}

/**
 * Prepara el próximo envío. Si está pendiente o en conflicto, conserva la clave y el
 * payload originales; nunca construye un payload distinto para esa clave.
 */
export function prepararEnvio(envio, payloadDesdeFormulario, crearClave = nuevaClaveIdempotencia) {
  if (envio?.estado === 'ambiguo' || envio?.estado === 'conflicto') {
    return {
      clave: envio.clave,
      payload: envio.payload,
      bloqueado: true,
      conflicto: envio.estado === 'conflicto',
    }
  }
  return { clave: envio?.clave ?? crearClave(), payload: payloadDesdeFormulario, bloqueado: false }
}

export function registrarFalloConfirmar(envio, clave, payload, error) {
  return { clave, payload, estado: clasificarFalloConfirmar(error) }
}

/** Solo después de un rechazo confirmado un cambio de contenido habilita una clave nueva. */
export function alEditarTrasRechazo(envio, crearClave = nuevaClaveIdempotencia) {
  if (envio?.estado === 'rechazado') {
    return { ...envio, clave: crearClave(), payload: null, estado: 'editando' }
  }
  return envio
}

/** Reconstruye el formulario a partir del payload ya enviado, solo para mostrarlo bloqueado. */
export function formDesdePayload(payload) {
  if (!payload) return null
  return {
    idProveedor: payload.idProveedor ?? '',
    fechaRecepcion: payload.fechaRecepcion ?? '',
    numeroComprobante: payload.numeroComprobante ?? '',
    observaciones: payload.observaciones ?? '',
    lineas: (payload.detalles ?? []).map((detalle) => ({
      tipo: detalle.idInsumo != null ? 'insumo' : 'producto',
      idArticulo: String(detalle.idInsumo ?? detalle.idProducto ?? ''),
      cantidad: String(detalle.cantidad),
      unidadMedida: detalle.unidadMedida,
      costoUnitario: String(detalle.costoUnitario),
    })),
  }
}
