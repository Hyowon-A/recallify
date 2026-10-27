package com.andy.recallify.identity.service;

import com.andy.recallify.identity.api.IdentityUserLookup;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class IdentityUserLookupService implements IdentityUserLookup {
    private final UserRepository userRepository;

    public IdentityUserLookupService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public Long requireIdByEmail(String email) {
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    @Override
    public boolean isSessionVersionCurrent(String email, long sessionVersion) {
        return userRepository.findByEmail(email)
                .map(user -> user.getSessionVersion() == sessionVersion)
                .orElse(false);
    }
}
