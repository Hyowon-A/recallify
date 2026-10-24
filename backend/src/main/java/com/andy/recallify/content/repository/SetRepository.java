package com.andy.recallify.content.repository;

import com.andy.recallify.content.model.Set;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SetRepository extends JpaRepository<Set, Long> {

    Optional<Set> findById(Long id);

    List<Set> findAllByIsPublicTrue();

    boolean existsByTitleAndUserId(String title, Long userId);

    List<Set> findAllByUserId(Long userId);

    List<Set> findAllByFolderIdAndUserId(Long folderId, Long userId);
}
