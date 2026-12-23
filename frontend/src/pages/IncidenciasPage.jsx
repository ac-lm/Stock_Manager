import { useEffect, useState } from 'react'
import Modal from '../components/Modal'
import { useAuth } from '../context/auth-context'
import { insumosService, productosService } from '../services/catalogoService'
import { incidenciasService } from '../services/incidenciasService'
import { stockService } from '../services/stockService'

const TAMANIO_PAGINA = 10
const LARGO_MAXIMO_TEXTO = 100
const LARGO_MAXIMO_NOMBRE = 50
const CANTIDAD_CON_DECIMALES = /^\d+(\.\d{1,3})?$/

const ESTADOS = [
  { value: 'ABIERTA', label: 'Abierta' },
  { value: 'CERRADA', label: 'Cerrada' },
]

const FORM_VACIO = {
  id_tipo_incidencia: '',
  id_insumo: '',
  id_producto: '',
  cantidadAfectada: '',
  descripcion: '',
  observaciones: '',
}

const FORM_TIPO_VACIO = { nombre: '', activo: true }

const etiquetaEstado = (estado) =>
  ESTADOS.find((item) => item.value === estado)?.label ?? estado ?? '—'

const formatearFechaHora = (valor) => {
  if (!valor) return '—'
  const [fecha, hora] = valor.split('T')
  const [anio, mes, dia] = (fecha ?? '').split('-')
  const fechaFormateada = dia && mes && anio ? `${dia}/${mes}/${anio}` : fecha
  return hora ? `${fechaFormateada} ${hora.slice(0, 5)}` : fechaFormateada
}

const formatoCantidad = (valor) =>
  Number(valor ?? 0).toLocaleString('es-AR', { maximumFractionDigits: 3 })

