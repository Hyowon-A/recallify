package com.andy.recallify.content.service;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.study.repository.McqSRSRepository;
import com.andy.recallify.study.repository.FlashcardSRSRepository;
import com.andy.recallify.identity.service.IdentityUserLookupService;
import com.andy.recallify.study.service.StudyProgressService;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({SetService.class, IdentityUserLookupService.class, StudyProgressService.class})
class SetServiceIT extends PostgresIT {

    @Autowired private SetService setService;
    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private SetRepository setRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    // This test commits, and the Postgres container is shared by every IT: remove its user (the schema cascades).
    @AfterEach
    void cleanUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> userRepository.deleteAll());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void deleteSetByIdDeletesOwnedSetUsingOwnerId() {
        Long setId = new TransactionTemplate(transactionManager).execute(status -> {
            User user = new User();
            user.setEmail("owner@example.com");
            user.setPassword("password");
            user.setName("Owner");
            userRepository.save(user);

            Folder folder = new Folder();
            folder.setUserId(user.getId());
            folder.setTitle("Folder");
            folderRepository.save(folder);

            Set set = new Set();
            set.setUserId(user.getId());
            set.setFolder(folder);
            set.setTitle("Set to delete");
            set.setPublic(false);
            setRepository.saveAndFlush(set);
            return set.getId();
        });

        setService.deleteSetById(setRepository.findById(setId).orElseThrow().getPublicId().toString(), userRepository.findAll().get(0).getId());

        assertThat(setRepository.existsById(setId)).isFalse();
    }
}
