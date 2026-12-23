# Backlog — Módulo Incidencias

Tickets necesarios para implementar el módulo `incidencias` según las respuestas de
[`preguntas.md`](preguntas.md).

Leyenda de estado: ✅ Hecho · 🟡 En curso / En definición · 🟢 Listo · 🔴 Bloqueado.

## Decisiones cerradas

- **Usuario de alta y resolución:** se toma de la sesión (`UsuarioService.obtenerAutenticado()`),
  no del body. `id_usuario` y `id_usuario_resolucion` son FK reales a `Usuario`.
- **Motivo del descuento (INC-07):** `MERMA` ya existente. Así REP-13 cuenta las salidas de las
  incidencias cerradas como descartes sin modificar el módulo `reportes`.
- **Frontend (INC-09):** pantalla única `/incidencias` con incidencias y ABM de
  `Tipo_Incidencia` (edición de tipos para administradores).
- **Alcance de la afectación:** toda incidencia afecta al menos un producto o un insumo; si
  afecta ambos, al resolver se descuentan los dos en la misma transacción.

## Mapa de dependencias

```mermaid
flowchart LR
    CAT[CAT ✅<br/>catálogo] --> INC
    USU[USU-01 ✅<br/>consulta de usuario] --> INC
    STOCK[STOCK-01 ✅<br/>movimientos de stock] --> INC07[INC-07 ✅<br/>descuento al cerrar]
    USU --> STOCK
    INC01[INC-01<br/>modelo Vertabelo] --> INC02[INC-02 ✅<br/>entidad y enums]
    INC02 --> INC03[INC-03 ✅<br/>CRUD tipos]
    INC02 --> INC05[INC-05 ✅<br/>listar/obtener]
    INC03 --> INC04[INC-04 ✅<br/>crear incidencia]
    INC04 --> INC06[INC-06 ✅<br/>resolver con stock]
    INC06 --> INC07
    INC04 --> INC08[INC-08 ✅<br/>tests]
    INC05 --> INC08
    INC07 --> INC08
    INC08 --> INC09[INC-09 ✅<br/>frontend]
    INC08 --> INC10[INC-10 ✅<br/>Swagger y docs]

    style CAT fill:#dcfce7,stroke:#16a34a
    style USU fill:#dcfce7,stroke:#16a34a
    style STOCK fill:#dcfce7,stroke:#16a34a
    style INC07 fill:#dcfce7,stroke:#16a34a
    style INC fill:#f3f4f6,stroke:#6b7280
```

## Orden recomendado (estado actual)

1. ✅ `DB-01` sigue opcional; `USU-01` y `STOCK-01` están resueltos.
2. 🟡 `INC-01` (decisión aplicada en el código; falta exportar el XML de Vertabelo).
3. ✅ `INC-02`.
4. ✅ `INC-03`, `INC-05`.
5. ✅ `INC-04`, `INC-06`, `INC-07`.
6. ✅ `INC-08`, `INC-09`, `INC-10`.

**Camino crítico resuelto:** `USU-01 → INC-02 → INC-03 → INC-04 → INC-06 → INC-07 (con STOCK-01) → INC-08 → INC-09 / INC-10`.

---

## Prerrequisitos de otros módulos

### DB-01 — Adoptar Flyway y baseline del esquema

| Campo | Valor |
|---|---|
| Estado | 🟢 Listo |
| Bloqueada por | — |
| Bloquea | Cambios de esquema de `INC-02` (recomendado) |
| Etiquetas | `db`, `infra` |

**Objetivo:** dejar de depender de `ddl-auto=update` para evolucionar el esquema.

**Alcance:**
- Crear `backend/src/main/resources/db/migration/` con una migración baseline que refleje el esquema actual.
- Activar Flyway y usar `ddl-auto=validate` al menos en un perfil de producción.
- Documentar el flujo en `docs/db/README.md`.

