package com.andy.recallify.study.repository;

import com.andy.recallify.study.model.McqSRS;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface McqSRSRepository extends JpaRepository<McqSRS, Long> {
    Optional<McqSRS> findByMcqId(Long mcqId);
    List<McqSRS> findAllByMcqIdIn(List<Long> mcqIds);
    void deleteAllByMcqIdIn(List<Long> mcqIds);
}
