# Modelo de datos

El diseño completo se hace en **Vertabelo** y es la fuente de verdad
(ver [`db/README.md`](db/README.md)). Este documento describe las tablas que ya están
implementadas en el backend y las decisiones tomadas al mapearlas.

## Convenciones

- Nombres de tablas y columnas en `PascalCase`/`snake_case`, tal como vienen del modelo.
- IDs `Long`, autogenerados con `GenerationType.IDENTITY`.
- En Java los atributos van en `camelCase` (`stockActual`), pero la columna conserva el nombre
  del modelo (`stock_actual`) vía `@Column(name = ...)`.
- Los IDs mantienen el guion bajo también en Java, DTOs, JSON y JPQL: `id_insumo`,
  `id_producto_insumo`, etc.
- Las relaciones entre módulos se resuelven con `@ManyToOne` a la entidad real, no con un `Long`
  suelto (excepto en `Venta`, que todavía está en su versión inicial).

## Tablas implementadas

### `Insumo` (módulo `catalogo`)

Materias primas que consume la producción.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_insumo` | `bigint` | PK, autoincremental |
| `nombre` | `varchar(50)` | not null |
| `stock_actual` | `numeric(12,3)` | not null |
| `unidad_medida` | `varchar(50)` | not null |
| `stock_minimo` | `integer` | not null |
| `costo` | `numeric(12,2)` | not null |

Al eliminar un insumo se eliminan en cascada sus filas de `Producto_Insumo` y
`Proveedor_Insumo` (relaciones `@OneToMany` con `orphanRemoval`).

### `Producto` (módulo `catalogo`)

Productos terminados.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_producto` | `bigint` | PK, autoincremental |
| `nombre` | `varchar(50)` | not null |
| `precio` | `numeric(12,2)` | not null |
| `stock_actual` | `numeric(12,3)` | not null |
| `categoria` | `varchar(50)` | not null |
| `unidad_venta` | `varchar(50)` | nullable; texto libre (unidades, kg, docenas, etc.) |
| `stock_minimo` | `numeric(12,3)` | nullable; admite fracciones para productos vendidos por peso |

Al eliminar un producto se eliminan en cascada sus filas de `Producto_Insumo`.

### `Producto_Insumo` (módulo `catalogo`)

Receta: qué insumos y en qué cantidad necesita cada producto.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_producto_insumo` | `bigint` | PK, autoincremental |
| `id_producto` | `bigint` | FK → `Producto`, not null |
| `id_insumo` | `bigint` | FK → `Insumo`, not null |
| `cant_necesaria` | `real` | not null |
| `unidad_medida` | `varchar(50)` | not null |

### `Proveedor` (módulo `proveedores`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_proveedor` | `bigint` | PK, autoincremental |
| `nombre` | `varchar(50)` | not null |
| `CUIT` | `varchar(13)` | not null, **unique** |
| `telefono` | `varchar(50)` | not null |
| `email` | `varchar(50)` | nullable |
| `tipo_producto` | `varchar(50)` | not null |
| `observaciones` | `varchar(50)` | nullable |

El modelo no define columna de estado: la baja es **física** y arrastra en cascada sus
filas de `Proveedor_Insumo`.

### `Proveedor_Insumo` (módulo `proveedores`)

Qué insumos provee cada proveedor.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_proveedor_insumo` | `bigint` | PK, autoincremental |
| `id_proveedor` | `bigint` | FK → `Proveedor`, not null |
| `id_insumo` | `bigint` | FK → `Insumo`, not null |

### `Tipo_Incidencia` (módulo `incidencias`)

Catálogo editable de tipos de incidencia (baja lógica mediante `activo`).

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_tipo_incidencia` | `bigint` | PK, autoincremental |
| `nombre` | `varchar(50)` | not null, sin duplicados |
| `activo` | `boolean` | not null |

