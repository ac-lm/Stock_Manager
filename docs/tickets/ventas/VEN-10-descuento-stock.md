# VEN-10. Descuento de stock al confirmar

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueado por | — (`STOCK-01` implementado) |
| Bloquea | — |
| Etiquetas | `ventas`, `stock`, `backend` |

**Historia:** como sistema, quiero que el stock baje al confirmar una venta, dejando un
`Movimiento_Stock` auditable.

## Qué construir

- Descontar `cantidad` de `Producto.stockActual` por cada renglón.
- Registrar `Movimiento_Stock` con `id_venta`, usuario y fecha/hora.

## Criterios de aceptación

- [x] El descuento ocurre en la misma transacción que la venta (y los cobros de caja).
- [x] Falta de stock **bloquea** con `409`: la venta no se confirma y no se registra movimiento.
      No se permite stock negativo.
- [x] Anular una venta revierte el movimiento. CAJA-07 ya está listo: busca las `SALIDA` con
      `id_venta` y genera una `ENTRADA`/`DEVOLUCION` por cada una; este ticket solo debe asegurar
      que sus salidas se registren con esa FK.
- [x] No se descuenta dos veces si se reintenta el alta: cada renglón de una venta guardada
      genera exactamente una `SALIDA`; si la transacción falla, se revierte completa y el reintento
      es una venta nueva con su propio descuento.

## Implementación

- `VentaService.crearVenta`: después de `ventaRepository.save(venta)` y antes de registrar los
  cobros, llama `descontarStock(guardada)` una vez por `DetalleVenta`. Todo queda en la misma
  transacción `@Transactional`; cualquier falla (stock insuficiente, producto inexistente)
  revierte venta, detalles, movimientos de stock e ingresos de caja.
- `StockService.descontarProductoDeVenta(venta, id_producto, cantidad)`: delega en
  `registrarMovimiento` con `SALIDA`, bloqueo `PESSIMISTIC_WRITE` sobre `Producto`, usuario de la
  sesión, `observaciones = "Salida por venta #<id>"` y FK `id_venta`. El motivo de auditoría es
  `AJUSTE` porque el discriminador de salida por venta es la FK `id_venta` (no existe motivo
  `VENTA` en `MotivoMovimientoStock`, y REP-09/REP-13 ya priorizan `id_venta`).
- Sin cambios en `CAJA-07`: `devolverStockDeVenta` encuentra esas `SALIDA` y genera la
  `ENTRADA`/`DEVOLUCION` con la misma FK.

## Notas

La decisión 8b del relevamiento (confirmar con stock negativo) quedó **revertida el 26/11/2026**:
prevalece la regla general "`stock` nunca negativo", igual que en `incidencias` (`409`). Ver
[`preguntas.md`](preguntas.md#8-si-al-vender-no-alcanza-el-stock-qué-pasa). El DDL ya trae
`Movimiento_Stock` con `id_venta` nullable, ya usado por CAJA-07 para las devoluciones.

## Verificación

`VentaStockIntegrationTest` (PostgreSQL con Testcontainers, MockMvc autenticado) cubre: descuento
y `SALIDA` con `id_venta`, bloqueo `409` sin efectos, reintento tras reponer stock sin doble
descuento, y anulación con `ENTRADA`/`DEVOLUCION`. También se agregaron tests unitarios en
`VentaServiceTest` y `StockServiceTest`.
