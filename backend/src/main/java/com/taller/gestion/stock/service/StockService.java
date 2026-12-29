package com.taller.gestion.stock.service;

import com.taller.gestion.catalogo.entity.Insumo;
import com.taller.gestion.catalogo.entity.Producto;
import com.taller.gestion.catalogo.repository.InsumoRepository;
import com.taller.gestion.catalogo.repository.ProductoRepository;
import com.taller.gestion.common.exception.DatosInvalidosException;
import com.taller.gestion.common.exception.OperacionNoPermitidaException;
import com.taller.gestion.common.exception.RecursoNoEncontradoException;
import com.taller.gestion.stock.dto.MovimientoStockResponseDTO;
import com.taller.gestion.stock.dto.StockInsumoResponseDTO;
import com.taller.gestion.stock.dto.StockProductoResponseDTO;
import com.taller.gestion.stock.entity.MotivoMovimientoStock;
import com.taller.gestion.stock.entity.MovimientoStock;
import com.taller.gestion.stock.entity.TipoMovimientoStock;
import com.taller.gestion.stock.repository.MovimientoStockRepository;
import com.taller.gestion.usuario.entity.Usuario;
import com.taller.gestion.usuario.service.UsuarioService;
import com.taller.gestion.venta.entity.Venta;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Único punto por el que se modifica {@code stock_actual}. El movimiento y el cambio de saldo
 * se guardan en la misma transacción y la fila del ítem se bloquea con {@code PESSIMISTIC_WRITE}
 * para evitar condiciones de carrera.
 */
@Service
@RequiredArgsConstructor
public class StockService {

    private final MovimientoStockRepository movimientoStockRepository;
    private final ProductoRepository productoRepository;
    private final InsumoRepository insumoRepository;
    private final UsuarioService usuarioService;

