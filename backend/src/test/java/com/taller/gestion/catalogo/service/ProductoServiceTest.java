package com.taller.gestion.catalogo.service;

import com.taller.gestion.catalogo.dto.ProductoCreateDTO;
import com.taller.gestion.catalogo.dto.ProductoResponseDTO;
import com.taller.gestion.catalogo.dto.ProductoUpdateDTO;
import com.taller.gestion.catalogo.entity.Producto;
import com.taller.gestion.catalogo.repository.ProductoRepository;
import com.taller.gestion.common.exception.DatosInvalidosException;
import com.taller.gestion.stock.service.StockService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductoServiceTest {

    @Mock
    private ProductoRepository productoRepository;
    @Mock
    private StockService stockService;
    @InjectMocks
    private ProductoService service;

    private Producto producto(String unidadVenta, String stockMinimo) {
        Producto p = new Producto();
        p.setId_producto(3L);
        p.setNombre("Torta");
        p.setPrecio(new BigDecimal("1500.00"));
        p.setStockActual(new BigDecimal("10.000"));
        p.setCategoria("Repostería");
        p.setUnidadVenta(unidadVenta);
        p.setStockMinimo(stockMinimo != null ? new BigDecimal(stockMinimo) : null);
        return p;
    }

    @Test
    @DisplayName("Crear guarda unidadVenta y stockMinimo y los devuelve en la respuesta")
    void crear_conUnidadYMinimo() {
        when(productoRepository.save(any(Producto.class))).thenAnswer(inv -> {
            Producto guardado = inv.getArgument(0);
            guardado.setId_producto(3L);
            return guardado;
        });

        ProductoResponseDTO r = service.crearProducto(new ProductoCreateDTO(
                "Torta", new BigDecimal("1500.00"), BigDecimal.ZERO, "Repostería",
                "  kg  ", new BigDecimal("2.500")));

        assertThat(r.unidadVenta()).isEqualTo("kg");
        assertThat(r.stockMinimo()).isEqualByComparingTo("2.500");
        ArgumentCaptor<Producto> captor = ArgumentCaptor.forClass(Producto.class);
        verify(productoRepository).save(captor.capture());
        assertThat(captor.getValue().getUnidadVenta()).isEqualTo("kg");
        assertThat(captor.getValue().getStockMinimo()).isEqualByComparingTo("2.500");
    }

    @Test
    @DisplayName("Crear sin unidad ni mínimo: ambos quedan nulos")
    void crear_sinUnidadNiMinimo() {
        when(productoRepository.save(any(Producto.class))).thenAnswer(inv -> {
            Producto guardado = inv.getArgument(0);
            guardado.setId_producto(3L);
            return guardado;
        });

        ProductoResponseDTO r = service.crearProducto(new ProductoCreateDTO(
                "Torta", new BigDecimal("1500.00"), BigDecimal.ZERO, "Repostería"));

        assertThat(r.unidadVenta()).isNull();
        assertThat(r.stockMinimo()).isNull();
        verify(stockService, never()).registrarMovimiento(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Crear con stock mínimo negativo o unidad demasiado larga: falla")
    void crear_validaciones() {
        assertThatThrownBy(() -> service.crearProducto(new ProductoCreateDTO(
                "Torta", BigDecimal.TEN, BigDecimal.ZERO, "Repostería", "kg",
                new BigDecimal("-0.001"))))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("stock mínimo");
        assertThatThrownBy(() -> service.crearProducto(new ProductoCreateDTO(
                "Torta", BigDecimal.TEN, BigDecimal.ZERO, "Repostería", "x".repeat(51), null)))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("unidad de venta");
        verify(productoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Actualizar reemplaza unidadVenta y stockMinimo, y permite limpiarlos con null")
    void actualizar() {
        Producto existente = producto("unidades", "5.000");
        when(productoRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(productoRepository.save(any(Producto.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductoResponseDTO r = service.actualizarProducto(3L,
                new ProductoUpdateDTO(null, null, null, "kg", new BigDecimal("2.250")));
        assertThat(r.unidadVenta()).isEqualTo("kg");
        assertThat(r.stockMinimo()).isEqualByComparingTo("2.250");

        ProductoResponseDTO limpia = service.actualizarProducto(3L,
                new ProductoUpdateDTO(null, null, null, "   ", null));
        assertThat(limpia.unidadVenta()).isNull();
        assertThat(limpia.stockMinimo()).isNull();
    }

    @Test
    @DisplayName("Listar y obtener exponen unidadVenta y stockMinimo")
    void consultas() {
        Producto p = producto("kg", "2.500");
        when(productoRepository.findAllByOrderByNombreAsc()).thenReturn(java.util.List.of(p));
        when(productoRepository.findById(3L)).thenReturn(Optional.of(p));

        assertThat(service.listarProductos().get(0).unidadVenta()).isEqualTo("kg");
        assertThat(service.listarProductos().get(0).stockMinimo()).isEqualByComparingTo("2.500");
        assertThat(service.obtenerProducto(3L).unidadVenta()).isEqualTo("kg");
    }
}
