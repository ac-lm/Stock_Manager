package com.taller.gestion.venta.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@Schema(description = "Edición del precio de un producto para un tipo de cliente. "
        + "El producto y el tipo son la clave natural de la fila y no se cambian: para cambiarlos, "
        + "elimine la fila y cree otra.")
public record PrecioTipoClienteUpdateDTO(

        @Schema(description = "Nuevo precio unitario", example = "1500.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "El precio es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 2 decimales")
        BigDecimal precio
) {
}
