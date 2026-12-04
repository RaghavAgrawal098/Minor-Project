package com.kyro.proctoring;

/**
 * Face/biometric data lifecycle. Prompt 3 implements enrolment and encrypted storage (FACE_DATA_KEY);
 * until then this deletes nothing but gives account deletion and the admin tool a stable hook.
 */
public interface BiometricDataService {
    /** Permanently deletes all biometric data (embeddings, enrolment images) of a user. Returns items deleted. */
    int deleteAllForUser(Long userId);
}
