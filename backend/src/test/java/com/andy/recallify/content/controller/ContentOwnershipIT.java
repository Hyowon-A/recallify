package com.andy.recallify.content.controller;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Mcq;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.generation.api.GenerationApi;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import com.andy.recallify.shared.security.JwtUtil;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import com.andy.recallify.study.model.McqSRS;
import com.andy.recallify.study.repository.McqSRSRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_SECRET_KEY=issue-30-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContentOwnershipIT extends PostgresIT {
    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private SetRepository setRepository;
    @Autowired private FlashcardRepository flashcardRepository;
    @Autowired private McqRepository mcqRepository;
    @Autowired private McqSRSRepository mcqSRSRepository;
    @Autowired private StudyProgressApi studyProgressApi;
    @MockitoBean private GenerationApi generationApi;

    private String ownerToken;
    private String viewerToken;
    private Long privateSetId;
    private String privateSetPublicId;
    private String publicSetPublicId;
    private Long flashcardId;
    private Long mcqId;
    private Long viewerFolderId;

    @BeforeEach
    void createOwnerViewerAndContent() {
        User owner = user("owner@example.com", "Owner");
        User viewer = user("viewer@example.com", "Viewer");
        Folder ownerFolder = folder(owner, "Owner folder");
        Folder viewerFolder = folder(viewer, "Viewer folder");
        Set privateSet = set(owner, ownerFolder, "Private set", false);
        Set publicSet = set(owner, ownerFolder, "Public set", true);

        Flashcard flashcard = new Flashcard();
        flashcard.setSet(privateSet);
        flashcard.setFront("Front");
        flashcard.setBack("Back");
        flashcard = flashcardRepository.saveAndFlush(flashcard);

        Mcq mcq = new Mcq();
        mcq.setSet(privateSet);
        mcq.setQuestion("Question");
        mcq.setOption1("Answer");
        mcq.setAnswer(1);
        mcq = mcqRepository.saveAndFlush(mcq);
        studyProgressApi.initialize(StudyKind.FLASHCARD, java.util.List.of(flashcard.getId()));
        studyProgressApi.initialize(StudyKind.MCQ, java.util.List.of(mcq.getId()));

        ownerToken = "Bearer " + jwtUtil.generateAccessToken(owner.getId(), owner.getSessionVersion());
        viewerToken = "Bearer " + jwtUtil.generateAccessToken(viewer.getId(), viewer.getSessionVersion());
        privateSetId = privateSet.getId();
        privateSetPublicId = privateSet.getPublicId().toString();
        publicSetPublicId = publicSet.getPublicId().toString();
        flashcardId = flashcard.getId();
        mcqId = mcq.getId();
        viewerFolderId = viewerFolder.getId();
    }

    @Test
    void contentReadsAndSrsUpdatesEnforceOwnershipAndPublicVisibility() throws Exception {
        mockMvc.perform(get("/api/flashcard/get/{id}", privateSetPublicId).header("Authorization", ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/flashcard/get/{id}", privateSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/flashcard/get/{id}", publicSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/flashcard/get/{id}", Long.MAX_VALUE).header("Authorization", viewerToken))
                .andExpect(status().isNotFound());
        // Legacy numeric ids only resolve on /api/set/meta (for old bookmarks), not here.
        mockMvc.perform(get("/api/flashcard/get/{id}", privateSetId).header("Authorization", ownerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/mcq/get/{id}", privateSetPublicId).header("Authorization", ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/mcq/get/{id}", privateSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/mcq/get/{id}", publicSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/mcq/get/{id}", Long.MAX_VALUE).header("Authorization", viewerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/flashcard/SRS/update/{id}", flashcardId)
                        .header("Authorization", viewerToken).contentType(MediaType.APPLICATION_JSON).content("{\"grade\":3}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/flashcard/SRS/update/{id}", flashcardId)
                        .header("Authorization", ownerToken).contentType(MediaType.APPLICATION_JSON).content("{\"grade\":3}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/mcq/SRS/update/{id}", mcqId)
                        .header("Authorization", viewerToken).contentType(MediaType.APPLICATION_JSON).content("{\"grade\":3}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/mcq/SRS/update/{id}", mcqId)
                        .header("Authorization", ownerToken).contentType(MediaType.APPLICATION_JSON).content("{\"grade\":3}"))
                .andExpect(status().isOk());
    }

    @Test
    void scoreCopyAndGenerationRoutesEnforceAccessBeforeSideEffects() throws Exception {
        mockMvc.perform(post("/api/score/store").header("Authorization", viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"setId\":\"%s\",\"score\":7}".formatted(privateSetPublicId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/score/store").header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"setId\":\"%s\",\"score\":7}".formatted(privateSetPublicId)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/score/get/{id}", privateSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/score/get/{id}", privateSetPublicId).header("Authorization", ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/score/get/{id}", publicSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/score/get/{id}", Long.MAX_VALUE).header("Authorization", viewerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/score/get/{id}", privateSetId).header("Authorization", ownerToken))
                .andExpect(status().isNotFound());

        String copyRequest = "{\"folderId\":%d}".formatted(viewerFolderId);
        mockMvc.perform(post("/api/set/copy/{id}", privateSetPublicId).header("Authorization", viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(copyRequest))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/set/copy/{id}", publicSetPublicId).header("Authorization", viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(copyRequest))
                .andExpect(status().isOk());

        MockMultipartFile file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        mockMvc.perform(multipart("/api/mcq/generate-from-pdf")
                        .file(file).param("setId", privateSetPublicId).param("count", "1").param("level", "easy")
                        .header("Authorization", viewerToken))
                .andExpect(status().isForbidden());
        verifyNoInteractions(generationApi);
    }

    @Test
    void srsReviewUsesStoredScheduleAndRejectsInvalidGrades() throws Exception {
        McqSRS progress = mcqSRSRepository.findByMcqId(mcqId).orElseThrow();
        progress.setInterval_hours(30);
        progress.setEf(2.5f);
        progress.setRepetitions(3);
        progress.setLastReviewedAt(Timestamp.from(Instant.parse("2026-10-01T00:00:00Z")));
        progress.setNextReviewAt(Timestamp.from(Instant.parse("2026-10-02T00:00:00Z")));
        mcqSRSRepository.saveAndFlush(progress);

        mockMvc.perform(post("/api/mcq/SRS/update/{id}", mcqId).header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":3,\"ef\":100,\"interval_hours\":99999,\"repetitions\":999}"))
                .andExpect(status().isOk());

        McqSRS reviewed = mcqSRSRepository.findByMcqId(mcqId).orElseThrow();
        assertThat(reviewed.getEf()).isEqualTo(2.5f);
        assertThat(reviewed.getInterval_hours()).isEqualTo(75);
        assertThat(reviewed.getRepetitions()).isEqualTo(4);

        mockMvc.perform(post("/api/mcq/SRS/update/{id}", mcqId).header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":5}"))
                .andExpect(status().isBadRequest());
        assertThat(reviewed.getInterval_hours()).isEqualTo(75);
        assertThat(reviewed.getRepetitions()).isEqualTo(4);
    }

    private User user(String email, String name) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("test-password");
        user.setName(name);
        return userRepository.saveAndFlush(user);
    }

    private Folder folder(User owner, String title) {
        Folder folder = new Folder();
        folder.setUserId(owner.getId());
        folder.setTitle(title);
        return folderRepository.saveAndFlush(folder);
    }

    private Set set(User owner, Folder folder, String title, boolean isPublic) {
        Set set = new Set();
        set.setUserId(owner.getId());
        set.setFolder(folder);
        set.setTitle(title);
        set.setPublic(isPublic);
        return setRepository.saveAndFlush(set);
    }
}
