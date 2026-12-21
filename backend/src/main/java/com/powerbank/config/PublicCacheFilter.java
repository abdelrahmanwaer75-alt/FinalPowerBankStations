package com.powerbank.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import com.powerbank.feature.station.data.Station;

/**
 * The catalogue endpoints change slowly and are read on every page, so the browser and any CDN
 * may keep them for five minutes and serve the stale copy for a day while revalidating. Admin
 * writes still show up immediately on the pages that matter, because those pages fetch with a
 * cache-busting parameter. Anything behind a sign-in keeps the default no-store behaviour.
 */
@Component
public class PublicCacheFilter extends OncePerRequestFilter {

    /** Prices and public settings rarely change, so they can be cached for minutes. */
    private static final List<String> SLOW_PREFIXES = List.of(
            "/api/pricing", "/api/settings/public");
    /** Station counts move as customers rent and return, so they keep the short window. */
    private static final List<String> FAST_PREFIXES = List.of("/api/stations");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!"GET".equals(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String uri = request.getRequestURI();
        if (SLOW_PREFIXES.stream().anyMatch(uri::startsWith)) {
            response.setHeader("Cache-Control", "public, max-age=600, stale-while-revalidate=86400");
        } else if (FAST_PREFIXES.stream().anyMatch(uri::startsWith)) {
            // Availability is part of this payload; a long cache here would offer units that are gone.
            response.setHeader("Cache-Control", "public, max-age=60, stale-while-revalidate=300");
        }
        chain.doFilter(request, response);
    }
}