    @Transactional(readOnly = true)
    public List<StockInsumoResponseDTO> listarInsumos() {
        return insumoRepository.findAllByOrderByNombreAsc().stream()
                .map(this::mapearInsumo)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StockProductoResponseDTO> listarProductos() {
        return productoRepository.findAllByOrderByNombreAsc().stream()
                .map(this::mapearProducto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MovimientoStockResponseDTO> kardexInsumo(Long id_insumo) {
        if (!insumoRepository.existsById(id_insumo)) {
            throw new RecursoNoEncontradoException("Insumo no encontrado con ID: " + id_insumo);
        }
        return movimientoStockRepository.listarPorInsumo(id_insumo).stream()
                .map(this::mapearMovimiento)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MovimientoStockResponseDTO> kardexProducto(Long id_producto) {
        if (!productoRepository.existsById(id_producto)) {
            throw new RecursoNoEncontradoException("Producto no encontrado con ID: " + id_producto);
        }
        return movimientoStockRepository.listarPorProducto(id_producto).stream()
                .map(this::mapearMovimiento)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<MovimientoStockResponseDTO> historial(
            TipoMovimientoStock tipo,
            MotivoMovimientoStock motivo,
            Long id_producto,
            Long id_insumo,
            Long id_usuario,
            LocalDateTime desde,
            LocalDateTime hasta,
            Pageable pageable) {
        return movimientoStockRepository.listar(
                        tipo, motivo, id_producto, id_insumo, id_usuario, desde, hasta, pageable)
                .map(this::mapearMovimiento);
    }

    /**
     * Registra un movimiento y actualiza el saldo. Es el único método que escribe
     * {@code stock_actual}. Lanzar la excepción antes de guardar hace que la transacción
     * haga rollback de todo, incluido el movimiento.
     */
    @Transactional
    public MovimientoStockResponseDTO registrarMovimiento(
            Long id_producto,
            Long id_insumo,
            TipoMovimientoStock tipo,
            MotivoMovimientoStock motivo,
            BigDecimal cantidad,
            String observaciones) {
        return registrarMovimiento(
                id_producto, id_insumo, tipo, motivo, cantidad, observaciones, null, null);
    }

    /** Igual que el método público, pero permite vincular el movimiento con una venta. */
    private MovimientoStockResponseDTO registrarMovimiento(
            Long id_producto,
            Long id_insumo,
            TipoMovimientoStock tipo,
            MotivoMovimientoStock motivo,
            BigDecimal cantidad,
            String observaciones,
            Venta venta) {
        return registrarMovimiento(id_producto, id_insumo, tipo, motivo, cantidad, observaciones, venta, null);
    }

    /** Registra un movimiento vinculado a una venta o a un ingreso de mercadería. */
    private MovimientoStockResponseDTO registrarMovimiento(
            Long id_producto,
            Long id_insumo,
            TipoMovimientoStock tipo,
            MotivoMovimientoStock motivo,
            BigDecimal cantidad,
            String observaciones,
            Venta venta,
            Long idIngresoMercaderia) {

        if (tipo == null) {
            throw new DatosInvalidosException("El tipo de movimiento es obligatorio");
        }
        if (motivo == null) {
            throw new DatosInvalidosException("El motivo del movimiento es obligatorio");
        }
        if (cantidad == null || cantidad.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DatosInvalidosException("La cantidad debe ser mayor a cero");
        }
        if ((id_producto == null) == (id_insumo == null)) {
            throw new DatosInvalidosException(
                    "El movimiento debe indicar exactamente un producto o un insumo");
        }

        Usuario usuario = usuarioService.obtenerAutenticado();

        MovimientoStock movimiento = new MovimientoStock();
        movimiento.setTipo(tipo);
        movimiento.setMotivo(motivo);
        movimiento.setCantidad(cantidad);
        movimiento.setUsuario(usuario);
        movimiento.setFechaHora(LocalDateTime.now());
        movimiento.setObservaciones(
                observaciones == null || observaciones.isBlank() ? null : observaciones.trim());
        movimiento.setVenta(venta);
        movimiento.setId_ingreso_mercaderia(idIngresoMercaderia);

        if (id_producto != null) {
            Producto producto = productoRepository.findByIdParaActualizar(id_producto)
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Producto no encontrado con ID: " + id_producto));
            BigDecimal saldo = saldoNoNulo(producto.getStockActual());
            producto.setStockActual(aplicarMovimiento(saldo, cantidad, tipo, "producto"));
            movimiento.setProducto(producto);
        } else {
            Insumo insumo = insumoRepository.findByIdParaActualizar(id_insumo)
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Insumo no encontrado con ID: " + id_insumo));
            BigDecimal saldo = saldoNoNulo(insumo.getStockActual());
            insumo.setStockActual(aplicarMovimiento(saldo, cantidad, tipo, "insumo"));
            movimiento.setInsumo(insumo);
        }

        return mapearMovimiento(movimientoStockRepository.save(movimiento));
    }

    /**
     * VEN-10: descuenta el producto de una venta ya guardada y vincula la salida con esa venta
     * mediante {@code id_venta}, para que CAJA-07 pueda revertirla al anular. El motivo de
     * auditoría es {@code AJUSTE}: el discriminador de salida por venta es la FK, no el motivo.
     */
    public MovimientoStockResponseDTO descontarProductoDeVenta(
            Venta venta, Long id_producto, BigDecimal cantidad) {
        if (venta == null || venta.getId_venta() == null) {
            throw new DatosInvalidosException(
                    "La venta debe estar guardada antes de descontar stock");
        }
        return registrarMovimiento(
                id_producto, null, TipoMovimientoStock.SALIDA,
                MotivoMovimientoStock.AJUSTE, cantidad,
                "Salida por venta #" + venta.getId_venta(), venta);
    }

    /**
     * CAJA-07: revierte las salidas que la venta haya generado. Si la venta no registró salidas
     * con {@code id_venta}, no se guarda ningún movimiento: la anulación no crea mercadería
     * de la nada.
     */
    @Transactional
    public void devolverStockDeVenta(Long id_venta, String motivo) {
        List<MovimientoStock> salidas = movimientoStockRepository.listarPorVentaYTipo(
                id_venta, TipoMovimientoStock.SALIDA);

        String texto = motivo == null || motivo.isBlank() ? null : motivo.trim();
        for (MovimientoStock salida : salidas) {
            registrarMovimiento(
                    salida.getProducto() != null ? salida.getProducto().getId_producto() : null,
                    salida.getInsumo() != null ? salida.getInsumo().getId_insumo() : null,
                    TipoMovimientoStock.ENTRADA,
                    MotivoMovimientoStock.DEVOLUCION,
                    salida.getCantidad(),
                    "Devolución por anulación de la venta #" + id_venta
                            + (texto == null ? "" : ": " + texto),
                    salida.getVenta());
        }
    }

    /**
     * Registra una entrada de mercadería confirmada. Se usa desde el flujo de ingreso: una línea
     * genera un movimiento COMPRA vinculado a la cabecera del ingreso.
     */
    @Transactional
    public MovimientoStockResponseDTO ingresarPorIngresoMercaderia(
            Long idIngresoMercaderia,
            Long id_producto,
            Long id_insumo,
            BigDecimal cantidad,
            String observaciones) {
        if (idIngresoMercaderia == null) {
            throw new DatosInvalidosException("El ingreso de mercadería es obligatorio");
        }
        return registrarMovimiento(
                id_producto, id_insumo,
                TipoMovimientoStock.ENTRADA,
                MotivoMovimientoStock.COMPRA,
                cantidad,
                observaciones,
                null,
                idIngresoMercaderia);
    }

    /**
     * Revierte las entradas generadas por un ingreso confirmado. Si no hay movimientos vinculados,
     * no hace nada. Si la reversión dejaría stock negativo, falla y hace rollback completo.
     */
    @Transactional
    public void revertirStockDeIngreso(Long idIngresoMercaderia, String motivo) {
        if (idIngresoMercaderia == null) {
            throw new DatosInvalidosException("El ingreso de mercadería es obligatorio");
        }
        List<MovimientoStock> entradas = movimientoStockRepository.listarPorIngresoYTipo(
                idIngresoMercaderia, TipoMovimientoStock.ENTRADA);

        String texto = motivo == null || motivo.isBlank() ? null : motivo.trim();
        for (MovimientoStock entrada : entradas) {
            registrarMovimiento(
                    entrada.getProducto() != null ? entrada.getProducto().getId_producto() : null,
                    entrada.getInsumo() != null ? entrada.getInsumo().getId_insumo() : null,
                    TipoMovimientoStock.SALIDA,
                    MotivoMovimientoStock.DEVOLUCION,
                    entrada.getCantidad(),
                    "Anulación del ingreso #" + idIngresoMercaderia
                            + (texto == null ? "" : ": " + texto),
                    null,
                    idIngresoMercaderia);
        }
    }

    // Métodos de uso interno para integraciones (CAJA-07, VEN-10, INC-07, CST-06).
    public MovimientoStockResponseDTO descontarProducto(
            Long id_producto, BigDecimal cantidad, MotivoMovimientoStock motivo) {
        return registrarMovimiento(
                id_producto, null, TipoMovimientoStock.SALIDA, motivo, cantidad, null);
    }

    public MovimientoStockResponseDTO ingresarProducto(
            Long id_producto, BigDecimal cantidad, MotivoMovimientoStock motivo) {
        return registrarMovimiento(
                id_producto, null, TipoMovimientoStock.ENTRADA, motivo, cantidad, null);
    }

    public MovimientoStockResponseDTO descontarInsumo(
            Long id_insumo, BigDecimal cantidad, MotivoMovimientoStock motivo) {
        return registrarMovimiento(
                null, id_insumo, TipoMovimientoStock.SALIDA, motivo, cantidad, null);
    }

    public MovimientoStockResponseDTO ingresarInsumo(
            Long id_insumo, BigDecimal cantidad, MotivoMovimientoStock motivo) {
        return registrarMovimiento(
                null, id_insumo, TipoMovimientoStock.ENTRADA, motivo, cantidad, null);
    }

    private BigDecimal aplicarMovimiento(
            BigDecimal saldo, BigDecimal cantidad, TipoMovimientoStock tipo, String nombreItem) {
        if (tipo == TipoMovimientoStock.ENTRADA) {
            return saldo.add(cantidad);
        }
        if (saldo.compareTo(cantidad) < 0) {
            throw new OperacionNoPermitidaException(
                    "Stock insuficiente para el " + nombreItem
                            + ". Saldo: " + saldo + ", se intentó descontar: " + cantidad);
        }
        return saldo.subtract(cantidad);
    }

    private BigDecimal saldoNoNulo(BigDecimal saldo) {
        return saldo != null ? saldo : BigDecimal.ZERO;
    }

    private StockInsumoResponseDTO mapearInsumo(Insumo insumo) {
        BigDecimal stock = saldoNoNulo(insumo.getStockActual());
        Integer minimo = insumo.getStockMinimo() != null ? insumo.getStockMinimo() : 0;
        return new StockInsumoResponseDTO(
                insumo.getId_insumo(),
                insumo.getNombre(),
                insumo.getUnidadMedida(),
                stock,
                minimo,
                stock.compareTo(BigDecimal.valueOf(minimo)) < 0);
    }

    private StockProductoResponseDTO mapearProducto(Producto producto) {
        return new StockProductoResponseDTO(
                producto.getId_producto(),
                producto.getNombre(),
                producto.getCategoria(),
                saldoNoNulo(producto.getStockActual()));
    }

    private MovimientoStockResponseDTO mapearMovimiento(MovimientoStock movimiento) {
        MovimientoStockResponseDTO resultado = new MovimientoStockResponseDTO(
                movimiento.getId_movimiento_stock(),
                movimiento.getProducto() != null ? movimiento.getProducto().getId_producto() : null,
                movimiento.getProducto() != null ? movimiento.getProducto().getNombre() : null,
                movimiento.getInsumo() != null ? movimiento.getInsumo().getId_insumo() : null,
                movimiento.getInsumo() != null ? movimiento.getInsumo().getNombre() : null,
                movimiento.getTipo(),
                movimiento.getMotivo(),
                movimiento.getCantidad(),
                movimiento.getUsuario() != null ? movimiento.getUsuario().getId_usuario() : null,
                movimiento.getUsuario() != null ? movimiento.getUsuario().getNombre() : null,
                movimiento.getFechaHora(),
                movimiento.getObservaciones(),
                movimiento.getVenta() != null ? movimiento.getVenta().getId_venta() : null
        );
        return resultado;
    }
}
