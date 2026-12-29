# CST-06. Costo automático desde el ingreso de mercadería

| Campo | Valor |
|---|---|
| Estado | ✅ Hecho (pendiente reflejar el diseño cabecera/detalle en el export de Vertabelo) |
| Bloqueado por | — (`CST-01` y el módulo de ingresos de mercadería están implementados) |
| Bloquea | — |
| Etiquetas | `costos`, `stock`, `backend`, `frontend` |

**Historia:** como administrador, quiero que al ingresar mercadería de un proveedor se registre
automáticamente un costo de tipo Insumos por el subtotal de las líneas de insumo, para no cargar
el mismo gasto dos veces.

## Alcance implementado

- Módulo de ingresos de mercadería (`Ingreso_Mercaderia` cabecera +
  `Ingreso_Mercaderia_Detalle` líneas) con API `/api/stock/ingresos/**` y pantalla
  `/stock/ingresos`, ambos solo para `ADMINISTRADOR`.
- `StockService` sigue siendo el único escritor de `stock_actual`: por cada línea genera un
  movimiento `ENTRADA`/`COMPRA` vinculado por `id_ingreso_mercaderia`, en la misma transacción.
  Los endpoints manuales `/api/stock/*/movimientos` rechazan `motivo=COMPRA` (`400`) para evitar
  bypass del ingreso.
- Generación del `Costo` de tipo reservado `Insumos` **solo si hay líneas de insumo**, por el
  total de esas líneas (`cantidad * costo_unitario`); sin insumos no se crea costo.
- `fechaPago` **nula** en el costo automático; `periodo_mes`/`periodo_anio` se derivan de
  `fecha_recepcion`. Los DTOs manuales (`CostoCreateDTO`, `CostoUpdateDTO`) siguen exigiendo
  `fechaPago`.
- Idempotencia por `Idempotency-Key` (obligatoria en `POST`, UUID generado por el frontend):
  misma clave + mismo contenido devuelve `200` con el ingreso existente sin afectar stock ni
  costos; misma clave + contenido distinto devuelve `409`. La clave queda consumida tras anular
  y `nro_comprobante` puede ser nulo. El vínculo `Costo.id_ingreso_mercaderia` es único.
- Bloqueo de edición y anulación manual del costo generado (`409`); se anula anulando el ingreso,
  que revierte el stock con movimientos compensatorios (`SALIDA`/`DEVOLUCION`) y anula el costo
  en una sola transacción. Si la reversión deja saldo negativo, falla con `409` y no anula nada.

## Criterios de aceptación

- [x] Al confirmar un ingreso con insumos se crea un `Costo` con tipo Insumos, monto igual al
      subtotal de las líneas de insumo y período derivado de `fecha_recepcion`.
- [x] El costo generado guarda `id_ingreso_mercaderia` (único) y se expone como `id_costo` en
      la respuesta del ingreso y como `id_ingreso_mercaderia` / `generadoPorIngreso` en la API de
      costos.
- [x] El costo generado usa el usuario de la sesión como usuario de alta.
- [x] Un costo generado por ingreso no se puede editar a mano (409).
- [x] Un costo generado por ingreso no se puede anular a mano (409); se anula anulando el ingreso.
- [x] El tipo Insumos se crea como `reservado` y no se puede usar para cargas manuales.
- [x] Hay tests de integración que cubren creación, comprobante nulo, idempotencia por
      `Idempotency-Key` (replay, conflicto por contenido distinto, clave consumida tras anular),
      bloqueo de edición/anulación, anulación trazable y rollback completo ante fallas de
      movimiento, stock o costo.

## Decisiones confirmadas

1. **Módulo de ingreso de mercadería (opción 1).** Cabecera + detalle confirmados por Mayra; la
   captura de Vertabelo mostraba una tabla única por artículo, discrepancia documentada en
   [`../../modelo-datos.md`](../../modelo-datos.md) y [`../../db/README.md`](../../db/README.md).
