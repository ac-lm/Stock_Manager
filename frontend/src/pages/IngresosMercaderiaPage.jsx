import { useEffect, useMemo, useState } from 'react'
import Modal from '../components/Modal'
import { insumosService, productosService } from '../services/catalogoService'
import { ingresosService } from '../services/ingresosService'
import { proveedoresService } from '../services/proveedoresService'
import { formatearMonto, formatoNumero } from '../utils/format'
import {
  alEditarTrasRechazo,
  clasificarFalloConfirmar,
  formDesdePayload,
  guardarEnvioPendiente,
  iniciarEnvio,
  leerEnvioPendiente,
  prepararEnvio,
  registrarFalloConfirmar,
} from '../utils/idempotenciaIngreso'

const TAMANIO_PAGINA = 10

const formatearFecha = (valor) => {
  if (!valor) return '—'
  const [anio, mes, dia] = valor.split('-')
  return dia && mes && anio ? `${dia}/${mes}/${anio}` : valor
}

const formatearFechaHora = (valor) => {
  if (!valor) return '—'
  const [fecha, hora] = valor.split('T')
  return `${formatearFecha(fecha)}${hora ? ` ${hora.slice(0, 5)}` : ''}`
}

function hoyISO() {
  const ahora = new Date()
  const mes = String(ahora.getMonth() + 1).padStart(2, '0')
  const dia = String(ahora.getDate()).padStart(2, '0')
  return `${ahora.getFullYear()}-${mes}-${dia}`
}

function lineaVacia() {
  return {
    tipo: 'insumo',
    idArticulo: '',
    cantidad: '',
    unidadMedida: '',
    costoUnitario: '',
  }
}

function formVacio() {
  return {
    idProveedor: '',
    fechaRecepcion: hoyISO(),
    numeroComprobante: '',
    observaciones: '',
    lineas: [lineaVacia()],
  }
}

