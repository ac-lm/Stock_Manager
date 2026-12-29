package com.taller.gestion.venta.service;

import com.taller.gestion.catalogo.entity.Producto;
import com.taller.gestion.catalogo.service.ProductoService;
import com.taller.gestion.clientes.entity.TipoCliente;
import com.taller.gestion.common.exception.RecursoDuplicadoException;
import com.taller.gestion.common.exception.RecursoNoEncontradoException;
import com.taller.gestion.venta.dto.PrecioTipoClienteCreateDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteResponseDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteUpdateDTO;
import com.taller.gestion.venta.entity.PrecioTipoCliente;
import com.taller.gestion.venta.repository.PrecioTipoClienteRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrecioTipoClienteServiceTest {

    @Mock
    private PrecioTipoClienteRepository precioTipoClienteRepository;
    @Mock
    private ProductoService productoService;
    @InjectMocks
    private PrecioTipoClienteService service;

    private PrecioTipoCliente fila(Long id, Long id_producto, TipoCliente tipo, String precio) {
        return new PrecioTipoCliente(id, id_producto, tipo, new BigDecimal(precio));
    }

    @Test
    @DisplayName("Listar devuelve todas las filas ordenadas")
    void listar() {
        when(precioTipoClienteRepository.listarTodos()).thenReturn(List.of(
                fila(1L, 7L, TipoCliente.GRAN_CLIENTE, "1450.00"),
                fila(2L, 7L, TipoCliente.CONSUMIDOR_FINAL, "1600.00")));

        List<PrecioTipoClienteResponseDTO> resultado = service.listar();

        assertThat(resultado).hasSize(2);
        assertThat(resultado.get(0).id_precio_tipo_cliente()).isEqualTo(1L);
        assertThat(resultado.get(0).id_producto()).isEqualTo(7L);
        assertThat(resultado.get(0).tipoCliente()).isEqualTo(TipoCliente.GRAN_CLIENTE);
        assertThat(resultado.get(0).precio()).isEqualByComparingTo("1450.00");
    }

    @Test
    @DisplayName("Crear valida el producto y la unicidad, y normaliza el precio a 2 decimales")
    void crear_valido() {
        when(productoService.obtenerPorId(7L)).thenReturn(new Producto());
        when(precioTipoClienteRepository.findByIdProductoAndTipoCliente(
                7L, TipoCliente.GRAN_CLIENTE)).thenReturn(Optional.empty());
        when(precioTipoClienteRepository.save(any(PrecioTipoCliente.class)))
                .thenAnswer(inv -> {
                    PrecioTipoCliente guardada = inv.getArgument(0);
                    guardada.setId_precio_tipo_cliente(10L);
                    return guardada;
                });

        PrecioTipoClienteResponseDTO r = service.crear(new PrecioTipoClienteCreateDTO(
                7L, TipoCliente.GRAN_CLIENTE, new BigDecimal("1450.5")));

        assertThat(r.id_precio_tipo_cliente()).isEqualTo(10L);
        assertThat(r.precio()).isEqualByComparingTo("1450.50");
        ArgumentCaptor<PrecioTipoCliente> captor = ArgumentCaptor.forClass(PrecioTipoCliente.class);
        verify(precioTipoClienteRepository).save(captor.capture());
        assertThat(captor.getValue().getId_producto()).isEqualTo(7L);
        assertThat(captor.getValue().getTipoCliente()).isEqualTo(TipoCliente.GRAN_CLIENTE);
    }

    @Test
    @DisplayName("Crear con producto inexistente: falla sin consultar unicidad")
    void crear_productoInexistente() {
        when(productoService.obtenerPorId(99L))
                .thenThrow(new RecursoNoEncontradoException("Producto no encontrado"));

        assertThatThrownBy(() -> service.crear(new PrecioTipoClienteCreateDTO(
                99L, TipoCliente.GRAN_CLIENTE, new BigDecimal("10.00"))))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(precioTipoClienteRepository, never())
                .findByIdProductoAndTipoCliente(any(), any());
        verify(precioTipoClienteRepository, never()).save(any());
    }

    @Test
    @DisplayName("Crear duplicado para el mismo producto y tipo: 409")
    void crear_duplicado() {
        when(productoService.obtenerPorId(7L)).thenReturn(new Producto());
        when(precioTipoClienteRepository.findByIdProductoAndTipoCliente(
                7L, TipoCliente.GRAN_CLIENTE))
                .thenReturn(Optional.of(fila(1L, 7L, TipoCliente.GRAN_CLIENTE, "100.00")));

        assertThatThrownBy(() -> service.crear(new PrecioTipoClienteCreateDTO(
                7L, TipoCliente.GRAN_CLIENTE, new BigDecimal("200.00"))))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessageContaining("Ya existe un precio");
        verify(precioTipoClienteRepository, never()).save(any());
    }

    @Test
    @DisplayName("Actualizar cambia solo el precio de la fila")
    void actualizar() {
        PrecioTipoCliente existente = fila(1L, 7L, TipoCliente.GRAN_CLIENTE, "1450.00");
        when(precioTipoClienteRepository.findById(1L)).thenReturn(Optional.of(existente));

        PrecioTipoClienteResponseDTO r = service.actualizar(1L,
                new PrecioTipoClienteUpdateDTO(new BigDecimal("1500.5")));

        assertThat(r.precio()).isEqualByComparingTo("1500.50");
        assertThat(existente.getId_producto()).isEqualTo(7L);
        assertThat(existente.getTipoCliente()).isEqualTo(TipoCliente.GRAN_CLIENTE);
    }

    @Test
    @DisplayName("Actualizar inexistente: 404")
    void actualizar_inexistente() {
        when(precioTipoClienteRepository.findById(50L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.actualizar(50L,
                new PrecioTipoClienteUpdateDTO(new BigDecimal("10.00"))))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    @DisplayName("Eliminar borra la fila y falla con 404 si no existe")
    void eliminar() {
        PrecioTipoCliente existente = fila(1L, 7L, TipoCliente.GRAN_CLIENTE, "1450.00");
        when(precioTipoClienteRepository.findById(1L)).thenReturn(Optional.of(existente));

        service.eliminar(1L);
        verify(precioTipoClienteRepository).delete(existente);

        when(precioTipoClienteRepository.findById(50L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.eliminar(50L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