function IncidenciasPage() {
  const { usuario } = useAuth()
  const esAdmin = usuario?.rol === 'ADMINISTRADOR'

  // Listado
  const [incidencias, setIncidencias] = useState([])
  const [pagina, setPagina] = useState(0)
  const [totalPaginas, setTotalPaginas] = useState(0)
  const [totalElementos, setTotalElementos] = useState(0)
  const [recarga, setRecarga] = useState(0)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [mensaje, setMensaje] = useState(null)

  // Filtros
  const [estado, setEstado] = useState('')
  const [id_tipo_incidencia, setIdTipoIncidencia] = useState('')
  const [id_insumo, setIdInsumo] = useState('')
  const [id_producto, setIdProducto] = useState('')
  const [desde, setDesde] = useState('')
  const [hasta, setHasta] = useState('')

  // Catálogos y saldos para los formularios
  const [tipos, setTipos] = useState([])
  const [insumos, setInsumos] = useState([])
  const [productos, setProductos] = useState([])
  const [saldosInsumos, setSaldosInsumos] = useState([])
  const [saldosProductos, setSaldosProductos] = useState([])
  const [errorCatalogos, setErrorCatalogos] = useState(null)

  // Modales
  const [modal, setModal] = useState(null)
  const [seleccionada, setSeleccionada] = useState(null)
  const [tipoSeleccionado, setTipoSeleccionado] = useState(null)
  const [form, setForm] = useState(FORM_VACIO)
  const [formTipo, setFormTipo] = useState(FORM_TIPO_VACIO)
  const [resolucionAdoptada, setResolucionAdoptada] = useState('')
  const [guardando, setGuardando] = useState(false)
  const [errorForm, setErrorForm] = useState(null)
  const [erroresCampos, setErroresCampos] = useState({})

  useEffect(() => {
    let cancelado = false

    const cargar = async () => {
      setCargando(true)
      try {
        const data = await incidenciasService.listar({
          estado,
          id_tipo_incidencia,
          id_insumo,
          id_producto,
          desde,
          hasta,
          page: pagina,
          size: TAMANIO_PAGINA,
        })
        if (!cancelado) {
          setIncidencias(data.content)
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
  }, [estado, id_tipo_incidencia, id_insumo, id_producto, desde, hasta, pagina, recarga])

  useEffect(() => {
    let cancelado = false

    const cargarCatalogos = async () => {
      const [tiposRes, insumosRes, productosRes, saldosInsumosRes, saldosProductosRes] =
        await Promise.allSettled([
          incidenciasService.listarTipos(),
          insumosService.listar(),
          productosService.listar(),
          stockService.listarInsumos(),
          stockService.listarProductos(),
        ])

      if (cancelado) return

      const fallos = []
      if (tiposRes.status === 'fulfilled') setTipos(tiposRes.value)
      else fallos.push(`tipos de incidencia (${tiposRes.reason.message})`)

      if (insumosRes.status === 'fulfilled') setInsumos(insumosRes.value)
      else fallos.push(`insumos (${insumosRes.reason.message})`)

      if (productosRes.status === 'fulfilled') setProductos(productosRes.value)
      else fallos.push(`productos (${productosRes.reason.message})`)

      if (saldosInsumosRes.status === 'fulfilled') setSaldosInsumos(saldosInsumosRes.value)
      else fallos.push(`saldos de insumos (${saldosInsumosRes.reason.message})`)

      if (saldosProductosRes.status === 'fulfilled') setSaldosProductos(saldosProductosRes.value)
      else fallos.push(`saldos de productos (${saldosProductosRes.reason.message})`)

      if (fallos.length) setErrorCatalogos(`No se pudieron cargar: ${fallos.join('; ')}.`)
    }

    cargarCatalogos()
    return () => {
      cancelado = true
    }
  }, [recarga])

  const tiposActivos = tipos.filter((tipo) => tipo.activo)

  const saldoInsumoDe = (id) =>
    saldosInsumos.find((item) => item.id_insumo === Number(id))?.stockActual
  const saldoProductoDe = (id) =>
    saldosProductos.find((item) => item.id_producto === Number(id))?.stockActual

  const cambiarFiltro = (setter) => (event) => {
    setter(event.target.value)
    setPagina(0)
  }

  const limpiarFiltros = () => {
    setEstado('')
    setIdTipoIncidencia('')
    setIdInsumo('')
    setIdProducto('')
    setDesde('')
    setHasta('')
    setPagina(0)
  }

  const cerrarModal = () => {
    setModal(null)
    setErrorForm(null)
    setErroresCampos({})
  }

  const abrirCrear = () => {
    setSeleccionada(null)
    setForm(FORM_VACIO)
    setErrorForm(null)
    setErroresCampos({})
    setError(null)
    setMensaje(null)
    setModal('crear')
  }

  const abrirEditar = (incidencia) => {
    setSeleccionada(incidencia)
    setForm({
      id_tipo_incidencia: incidencia.id_tipo_incidencia
        ? String(incidencia.id_tipo_incidencia)
        : '',
      id_insumo: incidencia.id_insumo ? String(incidencia.id_insumo) : '',
      id_producto: incidencia.id_producto ? String(incidencia.id_producto) : '',
      cantidadAfectada: incidencia.cantidadAfectada ?? '',
      descripcion: incidencia.descripcion ?? '',
      observaciones: incidencia.observaciones ?? '',
    })
    setErrorForm(null)
    setErroresCampos({})
    setError(null)
    setMensaje(null)
    setModal('editar')
  }

  const abrirDetalle = (incidencia) => {
    setSeleccionada(incidencia)
    setError(null)
    setMensaje(null)
    setModal('detalle')
  }

  const abrirResolver = (incidencia) => {
    setSeleccionada(incidencia)
    setResolucionAdoptada('')
    setErrorForm(null)
    setErroresCampos({})
    setError(null)
    setMensaje(null)
    setModal('resolver')
  }

  const abrirCrearTipo = () => {
    setTipoSeleccionado(null)
    setFormTipo(FORM_TIPO_VACIO)
    setErrorForm(null)
    setErroresCampos({})
    setError(null)
    setMensaje(null)
    setModal('tipo-crear')
  }

  const abrirEditarTipo = (tipo) => {
    setTipoSeleccionado(tipo)
    setFormTipo({ nombre: tipo.nombre, activo: tipo.activo })
    setErrorForm(null)
    setErroresCampos({})
    setError(null)
    setMensaje(null)
    setModal('tipo-editar')
  }

  const cambiarCampo = (campo) => (event) => {
    setForm((prev) => ({ ...prev, [campo]: event.target.value }))
    setErroresCampos((prev) => {
      if (!prev[campo]) return prev
      const resto = { ...prev }
      delete resto[campo]
      return resto
    })
  }

  const validarForm = () => {
    const errores = {}
    const descripcion = form.descripcion.trim()
    const observaciones = form.observaciones.trim()
    const cantidad = Number(form.cantidadAfectada)

    if (!form.id_tipo_incidencia) errores.id_tipo_incidencia = 'Seleccioná un tipo de incidencia.'
    if (!form.id_insumo && !form.id_producto)
      errores.articulo = 'Indicá al menos un producto o un insumo afectado.'

    if (!form.cantidadAfectada.trim()) errores.cantidadAfectada = 'Ingresá la cantidad afectada.'
    else if (!CANTIDAD_CON_DECIMALES.test(form.cantidadAfectada.trim()) || cantidad <= 0)
      errores.cantidadAfectada = 'La cantidad debe ser mayor a 0 y admitir hasta 3 decimales.'

    if (descripcion.length > LARGO_MAXIMO_TEXTO)
      errores.descripcion = `La descripción admite hasta ${LARGO_MAXIMO_TEXTO} caracteres.`
    if (observaciones.length > LARGO_MAXIMO_TEXTO)
      errores.observaciones = `Las observaciones admiten hasta ${LARGO_MAXIMO_TEXTO} caracteres.`

    return errores
  }

  const guardarIncidencia = async (event) => {
    event.preventDefault()
    setErrorForm(null)

    const errores = validarForm()
    setErroresCampos(errores)
    if (Object.keys(errores).length > 0) return

    const payload = {
      id_tipo_incidencia: Number(form.id_tipo_incidencia),
      id_insumo: form.id_insumo ? Number(form.id_insumo) : null,
      id_producto: form.id_producto ? Number(form.id_producto) : null,
      cantidadAfectada: Number(form.cantidadAfectada),
      descripcion: form.descripcion.trim() || null,
      observaciones: form.observaciones.trim() || null,
    }

    setGuardando(true)
    try {
      if (modal === 'editar') {
        await incidenciasService.actualizar(seleccionada.id_incidencia, payload)
        setMensaje(`Incidencia #${seleccionada.id_incidencia} actualizada.`)
      } else {
        const creada = await incidenciasService.crear(payload)
        setMensaje(`Incidencia #${creada.id_incidencia} registrada como abierta.`)
      }
      setModal(null)
      setRecarga((n) => n + 1)
    } catch (err) {
      if (err.campos && Object.keys(err.campos).length > 0) {
        setErroresCampos(err.campos)
        setErrorForm('Revisá los datos marcados en el formulario.')
      } else {
        setErrorForm(err.message)
      }
    } finally {
      setGuardando(false)
    }
  }

  const resolver = async (event) => {
    event.preventDefault()
    setErrorForm(null)

    const texto = resolucionAdoptada.trim()
    if (!texto) {
      setErroresCampos({ resolucionAdoptada: 'Ingresá la resolución adoptada.' })
      return
    }
    if (texto.length > LARGO_MAXIMO_TEXTO) {
      setErroresCampos({
        resolucionAdoptada: `La resolución admite hasta ${LARGO_MAXIMO_TEXTO} caracteres.`,
      })
      return
    }

    setGuardando(true)
    try {
      const cerrada = await incidenciasService.resolver(seleccionada.id_incidencia, texto)
      setMensaje(
        `Incidencia #${cerrada.id_incidencia} cerrada; se descontó el stock de los artículos afectados.`,
      )
      setModal(null)
      setRecarga((n) => n + 1)
    } catch (err) {
      if (err.campos?.resolucionAdoptada) {
        setErroresCampos({ resolucionAdoptada: err.campos.resolucionAdoptada })
        setErrorForm('Revisá la resolución marcada en el formulario.')
      } else {
        setErrorForm(err.message)
      }
    } finally {
      setGuardando(false)
    }
  }

  const eliminar = async (incidencia) => {
    if (!window.confirm(`¿Eliminar la incidencia #${incidencia.id_incidencia}?`)) return

    setError(null)
    setMensaje(null)
    try {
      await incidenciasService.eliminar(incidencia.id_incidencia)
      setMensaje(`Incidencia #${incidencia.id_incidencia} eliminada.`)
      setModal(null)
      setRecarga((n) => n + 1)
    } catch (err) {
      setError(err.message)
    }
  }

  const validarTipo = () => {
    const errores = {}
    const nombre = formTipo.nombre.trim()
    if (!nombre) errores.nombre = 'Ingresá el nombre del tipo.'
    else if (nombre.length > LARGO_MAXIMO_NOMBRE)
      errores.nombre = `El nombre admite hasta ${LARGO_MAXIMO_NOMBRE} caracteres.`
    return errores
  }

  const guardarTipo = async (event) => {
    event.preventDefault()
    setErrorForm(null)

    const errores = validarTipo()
    setErroresCampos(errores)
    if (Object.keys(errores).length > 0) return

    setGuardando(true)
    try {
      const nombre = formTipo.nombre.trim()
      if (modal === 'tipo-editar') {
        await incidenciasService.actualizarTipo(tipoSeleccionado.id_tipo_incidencia, {
          nombre,
          activo: formTipo.activo,
        })
        setMensaje('Tipo de incidencia actualizado.')
      } else {
        await incidenciasService.crearTipo({ nombre })
        setMensaje('Tipo de incidencia registrado.')
      }
      setModal(null)
      setRecarga((n) => n + 1)
    } catch (err) {
      if (err.campos && Object.keys(err.campos).length > 0) {
        setErroresCampos(err.campos)
        setErrorForm('Revisá los datos marcados en el formulario.')
      } else {
        setErrorForm(err.message)
      }
    } finally {
      setGuardando(false)
    }
  }

  const cambiarEstadoTipo = async (tipo) => {
    if (
      tipo.activo &&
      !window.confirm(
        `¿Desactivar el tipo "${tipo.nombre}"? No podrá usarse en incidencias nuevas, pero el historial se conserva.`,
      )
    ) {
      return
    }

    setError(null)
    setMensaje(null)
    try {
      await incidenciasService.actualizarTipo(tipo.id_tipo_incidencia, {
        nombre: tipo.nombre,
        activo: !tipo.activo,
      })
      setMensaje(tipo.activo ? 'Tipo de incidencia desactivado.' : 'Tipo de incidencia activado.')
      setRecarga((n) => n + 1)
    } catch (err) {
      setError(err.message)
    }
  }

  const articulosAfectados = seleccionada
    ? [
        seleccionada.id_producto != null
          ? {
              tipo: 'producto',
              nombre: seleccionada.producto ?? `Producto #${seleccionada.id_producto}`,
              saldo: saldoProductoDe(seleccionada.id_producto),
            }
          : null,
        seleccionada.id_insumo != null
          ? {
              tipo: 'insumo',
              nombre: seleccionada.insumo ?? `Insumo #${seleccionada.id_insumo}`,
              saldo: saldoInsumoDe(seleccionada.id_insumo),
            }
          : null,
      ].filter(Boolean)
    : []

  const saldoInsuficiente = articulosAfectados.some(
    (articulo) => articulo.saldo != null && Number(articulo.saldo) < Number(seleccionada?.cantidadAfectada),
  )

  return (
    <section className="page">
      <header className="page-header">
        <div>
          <h1>Incidencias</h1>
          <p className="page-subtitle">
            Registro y cierre de roturas, pérdidas y mermas. El alta y la resolución se atribuyen
            a la sesión iniciada.
          </p>
        </div>
        <button type="button" className="btn btn-primary" onClick={abrirCrear}>
          Nueva incidencia
        </button>
      </header>

      {error && <div className="banner banner-error">{error}</div>}
      {errorCatalogos && <div className="banner banner-error">{errorCatalogos}</div>}
      {mensaje && <div className="banner banner-success">{mensaje}</div>}

      <div className="toolbar">
        <label className="field">
          <span>Estado</span>
          <select value={estado} onChange={cambiarFiltro(setEstado)}>
            <option value="">Todos</option>
            {ESTADOS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </select>
        </label>

        <label className="field">
          <span>Tipo</span>
          <select value={id_tipo_incidencia} onChange={cambiarFiltro(setIdTipoIncidencia)}>
            <option value="">Todos</option>
            {tipos.map((tipo) => (
              <option key={tipo.id_tipo_incidencia} value={tipo.id_tipo_incidencia}>
                {tipo.nombre}
                {tipo.activo ? '' : ' (inactivo)'}
              </option>
            ))}
          </select>
        </label>

        <label className="field">
          <span>Insumo</span>
          <select value={id_insumo} onChange={cambiarFiltro(setIdInsumo)}>
            <option value="">Todos</option>
            {insumos.map((insumo) => (
              <option key={insumo.id_insumo} value={insumo.id_insumo}>
                {insumo.nombre}
              </option>
            ))}
          </select>
        </label>

        <label className="field">
          <span>Producto</span>
          <select value={id_producto} onChange={cambiarFiltro(setIdProducto)}>
            <option value="">Todos</option>
            {productos.map((producto) => (
              <option key={producto.id_producto} value={producto.id_producto}>
                {producto.nombre}
              </option>
            ))}
          </select>
        </label>

        <label className="field">
          <span>Desde</span>
          <input type="date" value={desde} onChange={cambiarFiltro(setDesde)} />
        </label>

        <label className="field">
          <span>Hasta</span>
          <input type="date" value={hasta} onChange={cambiarFiltro(setHasta)} />
        </label>

        <button type="button" className="btn btn-secondary btn-sm" onClick={limpiarFiltros}>
          Limpiar
        </button>
      </div>

      <div className="card">
        <div className="table-wrapper">
          <table className="table">
            <thead>
              <tr>
                <th>ID</th>
                <th>Fecha</th>
                <th>Tipo</th>
                <th>Artículo afectado</th>
                <th>Cantidad</th>
                <th>Estado</th>
                <th>Usuario</th>
                <th className="table-actions">Acciones</th>
              </tr>
            </thead>
            <tbody>
              {!cargando && incidencias.length === 0 && (
                <tr>
                  <td colSpan="8" className="empty-state">
                    No se encontraron incidencias.
                  </td>
                </tr>
              )}
              {incidencias.map((incidencia) => (
                <tr key={incidencia.id_incidencia}>
                  <td className="mono">#{incidencia.id_incidencia}</td>
                  <td className="mono">{formatearFechaHora(incidencia.fecha)}</td>
                  <td>{incidencia.tipoIncidencia ?? '—'}</td>
                  <td>
                    {[incidencia.producto, incidencia.insumo].filter(Boolean).join(' + ') || '—'}
                  </td>
                  <td className="mono">{formatoCantidad(incidencia.cantidadAfectada)}</td>
                  <td>
                    <span
                      className={
                        incidencia.estado === 'ABIERTA'
                          ? 'badge badge-abierta'
                          : 'badge badge-cerrada'
                      }
                    >
                      {etiquetaEstado(incidencia.estado)}
                    </span>
                  </td>
                  <td>{incidencia.usuario ?? '—'}</td>
                  <td className="table-actions">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => abrirDetalle(incidencia)}
                    >
                      Ver
                    </button>
                    {incidencia.estado === 'ABIERTA' && (
                      <>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => abrirEditar(incidencia)}
                        >
                          Editar
                        </button>
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          onClick={() => abrirResolver(incidencia)}
                        >
                          Resolver
                        </button>
                      </>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {cargando && <p className="loading">Cargando incidencias...</p>}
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
          Página {pagina + 1} de {Math.max(totalPaginas, 1)} · {totalElementos} incidencias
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

      {esAdmin && (
        <>
          <div className="seccion-header">
            <div>
              <h2>Tipos de incidencia</h2>
              <p className="page-subtitle">
                Catálogo editable. La baja desactiva el tipo sin borrar el historial.
              </p>
            </div>
            <button type="button" className="btn btn-secondary" onClick={abrirCrearTipo}>
              Nuevo tipo
            </button>
          </div>

          <div className="card">
            <div className="table-wrapper">
              <table className="table table-compact">
                <thead>
                  <tr>
                    <th>Nombre</th>
                    <th>Estado</th>
                    <th className="table-actions">Acciones</th>
                  </tr>
                </thead>
                <tbody>
                  {tipos.length === 0 && (
                    <tr>
                      <td colSpan="3" className="empty-state">
                        No hay tipos de incidencia.
                      </td>
                    </tr>
                  )}
                  {tipos.map((tipo) => (
                    <tr key={tipo.id_tipo_incidencia} className={tipo.activo ? '' : 'fila-inactiva'}>
                      <td>{tipo.nombre}</td>
                      <td>
                        <span className={tipo.activo ? 'badge badge-activo' : 'badge badge-inactivo'}>
                          {tipo.activo ? 'Activo' : 'Inactivo'}
                        </span>
                      </td>
                      <td className="table-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => abrirEditarTipo(tipo)}
                        >
                          Editar
                        </button>
                        <button
                          type="button"
                          className={tipo.activo ? 'btn btn-danger btn-sm' : 'btn btn-secondary btn-sm'}
                          onClick={() => cambiarEstadoTipo(tipo)}
                        >
                          {tipo.activo ? 'Desactivar' : 'Activar'}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}

      {(modal === 'crear' || modal === 'editar') && (
        <Modal
          title={modal === 'crear' ? 'Nueva incidencia' : `Editar incidencia #${seleccionada.id_incidencia}`}
          subtitle="El usuario de alta se toma de la sesión. El stock se descuenta recién al resolver."
          onClose={cerrarModal}
        >
          {errorForm && <div className="banner banner-error">{errorForm}</div>}

          <form className="form" onSubmit={guardarIncidencia} noValidate>
            <label className="field">
              <span>Tipo de incidencia *</span>
              <select
                value={form.id_tipo_incidencia}
                onChange={cambiarCampo('id_tipo_incidencia')}
                aria-invalid={Boolean(erroresCampos.id_tipo_incidencia)}
                required
                autoFocus
              >
                <option value="">Seleccioná un tipo...</option>
                {tiposActivos.map((tipo) => (
                  <option key={tipo.id_tipo_incidencia} value={tipo.id_tipo_incidencia}>
                    {tipo.nombre}
                  </option>
                ))}
              </select>
              {erroresCampos.id_tipo_incidencia && (
                <small className="field-error">{erroresCampos.id_tipo_incidencia}</small>
              )}
            </label>

            <div className="form-row">
              <label className="field">
                <span>Insumo afectado</span>
                <select value={form.id_insumo} onChange={cambiarCampo('id_insumo')}>
                  <option value="">Ninguno</option>
                  {insumos.map((insumo) => {
                    const saldo = saldoInsumoDe(insumo.id_insumo)
                    return (
                      <option key={insumo.id_insumo} value={insumo.id_insumo}>
                        {insumo.nombre}
                        {saldo != null ? ` (saldo: ${formatoCantidad(saldo)})` : ''}
                      </option>
                    )
                  })}
                </select>
              </label>

              <label className="field">
                <span>Producto afectado</span>
                <select value={form.id_producto} onChange={cambiarCampo('id_producto')}>
                  <option value="">Ninguno</option>
                  {productos.map((producto) => {
                    const saldo = saldoProductoDe(producto.id_producto)
                    return (
                      <option key={producto.id_producto} value={producto.id_producto}>
                        {producto.nombre}
                        {saldo != null ? ` (saldo: ${formatoCantidad(saldo)})` : ''}
                      </option>
                    )
                  })}
                </select>
              </label>
            </div>
            {erroresCampos.articulo && (
              <small className="field-error">{erroresCampos.articulo}</small>
            )}

            <label className="field">
              <span>Cantidad afectada *</span>
              <input
                type="number"
                min="0.001"
                step="0.001"
                value={form.cantidadAfectada}
                onChange={cambiarCampo('cantidadAfectada')}
                placeholder="0.000"
                aria-invalid={Boolean(erroresCampos.cantidadAfectada)}
                required
              />
              <small className="field-help">
                Se descontará esta misma cantidad de cada artículo seleccionado al resolver.
              </small>
              {erroresCampos.cantidadAfectada && (
                <small className="field-error">{erroresCampos.cantidadAfectada}</small>
              )}
            </label>

            <label className="field">
              <span>Descripción</span>
              <input
                type="text"
                value={form.descripcion}
                onChange={cambiarCampo('descripcion')}
                maxLength={LARGO_MAXIMO_TEXTO}
                aria-invalid={Boolean(erroresCampos.descripcion)}
              />
              {erroresCampos.descripcion && (
                <small className="field-error">{erroresCampos.descripcion}</small>
              )}
            </label>

            <label className="field">
              <span>Observaciones</span>
              <input
                type="text"
                value={form.observaciones}
                onChange={cambiarCampo('observaciones')}
                maxLength={LARGO_MAXIMO_TEXTO}
                aria-invalid={Boolean(erroresCampos.observaciones)}
              />
              {erroresCampos.observaciones && (
                <small className="field-error">{erroresCampos.observaciones}</small>
              )}
            </label>

            <div className="aviso">
              Indicá un insumo, un producto o ambos. No se modifica el stock hasta que se cierre
              la incidencia.
            </div>

            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cancelar
              </button>
              <button type="submit" className="btn btn-primary" disabled={guardando}>
                {guardando ? 'Guardando...' : 'Guardar'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {modal === 'detalle' && seleccionada && (
        <Modal
          title={`Incidencia #${seleccionada.id_incidencia}`}
          subtitle={seleccionada.tipoIncidencia ?? undefined}
          onClose={cerrarModal}
        >
          <div className="total-filtro">
            <span>Estado:</span>
            <strong>{etiquetaEstado(seleccionada.estado)}</strong>
            <span>{formatearFechaHora(seleccionada.fecha)}</span>
          </div>

          <div className="form-row">
            <div className="field">
              <span>Insumo</span>
              <span>{seleccionada.insumo ?? '—'}</span>
            </div>
            <div className="field">
              <span>Producto</span>
              <span>{seleccionada.producto ?? '—'}</span>
            </div>
            <div className="field">
              <span>Cantidad afectada</span>
              <span className="mono">{formatoCantidad(seleccionada.cantidadAfectada)}</span>
            </div>
          </div>

          <div className="form-row">
            <div className="field">
              <span>Usuario de alta</span>
              <span>{seleccionada.usuario ?? '—'}</span>
            </div>
            <div className="field">
              <span>Descripción</span>
              <span>{seleccionada.descripcion ?? '—'}</span>
            </div>
            <div className="field">
              <span>Observaciones</span>
              <span>{seleccionada.observaciones ?? '—'}</span>
            </div>
          </div>

          {seleccionada.estado === 'CERRADA' && (
            <>
              <div className="seccion-header">
                <h3>Resolución</h3>
              </div>
              <div className="form-row">
                <div className="field">
                  <span>Resolución adoptada</span>
                  <span>{seleccionada.resolucionAdoptada ?? '—'}</span>
                </div>
                <div className="field">
                  <span>Usuario que resolvió</span>
                  <span>{seleccionada.usuarioResolucion ?? '—'}</span>
                </div>
                <div className="field">
                  <span>Fecha de resolución</span>
                  <span className="mono">{formatearFechaHora(seleccionada.fechaResolucion)}</span>
                </div>
              </div>
            </>
          )}

          <div className="modal-footer">
            {seleccionada.estado === 'ABIERTA' && (
              <>
                <button
                  type="button"
                  className="btn btn-danger"
                  onClick={() => eliminar(seleccionada)}
                >
                  Eliminar
                </button>
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => abrirEditar(seleccionada)}
                >
                  Editar
                </button>
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() => abrirResolver(seleccionada)}
                >
                  Resolver
                </button>
              </>
            )}
            <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
              Cerrar
            </button>
          </div>
        </Modal>
      )}

      {modal === 'resolver' && seleccionada && (
        <Modal
          title="Resolver incidencia"
          subtitle={`Incidencia #${seleccionada.id_incidencia} · ${seleccionada.tipoIncidencia ?? ''}`}
          onClose={cerrarModal}
        >
          <form className="form" onSubmit={resolver} noValidate>
            {errorForm && <div className="banner banner-error">{errorForm}</div>}

            <div className="aviso" role="alert">
              Al confirmar se descontarán{' '}
              <strong>{formatoCantidad(seleccionada.cantidadAfectada)}</strong> del stock de{' '}
              {articulosAfectados.map((articulo) => articulo.nombre).join(' y ')} con motivo
              <strong> MERMA</strong> y la incidencia quedará cerrada. Si el saldo no alcanza,
              se revierte todo y la incidencia sigue abierta.
            </div>

            <div className="table-wrapper">
              <table className="table table-compact">
                <thead>
                  <tr>
                    <th>Artículo</th>
                    <th>Saldo actual</th>
                    <th>Descuento</th>
                  </tr>
                </thead>
                <tbody>
                  {articulosAfectados.map((articulo) => (
                    <tr key={articulo.tipo}>
                      <td>
                        {articulo.nombre} <span className="mono">({articulo.tipo})</span>
                      </td>
                      <td className="mono">
                        {articulo.saldo != null ? formatoCantidad(articulo.saldo) : '—'}
                      </td>
                      <td className="mono">{formatoCantidad(seleccionada.cantidadAfectada)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {saldoInsuficiente && (
              <div className="aviso" role="alert">
                El saldo informado es menor a la cantidad a descontar. El servidor rechazará la
                operación con 409 y no registrará ningún movimiento.
              </div>
            )}

            <label className="field">
              <span>Resolución adoptada *</span>
              <input
                type="text"
                value={resolucionAdoptada}
                onChange={(event) => {
                  setResolucionAdoptada(event.target.value)
                  if (erroresCampos.resolucionAdoptada) setErroresCampos({})
                }}
                maxLength={LARGO_MAXIMO_TEXTO}
                aria-invalid={Boolean(erroresCampos.resolucionAdoptada)}
                required
                autoFocus
              />
              {erroresCampos.resolucionAdoptada && (
                <small className="field-error">{erroresCampos.resolucionAdoptada}</small>
              )}
            </label>

            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cancelar
              </button>
              <button type="submit" className="btn btn-primary" disabled={guardando}>
                {guardando ? 'Resolviendo...' : 'Confirmar resolución'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {(modal === 'tipo-crear' || modal === 'tipo-editar') && (
        <Modal
          title={modal === 'tipo-crear' ? 'Nuevo tipo de incidencia' : 'Editar tipo de incidencia'}
          subtitle={modal === 'tipo-editar' ? `ID ${tipoSeleccionado.id_tipo_incidencia}` : undefined}
          onClose={cerrarModal}
        >
          {errorForm && <div className="banner banner-error">{errorForm}</div>}

          <form className="form" onSubmit={guardarTipo} noValidate>
            <label className="field">
              <span>Nombre *</span>
              <input
                type="text"
                value={formTipo.nombre}
                onChange={(event) => {
                  setFormTipo((prev) => ({ ...prev, nombre: event.target.value }))
                  if (erroresCampos.nombre) setErroresCampos({})
                }}
                maxLength={LARGO_MAXIMO_NOMBRE}
                aria-invalid={Boolean(erroresCampos.nombre)}
                required
                autoFocus
              />
              {erroresCampos.nombre && <small className="field-error">{erroresCampos.nombre}</small>}
            </label>

            {modal === 'tipo-editar' && (
              <label className="check">
                <input
                  type="checkbox"
                  checked={formTipo.activo}
                  onChange={(event) =>
                    setFormTipo((prev) => ({ ...prev, activo: event.target.checked }))
                  }
                />
                Activo (disponible para nuevas incidencias)
              </label>
            )}

            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={cerrarModal}>
                Cancelar
              </button>
              <button type="submit" className="btn btn-primary" disabled={guardando}>
                {guardando ? 'Guardando...' : 'Guardar'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </section>
  )
}

export default IncidenciasPage
