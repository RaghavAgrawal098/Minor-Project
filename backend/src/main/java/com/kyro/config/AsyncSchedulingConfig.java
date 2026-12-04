package com.kyro.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Schedulers are idempotent with catch-up (the Render free instance sleeps). Disabled in tests. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "kyro.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class AsyncSchedulingConfig {
}
