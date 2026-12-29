package com.taller.gestion.caja.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Corrección de un cierre (CAJA-08): nuevos declarados por medio, "
        + "observación y motivo obligatorio. No modifica los movimientos ni el esperado.")
public record CorreccionCierreDTO(

        @Schema(description = "Declarado corregido en efectivo", example = "1850.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "El declarado en efectivo es obligatorio")
        @DecimalMin(value = "0.00", message = "El declarado en efectivo no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El declarado admite hasta 2 decimales")
        BigDecimal declaradoEfectivo,

        @Schema(description = "Neto declarado corregido por transferencia (cobros menos pagos, "
                + "puede ser negativo)", example = "0.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "El declarado por transferencia es obligatorio")
        @Digits(integer = 10, fraction = 2, message = "El declarado admite hasta 2 decimales")
        BigDecimal declaradoTransferencia,

        @Schema(description = "Observación corregida del cierre", nullable = true)
        @Size(max = 100, message = "La observación admite hasta 100 caracteres")
        String observaciones,

        @Schema(description = "Motivo de la corrección, obligatorio y auditable",
                example = "Se recountó el efectivo con el supervisor",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "El motivo de la corrección es obligatorio")
        @Size(max = 150, message = "El motivo admite hasta 150 caracteres")
        String motivo
) {
}
