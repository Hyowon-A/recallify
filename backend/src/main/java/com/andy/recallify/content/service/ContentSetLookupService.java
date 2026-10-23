package com.andy.recallify.content.service;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.repository.SetRepository;
import org.springframework.stereotype.Service;

@Service
public class ContentSetLookupService implements ContentSetLookupApi {
    private final SetRepository setRepository;

    public ContentSetLookupService(SetRepository setRepository) {
        this.setRepository = setRepository;
    }

    @Override
    public void requireExists(Long setId) {
        if (!setRepository.existsById(setId)) {
            throw new IllegalArgumentException("Set not found");
        }
    }
}