### `Incidencia` (módulo `incidencias`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_incidencia` | `bigint` | PK, autoincremental |
| `id_tipo_incidencia` | `bigint` | FK → `Tipo_Incidencia`, not null |
| `id_insumo` | `bigint` | FK → `Insumo`, nullable |
| `id_producto` | `bigint` | FK → `Producto`, nullable |
| `descripcion` | `varchar(100)` | nullable |
| `cantidad_afectada` | `numeric(12,3)` | not null, > 0 |
| `estado` | `varchar(20)` | not null (`ABIERTA` o `CERRADA`) |
| `observaciones` | `varchar(100)` | nullable |
| `fecha` | `timestamp` | not null |
| `id_usuario` | `bigint` | FK → `Usuario`, not null (sesión que da de alta) |
| `id_usuario_resolucion` | `bigint` | FK → `Usuario`, nullable (sesión que resuelve) |
| `fecha_resolucion` | `timestamp` | nullable |
| `resolucion_adoptada` | `varchar(100)` | nullable |

> `CHECK (id_producto IS NOT NULL OR id_insumo IS NOT NULL)`: toda incidencia afecta al menos
> un producto o un insumo (puede afectar ambos). Al resolver, `IncidenciaService` descuenta
> `cantidad_afectada` de cada artículo afectado a través de `StockService` con motivo `MERMA`,
> en la misma transacción. No hay vínculo 1:1 con `Movimiento_Stock`; REP-13 cruza ambos
> hechos de forma agregada por artículo y período.

### `Usuario` (módulo `usuario`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_usuario` | `bigint` | PK, autoincremental |
| `nombre` | `varchar(100)` | not null |
| `email` | `varchar(255)` | not null, **unique**; se usa como nombre de usuario |
| `password` | `varchar(255)` | not null; se guarda con BCrypt |
| `rol` | `varchar(20)` | not null; `ADMINISTRADOR`, `VENDEDOR` |
| `activo` | `boolean` | not null, default `true` |

La baja es lógica para no perder el historial de ventas, movimientos y auditoría. El login usa
sesión HTTP con cookie `HttpOnly`; la sesión se valida contra la base en cada request.

### `Cliente` (módulo `clientes`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_cliente` | `bigint` | PK, autoincremental |
| `CUIT` | `varchar(13)` | nullable, **unique**; nulo solo para consumidor final |
| `nombre` | `varchar(50)` | not null |
| `telefono` | `varchar(30)` | nullable |
| `email` | `varchar(150)` | not null |
| `direccion` | `varchar(80)` | not null |
| `tipo_cliente` | `varchar(20)` | not null; enum `TipoCliente` |
| `observaciones` | `varchar(250)` | nullable |
| `activo` | `boolean` | not null, default `true` |
| `plazo_pago_dias` | `integer` | nullable |
| `nombre_normalizado` | `varchar(50)` | not null; se recalcula en cada alta/edición |

La baja es lógica (`activo`). El cliente genérico de consumidor final se crea al arrancar y no
se puede modificar ni desactivar.

### `Venta` (módulo `venta`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_venta` | `bigint` | PK, autoincremental |
| `id_cliente` | `bigint` | not null; FK validada por `ClienteService` |
| `id_vendedor` | `bigint` | not null; usuario autenticado |
| `fecha` | `date` | not null |
| `hora` | `time` | not null |
| `total` | `numeric(12,2)` | not null |
| `estado` | `varchar(20)` | not null; `CONFIRMADA`, `ANULADA` |
| `fecha_vencimiento` | `date` | nullable; se usa cuando la venta viene de un pedido |

Los renglones viven en `Detalle_Venta` con `@OneToMany` y `orphanRemoval`. Al confirmar la venta
se exige una sesión `Sesion_Caja` `ABIERTA`, se descuenta `Producto.stock_actual` por cada renglón
con una `SALIDA` vinculada por `id_venta` (`VEN-10`, `409` y rollback completo si falta stock) y
se crea un `Movimiento_Caja` `INGRESO`/`VENTA` por cada pago, con `id_venta`; venta, descuentos y
pagos se guardan en la misma transacción. No existe `Venta.medio_pago` ni una tabla de pagos: los
pagos se consultan desde `Movimiento_Caja` por `id_venta` y se exponen en
`VentaResponseDTO.pagos`. Al anular (CAJA-07) la venta pasa a `ANULADA` sin borrarse, se crea un
`EGRESO`/`ANULACION` por cada pago en la sesión abierta actual y se revierten las salidas de stock
con `ENTRADA`/`DEVOLUCION`, todo en una transacción.

