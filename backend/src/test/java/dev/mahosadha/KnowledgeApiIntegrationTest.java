package dev.mahosadha;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfSystemProperty(named="kb.integration", matches="true")
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class KnowledgeApiIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",postgres::getJdbcUrl);
        registry.add("spring.datasource.username",postgres::getUsername);
        registry.add("spring.datasource.password",postgres::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;

    @BeforeEach
    void invitedUser() {
        db.update("INSERT INTO invites(id,email,role) VALUES (?,'reader@example.com','DEVELOPER') ON CONFLICT(email) DO NOTHING",
            UUID.randomUUID());
        db.update("""
            INSERT INTO users(id,google_sub,email,display_name,role) VALUES (?,'reader-sub','reader@example.com','Reader','DEVELOPER')
            ON CONFLICT(google_sub) DO NOTHING
            """,UUID.randomUUID());
    }

    @Test
    void apiRejectsAnonymousAndAllowsInvitedUsers() throws Exception {
        mvc.perform(get("/api/v1/issues")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/issues").with(oidcLogin()
            .idToken(token -> token.subject("reader-sub").claim("email","reader@example.com"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void revokedInvitationBlocksExistingSession() throws Exception {
        db.update("UPDATE invites SET active=false WHERE email='reader@example.com'");
        mvc.perform(get("/api/v1/issues").with(oidcLogin()
            .idToken(token -> token.subject("reader-sub").claim("email","reader@example.com"))))
            .andExpect(status().isForbidden());
        db.update("UPDATE invites SET active=true WHERE email='reader@example.com'");
    }
}
