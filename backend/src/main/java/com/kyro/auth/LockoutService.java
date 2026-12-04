package com.kyro.auth;

import com.kyro.common.Texts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Account lockout with exponential back-off, persisted in Postgres (survives restarts) and keyed by the
 * hash of the normalized email so unknown and known emails behave identically.
 * After {@link #FREE_FAILURES} failures each further failure locks for 1, 2, 4 ... minutes (max {@link #MAX_LOCK_MINUTES}).
 */
@Service
@RequiredArgsConstructor
public class LockoutService {

    public static final int FREE_FAILURES = 5;
    public static final int MAX_LOCK_MINUTES = 60;

    private final LoginThrottleRepository repo;
    private final Clock clock;

    static String key(String email) {
        return Texts.sha256Hex("login:" + Texts.normalizeEmail(email));
    }

    @Transactional(readOnly = true)
    public boolean isLocked(String email) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        return repo.findById(key(email)).map(t -> t.getLockedUntil() != null && t.getLockedUntil().isAfter(now)).orElse(false);
    }

    /** Records a failure in its own transaction so it is kept even though the login request fails. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String email) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        LoginThrottle t = repo.findById(key(email)).orElseGet(() -> {
            LoginThrottle n = new LoginThrottle();
            n.setKeyHash(key(email));
            return n;
        });
        t.setFailures(t.getFailures() + 1);
        t.setUpdatedAt(now);
        if (t.getFailures() >= FREE_FAILURES) {
            int exp = Math.min(t.getFailures() - FREE_FAILURES, 6);
            t.setLockedUntil(now.plusMinutes(Math.min(1L << exp, MAX_LOCK_MINUTES)));
        }
        repo.save(t);
    }

    @Transactional
    public void reset(String email) {
        repo.deleteById(key(email));
    }
}