### `Costo` (módulo `costos`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_costo` | `bigint` | PK, autoincremental |
| `id_tipo_costo` | `bigint` | not null, FK → `TipoCosto` |
| `descripcion` | `varchar(255)` | not null |
| `monto` | `numeric(12,2)` | not null |
| `fecha_pago` | `date` | nullable; nula en costos automáticos de ingreso, obligatoria en costos manuales |
| `periodo_mes` | `integer` | not null |
| `periodo_anio` | `integer` | not null |
| `id_usuario` | `bigint` | not null, FK → `Usuario` |
| `id_ingreso_mercaderia` | `bigint` | nullable, **unique**; vínculo con el ingreso que lo generó |
| `anulado` | `boolean` | not null, default `false` |
| `motivo_anulacion` | `varchar(255)` | nullable |
| `id_usuario_anulacion` | `bigint` | nullable, FK → `Usuario` |
| `fecha_anulacion` | `timestamp` | nullable |
| `observaciones` | `varchar(255)` | nullable |

La baja es lógica (`anulado`). Los DTOs de alta y edición manual (`CostoCreateDTO`,
`CostoUpdateDTO`) siguen exigiendo `fechaPago`; `CostoService.crearCostoAutomaticoPorIngreso` la
deja nula y calcula `periodo_mes`/`periodo_anio` desde `Ingreso_Mercaderia.fecha_recepcion`.
Los costos con `id_ingreso_mercaderia` no se editan ni se anulan desde `/api/costos/**` (409):
solo se anulan al anular el ingreso. Los reportes de Costos ya se basan en
`periodo_anio`/`periodo_mes`, sin usar `fecha_pago`, y excluyen anulados.

> **Migración manual para bases existentes:** antes de desplegar esta funcionalidad, aplicar
> `ALTER TABLE "Costo" ALTER COLUMN "fecha_pago" DROP NOT NULL;`. No hay Flyway/Liquibase ni
> `ALTER TABLE` automático al arrancar; los entornos nuevos se crean desde JPA con la columna
>nullable. Ver [`db/README.md`](db/README.md).

### `Precio_Tipo_Cliente` (módulo `venta`)

Precios de catálogo por producto y tipo de cliente. Se usa como precio al vender (decisión 2b);
mientras no haya fila para el producto y el tipo, la venta usa `Producto.precio`.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_precio_tipo_cliente` | `bigint` | PK, autoincremental |
| `id_producto` | `bigint` | not null, FK → `Producto` |
| `tipo_cliente` | `varchar(20)` | not null; `GRAN_CLIENTE`, `CONSUMIDOR_FINAL` o `GENERICO` |
| `precio` | `numeric(12,2)` | not null, >= 0 |

Unicidad en `(id_producto, tipo_cliente)` (`uk_precio_tipo_cliente`).

### `Sesion_Caja` (módulo `caja`)

Una sesión de caja es el período entre una apertura y su cierre. Nunca hay dos sesiones
`ABIERTA` al mismo tiempo: la unicidad se protege con `pg_advisory_xact_lock(7401)` dentro de
la transacción de apertura, no con una constraint de base.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_sesion` | `bigint` | PK, autoincremental |
| `id_usuario_apertura` | `bigint` | not null, FK → `Usuario` |
| `id_usuario_cierre` | `bigint` | nullable, FK → `Usuario` |
| `id_usuario_revision` | `bigint` | nullable, FK → `Usuario` |
| `fecha_apertura` | `date` | not null |
| `hora_apertura` | `time` | not null |
| `fecha_cierre` | `date` | nullable |
| `hora_cierre` | `time` | nullable |
| `monto_inicial` | `numeric(12,2)` | not null |
| `motivo_ajuste_inicial` | `varchar(150)` | nullable; obligatorio si el monto difiere del sugerido |
| `estado` | `varchar(30)` | `ABIERTA`, `PENDIENTE_REVISION`, `CERRADA` |
| `total_esperado` | `numeric(12,2)` | nullable hasta cerrar |
| `total_declarado` | `numeric(12,2)` | nullable hasta cerrar |
| `diferencia` | `numeric(12,2)` | nullable hasta cerrar; declarado − esperado |
| `observaciones` | `varchar(100)` | nullable; obligatoria si hay diferencia |
| `fecha_revision` | `timestamp` | nullable; guarda fecha y hora |
| `observacion_revision` | `varchar(150)` | nullable |
| `corregida` | `boolean` | default false; marca si el cierre fue corregido (CAJA-08) |
| `id_usuario_correcion` | `bigint` | nullable; FK → `Usuario`, quién corrigió |
| `fecha_correcion` | `timestamp` | nullable; guarda fecha y hora |
| `motivo_correcion` | `varchar(150)` | nullable; motivo obligatorio al corregir |

