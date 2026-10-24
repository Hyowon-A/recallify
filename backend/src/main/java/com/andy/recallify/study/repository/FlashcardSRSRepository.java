package com.andy.recallify.study.repository;

import com.andy.recallify.study.model.FlashcardSRS;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FlashcardSRSRepository extends JpaRepository<FlashcardSRS, Long> {
    Optional<FlashcardSRS> findByFlashcardId(Long flashcardId);
    List<FlashcardSRS> findAllByFlashcardIdIn(List<Long> flashcardIds);
    void deleteAllByFlashcardIdIn(List<Long> flashcardIds);
}
