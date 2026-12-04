package com.kyro.auth;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "login_throttle")
@Getter
@Setter
@NoArgsConstructor
public class LoginThrottle {
    @Id
    @Column(name = "key_hash", length = 64)
    private String keyHash;

    @Column(nullable = false)
    private int failures;

    @Column(name = "locked_until")
    private OffsetDateTime lockedUntil;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
