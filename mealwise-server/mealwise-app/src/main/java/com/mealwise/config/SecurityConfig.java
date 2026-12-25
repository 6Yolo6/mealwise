package com.mealwise.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.common.result.R;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private final Environment environment;
    private final ObjectMapper json;

    @Bean
    SecretKey jwtKey(@Value("${mealwise.jwt-secret:}") String secret) throws NoSuchAlgorithmException {
        if (secret.isBlank() && environment.matchesProfiles("dev & !prod")) {
            return KeyGenerator.getInstance("HmacSHA256").generateKey();
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32 || secret.isBlank()) {
            throw new IllegalStateException("请通过 JWT_SECRET 配置至少 32 字节的随机签名密钥");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key, StringRedisTemplate redis) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer("mealwise"), jwt -> {
            try {
                if (jwt.getExpiresAt() != null && jwt.getId() != null && Long.parseLong(jwt.getSubject()) > 0
                        && !Boolean.TRUE.equals(redis.hasKey("jwt:blacklist:" + jwt.getId()))) {
                    return OAuth2TokenValidatorResult.success();
                }
            } catch (NumberFormatException invalidSubject) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_subject"));
            }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        }));
        return decoder;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        boolean development = environment.matchesProfiles("dev & !prod");
        var admins = Arrays.stream(environment.getProperty("MEALWISE_ADMIN_IDS", development ? "1" : "").split(","))
                .map(String::strip).filter(value -> !value.isBlank()).map(Long::valueOf).collect(Collectors.toSet());
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> {
                    requests.requestMatchers(HttpMethod.POST, "/api/v1/auth/wx-login").permitAll();
                    requests.requestMatchers(HttpMethod.GET, "/api/v1/media/**").permitAll();
                    if (development) {
                        requests.requestMatchers(HttpMethod.POST, "/api/v1/auth/dev-login").permitAll();
                    }
                    requests.requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
                    requests.anyRequest().authenticated();
                })
                .oauth2ResourceServer(resource -> resource
                        .authenticationEntryPoint((request, response, error) -> reject(response, ErrorCode.UNAUTHENTICATED))
                        .accessDeniedHandler((request, response, error) -> reject(response, ErrorCode.FORBIDDEN))
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                            var userId = Long.valueOf(token.getSubject());
                            return UsernamePasswordAuthenticationToken.authenticated(userId, null, admins.contains(userId)
                                    ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN")) : List.of());
                        })))
                .exceptionHandling(handler -> handler
                        .accessDeniedHandler((request, response, error) -> reject(response, ErrorCode.FORBIDDEN))
                        .authenticationEntryPoint((request, response, error) -> reject(response, ErrorCode.UNAUTHENTICATED)));
        return http.build();
    }

    private void reject(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(code.getStatus().value());
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(), R.error(code, code.getMessage()));
    }
}
