import { useEffect, useState } from 'react'
import Modal from '../components/Modal'
import { useAuth } from '../context/auth-context'
import { productosService } from '../services/catalogoService'
import { ventasService } from '../services/ventasService'
import { formatearMonto } from '../utils/format'

const FORM_VACIO = {
  id_producto: '',
  tipoCliente: 'GRAN_CLIENTE',
  precio: '',
}

const TIPOS_CLIENTE = [
  { value: 'GRAN_CLIENTE', label: 'Gran cliente' },
  { value: 'CONSUMIDOR_FINAL', label: 'Consumidor final' },
  { value: 'GENERICO', label: 'Genérico (mostrador)' },
]

const etiquetaTipo = (tipo) =>
  TIPOS_CLIENTE.find((opcion) => opcion.value === tipo)?.label ?? tipo ?? '—'

function PreciosTipoClientePage() {
  const { usuario } = useAuth()
  const esAdmin = usuario?.rol === 'ADMINISTRADOR'

  const [precios, setPrecios] = useState([])
  const [productos, setProductos] = useState([])
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [mensaje, setMensaje] = useState(null)

  const [modalAbierto, setModalAbierto] = useState(false)
  const [editando, setEditando] = useState(null)
  const [form, setForm] = useState(FORM_VACIO)
  const [guardando, setGuardando] = useState(false)

  const cargar = async () => {
    setCargando(true)
    setError(null)
    try {
      const [listaPrecios, listaProductos] = await Promise.all([
        ventasService.listarPreciosTipoCliente(),
        productosService.listar(),
      ])
      setPrecios(listaPrecios)
      setProductos(listaProductos)
    } catch (err) {
      setError(err.message)
    } finally {
      setCargando(false)
    }
  }

  useEffect(() => {
    let cancelado = false

    const cargarInicial = async () => {
      try {
        const [listaPrecios, listaProductos] = await Promise.all([
          ventasService.listarPreciosTipoCliente(),
          productosService.listar(),
        ])
        if (!cancelado) {
          setPrecios(listaPrecios)
          setProductos(listaProductos)
        }
      } catch (err) {
        if (!cancelado) setError(err.message)
      } finally {
        if (!cancelado) setCargando(false)
      }
    }

    cargarInicial()
    return () => {
      cancelado = true
    }
  }, [])

  const nombreProducto = (id_producto) =>
    productos.find((p) => p.id_producto === id_producto)?.nombre ?? `#${id_producto}`

  const abrirCrear = () => {
    setEditando(null)
    setForm(FORM_VACIO)
    setError(null)
    setMensaje(null)
    setModalAbierto(true)
  }

  const abrirEditar = (precio) => {
    setEditando(precio)
    setForm({ precio: String(precio.precio ?? '') })
    setError(null)
    setMensaje(null)
    setModalAbierto(true)
  }

  const cambiarCampo = (campo) => (event) => {
    setForm((prev) => ({ ...prev, [campo]: event.target.value }))
  }

  const guardar = async (event) => {
    event.preventDefault()
    setGuardando(true)
    setError(null)

    try {
      if (editando) {
        await ventasService.actualizarPrecioTipoCliente(editando.id_precio_tipo_cliente, {
          precio: Number(form.precio),
        })
        setMensaje('Precio actualizado correctamente.')
      } else {
        await ventasService.crearPrecioTipoCliente({
          id_producto: Number(form.id_producto),
          tipoCliente: form.tipoCliente,
          precio: Number(form.precio),
        })
        setMensaje('Precio creado correctamente.')
      }
      setModalAbierto(false)
      await cargar()
    } catch (err) {
      setError(err.message)
    } finally {
      setGuardando(false)
    }
  }

  const eliminar = async (precio) => {
    if (
      !window.confirm(
        `¿Eliminar el precio de "${nombreProducto(precio.id_producto)}" para ${etiquetaTipo(precio.tipoCliente)}?`,
      )
    ) {
      return
    }

    setError(null)
    try {
      await ventasService.eliminarPrecioTipoCliente(precio.id_precio_tipo_cliente)
      setMensaje('Precio eliminado correctamente.')
      await cargar()
    } catch (err) {
      setError(err.message)
    }
  }

  return (
    <section className="page">
      <header className="page-header">
        <div>
          <h1>Lista de precios por tipo de cliente</h1>
          <p className="page-subtitle">
            Precios especiales por producto y tipo de cliente. Si no hay fila, la venta usa el
            precio de catálogo del producto.
          </p>
        </div>
        {esAdmin && (
          <button type="button" className="btn btn-primary" onClick={abrirCrear}>
            Nuevo precio
          </button>
        )}
      </header>

      {error && <div className="banner banner-error">{error}</div>}
      {mensaje && <div className="banner banner-success">{mensaje}</div>}

      <div className="card">
        <div className="table-wrapper">
          <table className="table table-cards">
            <thead>
              <tr>
                <th>Producto</th>
                <th>Tipo de cliente</th>
                <th>Precio</th>
                {esAdmin && <th className="table-actions">Acciones</th>}
              </tr>
            </thead>
            <tbody>
              {!cargando && precios.length === 0 && (
                <tr>
                  <td colSpan={esAdmin ? 4 : 3} className="empty-state">
                    No hay precios por tipo de cliente cargados. Las ventas usan el precio de
                    catálogo.
                  </td>
                </tr>
              )}
              {precios.map((precio) => (
                <tr key={precio.id_precio_tipo_cliente}>
                  <td data-label="Producto">{nombreProducto(precio.id_producto)}</td>
                  <td data-label="Tipo de cliente">{etiquetaTipo(precio.tipoCliente)}</td>
                  <td className="mono" data-label="Precio">
                    {formatearMonto(precio.precio)}
                  </td>
                  {esAdmin && (
                    <td className="table-actions" data-label="Acciones">
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => abrirEditar(precio)}
                      >
                        Editar
                      </button>
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => eliminar(precio)}
                      >
                        Eliminar
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {cargando && <p className="loading">Cargando precios...</p>}
      </div>

      {modalAbierto && (
        <Modal
          title={editando ? 'Editar precio' : 'Nuevo precio por tipo de cliente'}
          subtitle={
            editando
              ? `${nombreProducto(editando.id_producto)} · ${etiquetaTipo(editando.tipoCliente)}`
              : 'La combinación de producto y tipo de cliente es única.'
          }
          onClose={() => setModalAbierto(false)}
        >
          <form className="form" onSubmit={guardar} noValidate>
            {!editando && (
              <>
                <label className="field">
                  <span>Producto *</span>
                  <select
                    value={form.id_producto}
                    onChange={cambiarCampo('id_producto')}
                    required
                    autoFocus
                  >
                    <option value="">Seleccioná un producto...</option>
                    {productos.map((producto) => (
                      <option key={producto.id_producto} value={producto.id_producto}>
                        {producto.nombre}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="field">
                  <span>Tipo de cliente *</span>
                  <select value={form.tipoCliente} onChange={cambiarCampo('tipoCliente')} required>
                    {TIPOS_CLIENTE.map((tipo) => (
                      <option key={tipo.value} value={tipo.value}>
                        {tipo.label}
                      </option>
                    ))}
                  </select>
                </label>
              </>
            )}

            <label className="field">
              <span>Precio unitario *</span>
              <input
                type="number"
                min="0"
                step="0.01"
                value={form.precio}
                onChange={cambiarCampo('precio')}
                placeholder="0.00"
                required
                autoFocus={Boolean(editando)}
              />
            </label>

            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setModalAbierto(false)}>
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

export default PreciosTipoClientePage
