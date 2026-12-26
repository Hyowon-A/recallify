package com.andy.recallify;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every route as the owner, another user and an anonymous caller. Each route also appears in
 * {@link #routes()} or {@link #PUBLIC}, and {@link #everyRouteIsCovered()} fails when a new route is missing.
 * Tokens in paths/bodies: @privateSet, @publicSet, @myFolder (the caller's own), @ownerFolder,
 * @emptyFolder, @flashcard, @mcq.
 */
@SpringBootTest(properties = {
        "JWT_SECRET_KEY=matrix-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthorizationMatrixIT extends PostgresIT {
    /** Owner-only data is invisible to others (404) or read-only (403). OK = any status except 401/403/404. */
    static final int OK = -1;

    record Route(String method, String pattern, String path, String body, int owner, int other, int anon) {}

    static Route route(String method, String pattern, String path, String body, int owner, int other, int anon) {
        return new Route(method, pattern, path, body, owner, other, anon);
    }

    static List<Route> routes() {
        return List.of(
                // sets
                route("GET", "/api/set/my", "/api/set/my", null, 200, 200, 401),
                route("GET", "/api/set/meta/{setId}", "/api/set/meta/@privateSet", null, 200, 404, 401),
                route("GET", "/api/set/meta/{setId}", "/api/set/meta/@publicSet", null, 200, 200, 401),
                route("GET", "/api/set/public", "/api/set/public", null, 404, 404, 401), // library disabled for launch
                route("POST", "/api/set/create", "/api/set/create", "{\"title\":\"New\",\"isPublic\":false,\"folderId\":@myFolder}", 200, 200, 401),
                route("POST", "/api/set/edit", "/api/set/edit", "{\"setId\":\"@privateSet\",\"title\":\"Renamed\"}", 200, 403, 401),
                route("POST", "/api/set/copy/{sourceSetId}", "/api/set/copy/@privateSet", "{\"folderId\":@myFolder}", 200, 404, 401),
                route("POST", "/api/set/copy/{sourceSetId}", "/api/set/copy/@publicSet", "{\"folderId\":@myFolder}", 200, 200, 401),
                route("DELETE", "/api/set/delete/{setId}", "/api/set/delete/@privateSet", null, 200, 403, 401),
                // folders
                route("GET", "/api/folder/my", "/api/folder/my", null, 200, 200, 401),
                route("POST", "/api/folder/create", "/api/folder/create", "{\"title\":\"Fresh\",\"isPublic\":false}", 200, 200, 401),
                route("POST", "/api/folder/edit", "/api/folder/edit", "{\"folderId\":@ownerFolder,\"title\":\"Renamed\"}", 200, 404, 401),
                route("GET", "/api/folder/{folderId}/sets", "/api/folder/@ownerFolder/sets", null, 200, 404, 401),
                route("DELETE", "/api/folder/delete/{folderId}", "/api/folder/delete/@emptyFolder", null, 200, 404, 401),
                // flashcards
                route("GET", "/api/flashcard/get/{setId}", "/api/flashcard/get/@privateSet", null, 200, 404, 401),
                route("GET", "/api/flashcard/get/{setId}", "/api/flashcard/get/@publicSet", null, 200, 200, 401),
                route("POST", "/api/flashcard/SRS/update/{id}", "/api/flashcard/SRS/update/@flashcard", "{\"grade\":3}", 200, 403, 401),
                route("POST", "/api/flashcard/generate-from-pdf", "/api/flashcard/generate-from-pdf", "multipart:@privateSet", OK, 403, 401),
                // mcqs
                route("GET", "/api/mcq/get/{setId}", "/api/mcq/get/@privateSet", null, 200, 404, 401),
                route("GET", "/api/mcq/get/{setId}", "/api/mcq/get/@publicSet", null, 200, 200, 401),
                route("POST", "/api/mcq/SRS/update/{id}", "/api/mcq/SRS/update/@mcq", "{\"grade\":3}", 200, 403, 401),
                route("POST", "/api/mcq/generate-from-pdf", "/api/mcq/generate-from-pdf", "multipart:@privateSet", OK, 403, 401),
                // scores
                route("POST", "/api/score/store", "/api/score/store", "{\"setId\":\"@privateSet\",\"score\":5}", 200, 403, 401),
                route("GET", "/api/score/get/{setId}", "/api/score/get/@privateSet", null, 200, 404, 401),
                route("GET", "/api/score/get/{setId}", "/api/score/get/@publicSet", null, 200, 200, 401),
                route("GET", "/api/generation/requestsRemaining", "/api/generation/requestsRemaining", null, 200, 200, 401),
                // account (acts on the caller's own account)
                route("PUT", "/api/user/edit", "/api/user/edit", "{\"name\":\"Renamed\"}", 200, 200, 401),
                route("POST", "/api/user/logout", "/api/user/logout", null, 200, 200, 401),
                route("DELETE", "/api/user/me", "/api/user/me", null, 204, 204, 401),
                // utility routes the frontend does not use: any signed-in user, nobody anonymous
                route("POST", "/ai/generateMcqs", "/ai/generateMcqs", "{\"text\":\"\",\"count\":\"1\"}", 400, 400, 401),
                route("POST", "/ai/generateFlashcards", "/ai/generateFlashcards", "{\"text\":\"\",\"count\":\"1\"}", 400, 400, 401),
                route("POST", "/api/upload/pdf", "/api/upload/pdf", "multipart:", OK, OK, 401));
    }

    /** Routes open to anonymous callers on purpose; each is exercised in {@link #publicRoutesAreReachableAnonymously}. */
    static final java.util.Set<String> PUBLIC = java.util.Set.of(
            "POST /api/user/register", "POST /api/user/login", "POST /api/user/google",
            "POST /api/user/sendResetCode", "POST /api/user/verifyResetCode", "PUT /api/user/resetPassword",
            "POST /api/user/refresh");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private SetRepository setRepository;
    @Autowired private FlashcardRepository flashcardRepository;
    @Autowired private McqRepository mcqRepository;
    @Autowired private StudyProgressApi studyProgressApi;
    // The actuator adds its own handler mapping; this one holds the application controllers.
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;
    @MockitoBean private GenerationApi generationApi;

    private String ownerToken;
    private String otherToken;
    private final Map<String, String> ids = new HashMap<>();
    private Long ownerFolderId;
    private Long otherFolderId;
    private static int nextIp;

    @BeforeEach
    void seed() {
        User owner = user("owner@example.com");
        User other = user("other@example.com");
        Folder ownerFolder = folder(owner, "Owner folder");
        Folder otherFolder = folder(other, "Other folder");
        Folder emptyFolder = folder(owner, "Empty folder");
        Set privateSet = set(owner, ownerFolder, "Private", false);
        Set publicSet = set(owner, ownerFolder, "Public", true);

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
        studyProgressApi.initialize(StudyKind.FLASHCARD, List.of(flashcard.getId()));
        studyProgressApi.initialize(StudyKind.MCQ, List.of(mcq.getId()));

        ownerToken = "Bearer " + jwtUtil.generateAccessToken(owner.getId(), owner.getSessionVersion());
        otherToken = "Bearer " + jwtUtil.generateAccessToken(other.getId(), other.getSessionVersion());
        ownerFolderId = ownerFolder.getId();
        otherFolderId = otherFolder.getId();
        ids.put("@privateSet", privateSet.getPublicId().toString());
        ids.put("@publicSet", publicSet.getPublicId().toString());
        ids.put("@ownerFolder", String.valueOf(ownerFolder.getId()));
        ids.put("@emptyFolder", String.valueOf(emptyFolder.getId()));
        ids.put("@flashcard", String.valueOf(flashcard.getId()));
        ids.put("@mcq", String.valueOf(mcq.getId()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("routes")
    void routeStatusPerCaller(Route r) throws Exception {
        // Destructive owner call goes last so the other callers still see the data.
        check(r, "other", otherToken, r.other(), otherFolderId);
        check(r, "anonymous", null, r.anon(), null);
        check(r, "owner", ownerToken, r.owner(), ownerFolderId);
    }

    @Test
    void healthChecksAreAnonymousButOtherActuatorEndpointsAreNot() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }

    @Test
    void preflightResponsesAreCacheable() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/set/my")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Access-Control-Max-Age", "3600"));
    }

    @Test
    void everyRouteIsCovered() {
        java.util.Set<String> covered = routes().stream()
                .map(r -> r.method() + " " + r.pattern()).collect(Collectors.toSet());
        covered.addAll(PUBLIC);
        java.util.Set<String> actual = handlerMapping.getHandlerMethods().entrySet().stream()
                .filter(e -> !e.getValue().getBeanType().getPackageName().startsWith("org.springframework"))
                .flatMap(e -> describe(e.getKey()))
                .collect(Collectors.toSet());
        assertThat(actual).as("routes missing from the authorisation matrix").isSubsetOf(covered);
    }

    @Test
    void publicRoutesAreReachableAnonymously() throws Exception {
        mockMvc.perform(post("/api/user/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/user/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Incorrect email or password"));
        // Reaches the controller (its own error body) whether or not GOOGLE_CLIENT_ID is set.
        mockMvc.perform(post("/api/user/google").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Google")));
        mockMvc.perform(post("/api/user/sendResetCode").contentType(MediaType.TEXT_PLAIN).content("nobody@example.com"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/user/verifyResetCode").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/user/resetPassword").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"code\":\"123456\",\"newPassword\":\"Password123\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/user/refresh").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void scoreHistoryIsPerCaller() throws Exception {
        String publicSet = ids.get("@publicSet");
        mockMvc.perform(post("/api/score/store").header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"setId\":\"" + publicSet + "\",\"score\":7}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/score/get/{id}", publicSet).header("Authorization", ownerToken))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/score/get/{id}", publicSet).header("Authorization", otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private void check(Route r, String who, String token, int expected, Long myFolder) throws Exception {
        AbstractMockHttpServletRequestBuilder<?> req = build(r, myFolder);
        if (token != null) req.header("Authorization", token);
        // A fresh client address per call keeps the per-IP generation limit out of the way.
        String ip = "10.0." + (nextIp / 250) + "." + (nextIp++ % 250 + 1);
        req.with(call -> { call.setRemoteAddr(ip); return call; });
        int actual = mockMvc.perform(req).andReturn().getResponse().getStatus();
        String label = who + " " + r.method() + " " + fill(r.path(), myFolder);
        if (expected == OK) {
            assertThat(actual).as(label).isNotIn(401, 403, 404);
        } else {
            assertThat(actual).as(label).isEqualTo(expected);
        }
    }

    private AbstractMockHttpServletRequestBuilder<?> build(Route r, Long myFolder) {
        String path = fill(r.path(), myFolder);
        if (r.body() != null && r.body().startsWith("multipart:")) {
            return multipart(path)
                    .file(new MockMultipartFile("file", "a.pdf", "application/pdf", "x".getBytes()))
                    .param("setId", fill(r.body().substring("multipart:".length()), myFolder))
                    .param("count", "2").param("level", "easy");
        }
        MockHttpServletRequestBuilder b = request(org.springframework.http.HttpMethod.valueOf(r.method()), path);
        if (r.body() != null) b.contentType(MediaType.APPLICATION_JSON).content(fill(r.body(), myFolder));
        return b;
    }

    private String fill(String template, Long myFolder) {
        String out = template.replace("@myFolder", String.valueOf(myFolder));
        for (Map.Entry<String, String> e : ids.entrySet()) out = out.replace(e.getKey(), e.getValue());
        return out;
    }

    private static Stream<String> describe(RequestMappingInfo info) {
        java.util.Set<String> patterns = info.getPathPatternsCondition() == null ? java.util.Set.of()
                : info.getPathPatternsCondition().getPatternValues();
        return info.getMethodsCondition().getMethods().stream().flatMap(m -> patterns.stream()
                .map(p -> m.name() + " " + (p.startsWith("/") ? p : "/" + p)));
    }

    private User user(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("test-password");
        user.setName("Test");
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
