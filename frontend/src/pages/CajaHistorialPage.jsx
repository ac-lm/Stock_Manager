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

function CajaHistorialPage() {
  const { usuario } = useAuth()
  const esAdmin = usuario?.rol === 'ADMINISTRADOR'

  const [sesiones, setSesiones] = useState([])
  const [usuarios, setUsuarios] = useState([])
  const [pagina, setPagina] = useState(0)
  const [totalPaginas, setTotalPaginas] = useState(0)
  const [totalElementos, setTotalElementos] = useState(0)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)

  const [estado, setEstado] = useState('')
  const [id_usuario, setIdUsuario] = useState('')
  const [desde, setDesde] = useState('')
  const [hasta, setHasta] = useState('')

  const [detalle, setDetalle] = useState(null)
  const [modal, setModal] = useState(null)
  const [cargandoDetalle, setCargandoDetalle] = useState(false)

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
  }, [estado, id_usuario, desde, hasta, pagina])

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
                <th className="table-actions">Acciones</th>
              </tr>
            </thead>
            <tbody>
              {!cargando && sesiones.length === 0 && (
                <tr>
                  <td colSpan="9" className="empty-state">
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
                  <td className="table-actions" data-label="Acciones">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => abrirDetalle(sesion.id_sesion)}
                    >
                      Ver
                    </button>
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
    </section>
  )
}

export default CajaHistorialPage
