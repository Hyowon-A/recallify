package com.andy.recallify.shared.security;

import io.jsonwebtoken.JwtException;
import com.andy.recallify.identity.api.IdentityUserLookup;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final IdentityUserLookup identityUserLookup;

    public JwtAuthFilter(JwtUtil jwtUtil, IdentityUserLookup identityUserLookup) {
        this.jwtUtil = jwtUtil;
        this.identityUserLookup = identityUserLookup;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header != null && !header.isBlank()) {
            String token = header.startsWith("Bearer ")
                    ? header.substring(7).trim()
                    : header.trim();
            if (token.isEmpty()) {
                filterChain.doFilter(request, response);
                return;
            }
            try {
                if (!jwtUtil.isAccessToken(token)) {
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid access token");
                    return;
                }
                Long userId = jwtUtil.extractUserId(token);
                Long sessionVersion = jwtUtil.extractSessionVersion(token);
                if (sessionVersion == null || !identityUserLookup.isSessionVersionCurrent(userId, sessionVersion)) {
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Expired session");
                    return;
                }

                UsernamePasswordAuthenticationToken authToken =
                        new UsernamePasswordAuthenticationToken(userId, null, Collections.emptyList());

                SecurityContextHolder.getContext().setAuthentication(authToken);

            } catch (JwtException e) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid JWT token");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}
