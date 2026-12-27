package dev.mahosadha.issues;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/issues")
public class IssueController {
    private final IssueService issues;
    public IssueController(IssueService issues) { this.issues = issues; }

    @PostMapping
    public ResponseEntity<Map<String,Object>> create(@RequestBody IssueService.Input input, Authentication auth) {
        var created = issues.create(input,auth);
        return ResponseEntity.created(URI.create("/api/v1/issues/" + created.get("id"))).body(created);
    }
    @GetMapping("/{id}")
    public Map<String,Object> get(@PathVariable UUID id, Authentication auth) { return issues.getForUser(id,auth); }
    @PutMapping("/{id}")
    public Map<String,Object> update(@PathVariable UUID id, @RequestBody IssueService.Input input, Authentication auth) {
        return issues.update(id,input,auth);
    }
    @PostMapping("/{id}/archive")
    public Map<String,Object> archive(@PathVariable UUID id, Authentication auth) {
        return issues.status(id,"ARCHIVED",auth);
    }
    @PostMapping("/{id}/restore")
    public Map<String,Object> restore(@PathVariable UUID id, Authentication auth) {
        return issues.status(id,"ACTIVE",auth);
    }
    @GetMapping("/{id}/revisions")
    public List<Map<String,Object>> revisions(@PathVariable UUID id) { return issues.history(id); }
    @GetMapping("/{id}/related")
    public Object related(@PathVariable UUID id) { return issues.get(id).get("relatedIds"); }
}
