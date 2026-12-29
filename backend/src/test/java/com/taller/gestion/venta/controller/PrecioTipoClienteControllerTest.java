package com.taller.gestion.venta.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taller.gestion.clientes.entity.TipoCliente;
import com.taller.gestion.common.security.ErrorResponseWriter;
import com.taller.gestion.common.security.RestAccessDeniedHandler;
import com.taller.gestion.common.security.RestAuthenticationEntryPoint;
import com.taller.gestion.common.security.SecurityConfig;
import com.taller.gestion.venta.dto.PrecioTipoClienteCreateDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteResponseDTO;
import com.taller.gestion.venta.dto.PrecioTipoClienteUpdateDTO;
import com.taller.gestion.venta.service.PrecioTipoClienteService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PrecioTipoClienteController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class, ErrorResponseWriter.class})
@WithMockUser(roles = "VENDEDOR")
class PrecioTipoClienteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PrecioTipoClienteService precioTipoClienteService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private PrecioTipoClienteResponseDTO respuesta() {
        return new PrecioTipoClienteResponseDTO(10L, 7L, TipoCliente.GRAN_CLIENTE,
                new BigDecimal("1450.00"));
    }

    @Test
    @DisplayName("GET: vendedor autenticado puede consultar la lista")
    void listar_vendedor() throws Exception {
        when(precioTipoClienteService.listar()).thenReturn(List.of(respuesta()));

        mockMvc.perform(get("/api/ventas/precios-tipo-cliente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id_precio_tipo_cliente").value(10))
                .andExpect(jsonPath("$[0].tipoCliente").value("GRAN_CLIENTE"))
                .andExpect(jsonPath("$[0].precio").value(1450.00));
    }

    @Test
    @DisplayName("GET sin autenticar: 401")
    void listar_sinAutenticar() throws Exception {
        mockMvc.perform(get("/api/ventas/precios-tipo-cliente").with(anonymous()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(precioTipoClienteService);
    }

    @Test
    @DisplayName("POST con vendedor: 403")
    void crear_vendedor_devuelve403() throws Exception {
        mockMvc.perform(post("/api/ventas/precios-tipo-cliente")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PrecioTipoClienteCreateDTO(
                                7L, TipoCliente.GRAN_CLIENTE, new BigDecimal("1450.00")))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(precioTipoClienteService);
    }

    @Test
    @DisplayName("POST con administrador: 201")
    @WithMockUser(roles = "ADMINISTRADOR")
    void crear_admin() throws Exception {
        when(precioTipoClienteService.crear(any(PrecioTipoClienteCreateDTO.class)))
                .thenReturn(respuesta());

        mockMvc.perform(post("/api/ventas/precios-tipo-cliente")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PrecioTipoClienteCreateDTO(
                                7L, TipoCliente.GRAN_CLIENTE, new BigDecimal("1450.00")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id_producto").value(7))
                .andExpect(jsonPath("$.precio").value(1450.00));
    }

    @Test
    @DisplayName("POST con precio negativo: 400")
    @WithMockUser(roles = "ADMINISTRADOR")
    void crear_precioNegativo_devuelve400() throws Exception {
        mockMvc.perform(post("/api/ventas/precios-tipo-cliente")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PrecioTipoClienteCreateDTO(
                                7L, TipoCliente.GRAN_CLIENTE, new BigDecimal("-1.00")))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(precioTipoClienteService);
    }

    @Test
    @DisplayName("PUT con administrador: 200")
    @WithMockUser(roles = "ADMINISTRADOR")
    void actualizar_admin() throws Exception {
        when(precioTipoClienteService.actualizar(eq(10L), any(PrecioTipoClienteUpdateDTO.class)))
                .thenReturn(respuesta());

        mockMvc.perform(put("/api/ventas/precios-tipo-cliente/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PrecioTipoClienteUpdateDTO(new BigDecimal("1450.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id_precio_tipo_cliente").value(10));
    }

    @Test
    @DisplayName("PUT con vendedor: 403")
    void actualizar_vendedor_devuelve403() throws Exception {
        mockMvc.perform(put("/api/ventas/precios-tipo-cliente/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PrecioTipoClienteUpdateDTO(new BigDecimal("1450.00")))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(precioTipoClienteService);
    }

    @Test
    @DisplayName("DELETE con administrador: 204")
    @WithMockUser(roles = "ADMINISTRADOR")
    void eliminar_admin() throws Exception {
        doNothing().when(precioTipoClienteService).eliminar(10L);

        mockMvc.perform(delete("/api/ventas/precios-tipo-cliente/10"))
                .andExpect(status().isNoContent());
        verify(precioTipoClienteService).eliminar(10L);
    }

    @Test
    @DisplayName("DELETE con vendedor: 403")
    void eliminar_vendedor_devuelve403() throws Exception {
        mockMvc.perform(delete("/api/ventas/precios-tipo-cliente/10"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(precioTipoClienteService);
    }
}
