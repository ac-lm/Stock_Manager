package com.taller.gestion.venta.dto;

import com.taller.gestion.clientes.entity.TipoCliente;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Precio de un producto para un tipo de cliente")
public record PrecioTipoClienteResponseDTO(

        @Schema(description = "Id del precio", example = "12") Long id_precio_tipo_cliente,
        @Schema(description = "Id del producto", example = "7") Long id_producto,
        @Schema(description = "Tipo de cliente", example = "GRAN_CLIENTE") TipoCliente tipoCliente,
        @Schema(description = "Precio unitario", example = "1450.00") BigDecimal precio
) {
}
