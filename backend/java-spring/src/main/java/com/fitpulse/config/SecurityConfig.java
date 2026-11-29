package com.fitpulse.config;

import com.fitpulse.security.CustomAccessDeniedHandler;
import com.fitpulse.security.JwtAuthenticationEntryPoint;
import com.fitpulse.security.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Security configuration for FitPulse Spring Boot enterprise microservice.
 * Configures stateless JWT Bearer token authentication, CORS whitelist, and RBAC endpoint rules.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String DEFAULT_ALLOWED_ORIGINS =
            "http://localhost:5173,http://localhost:3000,http://127.0.0.1:5173,https://guvi-java-project.vercel.app";

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint authenticationEntryPoint;
    private final CustomAccessDeniedHandler accessDeniedHandler;
    private final List<String> allowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          JwtAuthenticationEntryPoint authenticationEntryPoint,
                          CustomAccessDeniedHandler accessDeniedHandler) {
        this(jwtAuthenticationFilter, authenticationEntryPoint, accessDeniedHandler, DEFAULT_ALLOWED_ORIGINS);
    }

    @Autowired
    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          JwtAuthenticationEntryPoint authenticationEntryPoint,
                          CustomAccessDeniedHandler accessDeniedHandler,
                          @Value("${app.cors.allowed-origins:" + DEFAULT_ALLOWED_ORIGINS + "}") String allowedOriginsRaw) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.allowedOrigins = parseAndValidateOrigins(allowedOriginsRaw);
    }

    private static List<String> parseAndValidateOrigins(String allowedOriginsRaw) {
        if (allowedOriginsRaw == null || allowedOriginsRaw.isBlank()) {
            throw new IllegalStateException("app.cors.allowed-origins must specify at least one trusted origin.");
        }
        List<String> origins = Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();

        if (origins.isEmpty()) {
            throw new IllegalStateException("app.cors.allowed-origins must contain at least one non-empty origin.");
        }
        if (origins.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalStateException("Wildcard CORS origins ('*') are disallowed when allowCredentials is enabled.");
        }
        return origins;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(AbstractHttpConfigurer::disable)
            .headers(headers -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::disable)) // Allows embedded H2 console
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
            )
            .authorizeHttpRequests(auth -> auth
                // Public Documentation & Static Web Assets
                .requestMatchers(
                    "/",
                    "/login",
                    "/register",
                    "/h2-console/**",
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/v3/api-docs/**",
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/favicon.ico"
                ).permitAll()

                // Public Health & Authentication Endpoints
                .requestMatchers("/api/health", "/actuator/health").permitAll()
                .requestMatchers(
                    "/api/v1/auth/login",
                    "/api/v1/auth/register",
                    "/api/auth/login",
                    "/api/auth/register"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/challenges/**", "/api/challenges/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/content/**", "/api/content/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/activity-logs/recent", "/api/v1/activity-logs/recent").permitAll()

                // Admin-Restricted Endpoints (REST & Native Jakarta Servlets)
                .requestMatchers("/admin/**", "/api/v1/admin/**", "/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/activity-logs", "/api/v1/activity-logs", "/api/activity-logs/**", "/api/v1/activity-logs/**").hasRole("ADMIN")
                .requestMatchers(
                    "/servlet/admin/**",
                    "/api/servlet/admin/**",
                    "/api/v1/servlets/admin/**",
                    "/servlet/users/**",
                    "/api/servlet/users/**",
                    "/api/v1/servlets/users/**"
                ).hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT,
                    "/servlet/challenges/**",
                    "/api/servlet/challenges/**",
                    "/api/v1/servlets/challenges/**"
                ).hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE,
                    "/servlet/challenges/**",
                    "/api/servlet/challenges/**",
                    "/api/v1/servlets/challenges/**"
                ).hasRole("ADMIN")

                // Authenticated Athlete Servlet & REST Endpoints
                .requestMatchers(
                    "/servlet/workouts/**",
                    "/api/servlet/workouts/**",
                    "/api/v1/servlets/workouts/**",
                    "/servlet/goals/**",
                    "/api/servlet/goals/**",
                    "/api/v1/servlets/goals/**",
                    "/servlet/challenges/**",
                    "/api/servlet/challenges/**",
                    "/api/v1/servlets/challenges/**"
                ).hasAnyRole("USER", "ADMIN")
                .requestMatchers("/dashboard", "/workouts", "/analytics", "/challenges", "/profile").authenticated()
                .requestMatchers("/api/v1/**", "/api/**").authenticated()

                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With", "Accept"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
