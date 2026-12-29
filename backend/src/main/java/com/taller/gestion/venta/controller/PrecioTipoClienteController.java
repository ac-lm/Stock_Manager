package com.taller.gestion.venta.controller;

import com.taller.gestion.common.exception.ErrorResponse;
import com.taller.gestion.venta.dto.PrecioTipoClienteCreateDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteResponseDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteUpdateDTO;
import com.taller.gestion.venta.service.PrecioTipoClienteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ventas/precios-tipo-cliente")
@RequiredArgsConstructor
@Tag(name = "Lista de precios por tipo de cliente", description = "Alta, edición, baja y consulta "
        + "de los precios de productos por tipo de cliente (VEN-02). Consultable por cualquier "
        + "usuario autenticado; solo un administrador puede mantenerlos. Si no hay fila para un "
        + "producto y tipo, la venta usa Producto.precio como precio de catálogo.")
public class PrecioTipoClienteController {

    private final PrecioTipoClienteService precioTipoClienteService;

    @GetMapping
    @Operation(summary = "Listar precios por tipo de cliente",
            description = "Ordenados por id_producto y tipo_cliente.")
    public List<PrecioTipoClienteResponseDTO> listar() {
        return precioTipoClienteService.listar();
    }

    @PostMapping
    @Operation(summary = "Crear un precio por tipo de cliente",
            description = "Exige que el producto exista y que no haya otro precio para la misma "
                    + "combinación de producto y tipo de cliente.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Precio creado",
                    content = @Content(schema = @Schema(implementation = PrecioTipoClienteResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Datos inválidos"),
            @ApiResponse(responseCode = "403", description = "El usuario no es administrador",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Producto no encontrado"),
            @ApiResponse(responseCode = "409", description = "Ya existe un precio para ese producto y tipo")
    })
    public ResponseEntity<PrecioTipoClienteResponseDTO> crear(
            @Valid @RequestBody PrecioTipoClienteCreateDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(precioTipoClienteService.crear(dto));
    }

    @PutMapping("/{id_precio_tipo_cliente}")
    @Operation(summary = "Editar el precio de una fila",
            description = "El producto y el tipo de cliente son la clave natural y no se modifican.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Precio actualizado"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos"),
            @ApiResponse(responseCode = "403", description = "El usuario no es administrador"),
            @ApiResponse(responseCode = "404", description = "Precio no encontrado")
    })
    public PrecioTipoClienteResponseDTO actualizar(
            @Parameter(description = "Id del precio por tipo de cliente", example = "12")
            @PathVariable Long id_precio_tipo_cliente,
            @Valid @RequestBody PrecioTipoClienteUpdateDTO dto) {
        return precioTipoClienteService.actualizar(id_precio_tipo_cliente, dto);
    }

    @DeleteMapping("/{id_precio_tipo_cliente}")
    @Operation(summary = "Eliminar un precio por tipo de cliente",
            description = "Al no haber fila, las ventas de ese tipo vuelven a Producto.precio.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Precio eliminado"),
            @ApiResponse(responseCode = "403", description = "El usuario no es administrador"),
            @ApiResponse(responseCode = "404", description = "Precio no encontrado")
    })
    public ResponseEntity<Void> eliminar(
            @Parameter(description = "Id del precio por tipo de cliente", example = "12")
            @PathVariable Long id_precio_tipo_cliente) {
        precioTipoClienteService.eliminar(id_precio_tipo_cliente);
        return ResponseEntity.noContent().build();
    }
}
