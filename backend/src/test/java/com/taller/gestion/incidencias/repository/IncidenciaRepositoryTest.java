package com.taller.gestion.incidencias.repository;

import com.taller.gestion.catalogo.entity.Insumo;
import com.taller.gestion.catalogo.entity.Producto;
import com.taller.gestion.catalogo.repository.InsumoRepository;
import com.taller.gestion.catalogo.repository.ProductoRepository;
import com.taller.gestion.incidencias.entity.EstadoIncidencia;
import com.taller.gestion.incidencias.entity.Incidencia;
import com.taller.gestion.incidencias.entity.TipoIncidencia;
import com.taller.gestion.usuario.entity.Rol;
import com.taller.gestion.usuario.entity.Usuario;
import com.taller.gestion.usuario.repository.UsuarioRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class IncidenciaRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private IncidenciaRepository incidenciaRepository;
    @Autowired
    private TipoIncidenciaRepository tipoIncidenciaRepository;
    @Autowired
    private InsumoRepository insumoRepository;
    @Autowired
    private ProductoRepository productoRepository;
    @Autowired
    private UsuarioRepository usuarioRepository;

    private final PageRequest pagina = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "fecha"));

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setNombre("Ana");
        u.setEmail("ana.inc@taller.local");
        u.setPassword("x");
        u.setRol(Rol.VENDEDOR);
        u.setActivo(true);
        return usuarioRepository.save(u);
    }

    private TipoIncidencia tipo(String nombre) {
        TipoIncidencia t = new TipoIncidencia();
        t.setNombre(nombre);
        t.setActivo(true);
        return tipoIncidenciaRepository.save(t);
    }

    private Insumo insumo() {
        Insumo i = new Insumo();
        i.setNombre("Tinta");
        i.setStockActual(new BigDecimal("10.000"));
        i.setUnidadMedida("l");
        i.setStockMinimo(1);
        i.setCosto(new BigDecimal("50.00"));
        return insumoRepository.save(i);
    }

    private Producto producto() {
        Producto p = new Producto();
        p.setNombre("Banner");
        p.setPrecio(new BigDecimal("100.00"));
        p.setStockActual(new BigDecimal("5.000"));
        p.setCategoria("Impresión");
        return productoRepository.save(p);
    }

    private Incidencia guardar(TipoIncidencia tipo, Insumo insumo, Producto producto,
                               Usuario usuario, EstadoIncidencia estado, LocalDateTime fecha) {
        Incidencia i = new Incidencia();
        i.setTipoIncidencia(tipo);
        i.setInsumo(insumo);
        i.setProducto(producto);
        i.setUsuario(usuario);
        i.setEstado(estado);
        i.setFecha(fecha);
        i.setCantidadAfectada(new BigDecimal("1.000"));
        i.setDescripcion("Rotura");
        return incidenciaRepository.saveAndFlush(i);
    }

    @Test
    @DisplayName("buscar sin filtros ni fechas devuelve todas las incidencias")
    void buscarSinFiltros() {
        Usuario ana = usuario();
        TipoIncidencia rotura = tipo("Rotura");
        Insumo tinta = insumo();
        guardar(rotura, tinta, null, ana, EstadoIncidencia.ABIERTA,
                LocalDateTime.of(2026, 11, 10, 10, 0));
        guardar(rotura, null, producto(), ana, EstadoIncidencia.CERRADA,
                LocalDateTime.of(2026, 11, 20, 10, 0));

        var resultado = incidenciaRepository.buscar(
                null, null, null, null, null, null, pagina);

        assertThat(resultado.getTotalElements()).isEqualTo(2);
        assertThat(resultado.getContent().get(0).getFecha())
                .isAfter(resultado.getContent().get(1).getFecha());
    }

    @Test
    @DisplayName("buscar combina estado, tipo, artículo y rango de fechas")
    void buscarCombinaFiltros() {
        Usuario ana = usuario();
        TipoIncidencia rotura = tipo("Rotura");
        TipoIncidencia perdida = tipo("Pérdida");
        Insumo tinta = insumo();
        Producto banner = producto();

        guardar(rotura, tinta, null, ana, EstadoIncidencia.ABIERTA,
                LocalDateTime.of(2026, 11, 10, 10, 0));
        guardar(rotura, tinta, null, ana, EstadoIncidencia.CERRADA,
                LocalDateTime.of(2026, 11, 15, 10, 0));
        guardar(perdida, null, banner, ana, EstadoIncidencia.ABIERTA,
                LocalDateTime.of(2026, 11, 20, 10, 0));

        var filtrada = incidenciaRepository.buscar(
                EstadoIncidencia.ABIERTA, rotura.getId_tipo_incidencia(),
                tinta.getId_insumo(), null,
                LocalDateTime.of(2026, 11, 1, 0, 0),
                LocalDateTime.of(2026, 11, 30, 23, 59), pagina);

        assertThat(filtrada.getTotalElements()).isEqualTo(1);
        assertThat(filtrada.getContent().get(0).getEstado()).isEqualTo(EstadoIncidencia.ABIERTA);

        var soloFechaDesde = incidenciaRepository.buscar(
                null, null, null, null,
                LocalDateTime.of(2026, 11, 18, 0, 0), null, pagina);
        assertThat(soloFechaDesde.getTotalElements()).isEqualTo(1);
        assertThat(soloFechaDesde.getContent().get(0).getProducto().getId_producto())
                .isEqualTo(banner.getId_producto());
    }
}
