package com.andy.recallify;

import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Mcq;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.content.service.FolderService;
import com.andy.recallify.content.service.SetService;
import com.andy.recallify.identity.model.PasswordResetCode;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.PasswordResetCodeRepository;
import com.andy.recallify.identity.repository.UserRepository;
import com.andy.recallify.identity.service.UserService;
import com.andy.recallify.study.api.ScoreApi;
import com.andy.recallify.study.api.ScoreEntry;
import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real-Postgres checks for what H2 could not prove: SRS rows survive reviews and honour their unique
 * constraint, score history is kept per user, and the schema's ON DELETE CASCADE removes everything
 * under a deleted set, folder or user. Nothing here rolls back, so every test commits and
 * {@link #cleanUp()} deletes the users (which cascades) to leave the shared container empty.
 */
@SpringBootTest(properties = {
        "JWT_SECRET_KEY=issue-pg-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@ActiveProfiles("test")
class PostgresPersistenceIT extends PostgresIT {

    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private SetRepository setRepository;
    @Autowired private McqRepository mcqRepository;
    @Autowired private FlashcardRepository flashcardRepository;
    @Autowired private PasswordResetCodeRepository resetCodeRepository;
    @Autowired private StudyProgressApi study;
    @Autowired private ScoreApi scores;
    @Autowired private SetService setService;
    @Autowired private FolderService folderService;
    @Autowired private UserService userService;
    @Autowired private JdbcTemplate jdbc;

    /** One user's folder with one set holding one MCQ and one flashcard, both with SRS rows and one score. */
    private record Tree(Long userId, Long folderId, Long setId, String publicSetId, Long mcqId, Long flashcardId) {}

    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
        assertThat(count("users", "1", 1)).as("users left over").isZero();
    }

    @Test
    void srsStateIsPersistedAndUpdatedByEachReview() {
        Tree t = tree("srs@example.com");

        study.review(StudyKind.FLASHCARD, t.flashcardId(), 3);
        study.review(StudyKind.FLASHCARD, t.flashcardId(), 3);

        StudyItemProgress card = study.progress(StudyKind.FLASHCARD, List.of(t.flashcardId())).get(t.flashcardId());
        assertThat(card.repetitions()).isEqualTo(2);
        assertThat(card.intervalHours()).isEqualTo(144f); // second successful review, grade 3
        // Read the row itself, not the service view: both timestamps must have been written.
        assertThat(jdbc.queryForObject("select repetitions from flashcard_srs where flashcard_id = ?", Integer.class, t.flashcardId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from flashcard_srs where flashcard_id = ? and last_reviewed_at is not null and next_review_at > last_reviewed_at",
                Integer.class, t.flashcardId())).isEqualTo(1);
        // The MCQ's own row is untouched.
        assertThat(study.progress(StudyKind.MCQ, List.of(t.mcqId())).get(t.mcqId()).repetitions()).isZero();
    }

    @Test
    void anItemCanOnlyHaveOneSrsRow() {
        Tree t = tree("unique@example.com");

        assertThatThrownBy(() -> study.initialize(StudyKind.MCQ, List.of(t.mcqId())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void scoreHistoryIsKeptPerUserAndSet() {
        Tree owner = tree("scores-owner@example.com");
        Long other = user("scores-other@example.com").getId();

        scores.record(owner.setId(), owner.userId(), 40);
        scores.record(owner.setId(), owner.userId(), 70);
        scores.record(owner.setId(), owner.userId(), 90);
        scores.record(owner.setId(), other, 55);

        // ponytail: findAllBySetIdAndUserId has no ORDER BY, so order is unspecified; add one if a history chart needs it.
        List<ScoreEntry> mine = scores.scores(owner.setId(), owner.userId());
        assertThat(mine).extracting(ScoreEntry::score).containsExactlyInAnyOrder(50, 40, 70, 90); // 50 is the score tree() seeds
        assertThat(mine).extracting(ScoreEntry::takenAt).doesNotContainNull();
        assertThat(scores.scores(owner.setId(), other)).extracting(ScoreEntry::score).containsExactly(55);
    }

    @Test
    void deletingASetRemovesItsCardsSrsRowsAndScoresOnly() {
        Tree gone = tree("set-gone@example.com");
        Tree kept = treeFor(gone.userId(), gone.folderId(), "Kept set");

        setService.deleteSetById(gone.publicSetId(), gone.userId());

        assertNothingLeft(gone);
        assertThat(count("sets", "id", kept.setId())).isEqualTo(1);
        assertThat(count("mcq_srs", "mcq_id", kept.mcqId())).isEqualTo(1);
        assertThat(count("flashcard_srs", "flashcard_id", kept.flashcardId())).isEqualTo(1);
        assertThat(count("scores", "set_id", kept.setId())).isEqualTo(1);
    }

    @Test
    void deletingAFolderCascadesThroughTheSchema() {
        Tree gone = tree("folder-gone@example.com");
        Tree kept = tree("folder-kept@example.com");

        folderService.deleteFolder(gone.folderId(), gone.userId()); // bulk JPQL delete: only the DB cascade can clean up below it

        assertNothingLeft(gone);
        assertThat(count("folders", "id", gone.folderId())).isZero();
        assertThat(count("folders", "id", kept.folderId())).isEqualTo(1);
        assertThat(count("scores", "set_id", kept.setId())).isEqualTo(1);
    }

    @Test
    void deletingAUserRemovesTheirContentScoresAndResetCodes() {
        Tree gone = tree("user-gone@example.com");
        Tree kept = tree("user-kept@example.com");
        scores.record(kept.setId(), gone.userId(), 80); // the departing user's score on someone else's set
        PasswordResetCode code = new PasswordResetCode();
        code.setUser(userRepository.findById(gone.userId()).orElseThrow());
        code.setHashedCode("hash");
        code.setExpiresAt(Instant.now().plusSeconds(300));
        resetCodeRepository.save(code);

        userService.deleteUser(gone.userId());

        assertNothingLeft(gone);
        assertThat(count("users", "id", gone.userId())).isZero();
        assertThat(count("folders", "user_id", gone.userId())).isZero();
        assertThat(count("password_reset_codes", "user_id", gone.userId())).isZero();
        assertThat(count("scores", "user_id", gone.userId())).isZero();
        // The other user keeps everything, and only the departed user's score on their set is gone.
        assertThat(count("sets", "id", kept.setId())).isEqualTo(1);
        assertThat(count("mcq_srs", "mcq_id", kept.mcqId())).isEqualTo(1);
        assertThat(count("scores", "set_id", kept.setId())).isEqualTo(1);
    }

    private void assertNothingLeft(Tree t) {
        assertThat(count("sets", "id", t.setId())).isZero();
        assertThat(count("mcqs", "id", t.mcqId())).isZero();
        assertThat(count("flashcards", "id", t.flashcardId())).isZero();
        assertThat(count("mcq_srs", "mcq_id", t.mcqId())).isZero();
        assertThat(count("flashcard_srs", "flashcard_id", t.flashcardId())).isZero();
        assertThat(count("scores", "set_id", t.setId())).isZero();
    }

    private int count(String table, String column, Object value) {
        // Test-only: table and column names are literals above.
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, value);
    }

    private User user(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("test-password");
        user.setName("Test");
        return userRepository.save(user);
    }

    private Tree tree(String email) {
        User user = user(email);
        Folder folder = new Folder();
        folder.setUserId(user.getId());
        folder.setTitle("Folder");
        folder = folderRepository.save(folder);
        return treeFor(user.getId(), folder.getId(), "Set");
    }

    private Tree treeFor(Long userId, Long folderId, String title) {
        Set set = new Set();
        set.setUserId(userId);
        set.setFolder(folderRepository.findById(folderId).orElseThrow());
        set.setTitle(title);
        set.setPublic(false);
        set = setRepository.save(set);

        Mcq mcq = new Mcq();
        mcq.setSet(set);
        mcq.setQuestion("Question?");
        mcq.setOption1("a");
        mcq.setOption2("b");
        mcq.setOption3("c");
        mcq.setOption4("d");
        mcq.setAnswer(1);
        mcq = mcqRepository.save(mcq);

        Flashcard card = new Flashcard();
        card.setSet(set);
        card.setFront("Front");
        card.setBack("Back");
        card = flashcardRepository.save(card);

        study.initialize(StudyKind.MCQ, List.of(mcq.getId()));
        study.initialize(StudyKind.FLASHCARD, List.of(card.getId()));
        scores.record(set.getId(), userId, 50);
        return new Tree(userId, folderId, set.getId(), set.getPublicId().toString(), mcq.getId(), card.getId());
    }
}
