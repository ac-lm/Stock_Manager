package com.taller.gestion.venta.service;

import com.taller.gestion.catalogo.service.ProductoService;
import com.taller.gestion.clientes.entity.TipoCliente;
import com.taller.gestion.common.exception.RecursoDuplicadoException;
import com.taller.gestion.common.exception.RecursoNoEncontradoException;
import com.taller.gestion.venta.dto.PrecioTipoClienteCreateDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteResponseDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteUpdateDTO;
import com.taller.gestion.venta.entity.PrecioTipoCliente;
import com.taller.gestion.venta.repository.PrecioTipoClienteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Mantenimiento de la lista de precios por tipo de cliente (VEN-02). La resolución del precio
 * al vender sigue en {@link VentaService}, con fallback a {@code Producto.precio} cuando no hay
 * fila para el producto y el tipo de cliente.
 */
@Service
@RequiredArgsConstructor
public class PrecioTipoClienteService {

    private final PrecioTipoClienteRepository precioTipoClienteRepository;
    private final ProductoService productoService;

    @Transactional(readOnly = true)
    public List<PrecioTipoClienteResponseDTO> listar() {
        return precioTipoClienteRepository.listarTodos().stream()
                .map(this::mapearAResponse)
                .toList();
    }

    @Transactional
    public PrecioTipoClienteResponseDTO crear(PrecioTipoClienteCreateDTO dto) {
        productoService.obtenerPorId(dto.id_producto());
        validarUnicidad(dto.id_producto(), dto.tipoCliente());

        PrecioTipoCliente precio = new PrecioTipoCliente();
        precio.setId_producto(dto.id_producto());
        precio.setTipoCliente(dto.tipoCliente());
        precio.setPrecio(normalizar(dto.precio()));
        return mapearAResponse(precioTipoClienteRepository.save(precio));
    }

    @Transactional
    public PrecioTipoClienteResponseDTO actualizar(Long id_precio_tipo_cliente,
                                                   PrecioTipoClienteUpdateDTO dto) {
        PrecioTipoCliente precio = obtenerEditable(id_precio_tipo_cliente);
        precio.setPrecio(normalizar(dto.precio()));
        return mapearAResponse(precio);
    }

    @Transactional
    public void eliminar(Long id_precio_tipo_cliente) {
        precioTipoClienteRepository.delete(obtenerEditable(id_precio_tipo_cliente));
    }

    private PrecioTipoCliente obtenerEditable(Long id_precio_tipo_cliente) {
        return precioTipoClienteRepository.findById(id_precio_tipo_cliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Precio por tipo de cliente no encontrado con ID: " + id_precio_tipo_cliente));
    }

    private void validarUnicidad(Long id_producto, TipoCliente tipoCliente) {
        if (precioTipoClienteRepository.findByIdProductoAndTipoCliente(id_producto, tipoCliente)
                .isPresent()) {
            throw new RecursoDuplicadoException(
                    "Ya existe un precio para ese producto y tipo de cliente");
        }
    }

    private BigDecimal normalizar(BigDecimal precio) {
        return precio.setScale(2, RoundingMode.HALF_UP);
    }

    private PrecioTipoClienteResponseDTO mapearAResponse(PrecioTipoCliente p) {
        return new PrecioTipoClienteResponseDTO(p.getId_precio_tipo_cliente(), p.getId_producto(),
                p.getTipoCliente(), p.getPrecio());
    }
}
