package com.example.phantom.jwt;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import com.example.phantom.presence.PresenceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final JwtTokenResolveService jwtTokenResolveService;
    private final PresenceService presenceService;

    public JwtAuthFilter(JwtTokenProvider jwtTokenProvider, JwtTokenResolveService jwtTokenResolveService, PresenceService presenceService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtTokenResolveService = jwtTokenResolveService;
        this.presenceService = presenceService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String token = jwtTokenResolveService.resolve(request);

        if (token != null) {
            Long userId = jwtTokenProvider.getUserIdFromToken(token).orElse(null);

            if (userId != null) {
                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(userId, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
                presenceService.touch(userId);
            }
        }

        filterChain.doFilter(request, response);
    }
}
