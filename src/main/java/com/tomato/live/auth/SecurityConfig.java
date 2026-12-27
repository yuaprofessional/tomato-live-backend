package com.tomato.live.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {
    @Bean SecurityFilterChain security(HttpSecurity http, JwtAuthFilter jwt) throws Exception {
        return http.csrf(csrf -> csrf.disable()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers("/docs", "/docs/**", "/swagger-ui/**", "/v3/api-docs/**", "/actuator/health", "/api/payments/webhook", "/api/eval/actors").permitAll().anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex)->{res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);res.setContentType("application/json");res.getWriter().write("{\"error\":{\"code\":\"unauthorized\",\"message\":\"Bearer token required\"}}");})
                        .accessDeniedHandler((req,res,ex)->{res.setStatus(HttpServletResponse.SC_FORBIDDEN);res.setContentType("application/json");res.getWriter().write("{\"error\":{\"code\":\"forbidden\",\"message\":\"You do not have permission to perform this action\"}}");}))
                .addFilterBefore(jwt, UsernamePasswordAuthenticationFilter.class).build();
    }
}
