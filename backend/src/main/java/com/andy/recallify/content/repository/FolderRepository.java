package com.andy.recallify.content.repository;

import com.andy.recallify.content.model.Folder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FolderRepository extends JpaRepository<Folder, Long> {
    boolean existsByTitleAndUserId(String title, Long userId);

    List<Folder> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Folder> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("DELETE FROM Folder f WHERE f.id = :folderId AND f.userId = :userId")
    int deleteOwnedFolder(@Param("folderId") Long folderId, @Param("userId") Long userId);
}
