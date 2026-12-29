import assert from 'node:assert/strict'
import test from 'node:test'
import {
  alEditarTrasRechazo,
  clasificarFalloConfirmar,
  formDesdePayload,
  guardarEnvioPendiente,
  iniciarEnvio,
  leerEnvioPendiente,
  prepararEnvio,
  registrarFalloConfirmar,
} from './idempotenciaIngreso.js'

const payload = {
  idProveedor: 813,
  fechaRecepcion: '2026-11-19',
  numeroComprobante: null,
  observaciones: 'Recepción de prueba',
  detalles: [
    { idInsumo: 814, cantidad: 2, unidadMedida: 'l', costoUnitario: 10 },
  ],
}

test('el envío pendiente se conserva en sessionStorage para reanudarlo al volver a la pantalla', () => {
  const valores = new Map()
  const storage = {
    getItem: (clave) => valores.get(clave) ?? null,
    setItem: (clave, valor) => valores.set(clave, valor),
    removeItem: (clave) => valores.delete(clave),
  }
  const envio = { clave: 'uuid-pendiente', payload, estado: 'ambiguo' }

  guardarEnvioPendiente(envio, storage)
  assert.deepEqual(leerEnvioPendiente(storage), envio)

  guardarEnvioPendiente(null, storage)
  assert.equal(leerEnvioPendiente(storage), null)
})

test('fallos de red, timeout, 5xx, 408 y 409 sin código son ambiguos', () => {
  assert.equal(clasificarFalloConfirmar(new TypeError('Failed to fetch')), 'ambiguo')
  assert.equal(clasificarFalloConfirmar(Object.assign(new Error('timeout'), { name: 'AbortError' })), 'ambiguo')
  assert.equal(clasificarFalloConfirmar({ status: 408 }), 'ambiguo')
  assert.equal(clasificarFalloConfirmar({ status: 500 }), 'ambiguo')
  assert.equal(clasificarFalloConfirmar({ status: 503 }), 'ambiguo')
  assert.equal(clasificarFalloConfirmar({ status: 409, codigo: null }), 'ambiguo')
  assert.equal(clasificarFalloConfirmar({ status: 409, codigo: 'OTRO' }), 'ambiguo')
})

test('un conflicto de clave no se trata como rechazo seguro; duplicado de comprobante sí', () => {
  assert.equal(
    clasificarFalloConfirmar({ status: 409, codigo: 'IDEMPOTENCY_KEY_EN_USO' }),
    'conflicto',
  )
  assert.equal(
    clasificarFalloConfirmar({ status: 409, codigo: 'COMPROBANTE_DUPLICADO' }),
    'rechazado',
  )
  assert.equal(clasificarFalloConfirmar({ status: 400 }), 'rechazado')
  assert.equal(clasificarFalloConfirmar({ status: 403 }), 'rechazado')
  assert.equal(clasificarFalloConfirmar({ status: 404 }), 'rechazado')
})

test('un conflicto de clave conserva clave y payload y no habilita una nueva clave', () => {
  let clavesCreadas = 0
  const crearClave = () => {
    clavesCreadas += 1
    return `uuid-${clavesCreadas}`
  }
  const envio = registrarFalloConfirmar(
    iniciarEnvio('uuid-original'),
    'uuid-original',
    payload,
    { status: 409, codigo: 'IDEMPOTENCY_KEY_EN_USO' },
  )

  assert.equal(envio.estado, 'conflicto')
  assert.deepEqual(prepararEnvio(envio, { ...payload, observaciones: 'modificado' }, crearClave), {
    clave: 'uuid-original',
    payload,
    bloqueado: true,
    conflicto: true,
  })
  assert.equal(alEditarTrasRechazo(envio, crearClave), envio)
  assert.equal(clavesCreadas, 0)
})

test('tras un fallo ambiguo se conservan la clave y el payload exactos y se bloquea la edición', () => {
  let clavesCreadas = 0
  const crearClave = () => {
    clavesCreadas += 1
    return `uuid-${clavesCreadas}`
  }

  const envioInicial = iniciarEnvio(crearClave())
  const primerEnvio = prepararEnvio(envioInicial, payload, crearClave)
  assert.equal(primerEnvio.clave, 'uuid-1')
  assert.deepEqual(primerEnvio.payload, payload)
  assert.equal(primerEnvio.bloqueado, false)

  const trasFalloDeRed = registrarFalloConfirmar(
    envioInicial, primerEnvio.clave, primerEnvio.payload,
    new TypeError('Failed to fetch'),
  )
  assert.equal(trasFalloDeRed.estado, 'ambiguo')

  // Reintentar, reabrir el modal o editar no debe generar una clave nueva ni otro contenido.
  const reintento = prepararEnvio(trasFalloDeRed, { ...payload, observaciones: 'otro' }, crearClave)
  assert.equal(reintento.clave, 'uuid-1')
  assert.deepEqual(reintento.payload, payload)
  assert.equal(reintento.bloqueado, true)
  assert.equal(alEditarTrasRechazo(trasFalloDeRed), trasFalloDeRed)
  assert.equal(clavesCreadas, 1)
})

test('solo un rechazo confirmado permite clave nueva al corregir; el éxito limpia el envío', () => {
  let clavesCreadas = 0
  const crearClave = () => {
    clavesCreadas += 1
    return `uuid-${clavesCreadas}`
  }

  const inicial = iniciarEnvio(crearClave())
  const enviado = prepararEnvio(inicial, payload, crearClave)
  const rechazado = registrarFalloConfirmar(inicial, enviado.clave, enviado.payload, {
    status: 409,
    codigo: 'COMPROBANTE_DUPLICADO',
  })
  assert.equal(rechazado.estado, 'rechazado')

  const corregido = alEditarTrasRechazo(rechazado, crearClave)
  assert.equal(corregido.clave, 'uuid-2')
  assert.equal(corregido.estado, 'editando')
  // Una sola clave nueva por corrección, estable durante la edición posterior.
  assert.equal(alEditarTrasRechazo(corregido, crearClave), corregido)
  assert.equal(clavesCreadas, 2)

  const trasExito = null
  const siguiente = prepararEnvio(trasExito, payload, crearClave)
  assert.equal(siguiente.clave, 'uuid-3')
})

test('formDesdePayload permite mostrar el contenido enviado sin alterar el payload del reintento', () => {
  const formulario = formDesdePayload(payload)
  assert.equal(formulario.idProveedor, 813)
  assert.equal(formulario.numeroComprobante, '')
  assert.equal(formulario.lineas.length, 1)
  assert.equal(formulario.lineas[0].tipo, 'insumo')
  assert.equal(formulario.lineas[0].idArticulo, '814')
})
