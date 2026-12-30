# Arquitectura y convenciones

## Stack

| Capa | Tecnología |
|---|---|
| Backend | Java 17, Spring Boot 3.5.16, Spring Data JPA, Maven |
| Base de datos | PostgreSQL 15+ |
| Frontend | React 19, Vite 8, React Router |
| Documentación API | Springdoc OpenAPI (Swagger UI) |
| Empaquetado | WAR para despliegue en Tomcat externo |

## Organización del backend

Cada módulo vive en `com.taller.gestion.<modulo>` con esta estructura interna:

```
<modulo>/
├── controller/   Endpoints REST
├── service/      Lógica de negocio y transacciones
├── repository/   Acceso a datos (solo lo usa el service del módulo)
├── entity/       Entidades JPA
├── dto/          Records de request y response
└── exception/    Excepciones propias del módulo
```

Módulos del sistema:

`usuario`, `auditoria`, `catalogo`, `proveedores`, `stock`, `incidencias`, `cliente`, `venta`, `pedido`, `caja`, `costos`, `reportes`, `common`.

El nombre del paquete va en singular (`usuario`, `venta`), aunque la ruta de la API use el plural
(`/api/usuarios`, `/ventas`).

`reportes` no tiene entidades propias: solo consultas y DTOs de salida.

## Reglas de desarrollo

1. **DTOs con `record`.** Todos los request/response del backend son `record` de Java 17. No se exponen entidades JPA desde los controllers.
2. **IDs `Long` y nomenclatura `id_<nombre>`.** Aplica a entidades, DTOs, JSON, `@PathVariable` y JPQL. Ejemplos: `id_insumo`, `id_producto_insumo`, `id_proveedor`.
3. **Los repositorios solo se acceden desde el service de su propio módulo.** Para usar datos de otro módulo se inyecta el **service** correspondiente, nunca su repository.
4. **Borrado.** La regla general es baja lógica cuando el modelo define un estado/booleano (`Cliente.activo`). En `catalogo` y `proveedores` se acordó **baja física** porque el modelo de Vertabelo no define columna de estado para esas tablas. Las relaciones hijas se eliminan en cascada.
5. **Transacciones.** Las operaciones de escritura usan `@Transactional`; las lecturas `@Transactional(readOnly = true)`.
6. **Validación y errores.** Cada módulo lanza excepciones propias con `@ResponseStatus`:
   - `400` datos inválidos,
   - `404` recurso no encontrado,
   - `409` duplicado.
   El manejo global de errores queda pendiente en el módulo `common`.
7. **Nombres de DTOs.** `XCreateDTO`, `XUpdateDTO`, `XResponseDTO`.
8. **Actualizaciones parciales.** Los `UpdateDTO` aplican solo los campos no nulos.
9. **Queries con guion bajo.** Cuando una propiedad tiene `_` (`id_proveedor`), Spring Data la interpreta como ruta anidada. En esos casos se usa `@Query` con JPQL explícito.
10. **Relaciones entre módulos.** Se modelan con `@ManyToOne` a la entidad del otro módulo (por ejemplo `ProductoInsumo.insumo` → `Insumo`).

## Convenciones REST

| Acción | Método | Respuesta |
|---|---|---|
| Listar | `GET /api/...` | `200` + lista de DTOs |
| Obtener | `GET /api/.../{id}` | `200` + DTO |
| Crear | `POST /api/...` | `201` + DTO |
| Actualizar | `PUT /api/.../{id}` | `200` + DTO |
| Eliminar | `DELETE /api/.../{id}` | `204` |

Los recursos dependientes se exponen anidados: `/api/catalogo/productos/{id_producto}/insumos`.

## Autenticación y autorización

La API usa autenticación por sesión HTTP. Solo el login (`POST /api/auth/login`), Swagger y
`/error` son públicos; el resto requiere sesión por defecto. Las reglas más específicas de
`SecurityConfig` limitan usuarios, costos, reportes y operaciones administrativas a
`ADMINISTRADOR`; las anotaciones `@PreAuthorize` también se aplican mediante seguridad por método.
Las autoridades se construyen desde `Usuario.rol` como `ROLE_ADMINISTRADOR` y `ROLE_VENDEDOR`.

