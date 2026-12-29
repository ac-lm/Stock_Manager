package com.taller.gestion.stock.integration;

import com.taller.gestion.stock.dto.IngresoMercaderiaCreateDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaDetalleCreateDTO;
import com.taller.gestion.stock.service.IngresoMercaderiaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifica que cualquier falla durante la confirmación (movimiento, actualización de stock o
 * creación del costo) haga rollback completo de cabecera, líneas, movimientos, saldos y costo.
 */
@SpringBootTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class IngresoMercaderiaRollbackIntegrationTest {

    private static final String EMAIL_ADMIN = "admin.rollback@taller.local";
    private static final long ID_ADMIN = 911L;
    private static final long ID_PROVEEDOR = 912L;
    private static final long ID_INSUMO = 913L;
    private static final long ID_PRODUCTO = 914L;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private IngresoMercaderiaService ingresoMercaderiaService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepararDatos() {
        jdbcTemplate.update(
                "INSERT INTO Usuario (id_usuario, nombre, email, password, rol, activo) VALUES (?,?,?,?,?,?)",
                ID_ADMIN, "Admin Rollback", EMAIL_ADMIN, "hash", "ADMINISTRADOR", true);
        jdbcTemplate.update(
                "INSERT INTO Proveedor (id_proveedor, nombre,CUIT, telefono, tipo_producto) VALUES (?,?,?,?,?)",
                ID_PROVEEDOR, "Proveedor Rollback", "30-22222222-1", "2222", "Insumos");
        jdbcTemplate.update(
                "INSERT INTO Insumo (id_insumo, nombre, stock_actual, unidad_medida, stock_minimo, costo) "
                        + "VALUES (?,?,?,?,?,?)",
                ID_INSUMO, "Tinta Rollback", new BigDecimal("0.000"), "l", 1, new BigDecimal("10.00"));
        jdbcTemplate.update(
                "INSERT INTO Producto (id_producto, nombre, precio, stock_actual, categoria, unidad_venta) "
                        + "VALUES (?,?,?,?,?,?)",
                ID_PRODUCTO, "Banner Rollback", new BigDecimal("100.00"),
                new BigDecimal("1.000"), "Impresión", "un");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        EMAIL_ADMIN, "hash", List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    @AfterEach
    void limpiarDatos() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("DROP TRIGGER IF EXISTS fallar_movimiento ON movimiento_stock");
        jdbcTemplate.update("DROP FUNCTION IF EXISTS fallar_movimiento_fn()");
        jdbcTemplate.update("DROP TRIGGER IF EXISTS fallar_actualizacion_insumo ON insumo");
        jdbcTemplate.update("DROP FUNCTION IF EXISTS fallar_actualizacion_insumo_fn()");
        jdbcTemplate.update("UPDATE tipo_costo SET nombre_normalizado = 'insumos' "
                + "WHERE nombre_normalizado = 'insumos_temporal_rollback'");
        jdbcTemplate.update("DELETE FROM Auditoria WHERE tabla IN ('Costo', 'Ingreso_Mercaderia', "
                + "'Ingreso_Mercaderia_Detalle', 'Movimiento_Stock')");
        jdbcTemplate.update("DELETE FROM Movimiento_Stock");
        jdbcTemplate.update("DELETE FROM Ingreso_Mercaderia_Detalle");
        jdbcTemplate.update("DELETE FROM Ingreso_Mercaderia");
        jdbcTemplate.update("DELETE FROM Costo WHERE id_ingreso_mercaderia IS NOT NULL");
        jdbcTemplate.update("DELETE FROM Producto WHERE id_producto = ?", ID_PRODUCTO);
        jdbcTemplate.update("DELETE FROM Insumo WHERE id_insumo = ?", ID_INSUMO);
        jdbcTemplate.update("DELETE FROM Proveedor WHERE id_proveedor = ?", ID_PROVEEDOR);
        jdbcTemplate.update("DELETE FROM Usuario WHERE id_usuario = ?", ID_ADMIN);
    }

    private IngresoMercaderiaCreateDTO dto() {
        return new IngresoMercaderiaCreateDTO(
                ID_PROVEEDOR,
                LocalDate.of(2026, 11, 19),
                "ROLL-0001",
                null,
                List.of(
                        new IngresoMercaderiaDetalleCreateDTO(
                                ID_INSUMO, null, new BigDecimal("3.000"), "l", new BigDecimal("10.00")),
                        new IngresoMercaderiaDetalleCreateDTO(
                                null, ID_PRODUCTO, new BigDecimal("2.000"), "un", new BigDecimal("50.00"))));
    }

    private void verificarRollbackCompleto() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Ingreso_Mercaderia_Detalle", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Costo WHERE id_ingreso_mercaderia IS NOT NULL", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Insumo WHERE id_insumo = ?", BigDecimal.class, ID_INSUMO))
                .isEqualByComparingTo("0.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Producto WHERE id_producto = ?", BigDecimal.class, ID_PRODUCTO))
                .isEqualByComparingTo("1.000");
    }

    @Test
    @DisplayName("Falla al registrar el segundo movimiento: rollback de cabecera, líneas, stock y costo")
    void rollbackSiFallaMovimiento() {
        // El primer movimiento (insumo) se guarda; el segundo (producto) falla en la base.
        jdbcTemplate.update("""
                CREATE FUNCTION fallar_movimiento_fn() RETURNS trigger AS $$
                BEGIN
                    IF NEW.id_producto IS NOT NULL THEN
                        RAISE EXCEPTION 'Falla simulada al insertar movimiento';
                    END IF;
                    RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);
        jdbcTemplate.update("""
                CREATE TRIGGER fallar_movimiento
                BEFORE INSERT ON movimiento_stock
                FOR EACH ROW EXECUTE FUNCTION fallar_movimiento_fn()
                """);

        assertThatThrownBy(() -> ingresoMercaderiaService.confirmar(UUID.randomUUID().toString(), dto())).isInstanceOf(Exception.class);
        verificarRollbackCompleto();
    }

    @Test
    @DisplayName("Falla al actualizar stock_actual: rollback de cabecera, líneas y movimientos")
    void rollbackSiFallaActualizacionDeStock() {
        jdbcTemplate.update("""
                CREATE FUNCTION fallar_actualizacion_insumo_fn() RETURNS trigger AS $$
                BEGIN
                    IF NEW.stock_actual <> OLD.stock_actual THEN
                        RAISE EXCEPTION 'Falla simulada al actualizar stock';
                    END IF;
                    RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);
        jdbcTemplate.update("""
                CREATE TRIGGER fallar_actualizacion_insumo
                BEFORE UPDATE ON insumo
                FOR EACH ROW EXECUTE FUNCTION fallar_actualizacion_insumo_fn()
                """);

        assertThatThrownBy(() -> ingresoMercaderiaService.confirmar(UUID.randomUUID().toString(), dto())).isInstanceOf(Exception.class);
        verificarRollbackCompleto();
    }

    @Test
    @DisplayName("Falla al crear el costo automático: rollback de cabecera, líneas, movimientos y stock")
    void rollbackSiFallaCreacionDeCosto() {
        // Sin el tipo reservado 'Insumos', CostoService falla después de registrados los movimientos.
        jdbcTemplate.update("UPDATE tipo_costo SET nombre_normalizado = 'insumos_temporal_rollback' "
                + "WHERE nombre_normalizado = 'insumos'");

        assertThatThrownBy(() -> ingresoMercaderiaService.confirmar(UUID.randomUUID().toString(), dto()))
                .hasMessageContaining("Insumos");
        verificarRollbackCompleto();
    }
}
