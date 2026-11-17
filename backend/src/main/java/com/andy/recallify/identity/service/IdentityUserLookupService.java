package com.andy.recallify.identity.service;

import com.andy.recallify.identity.api.IdentityUserLookup;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class IdentityUserLookupService implements IdentityUserLookup {
    private final UserRepository userRepository;

    public IdentityUserLookupService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public boolean isSessionVersionCurrent(Long userId, long sessionVersion) {
        return userRepository.findById(userId)
                .map(user -> user.getSessionVersion() == sessionVersion)
                .orElse(false);
    }

    @Override
    public boolean tryConsumeGeneration(Long userId, LocalDate month, int limit) {
        return userRepository.consumeGeneration(userId, month, limit) == 1;
    }

    @Override
    public int generationsUsed(Long userId, LocalDate month) {
        return userRepository.generationsUsed(userId, month).orElse(0);
    }
}
