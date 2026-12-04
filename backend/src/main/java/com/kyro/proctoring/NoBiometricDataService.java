package com.kyro.proctoring;

import org.springframework.stereotype.Service;

/** Placeholder until face enrolment exists (Prompt 3): there is no biometric data to delete yet. */
@Service
public class NoBiometricDataService implements BiometricDataService {
    @Override
    public int deleteAllForUser(Long userId) {
        return 0;
    }
}
