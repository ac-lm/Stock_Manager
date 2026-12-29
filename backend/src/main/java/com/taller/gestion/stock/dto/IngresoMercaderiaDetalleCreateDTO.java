package com.taller.gestion.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Línea de un ingreso de mercadería. Debe indicar exactamente un insumo o un producto.")
public record IngresoMercaderiaDetalleCreateDTO(

        @Schema(description = "Id del insumo; exclusivo con idProducto", nullable = true, example = "1")
        Long idInsumo,

        @Schema(description = "Id del producto; exclusivo con idInsumo", nullable = true, example = "2")
        Long idProducto,

        @Schema(description = "Cantidad recibida", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        @NotNull(message = "La cantidad es obligatoria")
        @DecimalMin(value = "0.001", message = "La cantidad debe ser mayor a cero")
        @Digits(integer = 9, fraction = 3, message = "La cantidad admite hasta 3 decimales")
        BigDecimal cantidad,

        @Schema(description = "Unidad de medida de la línea", requiredMode = Schema.RequiredMode.REQUIRED, example = "kg")
        @NotBlank(message = "La unidad de medida es obligatoria")
        @Size(max = 50, message = "La unidad de medida admite hasta 50 caracteres")
        String unidadMedida,

        @Schema(description = "Costo unitario de adquisición", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200.50")
        @NotNull(message = "El costo unitario es obligatorio")
        @DecimalMin(value = "0.01", message = "El costo unitario debe ser mayor a cero")
        @Digits(integer = 10, fraction = 2, message = "El costo unitario admite hasta 2 decimales")
        BigDecimal costoUnitario
) {
}
