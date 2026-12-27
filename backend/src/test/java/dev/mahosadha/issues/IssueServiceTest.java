package dev.mahosadha.issues;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mahosadha.identity.IdentityService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class IssueServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final IssueService issues = new IssueService(mock(JdbcClient.class),mock(IdentityService.class),mapper);

    @Test
    void extractsTechnicalTextWithoutRecursingOnMissingContent() throws Exception {
        var doc = mapper.readTree("""
            {"type":"doc","content":[{"type":"heading","content":[{"type":"text","text":"Timeout"}]},
            {"type":"paragraph","content":[{"type":"text","text":"Increase pool size"}]},
            {"type":"image","attrs":{"src":"/api/v1/issues/a/images/b"}}]}
            """);
        assertEquals("Timeout Increase pool size", issues.plain(doc).strip());
    }

    @Test
    void refusesExternalImagesAndScriptLinks() throws Exception {
        UUID issueId = UUID.randomUUID();
        var image = mapper.readTree(""" 
            {"type":"doc","content":[{"type":"image","attrs":{"src":"https://attacker.example/track"}}]}
            """);
        var link = mapper.readTree("""
            {"type":"doc","content":[{"type":"text","text":"click","marks":[{"type":"link","attrs":{"href":"javascript:alert(1)"}}]}]}
            """);
        assertThrows(ResponseStatusException.class, () -> issues.safeDocument(image,issueId));
        assertThrows(ResponseStatusException.class, () -> issues.safeDocument(link,issueId));
    }
}