La cookie de sesión usa `HttpOnly` y `SameSite=Lax`. La protección CSRF permanece deshabilitada
en la configuración actual; antes de exponer la aplicación a redes no confiables debe evaluarse
una protección CSRF compatible con el flujo de sesión del frontend.

## Endpoints implementados

### Catálogo

| Método | Ruta |
|---|---|
| GET / POST | `/api/catalogo/insumos` |
| GET / PUT / DELETE | `/api/catalogo/insumos/{id_insumo}` |
| GET / POST | `/api/catalogo/productos` |
| GET / PUT / DELETE | `/api/catalogo/productos/{id_producto}` |
| GET / POST | `/api/catalogo/productos/{id_producto}/insumos` |
| PUT / DELETE | `/api/catalogo/productos/{id_producto}/insumos/{id_producto_insumo}` |

### Proveedores

| Método | Ruta |
|---|---|
| GET / POST | `/api/proveedores` |
| GET / PUT / DELETE | `/api/proveedores/{id_proveedor}` |
| GET / POST | `/api/proveedores/{id_proveedor}/insumos` |
| DELETE | `/api/proveedores/{id_proveedor}/insumos/{id_proveedor_insumo}` |

### Incidencias

Todos los endpoints requieren sesión iniciada; el usuario de alta y de resolución se toma de
la sesión (nunca del body). Al resolver se descuenta el stock de los artículos afectados con
motivo `MERMA` en la misma transacción, con rollback completo si no alcanza el saldo.

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/incidencias` | Listado paginado con filtros (`estado`, `id_tipo_incidencia`, `id_insumo`, `id_producto`, `desde`, `hasta`) |
| POST | `/api/incidencias` | Alta de una incidencia `ABIERTA` |
| GET | `/api/incidencias/{id_incidencia}` | Detalle |
| PUT | `/api/incidencias/{id_incidencia}` | Modificación (solo `ABIERTA`) |
| PUT | `/api/incidencias/{id_incidencia}/resolver` | Cierre con descuento de stock |
| DELETE | `/api/incidencias/{id_incidencia}` | Baja (solo `ABIERTA`) |
| GET / POST | `/api/incidencias/tipos` | Listado y alta de tipos |
| PUT / DELETE | `/api/incidencias/tipos/{id_tipo_incidencia}` | Modificación y baja lógica (`activo = false`) |

### Stock

Todos los endpoints requieren sesión iniciada; el usuario se toma de la sesión, nunca del body.

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/stock/insumos` | Saldos de insumos, mínimo y `stockBajoMinimo` |
| GET | `/api/stock/productos` | Saldos de productos |
| POST | `/api/stock/insumos/movimientos` | Entrada/salida de un insumo |
| POST | `/api/stock/productos/movimientos` | Entrada/salida de un producto |
| GET | `/api/stock/insumos/{id_insumo}/movimientos` | Kardex del insumo |
| GET | `/api/stock/productos/{id_producto}/movimientos` | Kardex del producto |
| GET | `/api/stock/movimientos` | Historial filtrable y paginado |

`StockService` es el único que escribe `stock_actual`. Bloquea la fila con
`PESSIMISTIC_WRITE`, aplica la entrada o salida y guarda el `Movimiento_Stock` en la misma
transacción. Una salida sin saldo suficiente devuelve `409` y no guarda nada: el stock nunca
queda negativo. El alta de catálogo con stock genera un movimiento `INICIAL` a través del mismo
servicio. La anulación de ventas (CAJA-07) revierte las salidas vinculadas a la venta con una
`ENTRADA`/`DEVOLUCION`, y la resolución de incidencias (INC-07) descuenta el stock con una
`SALIDA`/`MERMA`; el ingreso de mercadería (`CST-06`) registra `ENTRADA`/`COMPRA` vinculadas por
`id_ingreso_mercaderia` y `SALIDA`/`DEVOLUCION` compensatorias al anular.

