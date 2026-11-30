package com.andy.recallify.content.controller;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import com.andy.recallify.shared.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_SECRET_KEY=issue-11-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SetMetadataAuthorizationIT extends PostgresIT {
    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private SetRepository setRepository;

    private String ownerToken;
    private String viewerToken;
    private Long privateSetId;
    private Long publicSetId;
    private String privateSetPublicId;
    private String publicSetPublicId;

    @BeforeEach
    void createOwnerViewerAndSets() {
        User owner = user("owner@example.com", "Owner");
        User viewer = user("viewer@example.com", "Viewer");
        Folder privateFolder = new Folder();
        privateFolder.setUserId(owner.getId());
        privateFolder.setTitle("Owner's private folder");
        folderRepository.saveAndFlush(privateFolder);

        Set privateSet = set(owner, privateFolder, "Private set", false);
        Set publicSet = set(owner, privateFolder, "Public set", true);
        setRepository.saveAndFlush(privateSet);
        setRepository.saveAndFlush(publicSet);

        ownerToken = "Bearer " + jwtUtil.generateAccessToken(owner.getId(), owner.getSessionVersion());
        viewerToken = "Bearer " + jwtUtil.generateAccessToken(viewer.getId(), viewer.getSessionVersion());
        privateSetId = privateSet.getId();
        publicSetId = publicSet.getId();
        privateSetPublicId = privateSet.getPublicId().toString();
        publicSetPublicId = publicSet.getPublicId().toString();
    }

    @Test
    void metadataEnforcesOwnershipVisibilityAndAuthentication() throws Exception {
        mockMvc.perform(get("/api/set/meta/{id}", privateSetId).header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.isOwner").value(true))
                .andExpect(jsonPath("$.id").value(privateSetPublicId))
                .andExpect(jsonPath("$.folderTitle").value("Owner's private folder"));

        mockMvc.perform(get("/api/set/meta/{id}", privateSetPublicId).header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(privateSetPublicId));

        mockMvc.perform(get("/api/set/meta/{id}", privateSetId).header("Authorization", viewerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Set not found"));

        mockMvc.perform(get("/api/set/meta/{id}", privateSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Set not found"));

        mockMvc.perform(get("/api/set/meta/{id}", publicSetId).header("Authorization", viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isOwner").value(false))
                .andExpect(jsonPath("$.folderId").value(nullValue()))
                .andExpect(jsonPath("$.folderTitle").value(nullValue()))
                .andExpect(jsonPath("$.folderPublicId").value(nullValue()));

        mockMvc.perform(get("/api/set/meta/{id}", publicSetPublicId).header("Authorization", viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(publicSetPublicId));

        mockMvc.perform(get("/api/set/meta/{id}", Long.MAX_VALUE).header("Authorization", viewerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Set not found"));

        mockMvc.perform(get("/api/set/meta/{id}", publicSetId))
                .andExpect(status().isUnauthorized());
    }

    private User user(String email, String name) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("test-password");
        user.setName(name);
        return userRepository.saveAndFlush(user);
    }

    private Set set(User owner, Folder folder, String title, boolean isPublic) {
        Set set = new Set();
        set.setUserId(owner.getId());
        set.setFolder(folder);
        set.setTitle(title);
        set.setPublic(isPublic);
        return set;
    }
}
