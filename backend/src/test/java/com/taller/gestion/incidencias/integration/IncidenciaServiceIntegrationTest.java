package com.taller.gestion.incidencias.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taller.gestion.incidencias.dto.IncidenciaCreateDTO;
import com.taller.gestion.incidencias.dto.IncidenciaResolucionDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * INC-04, INC-06 y INC-07 de punta a punta: usuario de la sesión, descuento de stock con
 * motivo MERMA en la misma transacción y rollback completo si no alcanza el saldo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@WithMockUser(username = IncidenciaServiceIntegrationTest.EMAIL, roles = "VENDEDOR")
class IncidenciaServiceIntegrationTest {

    static final String EMAIL = "ana.incidencia@taller.local";

    private static final long ID_USUARIO = 901L;
    private static final long ID_TIPO = 902L;
    private static final long ID_INSUMO = 903L;
    private static final long ID_PRODUCTO = 904L;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepararDatos() {
        jdbcTemplate.update(
                "INSERT INTO Usuario (id_usuario, nombre, email, password, rol, activo) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                ID_USUARIO, "Ana Incidencia", EMAIL, "hash", "VENDEDOR", true);
        jdbcTemplate.update(
                "INSERT INTO Tipo_Incidencia (id_tipo_incidencia, nombre, activo) "
                        + "VALUES (?, ?, ?)",
                ID_TIPO, "Rotura INC-07", true);
        jdbcTemplate.update(
                "INSERT INTO Insumo (id_insumo, nombre, stock_actual, unidad_medida, "
                        + "stock_minimo, costo) VALUES (?, ?, ?, ?, ?, ?)",
                ID_INSUMO, "Tinta INC-07", new BigDecimal("10.000"), "l", 1,
                new BigDecimal("50.00"));
        jdbcTemplate.update(
                "INSERT INTO Producto (id_producto, nombre, precio, stock_actual, categoria) "
                        + "VALUES (?, ?, ?, ?, ?)",
                ID_PRODUCTO, "Banner INC-07", new BigDecimal("100.00"),
                new BigDecimal("5.000"), "Impresión");
    }

    @AfterEach
    void limpiarDatos() {
        for (String tabla : List.of("Incidencia", "Tipo_Incidencia", "Movimiento_Stock",
                "Insumo", "Producto")) {
            jdbcTemplate.update("DELETE FROM Auditoria WHERE tabla = ?", tabla);
        }
        jdbcTemplate.update("DELETE FROM Incidencia");
        jdbcTemplate.update("DELETE FROM Movimiento_Stock");
        jdbcTemplate.update("DELETE FROM Producto WHERE id_producto = ?", ID_PRODUCTO);
        jdbcTemplate.update("DELETE FROM Insumo WHERE id_insumo = ?", ID_INSUMO);
        jdbcTemplate.update("DELETE FROM Tipo_Incidencia WHERE id_tipo_incidencia = ?", ID_TIPO);
        jdbcTemplate.update("DELETE FROM Usuario WHERE id_usuario = ?", ID_USUARIO);
    }

    private Long guardarIncidencia(String cantidad) {
        jdbcTemplate.update(
                "INSERT INTO Incidencia (id_tipo_incidencia, id_insumo, id_producto, descripcion, "
                        + "cantidad_afectada, estado, observaciones, fecha, id_usuario) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ID_TIPO, ID_INSUMO, ID_PRODUCTO, "Rotura de material",
                new BigDecimal(cantidad), "ABIERTA", null, LocalDateTime.now(), ID_USUARIO);
        return jdbcTemplate.queryForObject("SELECT MAX(id_incidencia) FROM Incidencia", Long.class);
    }

    private BigDecimal stockProducto() {
        return jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Producto WHERE id_producto = ?",
                BigDecimal.class, ID_PRODUCTO);
    }

