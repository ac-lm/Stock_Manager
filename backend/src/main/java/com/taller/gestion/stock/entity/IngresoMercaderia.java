package com.taller.gestion.stock.entity;

import com.taller.gestion.proveedores.entity.Proveedor;
import com.taller.gestion.usuario.entity.Usuario;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cabecera de un ingreso de mercadería (recepción/comprobante). Se confirma al cargarse;
 * la anulación es trazable y no borra el registro ni sus movimientos.
 */
@Entity
@Table(name = "Ingreso_Mercaderia")
@Getter
@Setter
@NoArgsConstructor
public class IngresoMercaderia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ingreso")
    private Long id_ingreso;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private Proveedor proveedor;

    @Column(name = "fecha_recepcion", nullable = false)
    private LocalDate fechaRecepcion;

    @Column(name = "nro_comprobante", length = 50)
    private String numeroComprobante;

    /** Identidad del envío: la misma clave con el mismo contenido es un reintento, no un ingreso nuevo. */
    @Column(name = "clave_idempotencia", nullable = false, unique = true, length = 100)
    private String claveIdempotencia;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(name = "observaciones", length = 150)
    private String observaciones;

    @Column(name = "anulado", nullable = false)
    private boolean anulado = false;

    @Column(name = "motivo_anulacion", length = 255)
    private String motivoAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_anulacion")
    private Usuario usuarioAnulacion;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @OneToMany(mappedBy = "ingreso", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id_detalle_ingreso ASC")
    private List<IngresoMercaderiaDetalle> detalles = new ArrayList<>();

    public void agregarDetalle(IngresoMercaderiaDetalle detalle) {
        detalles.add(detalle);
        detalle.setIngreso(this);
    }
}
