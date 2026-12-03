package com.quizcraft.service;

import com.quizcraft.repository.AttemptRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AttemptExpiryScheduler {
    private final AttemptRepository attempts;

    public AttemptExpiryScheduler(AttemptRepository attempts) {
        this.attempts = attempts;
    }

    @Scheduled(fixedDelay = 1000)
    public void submitExpiredAttempts() {
        attempts.finishExpiredAttempts();
    }
}
