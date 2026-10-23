package com.andy.recallify.content.repository;

import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Mcq;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Map;

public interface FlashcardRepository extends JpaRepository<Flashcard, Long> {

    List<Flashcard> findBySetId(Long setId);
    List<Flashcard> findAllBySetIdIn(List<Long> setIds);
    boolean existsByIdAndSetId(Long id, Long setId);

    @Query("SELECT COUNT(f) FROM Flashcard f WHERE f.set.id = :setId")
    int countFlashcardsBySetId(@Param("setId") Long setId);

    @Query("SELECT f.set.id, COUNT(f) FROM Flashcard f WHERE f.set.id IN :setIds GROUP BY f.set.id")
    List<Object[]> countFlashcardsGroupedBySetIds(@Param("setIds") List<Long> setIds);

}
