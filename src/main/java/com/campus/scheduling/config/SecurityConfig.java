package com.campus.scheduling.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.wt.security.JwtAuthenticationFilter;
import com.campus.scheduling.engine.wt.security.JwtService;
import com.campus.scheduling.engine.wt.security.RestAccessDeniedHandler;
import com.campus.scheduling.engine.wt.security.RestAuthenticationEntryPoint;

import jakarta.servlet.DispatcherType;

/**
 * E1 — Web Interaction &amp; Access Control Engine: Spring Security configuration.
 *
 * <p>Stateless JWT authentication. Route-level rules are defined here; ownership rules
 * (for example "only the owner may cancel a booking") are enforced in the workflow services.</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String ADMIN_1 = Role.INSTITUTIONAL_ADMIN.name();
    private static final String ADMIN_2 = Role.SYSTEM_ADMIN.name();
    private static final String SYSTEM_ADMIN = Role.SYSTEM_ADMIN.name();

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtService jwtService,
                                                   UserDataService userDataService,
                                                   RestAuthenticationEntryPoint entryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler,
                                                   CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Public
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/verify-email").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll()

                        // Operations
                        .requestMatchers("/actuator/**").hasRole(SYSTEM_ADMIN)

                        // Administration
                        .requestMatchers("/api/v1/admin/audit-logs", "/api/v1/admin/performance",
                                "/api/v1/admin/faculty-access", "/api/v1/admin/faculty-access/**")
                        .hasRole(SYSTEM_ADMIN)
                        .requestMatchers("/api/v1/admin/**").hasAnyRole(ADMIN_1, ADMIN_2)

                        // Admin-only parts of otherwise shared resources
                        .requestMatchers(HttpMethod.POST, "/api/v1/scheduling/optimize")
                        .hasAnyRole(ADMIN_1, ADMIN_2)
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookings").hasAnyRole(ADMIN_1, ADMIN_2)

                        // Everything else under the API needs a valid login
                        .requestMatchers("/api/v1/**").authenticated()

                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, userDataService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Delegating encoder: new hashes are BCrypt and carry an algorithm prefix, so the algorithm can be
     * upgraded later without invalidating existing passwords.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /**
     * Authentication manager backed by {@code DatabaseUserDetailsService} and the password encoder.
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}