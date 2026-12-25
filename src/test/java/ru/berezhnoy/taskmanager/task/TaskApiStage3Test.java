package ru.berezhnoy.taskmanager.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.berezhnoy.taskmanager.TaskManagerIntegrationTest;
import ru.berezhnoy.taskmanager.user.Role;
import ru.berezhnoy.taskmanager.user.User;
import ru.berezhnoy.taskmanager.user.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TaskManagerIntegrationTest
@AutoConfigureMockMvc
class TaskApiStage3Test {

    private static final String TEST_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void listFilterSortAndIsolateOwners() throws Exception {
        String ownerToken = registerAndLogin("owner3", "owner3@example.com");
        String otherToken = registerAndLogin("other3", "other3@example.com");

        createTask(ownerToken, "Alpha", "PENDING", "2026-12-20");
        createTask(ownerToken, "Beta", "IN_PROGRESS", "2026-12-22");
        createTask(ownerToken, "Gamma", "DONE", "2026-12-22");
        createTask(otherToken, "Foreign", "PENDING", "2026-12-21");

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.content[0].title").value("Alpha"));

        mockMvc.perform(get("/api/tasks")
                        .param("status", "DONE")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Gamma"));

        mockMvc.perform(get("/api/tasks")
                        .param("deadlineFrom", "2026-12-22")
                        .param("deadlineTo", "2026-12-22")
                        .param("sort", "status,asc")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Gamma"))
                .andExpect(jsonPath("$.content[1].title").value("Beta"));

        mockMvc.perform(get("/api/tasks")
                        .param("sort", "title,asc")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/tasks")
                        .param("deadlineFrom", "2026-12-25")
                        .param("deadlineTo", "2026-12-20")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/tasks")
                        .param("page", "22000000")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/tasks")
                        .param("page", "50")
                        .param("size", "20")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Foreign"));
    }

    @Test
    void updateDeleteAndAdminAccess() throws Exception {
        String ownerToken = registerAndLogin("owner4", "owner4@example.com");
        String otherToken = registerAndLogin("other4", "other4@example.com");
        String adminToken = createAdminAndLogin("admin4", "admin4@example.com");

        long taskId = createTask(ownerToken, "Own", "PENDING", "2026-12-25");

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Own updated","description":"Stage 3","deadline":"2026-12-26","status":"IN_PROGRESS"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Own updated"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hack","status":"DONE"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Own updated"));

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Admin edit","status":"DONE"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(delete("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void weeklyStatsAndCompletedAtRules() throws Exception {
        String token = registerAndLogin("stats3", "stats3@example.com");
        String otherToken = registerAndLogin("stats-other", "stats-other@example.com");

        long taskId = createTask(token, "Finish", "PENDING", "2026-12-25");
        createTask(otherToken, "Foreign done", "DONE", "2026-12-25");

        MvcResult done = mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Finish","status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andReturn();
        String firstCompletedAt = objectMapper.readTree(done.getResponse().getContentAsString())
                .get("completedAt").asText();

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Finish edited","status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").value(firstCompletedAt));

        mockMvc.perform(get("/api/tasks/stats")
                        .param("period", "week")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(1));

        mockMvc.perform(get("/api/tasks/stats")
                        .param("period", "week")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(1));

        Task task = taskRepository.findById(taskId).orElseThrow();
        task.markCompleted(Instant.now().minus(8, ChronoUnit.DAYS));
        taskRepository.save(task);

        mockMvc.perform(get("/api/tasks/stats")
                        .param("period", "week")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(0));

        task = taskRepository.findById(taskId).orElseThrow();
        task.markCompleted(Instant.now().minus(7, ChronoUnit.DAYS).plusSeconds(5));
        taskRepository.save(task);

        mockMvc.perform(get("/api/tasks/stats")
                        .param("period", "week")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(1));

        task = taskRepository.findById(taskId).orElseThrow();
        task.markCompleted(Instant.now().plus(1, ChronoUnit.DAYS));
        taskRepository.save(task);

        mockMvc.perform(get("/api/tasks/stats")
                        .param("period", "week")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(0));

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Finish edited","status":"PENDING"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").doesNotExist());

        MvcResult redone = mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Finish edited","status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andReturn();
        String secondCompletedAt = objectMapper.readTree(redone.getResponse().getContentAsString())
                .get("completedAt").asText();
        assertThat(secondCompletedAt).isNotEqualTo(firstCompletedAt);

        mockMvc.perform(get("/api/tasks/stats")
                        .param("period", "week")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(1));
    }

    @Test
    void rejectsMissingAndExpiredTokens() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/tasks"))
                .andExpect(status().isUnauthorized());

        String expired = Jwts.builder()
                .subject("nobody")
                .issuedAt(Date.from(Instant.now().minus(2, ChronoUnit.HOURS)))
                .expiration(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(TEST_SECRET)))
                .compact();

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    private String registerAndLogin(String username, String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s","password":"password1"}
                                """.formatted(username, email)))
                .andExpect(status().isCreated());
        return login(username);
    }

    private String createAdminAndLogin(String username, String email) throws Exception {
        userRepository.save(new User(username, email, passwordEncoder.encode("password1"), Role.ADMIN));
        return login(username);
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"password1"}
                                """.formatted(username)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    private long createTask(String token, String title, String status, String deadline) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","status":"%s","deadline":"%s"}
                                """.formatted(title, status, deadline)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
