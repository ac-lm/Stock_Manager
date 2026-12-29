import assert from 'node:assert/strict'
import test from 'node:test'
import { ingresosService } from './ingresosService.js'
import { clasificarFalloConfirmar, prepararEnvio, registrarFalloConfirmar } from '../utils/idempotenciaIngreso.js'

const payload = {
  idProveedor: 813,
  fechaRecepcion: '2026-11-19',
  numeroComprobante: null,
  observaciones: null,
  detalles: [
    { idInsumo: 814, cantidad: 2, unidadMedida: 'l', costoUnitario: 10 },
  ],
}

const CLAVE = '6b3b1f9e-5f14-4c22-9b6a-3d1f8f4a2c10'

function conFetchStub(implementacion, correr) {
  const fetchOriginal = globalThis.fetch
  const solicitudes = []
  globalThis.fetch = async (url, options) => {
    solicitudes.push({ url, options })
    return implementacion(url, options, solicitudes.length)
  }
  return Promise.resolve()
    .then(correr)
    .finally(() => {
      globalThis.fetch = fetchOriginal
    })
    .then((resultado) => ({ resultado, solicitudes }))
}

test('un fallo de red y su reintento repiten exactamente la misma Idempotency-Key y el mismo cuerpo', async () => {
  await conFetchStub(async (_url, _options, n) => {
    if (n === 1) throw new TypeError('Failed to fetch')
    return new Response(JSON.stringify({ id_ingreso: 42, anulado: false }), { status: 200 })
  }, async () => {
    const clave = CLAVE
    let envio = null
    let error
    try {
      const preparado = prepararEnvio(envio, payload, () => clave)
      await ingresosService.confirmar(preparado.payload, preparado.clave)
    } catch (err) {
      error = err
      envio = registrarFalloConfirmar(envio, clave, payload, err)
    }

    assert.equal(error?.status, undefined)
    assert.equal(clasificarFalloConfirmar(error), 'ambiguo')
    assert.equal(envio.estado, 'ambiguo')

    const reintento = prepararEnvio(envio, { ...payload, observaciones: 'editado' }, () => 'clave-nueva')
    const creado = await ingresosService.confirmar(reintento.payload, reintento.clave)
    assert.equal(creado.id_ingreso, 42)
  }).then(({ solicitudes }) => {
    assert.equal(solicitudes.length, 2)
    assert.equal(solicitudes[0].options.headers['Idempotency-Key'], CLAVE)
    assert.equal(solicitudes[1].options.headers['Idempotency-Key'], CLAVE)
    assert.equal(solicitudes[0].options.body, solicitudes[1].options.body)
    assert.equal(JSON.parse(solicitudes[1].options.body).observaciones, null)
  })
})

test('un 503 se clasifica como ambiguo y no habilita clave nueva', async () => {
  await conFetchStub(async () =>
    new Response(JSON.stringify({ status: 503, mensaje: 'Servicio no disponible' }), { status: 503 }),
  async () => {
    await assert.rejects(
      () => ingresosService.confirmar(payload, CLAVE),
      (err) => {
        assert.equal(err.status, 503)
        assert.equal(clasificarFalloConfirmar(err), 'ambiguo')
        return true
      },
    )
  })
})

test('un 409 por clave usada con otro contenido se distingue como conflicto', async () => {
  await conFetchStub(async () => new Response(JSON.stringify({
    status: 409,
    mensaje: 'La clave Idempotency-Key ya fue utilizada con otro contenido',
    codigo: 'IDEMPOTENCY_KEY_EN_USO',
  }), { status: 409 }), async () => {
    await assert.rejects(
      () => ingresosService.confirmar(payload, CLAVE),
      (err) => {
        assert.equal(err.status, 409)
        assert.equal(err.codigo, 'IDEMPOTENCY_KEY_EN_USO')
        assert.equal(clasificarFalloConfirmar(err), 'conflicto')
        return true
      },
    )
  })
})