**Criterios de aceptación:**
- [ ] `./mvnw test` pasa con Flyway activo.
- [ ] La baseline crea las tablas actuales sin diferencias.
- [ ] Queda documentado cómo agregar una migración nueva.

**Nota:** se puede postergar si el equipo sigue usando `ddl-auto=update` en desarrollo. Tener en
cuenta que `id_usuario` pasó de columna suelta a FK real: sobre una base con datos previos puede
hacer falta limpiarla o ajustar la columna manualmente.

---

### USU-01 — Consulta de usuario para otros módulos

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — |
| Bloquea | `INC-02`, `INC-04`, `INC-06`, `STOCK-01`, `VENTA` |
| Etiquetas | `usuario`, `backend` |

**Objetivo:** que otros módulos puedan validar y asociar un usuario sin acceder a su repositorio.

**Alcance:**
- `UsuarioService.obtenerPorId(Long id_usuario)` y `obtenerAutenticado()`.
- `UsuarioResponseDTO` con `id_usuario`, `nombre`, `email` y `rol` (sin password).
- `GET /api/usuarios/{id_usuario}` y login con sesión.

**Criterios de aceptación:**
- [x] `GET /api/usuarios/{id_usuario}` devuelve 200 o 404 con el formato de error de `common`.
- [x] La respuesta nunca incluye `password`.
- [x] Otros módulos pueden inyectar `UsuarioService` sin tocar `UsuarioRepository`.

---

### STOCK-01 — Movimiento de stock y ajuste

