package com.andy.recallify.identity.repository;

import com.andy.recallify.identity.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    // One atomic statement: a new month restarts the count at 1, otherwise it counts up to the limit.
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update User u set u.generationCount = case when u.generationMonth = :month then u.generationCount + 1 else 1 end, "
            + "u.generationMonth = :month "
            + "where u.email = :email and (u.generationMonth is null or u.generationMonth <> :month or u.generationCount < :limit)")
    int consumeGeneration(@Param("email") String email, @Param("month") LocalDate month, @Param("limit") int limit);

    @Query("select case when u.generationMonth = :month then u.generationCount else 0 end from User u where u.email = :email")
    Optional<Integer> generationsUsed(@Param("email") String email, @Param("month") LocalDate month);
}
