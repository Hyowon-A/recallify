package com.andy.recallify.study.repository;

import com.andy.recallify.study.model.McqScore;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScoreRepository extends JpaRepository<McqScore, Long> {
    List<McqScore> findAllBySetId(Long setId);
    void deleteAllBySetId(Long setId);
}