> **Nota:** el alcance y el estado de este ticket se gestionan ahora en
> [`../stock/backlog.md`](../stock/backlog.md#stock-01--modelo-y-entidad-movimiento_stock).
> Esta sección queda como registro histórico del relevamiento de incidencias.

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho (gestionado en `../stock/backlog.md`) |
| Bloqueada por | — (`USU-01` resuelto) |
| Bloquea | `INC-07`, `VENTA`, `PEDIDOS`, `COSTOS`, `REPORTES` |
| Etiquetas | `stock`, `backend`, `db` |

**Criterios de aceptación:**
- [x] Ningún módulo actualiza `stock_actual` directamente: todos pasan por `StockService`.
- [x] Cada movimiento queda registrado con usuario y fecha.
- [x] Un intento de dejar stock negativo devuelve 409 y hace rollback.
- [x] Nombres de tabla/columnas alineados al XML de Vertabelo.

---

## Tickets del módulo Incidencias

### INC-01 — Actualizar el modelo de Vertabelo

| Campo | Valor |
|---|---|
| Estado | 🟡 En curso (decisión aplicada en código; falta exportar el XML) |
| Bloqueada por | — |
| Bloquea | `INC-02` |
| Etiquetas | `incidencias`, `db`, `diseño` |

**Cambios a modelar (ya aplicados en la entidad JPA):**
- Tabla `Tipo_Incidencia` (`id_tipo_incidencia`, `nombre`, `activo`).
- `Incidencia.id_tipo_incidencia` como FK a `Tipo_Incidencia`.
- `id_producto` e `id_insumo` nullables + `CHECK (id_producto IS NOT NULL OR id_insumo IS NOT NULL)`.
- `cantidad_afectada` como `numeric(12,3)`.
- `fecha` (`timestamp`, not null).
- `id_usuario` FK a `Usuario` (not null) e `id_usuario_resolucion` FK a `Usuario` (nullable).
- `fecha_resolucion` (`timestamp`, nullable).
- Sin `id_venta` ni `id_pedido`.

**Criterios de aceptación:**
- [x] El esquema de Hibernate refleja todos los cambios anteriores.
- [ ] Se exportó el XML a `docs/db/modelo-vertabelo.xml`.
- [x] Quedó documentada la decisión sobre `Tipo_Incidencia` (tabla vs. enum).

---

### INC-02 — Rediseñar entidad `Incidencia` y enums

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — |
| Bloquea | `INC-03`, `INC-04`, `INC-05`, `INC-06` |
| Etiquetas | `incidencias`, `backend`, `db` |

**Criterios de aceptación:**
- [x] `./mvnw compile` pasa.
- [x] La entidad no tiene `id_venta`.
- [x] `Producto` está habilitado como relación.
- [x] El estado inicial al crear es `ABIERTA`.
- [x] `id_usuario` e `id_usuario_resolucion` son FK a `Usuario`.

---

### INC-03 — CRUD de tipos de incidencia

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — |
| Bloquea | `INC-04` |
| Etiquetas | `incidencias`, `backend` |

**Criterios de aceptación:**
- [x] 200/201/204 en los casos felices.
- [x] 400 con nombre vacío y 409 con nombre duplicado.
- [x] Un tipo inactivo no se puede usar al crear o modificar una incidencia.
- [x] Baja lógica (`activo = false`) para conservar el historial.

---

### INC-04 — Crear incidencia

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — (`USU-01` resuelto) |
| Bloquea | `INC-06`, `INC-08` |
| Etiquetas | `incidencias`, `backend` |

**Alcance implementado:**
- `POST /api/incidencias` con `id_tipo_incidencia`, `id_insumo` y/o `id_producto`,
  `cantidad_afectada`, `descripcion`, `observaciones`. El `id_usuario` sale de la sesión.
- Validación de al menos un artículo, tipo activo, `cantidad_afectada > 0` y longitudes.

**Criterios de aceptación:**
- [x] Sin producto ni insumo devuelve 400.
- [x] Tipo inactivo o inexistente devuelve 400/404.
- [x] Usuario autenticado queda asociado por FK (ruta protegida, 401 sin sesión).
- [x] La respuesta incluye IDs, estado, fecha y datos del usuario.
- [x] No se modifica `stock_actual`.

---

### INC-05 — Listar y consultar incidencias

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — |
| Bloquea | `INC-08`, `INC-09` |
| Etiquetas | `incidencias`, `backend` |

**Criterios de aceptación:**
- [x] Listado sin filtros devuelve las incidencias más recientes primero.
- [x] Los filtros (`estado`, `id_tipo_incidencia`, `id_insumo`, `id_producto`, `desde`, `hasta`)
  se pueden combinar sin el bug de `LocalDateTime` nulo (implementado con `Specification`).
- [x] Un ID inexistente devuelve 404.
- [x] No se exponen entidades JPA.

---

### INC-06 — Resolver/cerrar incidencia

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — (`USU-01` resuelto) |
| Bloquea | `INC-07` |
| Etiquetas | `incidencias`, `backend` |

**Alcance implementado:**
- `PUT /api/incidencias/{id_incidencia}/resolver` con `resolucion_adoptada`; el usuario
  resolutor sale de la sesión.
- Solo se permite pasar de `ABIERTA` a `CERRADA`; si ya está cerrada, 409.

**Criterios de aceptación:**
- [x] Cerrar una incidencia abierta devuelve 200 con el DTO actualizado.
- [x] Cerrar dos veces devuelve 409.
- [x] Se registran `id_usuario_resolucion` (FK) y `fecha_resolucion`.

---

### INC-07 — Descontar stock al cerrar

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — (`INC-06`, `STOCK-01` resueltos) |
| Bloquea | `INC-08`, `REPORTES` (incidencias con pérdida) |
| Etiquetas | `incidencias`, `stock`, `backend` |

**Decisión:** motivo `MERMA` (ya existente). REP-13 define descarte como `SALIDA` + `MERMA`
+ sin `id_venta`, por lo que el cruce con incidencias cuadra sin tocar `reportes`.

**Alcance implementado:**
- En la misma transacción de la resolución se llama a `StockService.descontarProducto` y/o
  `descontarInsumo` con `cantidad_afectada` y `MotivoMovimientoStock.MERMA`.
- Usuario del movimiento: el authenticated de la sesión (lo toma `StockService`).
- Si falta stock, `409` y rollback: la incidencia queda `ABIERTA` sin movimientos.
- Si afecta producto e insumo a la vez, se descuentan ambos.

**Criterios de aceptación:**
- [x] Al cerrar, el stock baja exactamente en `cantidad_afectada`.
- [x] Quedan movimientos `SALIDA`/`MERMA` auditables.
- [x] Con stock insuficiente, la incidencia sigue `ABIERTA` y no hay movimiento.
- [x] Test de integración que verifica el rollback.

---

### INC-08 — Tests del flujo de incidencias

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — (`INC-07`, `USU-01` resueltos) |
| Bloquea | `INC-09`, `INC-10` |
| Etiquetas | `incidencias`, `tests` |

**Cobertura:**
- [x] `IncidenciaServiceTest` (13 tests): validaciones, alta, edición, baja, cierre, descuento
  de producto e insumo, resolución duplicada y propagación de `409`.
- [x] `TipoIncidenciaServiceTest` (7 tests).
- [x] `IncidenciaRepositoryTest` (2 tests, Postgres 15 con Testcontainers): filtros combinados
  y fechas nulas.
- [x] `IncidenciaServiceIntegrationTest` (3 tests, MockMvc + JDBC): alta desde la sesión,
  cierre con descuento `MERMA`, rollback por stock insuficiente y 401 sin sesión.

**Criterios de aceptación:**
- [x] `./mvnw test` pasa.
- [x] Los tests de stock usan la base de prueba de Testcontainers, igual que el resto del proyecto.

---

### INC-09 — Frontend de incidencias

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — (`INC-04`, `INC-05`, `INC-06`, `INC-07` resueltos) |
| Bloquea | — |
| Etiquetas | `incidencias`, `frontend` |

**Alcance implementado:**
- `frontend/src/services/incidenciasService.js` y `frontend/src/pages/IncidenciasPage.jsx`.
- Ruta protegida `/incidencias` y enlace en el navbar agrupado.
- Listado paginado con filtros por estado, tipo y rango de fechas; detalle, alta, edición y baja.
- Acción "Resolver" con aviso explícito de descuento de stock (`MERMA`) y confirmación.
- ABM de `Tipo_Incidencia` (alta, renombrar, activar/desactivar) solo para administradores.
- Manejo de errores 400/401/404/409 del backend.

**Criterios de aceptación:**
- [x] `npm run lint` y `npm run build` pasan.
- [x] Se puede crear y resolver una incidencia desde la UI.
- [x] El descuento de stock se refleja al consultar el insumo/producto.

---

### INC-10 — Swagger y documentación

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho |
| Bloqueada por | — (`INC-04`, `INC-05`, `INC-06`, `INC-07` resueltos) |
| Bloquea | — |
| Etiquetas | `incidencias`, `docs` |

**Alcance implementado:**
- `IncidenciaApi` y `TipoIncidenciaApi` con `@Tag`, `@Operation`, `@ApiResponses` y
  `@Parameter`; controllers implementan las interfaces.
- Actualizados `docs/arquitectura.md`, `docs/modelo-datos.md`, `README.md` y este backlog.
- Avisos de REP-13 y su fixture actualizados a la nueva realidad (FK de sesión y descuento
  `MERMA` al cerrar).

**Criterios de aceptación:**
- [x] `/swagger-ui.html` muestra todos los endpoints de incidencias y tipos.
- [x] La documentación coincide con el modelo implementado.
- [x] Quedan documentados los códigos 400/401/404/409 del módulo.

---

## Definición de terminado (todo el módulo)

- [x] `INC-02` a `INC-10` cerrados (`INC-01` pendiente solo de exportar el XML de Vertabelo).
- [x] `./mvnw test` pasa.
- [x] `npm run lint && npm run build` pasa.
- [ ] El modelo de Vertabelo está actualizado y exportado (`docs/db/modelo-vertabelo.xml`).
- [x] No hay actualizaciones directas de `stock_actual` fuera del servicio de stock.
- [x] La documentación de `docs/` refleja el módulo.
