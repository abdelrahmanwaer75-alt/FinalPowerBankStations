package com.powerbank.feature.auth.domain;

import com.powerbank.feature.auth.presentation.SessionResponse;
import com.powerbank.feature.auth.data.AuthSession;
import com.powerbank.feature.auth.data.AuthSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The signed-in devices of one account: open one at sign-in, list them, revoke them one by one. */
@Service
@Transactional
public class SessionService {

    private final AuthSessionRepository sessions;

    public SessionService(AuthSessionRepository sessions) {
        this.sessions = sessions;
    }

    public String open(long userId, String ip, String userAgent) {
        String id = UUID.randomUUID().toString();
        sessions.save(new AuthSession(id, userId, ip, userAgent));
        return id;
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> list(long userId, String currentSessionId) {
        return sessions.findByUserIdOrderByLastSeenAtDesc(userId).stream()
                .map(s -> new SessionResponse(s.getId(), s.getCreatedAt(), s.getLastSeenAt(),
                        s.getIp(), s.getUserAgent(), s.isActive(),
                        currentSessionId != null && currentSessionId.equals(s.getId())))
                .toList();
    }

    /** True when the token's session still exists and was not revoked. Tokens without one are accepted. */
    public boolean isActive(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return true;
        return sessions.findById(sessionId).map(AuthSession::isActive).orElse(false);
    }

    /** Records activity at most every five minutes, so a page load does not write on every request. */
    public void touch(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return;
        sessions.findById(sessionId).ifPresent(s -> {
            if (s.isActive() && s.getLastSeenAt().isBefore(Instant.now().minus(Duration.ofMinutes(5)))) {
                s.touch();
            }
        });
    }

    public void revoke(long userId, String sessionId) {
        sessions.findByIdAndUserId(sessionId, userId).ifPresent(AuthSession::revoke);
    }

    public void revokeAll(long userId, String keepSessionId) {
        for (AuthSession s : sessions.findByUserIdOrderByLastSeenAtDesc(userId)) {
            if (s.isActive() && !s.getId().equals(keepSessionId)) s.revoke();
        }
    }

    public void revokeEverySession(long userId) {
        for (AuthSession s : sessions.findByUserIdOrderByLastSeenAtDesc(userId)) {
            if (s.isActive()) s.revoke();
        }
    }
}