2. **Permisos:** carga, consulta y anulación de ingresos solo para `ADMINISTRADOR`.
3. **Comprobante e idempotencia:** `nro_comprobante` texto (`varchar(50)`), admite letras, ceros
   iniciales y `NULL`. La identidad del envío es la cabecera `Idempotency-Key` persistida en
   `Ingreso_Mercaderia.clave_idempotencia` (única, también sobre ingresos anulados), **no un hash
   del contenido**. El frontend genera un UUID nuevo para cada ingreso intencional y lo reutiliza
   en los reintentos de ese envío; para corregir o crear otro ingreso usa una clave nueva.
   Reintento con misma clave y mismo contenido → `200` con el ingreso ya creado (sin duplicar
   stock ni costos, incluso si fue anulado); misma clave con contenido distinto → `409`.
   Con clave distinta, un `(id_proveedor, nro_comprobante)` no nulo repetido mientras haya un
   ingreso activo sigue devolviendo `409`.
4. **Líneas:** exactamente un insumo o un producto por línea; mismo artículo al mismo
   `costo_unitario` se consolida, a costo distinto se conservan separados. La unidad debe
   coincidir con la del catálogo.
5. **Esquema y despliegue:** no se agregó Flyway/Liquibase ni `ALTER TABLE` automático al iniciar.
   Para bases existentes aplicar manualmente **antes de desplegar** (el de `Costo.fecha_pago` ya
   fue ejecutado por Mayra; **no ejecutar el nuevo SQL desde la aplicación ni contra su base**):

   ```sql
   ALTER TABLE "Costo" ALTER COLUMN "fecha_pago" DROP NOT NULL;

   ALTER TABLE "Ingreso_Mercaderia" ADD COLUMN "clave_idempotencia" varchar(100);
   UPDATE "Ingreso_Mercaderia"
   SET "clave_idempotencia" = 'legacy-ingreso-' || "id_ingreso"
   WHERE "clave_idempotencia" IS NULL;
   ALTER TABLE "Ingreso_Mercaderia"
     ALTER COLUMN "clave_idempotencia" SET NOT NULL,
     ADD CONSTRAINT "uk_ingreso_mercaderia_clave_idempotencia" UNIQUE ("clave_idempotencia");
   ```

   Ver [`../../db/README.md`](../../db/README.md). Los entornos nuevos quedan correctamente
   modelados desde JPA. Los reportes de Costos ya usan `periodo_anio`/`periodo_mes` y excluyen
   anulados, por lo que no requieren cambios.

## Opciones evaluadas (27/11/2026)

1. **Módulo de ingreso de mercadería (elegida).** Alta y confirmación de ingresos de proveedor con
   entidad y API propias; al confirmarse se genera el `Costo` de tipo Insumos y se guarda
   `id_ingreso_mercaderia`. Permite anular el ingreso y, junto con él, el costo generado.
2. **Reutilizar `Movimiento_Stock` (`ENTRADA`/`COMPRA`).** Sin módulo nuevo: disparar el costo desde
   el movimiento de stock existente. Descartada porque el movimiento guarda cantidades, pero no
   monto, proveedor ni una unidad de ingreso anulable, así que no se puede reconstruir el total ni
   revertir el costo.
3. **Puente solo en Costos con un endpoint propio, sin tocar Stock.** Descartada porque el origen
   queda fuera del módulo que realmente mueve el stock.

## Respuestas a las decisiones abiertas del cuestionario 04

Las respuestas vigentes son las de [`04-costos-res.md`](04-costos-res.md): Q7 (costo unitario por
ingreso) se materializa en `Ingreso_Mercaderia_Detalle.costo_unitario` y Q8 (solo
administradores) se aplica en `SecurityConfig` y en la UI. Sueldos (Q6) sigue siendo un gasto
manual por período y no amplía el alcance de este módulo.

## Notas

- La entidad `Costo` ya tenía `id_ingreso_mercaderia` único y `CostoService` ya rechazaba editar
  o anular costos con ese vínculo; se agregó la generación automática y la anulación vinculada.
- El tipo reservado **Insumos** se crea automáticamente al arrancar (ver `CST-01`).
- No se implementó producción ni costo de productos elaborados, ni tabla/módulo de salidas de
  mercadería.
