package com.restaurant.backend.Config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless bearer-token security.
 *
 * <p>Customer-facing reads, ordering and payment endpoints stay public. Admin
 * APIs and staff mutations require a token with an appropriate role.</p>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final AuthTokenFilter authTokenFilter;

    public SecurityConfig(AuthTokenFilter authTokenFilter) {
        this.authTokenFilter = authTokenFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers("/api/auth/**").authenticated()

                        // Customer action: requesting the bill from the table's QR code.
                        .requestMatchers(HttpMethod.POST, "/api/tables/*/request-bill").permitAll()

                        // Admin API: sensitive modules are ADMIN-only.
                        .requestMatchers(
                                "/api/admin/users/**",
                                "/api/admin/employees/**",
                                "/api/admin/attendance/**",
                                "/api/admin/payroll/**",
                                "/api/admin/audit-logs/**")
                        .hasRole("ADMIN")
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "MANAGER")

                        // Staff mutations outside /api/admin.
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/orders/*/status",
                                "/api/orders/*/priority",
                                "/api/orders/*/items/*/status")
                        .hasAnyRole("ADMIN", "MANAGER", "KITCHEN")
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/cancel")
                        .hasAnyRole("ADMIN", "MANAGER", "KITCHEN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/menu", "/api/menu/**",
                                "/api/categories", "/api/categories/**",
                                "/api/add-ons", "/api/add-ons/**",
                                "/api/tables", "/api/tables/**",
                                "/api/restaurants", "/api/restaurants/**")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.PUT,
                                "/api/menu/**", "/api/categories/**",
                                "/api/add-ons/**", "/api/restaurants/**")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/menu/**", "/api/categories/**", "/api/tables/**")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/menu/**", "/api/categories/**", "/api/add-ons/**")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/deliveries/**")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/deliveries/**")
                        .hasAnyRole("ADMIN", "MANAGER")

                        .anyRequest().permitAll())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) ->
                                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Authentication required"))
                        .accessDeniedHandler((request, response, exception) ->
                                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Insufficient permissions")))
                .addFilterBefore(authTokenFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