    private BigDecimal stockInsumo() {
        return jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Insumo WHERE id_insumo = ?",
                BigDecimal.class, ID_INSUMO);
    }

    @Test
    @DisplayName("Crear toma el usuario de la sesión y resolver descuenta producto e insumo con MERMA")
    void crearYResolverDescuentaAmbos() throws Exception {
        IncidenciaCreateDTO alta = new IncidenciaCreateDTO(
                ID_TIPO, ID_INSUMO, ID_PRODUCTO, new BigDecimal("2.000"),
                "Rotura", "Se rompió durante el impresión");

        mockMvc.perform(post("/api/incidencias")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alta)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ABIERTA"))
                .andExpect(jsonPath("$.id_usuario").value(ID_USUARIO))
                .andExpect(jsonPath("$.usuario").value("Ana Incidencia"));

        Long id = jdbcTemplate.queryForObject("SELECT MAX(id_incidencia) FROM Incidencia", Long.class);
        IncidenciaResolucionDTO resolucion = new IncidenciaResolucionDTO("Se descartó el material");

        mockMvc.perform(put("/api/incidencias/" + id + "/resolver")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resolucion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADA"))
                .andExpect(jsonPath("$.id_usuario_resolucion").value(ID_USUARIO))
                .andExpect(jsonPath("$.usuarioResolucion").value("Ana Incidencia"))
                .andExpect(jsonPath("$.resolucionAdoptada").value("Se descartó el material"));

        assertThat(stockProducto()).isEqualByComparingTo("3.000");
        assertThat(stockInsumo()).isEqualByComparingTo("8.000");

        List<Map<String, Object>> movimientos = jdbcTemplate.queryForList(
                "SELECT tipo, motivo, cantidad, id_usuario, id_producto, id_insumo "
                        + "FROM Movimiento_Stock ORDER BY id_movimiento_stock");
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos).allSatisfy(m -> {
            assertThat(m.get("TIPO")).isEqualTo("SALIDA");
            assertThat(m.get("MOTIVO")).isEqualTo("MERMA");
            assertThat(new BigDecimal(m.get("CANTIDAD").toString())).isEqualByComparingTo("2.000");
            assertThat(((Number) m.get("ID_USUARIO")).longValue()).isEqualTo(ID_USUARIO);
        });
    }

    @Test
    @DisplayName("Stock insuficiente devuelve 409 y revierte todo, dejando la incidencia abierta")
    void resolverConStockInsuficienteHaceRollback() throws Exception {
        Long id = guardarIncidencia("99.000");

        IncidenciaResolucionDTO resolucion = new IncidenciaResolucionDTO("Se descartó");
        mockMvc.perform(put("/api/incidencias/" + id + "/resolver")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resolucion)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString(
                        "Stock insuficiente")));

        String estado = jdbcTemplate.queryForObject(
                "SELECT estado FROM Incidencia WHERE id_incidencia = ?", String.class, id);
        Object fechaResolucion = jdbcTemplate.queryForObject(
                "SELECT fecha_resolucion FROM Incidencia WHERE id_incidencia = ?", Object.class, id);
        assertThat(estado).isEqualTo("ABIERTA");
        assertThat(fechaResolucion).isNull();
        // El insumo se descontó antes del producto: el rollback debe devolverlo.
        assertThat(stockInsumo()).isEqualByComparingTo("10.000");
        assertThat(stockProducto()).isEqualByComparingTo("5.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock", Integer.class)).isZero();
    }

    @Test
    @DisplayName("Listar con filtros de fecha nulos devuelve 200 en PostgreSQL")
    void listarConFiltrosNulosDevuelveOk() throws Exception {
        guardarIncidencia("1.000");

        mockMvc.perform(get("/api/incidencias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].estado").value("ABIERTA"));

        // El JPQL con (:desde IS NULL OR ...) fallaba en PostgreSQL con
        // "could not determine data type of parameter" cuando desde/hasta llegan null.
        mockMvc.perform(get("/api/incidencias")
                        .param("estado", "ABIERTA")
                        .param("id_tipo_incidencia", String.valueOf(ID_TIPO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithAnonymousUser
    @DisplayName("Los endpoints de incidencias requieren sesión iniciada")
    void sinSesionDevuelve401() throws Exception {
        mockMvc.perform(get("/api/incidencias"))
                .andExpect(status().isUnauthorized());
    }
}
