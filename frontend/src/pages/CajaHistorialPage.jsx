import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import Modal from '../components/Modal'
import MovimientosCajaTable from '../components/caja/MovimientosCajaTable'
import TotalesCaja from '../components/caja/TotalesCaja'
import { useAuth } from '../context/auth-context'
import { cajaService } from '../services/cajaService'
import { usuariosService } from '../services/usuariosService'
import {
  ESTADOS_CAJA,
  claseDiferencia,
  claseEstado,
  diferenciaConSigno,
  etiquetaEstado,
  formatearFechaHora,
  formatearFechaHoraISO,
} from '../utils/caja'
import { formatearMonto } from '../utils/format'

const TAMANIO_PAGINA = 10
const TAMANO_LISTA_USUARIOS = 1000
const LARGO_MAXIMO_OBSERVACION = 100
const LARGO_MAXIMO_MOTIVO = 150

const FORM_CORRECCION_VACIO = {
  declaradoEfectivo: '',
  declaradoTransferencia: '',
  observaciones: '',
  motivo: '',
}

function CajaHistorialPage() {
  const { usuario } = useAuth()
  const esAdmin = usuario?.rol === 'ADMINISTRADOR'

  const [sesiones, setSesiones] = useState([])
  const [usuarios, setUsuarios] = useState([])
  const [pagina, setPagina] = useState(0)
  const [totalPaginas, setTotalPaginas] = useState(0)
  const [totalElementos, setTotalElementos] = useState(0)
  const [recarga, setRecarga] = useState(0)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [mensaje, setMensaje] = useState(null)

  const [estado, setEstado] = useState('')
  const [id_usuario, setIdUsuario] = useState('')
  const [desde, setDesde] = useState('')
  const [hasta, setHasta] = useState('')

  const [detalle, setDetalle] = useState(null)
  const [modal, setModal] = useState(null)
  const [cargandoDetalle, setCargandoDetalle] = useState(false)
  const [correccionSesion, setCorreccionSesion] = useState(null)
  const [formCorreccion, setFormCorreccion] = useState(FORM_CORRECCION_VACIO)
  const [guardandoCorreccion, setGuardandoCorreccion] = useState(false)
  const [errorCorreccion, setErrorCorreccion] = useState(null)
  const [erroresCampos, setErroresCampos] = useState({})

  useEffect(() => {
    if (!esAdmin) return undefined
    let cancelado = false

    usuariosService
      .listar({ size: TAMANO_LISTA_USUARIOS, incluirInactivos: true })
      .then((data) => {
        if (cancelado) return
        const ordenados = [...(data.content ?? [])].sort((a, b) =>
          a.nombre.localeCompare(b.nombre, 'es'),
        )
        setUsuarios(ordenados)
      })
      .catch(() => {
        // Si falla la carga, el filtro de usuario queda solo con la opción "Todos".
      })

    return () => {
      cancelado = true
    }
  }, [esAdmin])

  useEffect(() => {
    let cancelado = false

    const cargar = async () => {
      setCargando(true)
      try {
        const data = await cajaService.listar({
          estado,
          id_usuario,
          desde,
          hasta,
          page: pagina,
          size: TAMANIO_PAGINA,
        })
        if (!cancelado) {
          setSesiones(data.content)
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
  }, [estado, id_usuario, desde, hasta, pagina, recarga])

  const cambiarFiltro = (setter) => (event) => {
    setter(event.target.value)
    setPagina(0)
  }

  const limpiarFiltros = () => {
    setEstado('')
    setIdUsuario('')
    setDesde('')
    setHasta('')
    setPagina(0)
  }

  const abrirDetalle = async (id_sesion) => {
    setError(null)
    setDetalle(null)
    setCargandoDetalle(true)
    setModal('detalle')
    try {
      setDetalle(await cajaService.obtener(id_sesion))
    } catch (err) {
      setError(err.message)
      setModal(null)
    } finally {
      setCargandoDetalle(false)
    }
  }

  const cerrarModal = () => {
    setModal(null)
    setDetalle(null)
    setCorreccionSesion(null)
    setFormCorreccion(FORM_CORRECCION_VACIO)
    setErrorCorreccion(null)
    setErroresCampos({})
  }

  const abrirCorreccion = (sesion) => {
    setError(null)
    setMensaje(null)
    setErrorCorreccion(null)
    setErroresCampos({})
    setCorreccionSesion(sesion)
    setFormCorreccion({
      declaradoEfectivo: String(sesion.totales.declaradoEfectivo ?? ''),
      declaradoTransferencia: String(sesion.totales.declaradoTransferencia ?? ''),
      observaciones: sesion.observaciones ?? '',
      motivo: '',
    })
    setModal('correccion')
  }

  const guardarCorreccion = async (event) => {
    event.preventDefault()
    setErrorCorreccion(null)

    const efectivo = Number(formCorreccion.declaradoEfectivo)
    const transferencia = Number(formCorreccion.declaradoTransferencia)
    const observaciones = formCorreccion.observaciones.trim()
    const motivo = formCorreccion.motivo.trim()
    const errores = {}

    if (
      formCorreccion.declaradoEfectivo === '' ||
      !Number.isFinite(efectivo) ||
      efectivo < 0 ||
      !/^\d{1,10}(\.\d{1,2})?$/.test(formCorreccion.declaradoEfectivo.trim())
    ) {
      errores.declaradoEfectivo = 'Ingresá un monto en efectivo válido (hasta 2 decimales).'
    }
    if (
      formCorreccion.declaradoTransferencia === '' ||
      !Number.isFinite(transferencia) ||
      !/^-?\d{1,10}(\.\d{1,2})?$/.test(formCorreccion.declaradoTransferencia.trim())
    ) {
      errores.declaradoTransferencia =
        'Ingresá un neto por transferencia válido (puede ser negativo).'
    }
    if (observaciones.length > LARGO_MAXIMO_OBSERVACION) {
      errores.observaciones = `La observación admite hasta ${LARGO_MAXIMO_OBSERVACION} caracteres.`
    }
    if (!motivo) {
      errores.motivo = 'El motivo de la corrección es obligatorio.'
    } else if (motivo.length > LARGO_MAXIMO_MOTIVO) {
      errores.motivo = `El motivo admite hasta ${LARGO_MAXIMO_MOTIVO} caracteres.`
    }
    if (Object.keys(errores).length > 0) {
      setErroresCampos(errores)
      return
    }

    setGuardandoCorreccion(true)
    try {
      await cajaService.corregir(correccionSesion.id_sesion, {
        declaradoEfectivo: efectivo,
        declaradoTransferencia: transferencia,
        observaciones: observaciones || null,
        motivo,
      })
      setMensaje(`Cierre de la sesión #${correccionSesion.id_sesion} corregido y auditado.`)
      cerrarModal()
      setRecarga((n) => n + 1)
    } catch (err) {
      if (err.campos) {
        setErroresCampos(err.campos)
        setErrorCorreccion('Revisá los campos marcados en el formulario.')
      } else {
        setErrorCorreccion(err.message)
      }
    } finally {
      setGuardandoCorreccion(false)
    }
  }

  const sesionDetalle = detalle?.sesion

  return (
    <section className="page">
      <header className="page-header">
        <div>
          <h1>Historial de caja</h1>
          <p className="page-subtitle">
            Sesiones abiertas y cerradas con sus totales y diferencias.
          </p>
        </div>
        <div className="caja-acciones">
          <Link className="btn btn-secondary" to="/caja">
            Volver a la caja
          </Link>
        </div>
      </header>

      {error && <div className="banner banner-error">{error}</div>}
      {mensaje && <div className="banner banner-success">{mensaje}</div>}

      <div className="toolbar">
        <label className="field field-inline">
          <span>Desde</span>
          <input
            type="date"
            value={desde}
            onChange={cambiarFiltro(setDesde)}
            aria-label="Fecha de apertura desde"
          />
        </label>

        <label className="field field-inline">
          <span>Hasta</span>
          <input
            type="date"
            value={hasta}
            onChange={cambiarFiltro(setHasta)}
            aria-label="Fecha de apertura hasta"
          />
        </label>

        <select
          value={estado}
          onChange={cambiarFiltro(setEstado)}
          aria-label="Filtrar por estado"
        >
          <option value="">Todos los estados</option>
          {ESTADOS_CAJA.map((opcion) => (
            <option key={opcion.value} value={opcion.value}>
              {opcion.label}
            </option>
          ))}
        </select>

        {esAdmin && (
          <select
            value={id_usuario}
            onChange={cambiarFiltro(setIdUsuario)}
            aria-label="Filtrar por usuario que abrió o cerró"
            title="Filtra por quien abrió o quien cerró la sesión"
          >
            <option value="">Todos los usuarios</option>
            {usuarios.map((u) => (
              <option key={u.id_usuario} value={u.id_usuario}>
                {u.nombre}
              </option>
            ))}
          </select>
        )}

        <button type="button" className="btn btn-secondary btn-sm" onClick={limpiarFiltros}>
          Limpiar filtros
        </button>
      </div>

      <div className="card">
        <div className="table-wrapper">
          <table className="table table-cards">
            <thead>
              <tr>
                <th>Apertura</th>
                <th>Cierre</th>
                <th>Abrió</th>
                <th>Cerró</th>
                <th>Esperado</th>
                <th>Declarado</th>
                <th>Diferencia</th>
                <th>Estado</th>
                <th>Corrección</th>
                <th className="table-actions">Acciones</th>
              </tr>
            </thead>
            <tbody>
              {!cargando && sesiones.length === 0 && (
                <tr>
                  <td colSpan="10" className="empty-state">
                    No se encontraron sesiones de caja.
                  </td>
                </tr>
              )}
              {sesiones.map((sesion) => (
                <tr key={sesion.id_sesion}>
                  <td data-label="Apertura">{formatearFechaHora(sesion.fechaApertura, sesion.horaApertura)}</td>
                  <td data-label="Cierre">
                    {sesion.fechaCierre
                      ? formatearFechaHora(sesion.fechaCierre, sesion.horaCierre)
                      : '—'}
                  </td>
                  <td data-label="Abrió">{sesion.usuarioApertura}</td>
                  <td data-label="Cerró">{sesion.usuarioCierre ?? '—'}</td>
                  <td className="mono" data-label="Esperado">{formatearMonto(sesion.totales.totalEsperado)}</td>
                  <td className="mono" data-label="Declarado">
                    {sesion.totales.totalDeclarado != null
                      ? formatearMonto(sesion.totales.totalDeclarado)
                      : '—'}
                  </td>
                  <td className={claseDiferencia(sesion.totales.diferencia)} data-label="Diferencia">
                    {sesion.totales.diferencia != null
                      ? diferenciaConSigno(sesion.totales.diferencia)
                      : '—'}
                  </td>
                  <td data-label="Estado">
                    <span className={claseEstado(sesion.estado)}>
                      {etiquetaEstado(sesion.estado)}
                    </span>
                  </td>
                  <td data-label="Corrección">
                    {sesion.corregida ? (
                      <span
                        className="badge badge-abierta"
                        title={sesion.motivoCorrecion ?? ''}
                      >
                        Corregida
                      </span>
                    ) : (
                      '—'
                    )}
                  </td>
                  <td className="table-actions" data-label="Acciones">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => abrirDetalle(sesion.id_sesion)}
                    >
                      Ver
                    </button>
                    {esAdmin && sesion.estado !== 'ABIERTA' && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => abrirCorreccion(sesion)}
                      >
                        Corregir
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {cargando && <p className="loading">Cargando sesiones...</p>}
      </div>

      <div className="paginacion">
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={pagina === 0}
          onClick={() => setPagina(pagina - 1)}
        >
          Anterior
        </button>
        <span>
          Página {pagina + 1} de {Math.max(totalPaginas, 1)} · {totalElementos} sesiones
        </span>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={pagina + 1 >= totalPaginas}
          onClick={() => setPagina(pagina + 1)}
        >
          Siguiente
        </button>
      </div>

      {modal === 'detalle' && (
        <Modal
          title="Sesión de caja"
          subtitle={
            sesionDetalle
              ? `${formatearFechaHora(
                  sesionDetalle.fechaApertura,
                  sesionDetalle.horaApertura,
                )} · ${etiquetaEstado(sesionDetalle.estado)}`
              : ''
          }
          onClose={cerrarModal}
        >
          {cargandoDetalle || !sesionDetalle ? (
            <p className="loading">Cargando sesión...</p>
          ) : (
            <>
              <div className="caja-estado-sesion">
                <span className={claseEstado(sesionDetalle.estado)}>
                  {etiquetaEstado(sesionDetalle.estado)}
                </span>
                <span>
                  Abrió: <strong>{sesionDetalle.usuarioApertura}</strong>
                </span>
                {sesionDetalle.usuarioCierre && (
                  <span>
                    Cerró: <strong>{sesionDetalle.usuarioCierre}</strong> el{' '}
                    {formatearFechaHora(
                      sesionDetalle.fechaCierre,
                      sesionDetalle.horaCierre,
                    )}
                  </span>
                )}
                <span>
                  Monto inicial: <strong>{formatearMonto(sesionDetalle.montoInicial)}</strong>
                </span>
              </div>

              {sesionDetalle.motivoAjusteInicial && (
                <div className="aviso" role="note">
                  Motivo del ajuste del monto inicial: {sesionDetalle.motivoAjusteInicial}
                </div>
              )}

              <TotalesCaja totales={sesionDetalle.totales} />

              {sesionDetalle.observaciones && (
                <p>
                  <strong>Observación del cierre:</strong> {sesionDetalle.observaciones}
                </p>
              )}

              {sesionDetalle.fechaRevision ? (
                <div className="aviso" role="note">
                  <strong>Revisión de {sesionDetalle.usuarioRevision}:</strong>{' '}
                  {formatearFechaHoraISO(sesionDetalle.fechaRevision)}
                  <br />
                  {sesionDetalle.observacionRevision ?? 'Sin observación.'}
                </div>
              ) : (
                sesionDetalle.estado === 'PENDIENTE_REVISION' && (
                  <div className="aviso" role="status">
                    La sesión está pendiente de revisión de un administrador.
                  </div>
                )
              )}

              {sesionDetalle.corregida && (
                <div className="aviso" role="note">
                  <strong>Corregida por {sesionDetalle.usuarioCorrecion}:</strong>{' '}
                  {formatearFechaHoraISO(sesionDetalle.fechaCorrecion)}
                  <br />
                  Motivo: {sesionDetalle.motivoCorrecion}
                </div>
              )}

              <div className="seccion-header">
                <h2>Movimientos</h2>
              </div>

              <MovimientosCajaTable movimientos={detalle.movimientos} />

              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                  Cerrar
                </button>
              </div>
            </>
          )}
        </Modal>
      )}

      {modal === 'correccion' && correccionSesion && (
        <Modal
          title="Corregir cierre"
          subtitle={`Sesión #${correccionSesion.id_sesion} · No se modifican los movimientos`}
          onClose={cerrarModal}
        >
          {errorCorreccion && <div className="banner banner-error">{errorCorreccion}</div>}

          <TotalesCaja totales={correccionSesion.totales} />

          <form className="form" onSubmit={guardarCorreccion} noValidate>
            <div className="form-row">
              <label className="field">
                <span>Declarado en efectivo *</span>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  value={formCorreccion.declaradoEfectivo}
                  onChange={(event) => {
                    setFormCorreccion((f) => ({ ...f, declaradoEfectivo: event.target.value }))
                    if (erroresCampos.declaradoEfectivo) setErroresCampos({})
                  }}
                  aria-invalid={Boolean(erroresCampos.declaradoEfectivo)}
                  required
                />
                {erroresCampos.declaradoEfectivo && (
                  <small className="field-error">{erroresCampos.declaradoEfectivo}</small>
                )}
              </label>

              <label className="field">
                <span>Neto declarado por transferencia *</span>
                <input
                  type="number"
                  step="0.01"
                  value={formCorreccion.declaradoTransferencia}
                  onChange={(event) => {
                    setFormCorreccion((f) => ({ ...f, declaradoTransferencia: event.target.value }))
                    if (erroresCampos.declaradoTransferencia) setErroresCampos({})
                  }}
                  aria-invalid={Boolean(erroresCampos.declaradoTransferencia)}
                  required
                />
                {erroresCampos.declaradoTransferencia && (
                  <small className="field-error">{erroresCampos.declaradoTransferencia}</small>
                )}
              </label>
            </div>

            <label className="field">
              <span>Observación del cierre</span>
              <input
                type="text"
                maxLength={LARGO_MAXIMO_OBSERVACION}
                value={formCorreccion.observaciones}
                onChange={(event) => {
                  setFormCorreccion((f) => ({ ...f, observaciones: event.target.value }))
                  if (erroresCampos.observaciones) setErroresCampos({})
                }}
                aria-invalid={Boolean(erroresCampos.observaciones)}
              />
              {erroresCampos.observaciones && (
                <small className="field-error">{erroresCampos.observaciones}</small>
              )}
            </label>

            <label className="field">
              <span>Motivo de la corrección *</span>
              <input
                type="text"
                maxLength={LARGO_MAXIMO_MOTIVO}
                value={formCorreccion.motivo}
                onChange={(event) => {
                  setFormCorreccion((f) => ({ ...f, motivo: event.target.value }))
                  if (erroresCampos.motivo) setErroresCampos({})
                }}
                aria-invalid={Boolean(erroresCampos.motivo)}
                placeholder="Por ejemplo: se recountó el efectivo con el supervisor"
                required
                autoFocus
              />
              {erroresCampos.motivo && (
                <small className="field-error">{erroresCampos.motivo}</small>
              )}
            </label>

            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cancelar
              </button>
              <button type="submit" className="btn btn-primary" disabled={guardandoCorreccion}>
                {guardandoCorreccion ? 'Guardando...' : 'Confirmar corrección'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </section>
  )
}

export default CajaHistorialPage
