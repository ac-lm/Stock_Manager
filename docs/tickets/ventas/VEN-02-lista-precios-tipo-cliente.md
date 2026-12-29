# VEN-02. Lista de precios por tipo de cliente

| Campo | Valor |
|---|---|
| Estado | ✅ Implementado |
| Bloqueado por | — |
| Bloquea | `VEN-03` (resuelto con fallback) |
| Etiquetas | `ventas`, `backend`, `db`, `diseño` |

**Historia:** como cliente grande, quiero que mis ventas usen mi lista de precios, sin que el
vendedor tenga que cambiar el precio a mano.

## Qué construir

- Entidad `Precio_Tipo_Cliente` con `id_producto`, `tipo_cliente` y `precio decimal(12,2)`.
- Resolución de precio en `VentaService`: lista del tipo de cliente, con fallback a
  `Producto.precio` mientras no haya filas cargadas.
- El CRUD queda en `venta`, bajo `/api/ventas/precios-tipo-cliente`; la tabla se documentó en el modelo de datos.

## Criterios de aceptación

- [x] Prevalece la decisión 2b sobre "precio de catálogo con descuento".
- [x] El precio nunca se recibe en el body del alta.
- [x] Si no hay fila para ese producto/tipo, se usa el precio de catálogo.
- [x] Unicidad `(id_producto, tipo_cliente)`.
- [x] Alta/edición/baja de precios (queda en `venta`).
- [x] La tabla existe en el modelo de datos (`docs/modelo-datos.md`); el export de Vertabelo sigue pendiente de INC-01.

## Tablas

`Precio_Tipo_Cliente` (en el modelo de datos, ver `docs/modelo-datos.md`).

La tabla se creó desde JPA con `ddl-auto=update`; el modelo documenta las mismas columnas:

> SQL a agregar al modelo (igual que la documentación):
>
> ```sql
> CREATE TABLE Precio_Tipo_Cliente (
>     id_precio_tipo_cliente serial NOT NULL,
>     id_producto int NOT NULL,
>     tipo_cliente varchar(20) NOT NULL,
>     precio decimal(12,2) NOT NULL,
>     CONSTRAINT Precio_Tipo_Cliente_pk PRIMARY KEY (id_precio_tipo_cliente),
>     CONSTRAINT uk_precio_tipo_cliente UNIQUE (id_producto, tipo_cliente)
> );
> ```
