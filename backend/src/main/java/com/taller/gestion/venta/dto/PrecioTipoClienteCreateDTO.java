package com.taller.gestion.venta.dto;

import com.taller.gestion.clientes.entity.TipoCliente;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@Schema(description = "Alta de un precio por producto y tipo de cliente")
public record PrecioTipoClienteCreateDTO(

        @Schema(description = "Id del producto", example = "7",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "El id del producto es obligatorio")
        Long id_producto,

        @Schema(description = "Tipo de cliente al que aplica el precio", example = "GRAN_CLIENTE",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "El tipo de cliente es obligatorio")
        TipoCliente tipoCliente,

        @Schema(description = "Precio unitario para ese tipo de cliente", example = "1450.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "El precio es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 2 decimales")
        BigDecimal precio
) {
}
