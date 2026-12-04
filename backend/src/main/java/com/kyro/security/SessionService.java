package com.kyro.security;

import com.kyro.common.Texts;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Creates, lists and revokes JDBC-backed sessions. Public session handles are SHA-256 hashes of the
 * real session id: the real id is a bearer credential and is never returned by the API.
 */
@Service
public class SessionService {

    public static final String ATTR_IP = "kyro.ip";
    public static final String ATTR_UA = "kyro.ua";
    public static final String ATTR_LOGIN_AT = "kyro.loginAt";

    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final ClientIpResolver ipResolver;

    public SessionService(FindByIndexNameSessionRepository<? extends Session> sessions, ClientIpResolver ipResolver) {
        this.sessions = sessions;
        this.ipResolver = ipResolver;
    }

    public record SessionInfo(String id, Instant createdAt, Instant lastAccessedAt, String ipAddress, String userAgent, boolean current) {}

    /** Authenticates the current request/session as {@code user}, rotating the session id (fixation defence). */
    public void startSession(SessionUser user, HttpServletRequest request) {
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().toUpperCase())));
        SecurityContext sc = SecurityContextHolder.createEmptyContext();
        sc.setAuthentication(auth);
        SecurityContextHolder.setContext(sc);
        HttpSession session = request.getSession(true);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, sc);
        session.setAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, user.getName());
        session.setAttribute(ATTR_IP, ipResolver.resolve(request));
        session.setAttribute(ATTR_UA, Texts.truncate(request.getHeader("User-Agent"), 300));
        session.setAttribute(ATTR_LOGIN_AT, Instant.now().toEpochMilli());
    }

    public void logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    public List<SessionInfo> list(Long userId, HttpServletRequest request) {
        String currentHash = currentHash(request);
        Map<String, ? extends Session> found = sessions.findByPrincipalName(String.valueOf(userId));
        return found.values().stream()
                .map(s -> new SessionInfo(Texts.sha256Hex(s.getId()), s.getCreationTime(), s.getLastAccessedTime(),
                        s.getAttribute(ATTR_IP), s.getAttribute(ATTR_UA), Texts.sha256Hex(s.getId()).equals(currentHash)))
                .sorted(Comparator.comparing(SessionInfo::lastAccessedAt).reversed())
                .toList();
    }

    /** Revokes one session of the user by its public handle. Returns false if not found. */
    public boolean revoke(Long userId, String handle) {
        Map<String, ? extends Session> found = sessions.findByPrincipalName(String.valueOf(userId));
        for (String id : found.keySet()) {
            if (Texts.sha256Hex(id).equals(handle)) {
                sessions.deleteById(id);
                return true;
            }
        }
        return false;
    }

    /** Revokes every session of the user (optionally keeping the caller's own). Returns the count removed. */
    public int revokeAll(Long userId, HttpServletRequest keepCurrentOf) {
        String keep = keepCurrentOf != null && keepCurrentOf.getSession(false) != null ? keepCurrentOf.getSession(false).getId() : null;
        Map<String, ? extends Session> found = sessions.findByPrincipalName(String.valueOf(userId));
        int n = 0;
        for (String id : found.keySet()) {
            if (id.equals(keep)) continue;
            sessions.deleteById(id);
            n++;
        }
        return n;
    }

    private String currentHash(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        return s == null ? null : Texts.sha256Hex(s.getId());
    }
}
