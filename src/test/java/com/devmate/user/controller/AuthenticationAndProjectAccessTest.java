package com.devmate.user.controller;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.devmate.common.web.RequestCorrelationFilter;
import com.devmate.user.entity.AppUser;
import com.devmate.user.mapper.AppUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "devmate.security.enabled=true",
        "devmate.security.jwt-secret=test-jwt-secret-with-at-least-32-characters"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthenticationAndProjectAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper appUserMapper;

    @Test
    void registersLogsInAndReturnsCurrentUserWithoutStoringPlainPassword() throws Exception {
        String token = register("alice", "alice@example.com");

        AppUser stored = appUserMapper.selectList(null).getFirst();
        assertThat(stored.getPasswordHash())
                .startsWith("$2")
                .isNotEqualTo("Password123");

        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isString())
                .andExpect(jsonPath("$.data.username").value("alice"))
                .andExpect(jsonPath("$.data.email").value("alice@example.com"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"Password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));
    }

    @Test
    void rejectsDuplicateRegistrationAndWrongPassword() throws Exception {
        register("alice", "alice@example.com");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"Password456","email":"other@example.com"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));
    }

    @Test
    void rejectsMissingAndTamperedTokensWhileHealthRemainsPublic() throws Exception {
        String token = register("alice", null);
        String expiredToken = JWT.create()
                .withIssuer("devmate-ai")
                .withSubject("1")
                .withClaim("username", "alice")
                .withExpiresAt(Instant.now().minusSeconds(60))
                .sign(Algorithm.HMAC256("test-jwt-secret-with-at-least-32-characters"));

        mockMvc.perform(get("/api/projects")
                        .header(RequestCorrelationFilter.REQUEST_ID_HEADER, "unauthorized-case-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        RequestCorrelationFilter.REQUEST_ID_HEADER,
                        "unauthorized-case-1"
                ))
                .andExpect(jsonPath("$.code").value(40100));

        mockMvc.perform(get("/api/projects")
                        .header("Authorization", bearer(token + "tampered")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        mockMvc.perform(get("/api/projects")
                        .header("Authorization", bearer(expiredToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UP"));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("DevMate AI API"));
    }

    @Test
    void createsOwnerMembershipAndIsolatesAllProjectRoutesBetweenUsers() throws Exception {
        String aliceToken = register("alice", "alice@example.com");
        String projectId = createProject(aliceToken, "alice-project");
        String bobToken = register("bob", "bob@example.com");

        mockMvc.perform(get("/api/projects").header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(projectId));

        mockMvc.perform(get("/api/projects").header("Authorization", bearer(bobToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        expectForbidden(get("/api/projects/{id}", projectId), bobToken);
        expectForbidden(put("/api/projects/{id}", projectId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"hijacked","sourceType":"GIT","sourceLocation":"https://example.com/repo.git"}
                        """), bobToken);
        expectForbidden(delete("/api/projects/{id}", projectId), bobToken);
        expectForbidden(post("/api/projects/{id}/imports", projectId), bobToken);
        expectForbidden(get("/api/projects/{id}/retrieval/evaluation-cases", projectId)
                .param("datasetVersion", "v1"), bobToken);
        expectForbidden(get("/api/projects/{id}/retrieval/evaluation-runs/latest", projectId)
                .param("datasetVersion", "v1"), bobToken);
        expectForbidden(get("/api/projects/{id}/retrieval/evaluation-runs", projectId)
                .param("datasetVersion", "v1"), bobToken);
        expectForbidden(get("/api/projects/{id}/retrieval/evaluation-runs/1", projectId), bobToken);
        expectForbidden(post("/api/projects/{id}/retrieval/evaluation-runs", projectId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"datasetVersion\":\"v1\",\"tokenBudget\":500}"), bobToken);
        expectForbidden(post("/api/projects/{id}/retrieval/evaluation-cases", projectId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"datasetVersion\":\"v1\",\"name\":\"test\",\"query\":\"login\",\"expectedFilePath\":\"login.ts\"}"), bobToken);
        mockMvc.perform(post("/api/projects/{id}/retrieval/evaluation-runs", projectId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"datasetVersion\":\"v1\"}"))
                .andExpect(status().isUnauthorized());
        expectForbidden(post("/api/projects/{id}/review-workflows", projectId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"attemptKey\":\"123e4567-e89b-42d3-a456-426614174000\"}"), bobToken);

        mockMvc.perform(get("/api/projects/{id}", projectId)
                        .header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("alice-project"));

        Number owners = jdbcOwnerCount(projectId);
        assertThat(owners.intValue()).isEqualTo(1);
    }

    @Test
    void isolatesGenerationSessionsBetweenUsers() throws Exception {
        String aliceToken = register("alice", "alice@example.com");
        MvcResult created = mockMvc.perform(post("/api/generation-sessions")
                        .header("Authorization", bearer(aliceToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requirement\":\"做一个企业工单管理系统\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String sessionId = com.jayway.jsonpath.JsonPath.read(
                created.getResponse().getContentAsString(),
                "$.data.id"
        );
        String bobToken = register("bob", "bob@example.com");

        expectForbidden(get("/api/generation-sessions/{id}", sessionId), bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/runs/latest", sessionId), bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/runs/1/files", sessionId).param("path", "README.md"), bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/runs/1/download", sessionId), bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/runs/1/revisions",sessionId),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/runs/1/revisions",sessionId),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/runs/1/selection",sessionId),bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/runs/1/selection/1",sessionId),bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/revisions/1/change-plans",sessionId).contentType(MediaType.APPLICATION_JSON).content("{\"request\":\"增加搜索\",\"attemptKey\":\"change-access-00001\"}"),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1",sessionId),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/tasks/latest",sessionId).param("kind","GENERATE").param("referenceId","1"),bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/tasks/1/cancellations",sessionId),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1/learning-guides/latest",sessionId),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1/runtime-guide",sessionId),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1/error-help/latest",sessionId),bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/revisions/1/error-help",sessionId).contentType(MediaType.APPLICATION_JSON).content("{\"error\":\"test error\",\"attemptKey\":\"error-access-00001\"}"),bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/revisions/1/learning-guides",sessionId).contentType(MediaType.APPLICATION_JSON).content("{\"attemptKey\":\"guide-access-00001\"}"),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1/files",sessionId).param("path","README.md"),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1/download",sessionId),bobToken);
        expectForbidden(post("/api/generation-sessions/{id}/revisions/1/verifications",sessionId).contentType(MediaType.APPLICATION_JSON).content("{\"attemptKey\":\"verify-access-00001\",\"repairLimit\":0}"),bobToken);
        expectForbidden(get("/api/generation-sessions/{id}/revisions/1/verifications/latest",sessionId),bobToken);
        mockMvc.perform(get("/api/generation-sessions").header("Authorization", bearer(bobToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/generation-sessions/{id}/runs/latest", sessionId)).andExpect(status().isUnauthorized());

        expectForbidden(post("/api/generation-sessions/{id}/clarifications", sessionId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"answers":[{"questionId":"target-users","answer":"管理员"}]}
                        """), bobToken);

        mockMvc.perform(get("/api/generation-sessions/{id}", sessionId)
                        .header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalRequirement").value("做一个企业工单管理系统"));
    }

    @Test
    void deletesOnlyOwnModelConnectionAndRequiresAuthentication() throws Exception {
        String aliceToken = register("alice", null);
        String bobToken = register("bob", null);
        mockMvc.perform(put("/api/model-connections")
                        .header("Authorization", bearer(aliceToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider":"DEEPSEEK","model":"deepseek-v4-flash","apiKey":"test-delete-only"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/model-connections/DEEPSEEK"))
                .andExpect(status().isUnauthorized());
        // The resource is always scoped to the caller; Bob cannot name Alice's account.
        mockMvc.perform(delete("/api/model-connections/DEEPSEEK")
                        .header("Authorization", bearer(bobToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[?(@.provider == 'DEEPSEEK')].configured").value(org.hamcrest.Matchers.contains(false)));
        mockMvc.perform(get("/api/model-connections").header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.provider == 'DEEPSEEK')].configured").value(org.hamcrest.Matchers.contains(true)));
        mockMvc.perform(delete("/api/model-connections/DEEPSEEK")
                        .header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.provider == 'DEEPSEEK')].configured").value(org.hamcrest.Matchers.contains(false)))
                .andExpect(jsonPath("$.data[?(@.active == true)]").isEmpty());
        mockMvc.perform(delete("/api/model-connections/UNKNOWN")
                        .header("Authorization", bearer(aliceToken)))
                .andExpect(status().isBadRequest());
    }

    private String register(String username, String email) throws Exception {
        String emailField = email == null ? "null" : "\"" + email + "\"";
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"Password123","email":%s}
                                """.formatted(username, emailField)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.id").isString())
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.data.accessToken"
        );
    }

    private String createProject(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/projects")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"%s",
                                  "sourceType":"GIT",
                                  "sourceLocation":"https://github.com/example/%s.git",
                                  "defaultBranch":"main"
                                }
                                """.formatted(name, name)))
                .andExpect(status().isCreated())
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.data.id"
        );
    }

    private void expectForbidden(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            String token
    ) throws Exception {
        mockMvc.perform(request.header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
    }

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private Number jdbcOwnerCount(String projectId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM project_member WHERE project_id = ? AND member_role = 'OWNER'",
                Number.class,
                Long.valueOf(projectId)
        );
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