### Caja

| Método | Ruta | Rol |
|---|---|---|
| GET | `/api/caja/actual` | autenticado |
| POST | `/api/caja/sesiones` | autenticado |
| POST | `/api/caja/sesiones/{id_sesion}/movimientos` | autenticado |
| POST | `/api/caja/sesiones/{id_sesion}/cierre` | autenticado |
| GET | `/api/caja/sesiones` | autenticado |
| GET | `/api/caja/sesiones/{id_sesion}` | autenticado |
| POST | `/api/caja/sesiones/{id_sesion}/revision` | `ADMINISTRADOR` |

Hay una sola caja compartida. La apertura toma un advisory lock transaccional de PostgreSQL
(`pg_advisory_xact_lock(7401)`) y verifica que no exista otra sesión `ABIERTA`; el cierre y la
revisión bloquean la fila con `PESSIMISTIC_WRITE`. La sesión `PENDIENTE_REVISION` ya no admite
movimientos y no impide abrir la siguiente. Los vendedores pueden abrir, egresar, cerrar y
consultar; solo el administrador revisa diferencias. Los egresos pueden referenciar un costo con
`id_costo` (CST-05); un costo con egreso asociado no se puede anular desde costos. No hay
migraciones Flyway en esta fase: el esquema se mantiene con `ddl-auto=update`.

## Frontend

- `src/services/` contiene el cliente HTTP y un servicio por módulo.
- `src/pages/` contiene una pantalla por módulo.
- Las pantallas de catálogo, proveedores, ventas, costos, caja, stock e incidencias consumen la API real.
- `/incidencias` ofrece listado con filtros, alta, detalle, edición, resolución con aviso de
  descuento y, para administradores, ABM de tipos de incidencia.
- Caja tiene `/caja` (sesión abierta o apertura), `/caja/historial` (filtros y detalle) y
  `/caja/revision` (solo administradores).
- Stock tiene `/stock/insumos` y `/stock/productos`, visibles para ambos roles: tabla de
  saldos, filtro por nombre, registro de movimientos y kardex.
- El proxy de Vite evita CORS en desarrollo. Para producción o Tomcat externo habrá que configurar CORS en el módulo `common`.

## CI

`.github/workflows/ci.yml` se ejecuta en push/PR a `develop` y `main`:

- Backend contra PostgreSQL 15 y 17 (`./mvnw verify`).
- Despliegue del WAR en Tomcat 10.1 y 11.
- Frontend con Node 22 y 26 (`npm ci && npm run build`).

Antes de abrir un PR conviene correr localmente:

```bash
cd backend && ./mvnw verify
cd frontend && npm run lint && npm run build
```

## Pendientes técnicos

- Módulo `common`: manejo global de excepciones, formato único de error y configuración de CORS.
- Módulo `usuarios`: login, roles y permisos.
- Migraciones Flyway (las dependencias ya están en el `pom.xml`, pero todavía no hay migraciones).
- Caja Fase 2: cobro (CAJA-02) y anulación con contramovimientos (CAJA-07) ya integrados en
  `VentaService`, con devolución condicional de stock a través de `StockService`.
- Caja Fase 3: corrección de cierres con auditoría (CAJA-08).
- Vínculo entre egresos de caja y costos (CST-05).
- Integración de ingresos de mercadería (`CST-06`): `/api/stock/ingresos/**` confirma cabecera y
  líneas, actualiza stock vía `StockService` y genera el costo automático de `Insumos` en una
  transacción. El descuento en ventas (`VEN-10`) y en incidencias (`INC-07`) ya está integrado; `VEN-10` registra sus `SALIDA` con
  `id_venta` para que CAJA-07 las revierta automáticamente, e `INC-07` usa `MERMA` sin
  `id_venta` para que REP-13 las cuente como descartes.
- Módulos de negocio restantes: pedidos.