`PENDIENTE_REVISION` ya no admite movimientos y no bloquea la apertura de la sesión siguiente.
La revisión solo la puede hacer un administrador y no cambia los montos.

### `Movimiento_Caja` (módulo `caja`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_movimiento_caja` | `bigint` | PK, autoincremental |
| `id_sesion_caja` | `bigint` | not null, FK → `Sesion_Caja` |
| `id_usuario` | `bigint` | not null, FK → `Usuario` |
| `id_venta` | `bigint` | nullable; ingreso por venta (CAJA-02) y contramovimiento por anulación (CAJA-07) |
| `id_costo` | `bigint` | nullable; se usa con CST-05 |
| `tipo` | `varchar(20)` | `INGRESO`, `EGRESO` |
| `concepto` | `varchar(20)` | `VENTA`, `RETIRO`, `GASTO`, `ANULACION` |
| `monto` | `numeric(12,2)` | not null, mayor a 0 |
| `medio_pago` | `varchar(20)` | `EFECTIVO`, `TRANSFERENCIA` |
| `fecha` | `date` | not null |
| `hora` | `time` | not null |
| `observaciones` | `varchar(150)` | nullable |

Los movimientos no se editan ni se borran: una anulación se registra con un contramovimiento.
Además de los egresos `RETIRO`/`GASTO` y los ingresos `VENTA` (CAJA-02), CAJA-07 crea egresos
`ANULACION` en la sesión abierta actual, con el mismo monto y medio del ingreso original y el
motivo en `observaciones`.

### `Cierre_Caja_Detalle` (módulo `caja`)

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_sesion` | `bigint` | PK, FK → `Sesion_Caja` |
| `medio_pago` | `varchar(20)` | PK; `EFECTIVO` o `TRANSFERENCIA` |
| `total_esperado` | `numeric(12,2)` | not null |
| `total_declarado` | `numeric(12,2)` | not null |
| `diferencia` | `numeric(12,2)` | not null; declarado − esperado |

La clave es compuesta (`id_sesion`, `medio_pago`). Siempre se crean las dos filas al cerrar,
aunque algún medio quede en cero. El `total_declarado` de `TRANSFERENCIA` es el neto de la
sesión (ingresos − egresos) y puede ser negativo; el de `EFECTIVO` no puede ser negativo.

### `Movimiento_Stock` (módulo `stock`)

Trazabilidad de entradas y salidas de stock. Cada movimiento afecta **exactamente uno** de
`Producto` o `Insumo`, es inmutable y se guarda en la misma transacción que el cambio de saldo.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_movimiento_stock` | `bigint` | PK, autoincremental |
| `id_producto` | `bigint` | FK → `Producto`, nullable |
| `id_insumo` | `bigint` | FK → `Insumo`, nullable |
| `tipo` | `varchar(10)` | `ENTRADA` o `SALIDA`, not null |
| `cantidad` | `numeric(12,3)` | not null, mayor a cero |
| `motivo` | `varchar(30)` | `INICIAL`, `COMPRA`, `AJUSTE`, `MERMA` o `DEVOLUCION`, not null |
| `id_usuario` | `bigint` | FK → `Usuario`, not null |
| `fecha_hora` | `timestamp` | not null |
| `observaciones` | `varchar(150)` | nullable |
| `id_venta` | `bigint` | FK → `Venta`, nullable; salidas por venta (`VEN-10`) y devoluciones por anulación (CAJA-07) |
| `id_ingreso_mercaderia` | `bigint` | nullable; FK lógica a `Ingreso_Mercaderia`, vincula entradas `COMPRA` y compensaciones `DEVOLUCION` |

