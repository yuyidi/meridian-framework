package com.meridian.platform.security.config;

import com.meridian.platform.security.jwt.MeridianJwtConverter;
import com.meridian.platform.security.permission.PermissionAuthorizationAspect;
import com.meridian.platform.security.permission.PermissionProvider;
import com.meridian.platform.security.user.ActiveUserFilter;
import com.meridian.platform.security.user.AuthUserLoader;
import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class MeridianSecurityConfig {
    @Bean
    SecurityFilterChain meridianSecurityFilterChain(
            HttpSecurity http,
            JwtDecoder decoder,
            MeridianJwtConverter jwtConverter,
            ActiveUserFilter activeUserFilter,
            SecurityErrorWriter securityErrorWriter
    ) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout"
                        ).permitAll()
                        .requestMatchers(
                                "/api/health",
                                "/actuator/health",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(securityErrorWriter::writeUnauthorized)
                        .accessDeniedHandler(securityErrorWriter::writeForbidden))
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter)))
                .addFilterAfter(activeUserFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    MeridianJwtConverter meridianJwtConverter() {
        return new MeridianJwtConverter();
    }

    @Bean
    ActiveUserFilter activeUserFilter(
            AuthUserLoader userLoader,
            PermissionProvider permissionProvider,
            SecurityErrorWriter securityErrorWriter
    ) {
        return new ActiveUserFilter(userLoader, permissionProvider, securityErrorWriter);
    }

    @Bean
    SecurityErrorWriter securityErrorWriter() {
        return new SecurityErrorWriter();
    }

    @Bean
    PermissionAuthorizationAspect permissionAuthorizationAspect() {
        return new PermissionAuthorizationAspect();
    }

    @Bean
    PasswordEncoder meridianPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtDecoder meridianJwtDecoder(JwtProperties properties) {
        SecretKeySpec key = new SecretKeySpec(
                properties.secret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        return NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }
}
