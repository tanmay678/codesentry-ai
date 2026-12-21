package com.aireview.platform.security;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            if (request.getRequestURI().startsWith("/api/") && !request.getRequestURI().startsWith("/api/auth/")) {
                log.warn("No Authorization header on protected request: {} {}", request.getMethod(), request.getRequestURI());
            }
        } else {
            String token = header.substring(7);
            try {
                if (jwtService.isValid(token)) {
                    String username = jwtService.extractUsername(token);
                    String role = jwtService.extractRole(token);

                    var authToken = new UsernamePasswordAuthenticationToken(
                            username, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                } else {
                    log.warn("Rejected token on {} {}: token failed validation", request.getMethod(), request.getRequestURI());
                }
            } catch (ExpiredJwtException ex) {
                log.warn("Rejected token on {} {}: expired at {}", request.getMethod(), request.getRequestURI(), ex.getClaims().getExpiration());
            } catch (JwtException ex) {
                log.warn("Rejected token on {} {}: {} ({})", request.getMethod(), request.getRequestURI(),
                        ex.getClass().getSimpleName(), ex.getMessage());
            }
        }

        filterChain.doFilter(request, response);
    }
}
