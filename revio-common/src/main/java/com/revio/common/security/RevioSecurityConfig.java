package com.revio.common.security;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * THE security setup for every Revio component (gateway + all services). Because every module
 * imports this one class, the rules cannot drift apart:
 *   - stateless, CSRF off (no cookies), JWT verified the same way everywhere
 *   - everything requires authentication except an explicit allow-list
 *     (revio.security.public-paths, plus health and API docs)
 *   - JSON 401 / 403 bodies in the shared error format
 *   - role checks via @PreAuthorize on controllers (method security is enabled)
 */
@Configuration
@EnableMethodSecurity
public class RevioSecurityConfig {

    @Bean
    public JwtTokenService jwtTokenService(
            @Value("${revio.jwt.secret}") String secret,
            @Value("${revio.jwt.access-ttl-seconds:900}") long accessTtlSeconds,
            @Value("${revio.jwt.issuer:revio}") String issuer) {
        return new JwtTokenService(secret, accessTtlSeconds, issuer);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Stops Spring Boot from generating a default in-memory user with a random password.
     * Users live in the auth service database; nothing authenticates through this bean.
     */
    @Bean
    public UserDetailsService noLocalUsers() {
        return username -> {
            throw new UsernameNotFoundException("No local users; authenticate with a JWT");
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${revio.cors.allowed-origins:http://localhost:3000,http://localhost:5173}") String origins) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    @Bean
    public SecurityFilterChain revioSecurityFilterChain(
            HttpSecurity http,
            JwtTokenService jwt,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,
            @Value("${revio.cors.enabled:true}") boolean corsEnabled,
            @Value("${revio.security.public-paths:}") String configuredPublicPaths) throws Exception {

        List<String> publicPaths = new ArrayList<>(List.of(
                "/actuator/health", "/actuator/health/**", "/actuator/info",
                "/error", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**"));
        Arrays.stream(configuredPublicPaths.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .forEach(publicPaths::add);

        http
            .csrf(csrf -> csrf.disable())
            .cors(c -> { if (corsEnabled) c.configurationSource(cors); else c.disable(); })
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(b -> b.disable())
            .formLogin(f -> f.disable())
            .logout(l -> l.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(publicPaths.toArray(new String[0])).permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> writeError(res, 401, "UNAUTHORIZED",
                        "Authentication required or token invalid/expired", req.getRequestURI()))
                .accessDeniedHandler((req, res, ex) -> writeError(res, 403, "FORBIDDEN",
                        "You do not have permission to perform this action", req.getRequestURI())))
            .addFilterBefore(new JwtAuthenticationFilter(jwt), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeError(jakarta.servlet.http.HttpServletResponse res, int status, String code,
            String message, String path) throws java.io.IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        String body = com.revio.common.json.MiniJson.canonical(java.util.Map.of(
                "status", status,
                "code", code,
                "message", message,
                "path", path == null ? "" : path,
                "timestamp", java.time.Instant.now().toString()));
        res.getWriter().write(body);
    }
}
