package com.powerbank.security;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import com.powerbank.feature.customer.data.AccountStatus;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.feature.auth.domain.SessionService;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Reads "Authorization: Bearer <token>" and sets the authenticated user id. Invalid tokens are ignored. */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserAccountRepository users;
    private final SessionService sessions;

    public JwtAuthFilter(JwtService jwtService, UserAccountRepository users, SessionService sessions) {
        this.jwtService = jwtService;
        this.users = users;
        this.sessions = sessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                long userId = jwtService.userIdFrom(header.substring(7));
                int tokenVersion = jwtService.authVersionFrom(header.substring(7));
                var user = users.findById(userId).orElse(null);
                // A retired account is refused here too: deleting the account removes its sessions,
                // and a token issued before that must not outlive the delete if a row survived.
                if (user == null || user.isDeleted() || user.getAccountStatus() != AccountStatus.ACTIVE
                        || user.getAuthVersion() != tokenVersion) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                String sessionId = jwtService.sessionIdFrom(header.substring(7));
                // A token whose session row was revoked stops working immediately.
                if (!sessions.isActive(sessionId)) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                sessions.touch(sessionId);
                // The controller can reuse the row this filter already loaded instead of reading it again.
                request.setAttribute("pb.user", user);
                var auth = new UsernamePasswordAuthenticationToken(userId, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (RuntimeException expiredOrInvalid) {
                // The client sent a token that no longer works. Answer 401, not an anonymous 403:
                // the app clears its token on 401 and shows a clean sign-in instead of an error banner.
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