function IngresosMercaderiaPage() {
  const [ingresos, setIngresos] = useState([])
  const [pagina, setPagina] = useState(0)
  const [totalPaginas, setTotalPaginas] = useState(0)
  const [totalElementos, setTotalElementos] = useState(0)
  const [recarga, setRecarga] = useState(0)

  const [proveedores, setProveedores] = useState([])
  const [insumos, setInsumos] = useState([])
  const [productos, setProductos] = useState([])

  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [mensaje, setMensaje] = useState(null)

  const [modal, setModal] = useState(null)
  const [seleccionado, setSeleccionado] = useState(null)
  const [form, setForm] = useState(() =>
    formDesdePayload(leerEnvioPendiente()?.payload) ?? formVacio(),
  )
  const [motivo, setMotivo] = useState('')
  const [guardando, setGuardando] = useState(false)
  const [errorForm, setErrorForm] = useState(null)
  // { clave, payload, estado: 'editando' | 'ambiguo' | 'rechazado' } | null
  const [envio, setEnvio] = useState(() => leerEnvioPendiente())

  useEffect(() => {
    let cancelado = false
    const cargar = async () => {
      setCargando(true)
      try {
        const data = await ingresosService.listar(pagina, TAMANIO_PAGINA)
        if (!cancelado) {
          setIngresos(data.content)
          setTotalPaginas(data.totalPages)
          setTotalElementos(data.totalElements)
          setError(null)
        }
      } catch (err) {
        if (!cancelado) setError(err.message)
      } finally {
        if (!cancelado) setCargando(false)
      }
    }
    cargar()
    return () => {
      cancelado = true
    }
  }, [pagina, recarga])

  useEffect(() => {
    let cancelado = false
    const cargarCatalogos = async () => {
      try {
        const [prov, ins, prod] = await Promise.all([
          proveedoresService.listar(),
          insumosService.listar(),
          productosService.listar(),
        ])
        if (!cancelado) {
          setProveedores(prov)
          setInsumos(ins)
          setProductos(prod)
        }
      } catch (err) {
        if (!cancelado) setError(err.message)
      }
    }
    cargarCatalogos()
    return () => {
      cancelado = true
    }
  }, [])

  const articulosPorTipo = useMemo(
    () => ({ insumo: insumos, producto: productos }),
    [insumos, productos],
  )

  const totalLineas = useMemo(
    () =>
      form.lineas.reduce((suma, linea) => {
        const cantidad = Number(linea.cantidad || 0)
        const costo = Number(linea.costoUnitario || 0)
        return suma + (Number.isFinite(cantidad) && Number.isFinite(costo) ? cantidad * costo : 0)
      }, 0),
    [form.lineas],
  )

  const totalInsumosLineas = useMemo(
    () =>
      form.lineas
        .filter((linea) => linea.tipo === 'insumo')
        .reduce((suma, linea) => {
          const cantidad = Number(linea.cantidad || 0)
          const costo = Number(linea.costoUnitario || 0)
          return suma + (Number.isFinite(cantidad) && Number.isFinite(costo) ? cantidad * costo : 0)
        }, 0),
    [form.lineas],
  )

  const envioAmbiguo = envio?.estado === 'ambiguo'
  const envioConflicto = envio?.estado === 'conflicto'
  const envioBloqueado = envioAmbiguo || envioConflicto
  const bloqueado = envioBloqueado || guardando

  const cerrarModal = () => {
    setModal(null)
    setErrorForm(null)
    setMensaje(null)
    // Se conserva cualquier envío que requiera resolver el estado de la clave.
    if (!envioBloqueado) setEnvio(null)
  }

  const abrirCrear = () => {
    if (envioBloqueado) {
      // No se genera una clave nueva: se reabre el envío pendiente, bloqueado, para reintentarlo.
      setForm(formDesdePayload(envio.payload) ?? formVacio())
      setErrorForm(null)
      setMensaje(null)
      setModal('crear')
      return
    }
    setForm(formVacio())
    setEnvio(iniciarEnvio())
    setErrorForm(null)
    setError(null)
    setMensaje(null)
    setModal('crear')
  }

  const iniciarNuevoTrasResolverConflicto = () => {
    if (!window.confirm(
      'Esta clave ya está asociada a otro contenido. Revisá los ingresos registrados antes de '
      + 'continuar. ¿Confirmás que querés iniciar un ingreso distinto con una clave nueva?',
    )) return
    setEnvio(null)
    setForm(formVacio())
    setErrorForm(null)
    setMensaje(null)
    setModal('crear')
  }

  const abrirDetalle = async (ingreso) => {
    setSeleccionado(ingreso)
    setError(null)
    setModal('detalle')
    try {
      setSeleccionado(await ingresosService.obtener(ingreso.id_ingreso))
    } catch (err) {
      setError(err.message)
    }
  }

  const abrirAnular = (ingreso) => {
    setSeleccionado(ingreso)
    setMotivo('')
    setErrorForm(null)
    setError(null)
    setMensaje(null)
    setModal('anular')
  }

  const cambiarCampo = (campo) => (event) => {
    if (envioBloqueado) return
    setEnvio((prev) => alEditarTrasRechazo(prev))
    setForm((prev) => ({ ...prev, [campo]: event.target.value }))
  }

  const cambiarLinea = (indice, campo, valor) => {
    if (envioBloqueado) return
    setEnvio((prev) => alEditarTrasRechazo(prev))
    setForm((prev) => ({
      ...prev,
      lineas: prev.lineas.map((linea, i) => (i === indice ? { ...linea, [campo]: valor } : linea)),
    }))
  }

  const cambiarTipoLinea = (indice, tipo) => {
    if (envioBloqueado) return
    setEnvio((prev) => alEditarTrasRechazo(prev))
    setForm((prev) => ({
      ...prev,
      lineas: prev.lineas.map((linea, i) =>
        i === indice ? { ...linea, tipo, idArticulo: '', unidadMedida: '' } : linea,
      ),
    }))
  }

  const cambiarArticuloLinea = (indice, idArticulo) => {
    if (envioBloqueado) return
    setEnvio((prev) => alEditarTrasRechazo(prev))
    const linea = form.lineas[indice]
    const articulo = (articulosPorTipo[linea.tipo] ?? []).find(
      (item) => String(item[linea.tipo === 'insumo' ? 'id_insumo' : 'id_producto']) === idArticulo,
    )
    const unidad = articulo ? (articulo.unidadMedida ?? articulo.unidadVenta ?? '') : ''
    setForm((prev) => ({
      ...prev,
      lineas: prev.lineas.map((l, i) =>
        i === indice ? { ...l, idArticulo, unidadMedida: unidad } : l,
      ),
    }))
  }

  const agregarLinea = () => {
    if (envioBloqueado) return
    setEnvio((prev) => alEditarTrasRechazo(prev))
    setForm((prev) => ({ ...prev, lineas: [...prev.lineas, lineaVacia()] }))
  }

  const quitarLinea = (indice) => {
    if (envioBloqueado) return
    setEnvio((prev) => alEditarTrasRechazo(prev))
    setForm((prev) => ({
      ...prev,
      lineas: prev.lineas.length > 1 ? prev.lineas.filter((_, i) => i !== indice) : prev.lineas,
    }))
  }

  const guardarIngreso = async (event) => {
    event.preventDefault()
    let preparado
    if (envioConflicto) {
      setErrorForm(
        'La clave ya está asociada a otro contenido. Revisá los ingresos registrados antes de '
        + 'iniciar una operación distinta.',
      )
      return
    }
    if (envioAmbiguo) {
      // Reintento exacto: misma Idempotency-Key y mismo contenido ya enviado.
      preparado = prepararEnvio(envio)
      if (!preparado.payload) {
        setErrorForm('No se pudo recuperar el envío pendiente.')
        return
      }
    } else {
      for (const linea of form.lineas) {
        if (!linea.idArticulo) {
          setErrorForm('Seleccioná un insumo o producto en cada línea.')
          return
        }
        if (!(Number(linea.cantidad) > 0) || !(Number(linea.costoUnitario) > 0)) {
          setErrorForm('Cantidad y costo unitario deben ser mayores a cero en cada línea.')
          return
        }
        if (!linea.unidadMedida.trim()) {
          setErrorForm('La unidad de medida es obligatoria en cada línea.')
          return
        }
      }

      const payload = {
        idProveedor: Number(form.idProveedor),
        fechaRecepcion: form.fechaRecepcion,
        numeroComprobante: form.numeroComprobante.trim() || null,
        observaciones: form.observaciones.trim() || null,
        detalles: form.lineas.map((linea) => ({
          [linea.tipo === 'insumo' ? 'idInsumo' : 'idProducto']: Number(linea.idArticulo),
          cantidad: Number(linea.cantidad),
          unidadMedida: linea.unidadMedida.trim(),
          costoUnitario: Number(linea.costoUnitario),
        })),
      }
      preparado = prepararEnvio(envio, payload)
    }

    setGuardando(true)
    setErrorForm(null)
    const envioEnCurso = {
      clave: preparado.clave,
      payload: preparado.payload,
      estado: 'ambiguo',
    }
    try {
      guardarEnvioPendiente(envioEnCurso)
    } catch {
      setGuardando(false)
      setErrorForm(
        'No se pudo conservar el envío para reintentar con seguridad. No se envió el ingreso; '
        + 'revisá el almacenamiento del navegador e intentá de nuevo.',
      )
      return
    }
    setEnvio(envioEnCurso)

    try {
      const creado = await ingresosService.confirmar(preparado.payload, preparado.clave)
      setEnvio(null)
      try {
        guardarEnvioPendiente(null)
      } catch {
        setError('El ingreso se confirmó, pero no se pudo limpiar el envío pendiente del navegador.')
      }
      setModal(null)
      setMensaje(creado.anulado
        ? `Ingreso #${creado.id_ingreso} ya había sido registrado y está anulado.`
        : `Ingreso #${creado.id_ingreso} confirmado.`)
      setPagina(0)
      setRecarga((n) => n + 1)
    } catch (err) {
      const envioFallido = registrarFalloConfirmar(envioEnCurso, preparado.clave, preparado.payload, err)
      setEnvio(envioFallido)
      try {
        guardarEnvioPendiente(
          envioFallido.estado === 'rechazado' ? null : envioFallido,
        )
      } catch {
        setErrorForm(
          'No se pudo actualizar el envío pendiente del navegador. No cierres esta pantalla; '
          + 'reintentá conservar la misma clave y los mismos datos.',
        )
      }
      const estadoFallo = clasificarFalloConfirmar(err)
      if (estadoFallo === 'conflicto') {
        setErrorForm(
          'Esta Idempotency-Key ya está asociada a otro contenido. No se creó una clave nueva. '
          + 'Revisá los ingresos registrados antes de iniciar otra carga.',
        )
      } else if (estadoFallo === 'ambiguo') {
        setErrorForm(
          'No se pudo confirmar si el ingreso se guardó (fallo de red, timeout o error del servidor). '
          + 'Se conservan la misma Idempotency-Key y los mismos datos: reintentá el envío sin modificarlos '
          + 'hasta obtener una respuesta definitiva.',
        )
      } else {
        setErrorForm(err.message)
      }
    } finally {
      setGuardando(false)
    }
  }

  const confirmarAnulacion = async (event) => {
    event.preventDefault()
    if (!motivo.trim()) {
      setErrorForm('El motivo de anulación es obligatorio.')
      return
    }
    setGuardando(true)
    setErrorForm(null)
    try {
      await ingresosService.anular(seleccionado.id_ingreso, motivo.trim())
      setModal(null)
      setMensaje(`Ingreso #${seleccionado.id_ingreso} anulado.`)
      setRecarga((n) => n + 1)
    } catch (err) {
      setErrorForm(err.status === 409 ? `No se pudo anular. ${err.message}` : err.message)
    } finally {
      setGuardando(false)
    }
  }

  return (
    <section className="page">
      <header className="page-header">
        <div>
          <h1>Ingresos de mercadería</h1>
          <p className="page-subtitle">
            Comprobantes de recepción de insumos y productos. La carga actualiza el stock y genera
            el costo automático de insumos.
          </p>
        </div>
        <button type="button" className="btn btn-primary" onClick={abrirCrear}>
          {envioBloqueado
            ? envioConflicto ? 'Resolver conflicto de clave' : 'Resolver envío pendiente'
            : 'Nuevo ingreso'}
        </button>
      </header>

      {error && <div className="banner banner-error">{error}</div>}
      {mensaje && <div className="banner banner-success">{mensaje}</div>}
      {envioAmbiguo && modal !== 'crear' && (
        <div className="banner banner-error">
          Hay un envío pendiente de confirmación. Reintentá exactamente el mismo ingreso antes de
          iniciar uno nuevo.{' '}
          <button type="button" className="btn btn-secondary btn-sm" onClick={abrirCrear}>
            Reintentar envío pendiente
          </button>
        </div>
      )}
      {envioConflicto && modal !== 'crear' && (
        <div className="banner banner-error">
          La Idempotency-Key ya está asociada a otro contenido. Revisá los ingresos existentes
          antes de iniciar una operación nueva.{' '}
          <button type="button" className="btn btn-secondary btn-sm" onClick={abrirCrear}>
            Ver envío en conflicto
          </button>{' '}
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={iniciarNuevoTrasResolverConflicto}
          >
            Ya revisé; iniciar otro ingreso
          </button>
        </div>
      )}

      <div className="card">
        <div className="table-wrapper">
          <table className="table table-cards">
            <thead>
              <tr>
                <th>#</th>
                <th>Proveedor</th>
                <th>Fecha recepción</th>
                <th>Comprobante</th>
                <th>Usuario</th>
                <th>Total</th>
                <th>Estado</th>
                <th className="table-actions">Acciones</th>
              </tr>
            </thead>
            <tbody>
              {!cargando && ingresos.length === 0 && (
                <tr>
                  <td colSpan={8} className="empty-state">
                    No hay ingresos de mercadería para mostrar.
                  </td>
                </tr>
              )}
              {ingresos.map((ingreso) => (
                <tr key={ingreso.id_ingreso}>
                  <td className="mono" data-label="#">{ingreso.id_ingreso}</td>
                  <td data-label="Proveedor">{ingreso.proveedor}</td>
                  <td data-label="Fecha recepción">{formatearFecha(ingreso.fechaRecepcion)}</td>
                  <td data-label="Comprobante">{ingreso.numeroComprobante ?? '—'}</td>
                  <td data-label="Usuario">{ingreso.usuario}</td>
                  <td className="mono" data-label="Total">{formatearMonto(ingreso.total)}</td>
                  <td data-label="Estado">
                    <span className={ingreso.anulado ? 'badge badge-pendiente' : 'badge badge-activo'}>
                      {ingreso.anulado ? 'Anulado' : 'Confirmado'}
                    </span>
                  </td>
                  <td className="table-actions" data-label="Acciones">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => abrirDetalle(ingreso)}
                    >
                      Ver detalle
                    </button>
                    {!ingreso.anulado && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => abrirAnular(ingreso)}
                      >
                        Anular
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {cargando && <p className="loading">Cargando ingresos...</p>}
        {totalElementos > 0 && (
          <div className="pagination">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setPagina((p) => Math.max(0, p - 1))}
              disabled={pagina === 0}
            >
              Anterior
            </button>
            <span>
              Página {pagina + 1} de {totalPaginas} · {totalElementos} ingresos
            </span>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setPagina((p) => Math.min(totalPaginas - 1, p + 1))}
              disabled={pagina >= totalPaginas - 1}
            >
              Siguiente
            </button>
          </div>
        )}
      </div>

      {modal === 'crear' && (
        <Modal
          title={envioConflicto
            ? 'Resolver conflicto de clave'
            : envioAmbiguo ? 'Reintentar envío pendiente' : 'Nuevo ingreso de mercadería'}
          subtitle={envioConflicto
            ? 'La clave ya está vinculada a otro contenido; no se enviará otra solicitud.'
            : envioAmbiguo
              ? 'El resultado anterior es desconocido: se repite la misma clave y los mismos datos.'
              : 'El ingreso se confirma al guardar y actualiza el stock.'}
          onClose={cerrarModal}
        >
          <form className="form" onSubmit={guardarIngreso}>
            {errorForm && <div className="banner banner-error">{errorForm}</div>}
            {envioConflicto && (
              <div className="banner banner-error">
                No reenvíes este contenido con otra clave hasta verificar si el ingreso asociado a
                esta clave ya figura en el listado.
              </div>
            )}

            <div className="form-row">
              <label className="field">
                <span>Proveedor *</span>
                <select
                  value={form.idProveedor}
                  onChange={cambiarCampo('idProveedor')}
                  disabled={bloqueado}
                  required
                >
                  <option value="">Seleccionar...</option>
                  {proveedores.map((prov) => (
                    <option key={prov.id_proveedor} value={prov.id_proveedor}>
                      {prov.nombre}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>Fecha de recepción *</span>
                <input
                  type="date"
                  value={form.fechaRecepcion}
                  onChange={cambiarCampo('fechaRecepcion')}
                  disabled={bloqueado}
                  required
                />
              </label>
            </div>

            <div className="form-row">
              <label className="field">
                <span>Número de comprobante / remito</span>
                <input
                  type="text"
                  value={form.numeroComprobante}
                  onChange={cambiarCampo('numeroComprobante')}
                  disabled={bloqueado}
                  placeholder="Ej: A-000123"
                />
              </label>
              <label className="field">
                <span>Observaciones</span>
                <input
                  type="text"
                  value={form.observaciones}
                  onChange={cambiarCampo('observaciones')}
                  disabled={bloqueado}
                />
              </label>
            </div>

            <h3>Líneas</h3>
            {form.lineas.map((linea, indice) => (
              <div className="form-row" key={indice}>
                <label className="field">
                  <span>Tipo *</span>
                  <select
                    value={linea.tipo}
                    onChange={(event) => cambiarTipoLinea(indice, event.target.value)}
                    disabled={bloqueado}
                  >
                    <option value="insumo">Insumo</option>
                    <option value="producto">Producto</option>
                  </select>
                </label>
                <label className="field">
                  <span>Artículo *</span>
                  <select
                    value={linea.idArticulo}
                    onChange={(event) => cambiarArticuloLinea(indice, event.target.value)}
                    disabled={bloqueado}
                    required
                  >
                    <option value="">Seleccionar...</option>
                    {(articulosPorTipo[linea.tipo] ?? []).map((articulo) => (
                      <option
                        key={articulo[linea.tipo === 'insumo' ? 'id_insumo' : 'id_producto']}
                        value={articulo[linea.tipo === 'insumo' ? 'id_insumo' : 'id_producto']}
                      >
                        {articulo.nombre}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="field">
                  <span>Cantidad *</span>
                  <input
                    type="number"
                    step="0.001"
                    min="0.001"
                    value={linea.cantidad}
                    onChange={(event) => cambiarLinea(indice, 'cantidad', event.target.value)}
                    disabled={bloqueado}
                    required
                  />
                </label>
                <label className="field">
                  <span>Unidad *</span>
                  <input
                    type="text"
                    value={linea.unidadMedida}
                    onChange={(event) => cambiarLinea(indice, 'unidadMedida', event.target.value)}
                    disabled={bloqueado}
                    required
                  />
                </label>
                <label className="field">
                  <span>Costo unitario *</span>
                  <input
                    type="number"
                    step="0.01"
                    min="0.01"
                    value={linea.costoUnitario}
                    onChange={(event) => cambiarLinea(indice, 'costoUnitario', event.target.value)}
                    disabled={bloqueado}
                    required
                  />
                </label>
                <button
                  type="button"
                  className="btn btn-ghost"
                  onClick={() => quitarLinea(indice)}
                  disabled={bloqueado || form.lineas.length === 1}
                  aria-label="Quitar línea"
                >
                  ×
                </button>
              </div>
            ))}

            <div className="toolbar">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={agregarLinea}
                disabled={bloqueado}
              >
                Agregar línea
              </button>
            </div>

            <div className="totales">
              <p>Total del ingreso: <strong>{formatearMonto(totalLineas)}</strong></p>
              <p>Total de insumos (costo automático): <strong>{formatearMonto(totalInsumosLineas)}</strong></p>
            </div>

            <div className="form-actions">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cancelar
              </button>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={guardando || envioConflicto}
              >
                {envioConflicto
                  ? 'Envío bloqueado'
                  : guardando
                  ? 'Confirmando...'
                  : envioAmbiguo ? 'Reintentar mismo envío' : 'Confirmar ingreso'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {modal === 'detalle' && seleccionado && (
        <Modal
          title={`Ingreso #${seleccionado.id_ingreso}`}
          subtitle={`${seleccionado.proveedor} · ${formatearFecha(seleccionado.fechaRecepcion)}`}
          onClose={cerrarModal}
        >
          <div className="form">
            <p><strong>Comprobante:</strong> {seleccionado.numeroComprobante ?? '—'}</p>
            <p><strong>Usuario:</strong> {seleccionado.usuario}</p>
            <p><strong>Observaciones:</strong> {seleccionado.observaciones ?? '—'}</p>
            <p><strong>Total:</strong> {formatearMonto(seleccionado.total)}</p>
            <p><strong>Total de insumos:</strong> {formatearMonto(seleccionado.totalInsumos)}</p>
            {seleccionado.id_costo && (
              <p><strong>Costo automático:</strong> #{seleccionado.id_costo}</p>
            )}
            {seleccionado.anulado && (
              <div className="banner banner-error">
                Anulado por {formatearFechaHora(seleccionado.fechaAnulacion)}: {seleccionado.motivoAnulacion}
              </div>
            )}
            <div className="table-wrapper">
              <table className="table">
                <thead>
                  <tr>
                    <th>Tipo</th>
                    <th>Artículo</th>
                    <th>Cantidad</th>
                    <th>Unidad</th>
                    <th>Costo unit.</th>
                    <th>Subtotal</th>
                  </tr>
                </thead>
                <tbody>
                  {(seleccionado.detalles ?? []).map((detalle) => (
                    <tr key={detalle.id_detalle_ingreso}>
                      <td data-label="Tipo">{detalle.id_insumo ? 'Insumo' : 'Producto'}</td>
                      <td data-label="Artículo">{detalle.nombreInsumo ?? detalle.nombreProducto}</td>
                      <td className="mono" data-label="Cantidad">{formatoNumero(detalle.cantidad, 3)}</td>
                      <td data-label="Unidad">{detalle.unidadMedida}</td>
                      <td className="mono" data-label="Costo unit.">{formatearMonto(detalle.costoUnitario)}</td>
                      <td className="mono" data-label="Subtotal">{formatearMonto(detalle.subtotal)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="form-actions">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cerrar
              </button>
              {!seleccionado.anulado && (
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() => abrirAnular(seleccionado)}
                >
                  Anular ingreso
                </button>
              )}
            </div>
          </div>
        </Modal>
      )}

      {modal === 'anular' && seleccionado && (
        <Modal
          title={`Anular ingreso #${seleccionado.id_ingreso}`}
          subtitle="Se revertirá el stock y se anulará el costo automático generado."
          onClose={cerrarModal}
        >
          <form className="form" onSubmit={confirmarAnulacion}>
            {errorForm && <div className="banner banner-error">{errorForm}</div>}
            <label className="field">
              <span>Motivo *</span>
              <textarea
                value={motivo}
                onChange={(event) => setMotivo(event.target.value)}
                rows={3}
                required
              />
            </label>
            <div className="form-actions">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cancelar
              </button>
              <button type="submit" className="btn btn-primary" disabled={guardando}>
                {guardando ? 'Anulando...' : 'Confirmar anulación'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </section>
  )
}

export default IngresosMercaderiaPage
