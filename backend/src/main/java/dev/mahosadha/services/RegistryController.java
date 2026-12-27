package dev.mahosadha.services;

import dev.mahosadha.identity.IdentityService;
import java.net.URI;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/microservices")
public class RegistryController {
    private final JdbcClient db;
    private final IdentityService identity;
    public RegistryController(JdbcClient db, IdentityService identity) { this.db=db; this.identity=identity; }
    public record Input(String name, String description, String ownerTeam, String repositoryUrl,
                        String documentationUrl, String technologyStack, String environmentDetails) {}
    private Map<String,Object> row(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("id",rs.getObject("id",UUID.class));
        result.put("name",rs.getString("name"));
        for (String field : List.of("description","owner_team","repository_url","documentation_url",
            "technology_stack","environment_details")) {
            String key = switch(field) {
                case "owner_team" -> "ownerTeam"; case "repository_url" -> "repositoryUrl";
                case "documentation_url" -> "documentationUrl"; case "technology_stack" -> "technologyStack";
                case "environment_details" -> "environmentDetails"; default -> field;
            };
            result.put(key,rs.getString(field));
        }
        return result;
    }
    private void validate(Input input) {
        if (input == null || input.name() == null || input.name().isBlank() || input.name().length()>100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Service name required");
        for (String url : List.of(input.repositoryUrl()==null?"":input.repositoryUrl(),
                                   input.documentationUrl()==null?"":input.documentationUrl())) {
            if (!url.isBlank() && !url.matches("^https://[^\\s]+$"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"HTTPS URL required");
        }
    }
    @GetMapping
    public List<Map<String,Object>> list() {
        return db.sql("SELECT * FROM microservices ORDER BY name").query((rs,n)->row(rs)).list();
    }
    @GetMapping("/{id}")
    public Map<String,Object> get(@PathVariable UUID id) {
        return db.sql("SELECT * FROM microservices WHERE id=:id").param("id",id)
            .query((rs,n)->row(rs)).optional()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Service not found"));
    }
    @PostMapping
    public ResponseEntity<Map<String,Object>> create(@RequestBody Input input, Authentication auth) {
        identity.admin(auth); validate(input);
        UUID id=UUID.randomUUID();
        save(id,input,true);
        return ResponseEntity.created(URI.create("/api/v1/microservices/"+id)).body(get(id));
    }
    @PatchMapping("/{id}")
    public Map<String,Object> update(@PathVariable UUID id,@RequestBody Input input,Authentication auth) {
        identity.admin(auth); get(id); validate(input); save(id,input,false); return get(id);
    }
    private void save(UUID id,Input input,boolean create) {
        String fields = "name=:name,description=:description,owner_team=:owner,repository_url=:repo,documentation_url=:docs,technology_stack=:stack,environment_details=:environment";
        String sql = create
            ? "INSERT INTO microservices(id,name,description,owner_team,repository_url,documentation_url,technology_stack,environment_details) VALUES (:id,:name,:description,:owner,:repo,:docs,:stack,:environment)"
            : "UPDATE microservices SET " + fields + ",updated_at=now() WHERE id=:id";
        db.sql(sql).param("id",id).param("name",input.name().trim())
            .param("description",Objects.toString(input.description(),""))
            .param("owner",Objects.toString(input.ownerTeam(),""))
            .param("repo",input.repositoryUrl()).param("docs",input.documentationUrl())
            .param("stack",Objects.toString(input.technologyStack(),""))
            .param("environment",Objects.toString(input.environmentDetails(),"")).update();
    }
}
