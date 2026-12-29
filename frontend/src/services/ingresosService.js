import { api } from './api.js'

const INGRESOS = '/stock/ingresos'

export const ingresosService = {
  listar: (page = 0, size = 10) =>
    api.get(`${INGRESOS}?page=${page}&size=${size}`),
  obtener: (idIngreso) => api.get(`${INGRESOS}/${idIngreso}`),
  confirmar: (dto, claveIdempotencia) =>
    api.post(INGRESOS, dto, { headers: { 'Idempotency-Key': claveIdempotencia } }),
  anular: (idIngreso, motivo) =>
    api.patch(`${INGRESOS}/${idIngreso}/anulacion`, { motivo }),
}
