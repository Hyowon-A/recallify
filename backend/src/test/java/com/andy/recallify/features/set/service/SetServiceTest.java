package com.andy.recallify.features.set.service;

import com.andy.recallify.features.set.model.Folder;
import com.andy.recallify.features.set.model.Set;
import com.andy.recallify.features.set.repository.FolderRepository;
import com.andy.recallify.features.set.repository.SetRepository;
import com.andy.recallify.features.user.model.User;
import com.andy.recallify.features.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:set-deletion-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import(SetService.class)
class SetServiceTest {

    @Autowired private SetService setService;
    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private SetRepository setRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void deleteSetByIdDeletesOwnedSetWithLazyUserOwnershipCheck() {
        Long setId = new TransactionTemplate(transactionManager).execute(status -> {
            User user = new User();
            user.setEmail("owner@example.com");
            user.setPassword("password");
            user.setName("Owner");
            userRepository.save(user);

            Folder folder = new Folder();
            folder.setUser(user);
            folder.setTitle("Folder");
            folderRepository.save(folder);

            Set set = new Set();
            set.setUser(user);
            set.setFolder(folder);
            set.setTitle("Set to delete");
            set.setPublic(false);
            setRepository.saveAndFlush(set);
            return set.getId();
        });

        setService.deleteSetById(setId, "owner@example.com");

        assertThat(setRepository.existsById(setId)).isFalse();
    }
}
