package com.andy.recallify.shared.security;

import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtUtil jwtUtil;
    private final IdentityUserLookup identityUserLookup;

    public SecurityConfig(JwtUtil jwtUtil, IdentityUserLookup identityUserLookup) {
        this.jwtUtil = jwtUtil;
        this.identityUserLookup = identityUserLookup;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JsonMapper objectMapper, RequestRateLimiter rateLimiter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sess -> sess.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST,
                                "/api/user/register",
                                "/api/user/login",
                                "/api/user/google",
                                "/api/user/sendResetCode",
                                "/api/user/verifyResetCode",
                                "/api/user/refresh").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/user/resetPassword").permitAll()
                        // Render's health check cannot send a token. Health only; /actuator/info stays private.
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(new JwtAuthFilter(jwtUtil, identityUserLookup), UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new RequestRateLimitFilter(objectMapper, rateLimiter), JwtAuthFilter.class);

        return http.build();
    }


    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${cors.origins}") String[] origins) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(List.of(origins));
        cfg.setAllowedMethods(List.of("GET","POST","PUT","DELETE","OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization","Content-Type"));
        cfg.setExposedHeaders(List.of("Retry-After"));
        cfg.setAllowCredentials(true);
        cfg.setMaxAge(3600L); // browsers reuse a preflight result for an hour (Chrome caps it at 2 h) instead of repeating OPTIONS

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    @Bean
    public UserDetailsService userDetailsService() {
        // No default user, rely only on your JWT flow
        return username -> {
            throw new UsernameNotFoundException("Default login is disabled");
        };
    }

    @Bean
    JwtDecoder googleJwtDecoder() {
        return NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
    }
}
