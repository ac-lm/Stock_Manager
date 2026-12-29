package com.taller.gestion.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler) throws Exception {

        http
                // La API usa sesión con cookie SameSite=Lax y el frontend la consume
                // desde el mismo origen (proxy de Vite o mismo Tomcat).
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .securityContext(context ->
                        context.securityContextRepository(securityContextRepository))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login").permitAll()
                        .requestMatchers("/api/auth/**").authenticated()
                        .requestMatchers("/api/usuarios/**", "/api/costos/**", "/api/tipos-costo/**",
                                "/api/reportes/**")
                        .hasRole("ADMINISTRADOR")
                        // Solo un administrador revisa y corrige cierres, y mantiene la lista
                        // de precios por tipo de cliente (VEN-02).
                        .requestMatchers(HttpMethod.POST, "/api/caja/sesiones/*/revision",
                                "/api/caja/sesiones/*/correccion",
                                "/api/ventas/precios-tipo-cliente")
                        .hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/ventas/precios-tipo-cliente/*")
                        .hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.DELETE, "/api/ventas/precios-tipo-cliente/*")
                        .hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/ventas/precios-tipo-cliente")
                        .authenticated()
                        .requestMatchers("/api/caja/**").authenticated()
                        // Ingreso de mercadería: carga/anulación solo para administrador.
                        .requestMatchers("/api/stock/ingresos/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/stock/**", "/api/incidencias/**").authenticated()
                        // Swagger queda público para consultar y probar la API.
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // TODO: cuando el frontend tenga pantalla de login, cambiar por
                        // .anyRequest().authenticated() para proteger el resto de la API.
                        .anyRequest().permitAll());

        return http.build();
    }
}
