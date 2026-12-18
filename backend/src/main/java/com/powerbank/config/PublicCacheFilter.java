package com.powerbank.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * The catalogue endpoints change slowly and are read on every page, so let the
 * browser and any CDN keep them for a minute instead of refetching each time.
 * Anything behind a sign-in keeps the default no-store behaviour.
 */
@Component
public class PublicCacheFilter extends OncePerRequestFilter {

    private static final List<String> PUBLIC_PREFIXES = List.of(
            "/api/stations", "/api/pricing", "/api/settings/public");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("GET".equals(request.getMethod()) && PUBLIC_PREFIXES.stream()
                .anyMatch(prefix -> request.getRequestURI().startsWith(prefix))) {
            response.setHeader("Cache-Control", "public, max-age=60, stale-while-revalidate=300");
        }
        chain.doFilter(request, response);
    }
}
