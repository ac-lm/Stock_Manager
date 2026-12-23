import { api } from './api'

const INCIDENCIAS = '/incidencias'
const TIPOS = '/incidencias/tipos'

function paramsListar({
  estado = '',
  id_tipo_incidencia = '',
  id_insumo = '',
  id_producto = '',
  desde = '',
  hasta = '',
  page = 0,
  size = 10,
} = {}) {
  const params = new URLSearchParams({ page, size })

  if (estado) params.set('estado', estado)
  if (id_tipo_incidencia !== '') params.set('id_tipo_incidencia', id_tipo_incidencia)
  if (id_insumo !== '') params.set('id_insumo', id_insumo)
  if (id_producto !== '') params.set('id_producto', id_producto)
  if (desde) params.set('desde', `${desde}T00:00:00`)
  if (hasta) params.set('hasta', `${hasta}T23:59:59`)

  return params
}

export const incidenciasService = {
  listar: (filtros = {}) => api.get(`${INCIDENCIAS}?${paramsListar(filtros)}`),
  obtener: (id_incidencia) => api.get(`${INCIDENCIAS}/${id_incidencia}`),
  crear: (dto) => api.post(INCIDENCIAS, dto),
  actualizar: (id_incidencia, dto) => api.put(`${INCIDENCIAS}/${id_incidencia}`, dto),
  resolver: (id_incidencia, resolucionAdoptada) =>
    api.put(`${INCIDENCIAS}/${id_incidencia}/resolver`, { resolucionAdoptada }),
  eliminar: (id_incidencia) => api.delete(`${INCIDENCIAS}/${id_incidencia}`),

  listarTipos: () => api.get(TIPOS),
  crearTipo: (dto) => api.post(TIPOS, dto),
  actualizarTipo: (id_tipo_incidencia, dto) =>
    api.put(`${TIPOS}/${id_tipo_incidencia}`, dto),
  eliminarTipo: (id_tipo_incidencia) => api.delete(`${TIPOS}/${id_tipo_incidencia}`),
}
