package ru.berezhnoy.taskmanager;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.logback.StructuredLogEncoder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.berezhnoy.taskmanager.user.UserRepository;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TaskManagerIntegrationTest
@AutoConfigureMockMvc
class ObservabilityApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger("http.access");
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger("http.access");
        logger.detachAppender(appender);
    }

    @Test
    void logsFinalStatusesWithoutSensitiveData() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/tasks"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"obs4","email":"obs4@example.com","password":"password1"}
                                """))
                .andExpect(status().isCreated());

        String token = login("obs4", "password1");

        mockMvc.perform(get("/api/tasks/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/tasks")
                        .param("status", "PENDING")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tasks/stats")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")));

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("title=demo"))
                .andExpect(status().isUnsupportedMediaType());

        mockMvc.perform(get("/api/test/boom")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Internal error"));

        List<ILoggingEvent> events = List.copyOf(appender.list);
        assertThat(events).anyMatch(event -> hasAccess(event, "/actuator/health", 200));
        assertThat(events).anyMatch(event -> hasAccess(event, "/api/auth/register", 400));
        assertThat(events).anyMatch(event -> hasAccess(event, "/api/tasks", 401));
        assertThat(events).anyMatch(event -> hasAccess(event, "/api/tasks/999999", 404));
        assertThat(events).anyMatch(event -> hasAccess(event, "/api/test/boom", 500));
        assertThat(events).anyMatch(event -> hasAccess(event, "/api/tasks", 200) && "obs4".equals(value(event, "user")));
        assertThat(events).noneMatch(event -> "PENDING".equals(String.valueOf(value(event, "status"))));
        assertThat(events).noneMatch(event -> containsSensitive(event, token));
        assertThat(events.stream().filter(event -> hasAccess(event, "/api/test/boom", 500)).count()).isEqualTo(1);
        assertThat(events.stream().filter(event -> "/error".equals(value(event, "path"))).count()).isZero();
    }

    @Test
    void serializesAccessLogWithBackslashUsername() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"obs\\\\user","email":"obs-slash@example.com","password":"password1"}
                                """))
                .andExpect(status().isCreated());
        String token = login("obs\\user", "password1");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        ILoggingEvent event = appender.list.stream()
                .filter(item -> hasAccess(item, "/api/users/me", 200))
                .findFirst()
                .orElseThrow();
        assertThat(value(event, "user")).isEqualTo("obs\\user");

        StructuredLogEncoder encoder = new StructuredLogEncoder();
        encoder.setFormat("logstash");
        encoder.setContext(((Logger) LoggerFactory.getLogger("http.access")).getLoggerContext());
        encoder.start();
        String json = new String(encoder.encode(event), StandardCharsets.UTF_8);
        JsonNode node = objectMapper.readTree(json);
        assertThat(node.get("user").asText()).isEqualTo("obs\\user");
        assertThat(node.get("path").asText()).isEqualTo("/api/users/me");
    }

    @Test
    void deletedUserTokenReturnsUnauthorizedAndIsLogged() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"gone4","email":"gone4@example.com","password":"password1"}
                                """))
                .andExpect(status().isCreated());
        String token = login("gone4", "password1");
        userRepository.findByUsername("gone4").ifPresent(userRepository::delete);

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        assertThat(appender.list.stream().filter(event -> hasAccess(event, "/api/users/me", 401)).count()).isEqualTo(1);
    }

    @Test
    void protectsMetricsAndPrometheus() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"obs5","email":"obs5@example.com","password":"password1"}
                                """))
                .andExpect(status().isCreated());
        String token = login("obs5", "password1");

        mockMvc.perform(get("/actuator/metrics")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());
        mockMvc.perform(get("/actuator/prometheus")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/env")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    private boolean hasAccess(ILoggingEvent event, String path, int status) {
        return path.equals(value(event, "path")) && Integer.valueOf(status).equals(asInt(value(event, "status")));
    }

    private Object value(ILoggingEvent event, String key) {
        if (event.getKeyValuePairs() == null) {
            return null;
        }
        return event.getKeyValuePairs().stream()
                .filter(pair -> key.equals(pair.key))
                .map(pair -> pair.value)
                .findFirst()
                .orElse(null);
    }

    private Integer asInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
    }

    private boolean containsSensitive(ILoggingEvent event, String token) {
        String rendered = String.valueOf(event.getKeyValuePairs()) + event.getFormattedMessage();
        return rendered.contains("password1")
                || rendered.contains(token)
                || rendered.toLowerCase().contains("authorization")
                || rendered.contains("status=PENDING");
    }
}
