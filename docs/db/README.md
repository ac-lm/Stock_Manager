# Modelo de base de datos

El modelo relacional del proyecto se diseña en [Vertabelo](https://www.vertabelo.com/) y ese
diseño es la **fuente de verdad** de la base de datos.

## Qué guardar en esta carpeta

El XML exportado por Vertabelo debe versionarse acá con el nombre `modelo-vertabelo.xml`:

```
docs/db/
├── README.md              (este archivo)
└── modelo-vertabelo.xml   (export de Vertabelo)
```

Para exportarlo:

1. Abrir el modelo en Vertabelo.
2. Menú **File → Export → XML**.
3. Guardar el archivo como `docs/db/modelo-vertabelo.xml`.

## Reglas

- Cualquier cambio de tablas, columnas, tipos o claves debe hacerse **primero en Vertabelo** y
  después en las entidades JPA del backend.
- Al cambiar el modelo, exportar el XML de nuevo y commitearlo junto con los cambios de código.
- No editar el XML a mano: se regenera desde Vertabelo.
- Los nombres de tablas y columnas del XML son los que se usan en `@Table` y `@Column`.

## Situación actual

El XML todavía **no está versionado** en esta carpeta. Mientras tanto, el detalle de las tablas
implementadas está en [`../modelo-datos.md`](../modelo-datos.md).

> Pendiente: agregar `modelo-vertabelo.xml` con el export completo y reflejar el diseño
> cabecera/detalle de `Ingreso_Mercaderia` descrito abajo.

## Cambio manual de esquema para bases existentes (ingreso de mercadería / CST-06)

El proyecto **no usa Flyway ni Liquibase** y la aplicación **no ejecuta `ALTER TABLE` al
arrancar**. Los entornos nuevos se modelan desde las entidades JPA
(`spring.jpa.hibernate.ddl-auto=update`, o `create-drop` en tests).

Para costos automáticos generados por ingresos de mercadería, `Costo.fecha_pago` pasó a ser
nullable (el período se calcula desde `Ingreso_Mercaderia.fecha_recepcion`; los DTOs manuales
siguen exigiendo `fechaPago`). En una base **ya existente**, aplicar manualmente **antes de
desplegar** esta funcionalidad:

```sql
ALTER TABLE "Costo" ALTER COLUMN "fecha_pago" DROP NOT NULL;
```

No ejecutar este `ALTER` automáticamente ni contra bases existentes sin autorización explícita
(ya fue aplicado manualmente en la base de Mayra).

Para la idempotencia de `POST /api/stock/ingresos`, `Ingreso_Mercaderia` incorpora la columna
única `clave_idempotencia` (`varchar(100)`, not null), alimentada desde la cabecera
`Idempotency-Key`. En una base **ya existente**, aplicar manualmente **antes de desplegar**:

```sql
-- 1) Columna nueva, nullable temporariamente para poder completar los ingresos preexistentes.
ALTER TABLE "Ingreso_Mercaderia" ADD COLUMN "clave_idempotencia" varchar(100);

-- 2) Clave única para los ingresos ya cargados (no colisiona con los UUID generados por el frontend).
UPDATE "Ingreso_Mercaderia"
SET "clave_idempotencia" = 'legacy-ingreso-' || "id_ingreso"
WHERE "clave_idempotencia" IS NULL;

-- 3) Not null + restricción única, también sobre ingresos anulados.
ALTER TABLE "Ingreso_Mercaderia"
  ALTER COLUMN "clave_idempotencia" SET NOT NULL,
  ADD CONSTRAINT "uk_ingreso_mercaderia_clave_idempotencia" UNIQUE ("clave_idempotencia");
```

Ejecutar este bloque una sola vez; si el esquema se creó sin comillas (nombres en minúsculas),
quitar las comillas del nombre de la tabla. No ejecutar este SQL desde la aplicación ni contra
bases existentes sin autorización explícita; los entornos nuevos lo modelan desde JPA.

### Discrepancia pendiente con la captura de Vertabelo

La captura compartida del modelo de `Ingreso_Mercaderia` mostraba una tabla única con
`id_ingreso`, `id_proveedor`, `fecha`, `nro_comprobante`, `id_usuario`, `id_insumo`,
`id_producto`, `cantidad`, `unidad_medida`, `costo_unitario` y `observaciones` (una fila por
artículo). La implementación usa **cabecera + detalle**:

- `Ingreso_Mercaderia` (`id_ingreso`, `id_proveedor`, `fecha_recepcion`, `nro_comprobante`,
  `clave_idempotencia`, `id_usuario`, `observaciones` y campos de anulación).
- `Ingreso_Mercaderia_Detalle` (`id_detalle_ingreso`, `id_ingreso`, `id_insumo`, `id_producto`,
  `cantidad`, `unidad_medida`, `costo_unitario`).

Motivo: un comprobante puede traer varios artículos y tanto `Movimiento_Stock` como `Costo`
vinculan sus filas a una única cabecera mediante `id_ingreso_mercaderia`. Ver
[`../modelo-datos.md`](../modelo-datos.md#ingreso_mercaderia-módulo-stock).