Regla de integridad: exactamente uno de `id_producto` / `id_insumo` debe estar presente. El
saldo nunca puede ser negativo: una `SALIDA` mayor al saldo se rechaza con `409` y no persiste
ni el movimiento ni el cambio. `INICIAL` se genera al dar de alta un producto/insumo con stock;
el usuario siempre se toma de la sesión. El motivo `COMPRA` se genera únicamente desde
`IngresoMercaderiaService` (los endpoints manuales `/api/stock/*/movimientos` lo rechazan con
`400`) y las anulaciones de ingreso registran `SALIDA`/`DEVOLUCION` vinculadas por
`id_ingreso_mercaderia`. La estructura quedó aceptada en la revisión del
backlog ([`tickets/stock/backlog.md`](tickets/stock/backlog.md#stock-01--modelo-y-entidad-movimiento_stock));
si aparece el export de Vertabelo se contrastan los nombres antes de cualquier cambio.

### `Ingreso_Mercaderia` (módulo `stock`)

Cabecera de una recepción de mercadería confirmada. Se registra con `POST /api/stock/ingresos`
(solo `ADMINISTRADOR`) en la misma transacción que sus líneas, los movimientos de stock y el
costo automático de insumos. La anulación es lógica y trazable; nunca se borra.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_ingreso` | `bigint` | PK, autoincremental |
| `id_proveedor` | `bigint` | FK → `Proveedor`, not null |
| `fecha_recepcion` | `date` | not null; define el período del costo automático |
| `nro_comprobante` | `varchar(50)` | nullable; texto libre (admite letras y ceros iniciales) |
| `clave_idempotencia` | `varchar(100)` | not null, única; identidad del envío (`Idempotency-Key`) |
| `id_usuario` | `bigint` | FK → `Usuario`, not null (sesión que confirma) |
| `observaciones` | `varchar(150)` | nullable |
| `anulado` | `boolean` | not null, default `false` |
| `motivo_anulacion` | `varchar(255)` | nullable |
| `id_usuario_anulacion` | `bigint` | FK → `Usuario`, nullable |
| `fecha_anulacion` | `timestamp` | nullable |

**Idempotencia por `Idempotency-Key`** (obligatoria en `POST /api/stock/ingresos`): el frontend
genera un UUID nuevo para cada ingreso intencional y lo reutiliza en los reintentos de ese envío;
el backend lo persiste en `clave_idempotencia` con restricción única. No se usa un hash del
contenido como identidad. Si la clave ya existe:

- Mismo contenido canónico (proveedor, `fecha_recepcion`, `nro_comprobante`, observaciones y
  líneas consolidadas/ordenadas): devuelve `200` con el ingreso ya creado, **sin volver a afectar
  stock ni costos** (tampoco si el ingreso está anulado).
- Contenido distinto: `409`.

La clave queda **consumida** tras una anulación: un reintento con esa clave no crea movimientos
ni costos (devuelve el ingreso anulado o `409` si cambió el contenido); un ingreso nuevo o
corregido recibe una clave nueva. Adicionalmente, se rechaza con `409` un `(id_proveedor,
nro_comprobante)` repetido mientras exista un ingreso activo, con clave distinta; cuando
`nro_comprobante` es nulo, la unicidad del envío depende únicamente de `clave_idempotencia`.
La confirmación bloquea la fila del proveedor durante la comprobación e inserción para serializar
ingresos concurrentes del mismo proveedor. La anulación bloquea la cabecera del ingreso para que
solo una solicitud pueda generar movimientos compensatorios y anular el costo.

Al anular (`PATCH /api/stock/ingresos/{id_ingreso}/anulacion`) se revierten los movimientos
`ENTRADA` con `SALIDA`/`DEVOLUCION` y se anula el costo generado; si la reversión dejaría stock
negativo, falla con `409` y no se anula nada.

> **Migración manual para bases existentes:** además del `ALTER` de `Costo.fecha_pago`, agregar
> `clave_idempotencia` con restricción única según [`db/README.md`](db/README.md). No se ejecuta
>SQL automáticamente ni contra bases existentes sin autorización.

### `Ingreso_Mercaderia_Detalle` (módulo `stock`)

Líneas de la cabecera: cada fila apunta a **exactamente un** insumo o un producto.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id_detalle_ingreso` | `bigint` | PK, autoincremental |
| `id_ingreso` | `bigint` | FK → `Ingreso_Mercaderia`, not null |
| `id_insumo` | `bigint` | FK → `Insumo`, nullable |
| `id_producto` | `bigint` | FK → `Producto`, nullable |
| `cantidad` | `numeric(12,3)` | not null, > 0 |
| `unidad_medida` | `varchar(50)` | not null; debe coincidir con la del artículo |
| `costo_unitario` | `numeric(12,2)` | not null, > 0 |

El mismo artículo repetido al mismo `costo_unitario` se consolida en una sola línea; si los
costos difieren, se conservan líneas separadas. El total de líneas de insumo
(`cantidad * costo_unitario`) es la base del único `Costo` automático de tipo `Insumos`; si el
ingreso no tiene insumos, no se crea costo.

> **Discrepancia con la captura de Vertabelo:** la captura compartida del modelo mostraba
> `Ingreso_Mercaderia` como una tabla única con columnas de artículo por fila
> (`id_ingreso`, `id_proveedor`, `fecha`, `nro_comprobante`, `id_usuario`, `id_insumo`,
> `id_producto`, `cantidad`, `unidad_medida`, `costo_unitario`, `observaciones`). Se implementó
> **cabecera + detalle** (`Ingreso_Mercaderia` + `Ingreso_Mercaderia_Detalle`) porque un ingreso
> puede contener varios artículos, para que `Movimiento_Stock.id_ingreso_mercaderia` y
> `Costo.id_ingreso_mercaderia` apunten a una única cabecera y la anulación revierta todas las
> líneas en bloque. `fecha` se concretó como `fecha_recepcion` y `nro_comprobante` como texto.
> Pendiente contrastar y reflejar este diseño en el export de Vertabelo cuando se versione.

## Tablas pendientes

Además de las documentadas, el modelo de Vertabelo contempla tablas que todavía no están
implementadas en el backend:

- `Pedido` y `Detalle_Pedido`.
- `Auditoria`.
- `Salida_Mercaderia` y las tablas restantes del modelo (no incluidas en este alcance).

No se documentan columnas de esas tablas hasta implementarlas, para no inventar estructura.

## Reglas de borrado

| Tabla | Tipo de baja | Motivo |
|---|---|---|
| `Insumo`, `Producto`, `Producto_Insumo` | física | el modelo no define estado |
| `Proveedor`, `Proveedor_Insumo` | física | el modelo no define estado |
| `Cliente` | lógica (`activo`) | el modelo sí define estado |
| `Costo` | lógica (`anulado`) | conserva el historial de gastos |
| `Ingreso_Mercaderia`, `Ingreso_Mercaderia_Detalle` | lógica en cabecera (`anulado`) | conserva comprobantes y líneas para trazabilidad |
| `Movimiento_Stock`, `Movimiento_Caja` | no se borra | trazabilidad de stock y de la caja |
| `Sesion_Caja`, `Cierre_Caja_Detalle` | no se borra | historial de cierres |

Las tablas con baja física eliminan sus dependencias en cascada.
