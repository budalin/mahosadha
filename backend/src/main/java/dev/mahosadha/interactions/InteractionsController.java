package dev.mahosadha.interactions;

import dev.mahosadha.identity.IdentityService;
import dev.mahosadha.issues.IssueService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/issues/{issueId}")
public class InteractionsController {
    private final JdbcClient db;
    private final IdentityService identity;
    private final IssueService issues;
    public InteractionsController(JdbcClient db,IdentityService identity,IssueService issues) {
        this.db=db;this.identity=identity;this.issues=issues;
    }
    @PutMapping("/like")
    public ResponseEntity<?> like(@PathVariable UUID issueId, Authentication auth) {
        issues.active(issueId);
        db.sql("INSERT INTO likes(issue_id,user_id) VALUES (:knowledge,:user) ON CONFLICT DO NOTHING")
            .param("knowledge",issueId).param("user",identity.userId(auth)).update();
        return ResponseEntity.noContent().build();
    }
    @DeleteMapping("/like")
    public ResponseEntity<?> unlike(@PathVariable UUID issueId, Authentication auth) {
        issues.get(issueId);
        db.sql("DELETE FROM likes WHERE issue_id=:knowledge AND user_id=:user")
            .param("knowledge",issueId).param("user",identity.userId(auth)).update();
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/views")
    public ResponseEntity<?> view(@PathVariable UUID issueId, Authentication auth) {
        issues.active(issueId);
        db.sql("INSERT INTO issue_views(issue_id,user_id,view_date) VALUES (:knowledge,:user,current_date) ON CONFLICT DO NOTHING")
            .param("knowledge",issueId).param("user",identity.userId(auth)).update();
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/comments")
    public List<Map<String,Object>> comments(@PathVariable UUID issueId,
        @RequestParam(defaultValue="0") int page) {
        issues.get(issueId);
        if (page < 0 || page > 10000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page");
        return db.sql("""
            SELECT c.id,c.body,c.author_id,u.display_name,c.created_at,c.updated_at
            FROM comments c JOIN users u ON u.id=c.author_id WHERE c.issue_id=:knowledge AND c.deleted_at IS NULL
            ORDER BY c.created_at,c.id LIMIT 50 OFFSET :offset
            """).param("knowledge",issueId).param("offset",(long)page*50)
            .query((rs,n)->Map.<String,Object>of("id",rs.getObject(1,UUID.class),"body",rs.getString(2),
                "authorId",rs.getObject(3,UUID.class),"authorName",rs.getString(4),
                "createdAt",rs.getObject(5,java.time.OffsetDateTime.class),
                "updatedAt",rs.getObject(6,java.time.OffsetDateTime.class))).list();
    }
    public record CommentInput(String body) {}
    private String valid(CommentInput input) {
        if (input == null || input.body()==null || input.body().isBlank() || input.body().length()>5000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Comment must be 1-5000 characters");
        return input.body().trim();
    }
    @PostMapping("/comments")
    public ResponseEntity<?> comment(@PathVariable UUID issueId,@RequestBody CommentInput input,Authentication auth) {
        issues.active(issueId);
        UUID id=UUID.randomUUID();
        db.sql("INSERT INTO comments(id,issue_id,author_id,body) VALUES (:id,:knowledge,:author,:body)")
            .param("id",id).param("knowledge",issueId).param("author",identity.userId(auth))
            .param("body",valid(input)).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id",id));
    }
    private void canModify(UUID issueId,UUID commentId,Authentication auth) {
        UUID author=db.sql("SELECT author_id FROM comments WHERE id=:id AND issue_id=:knowledge AND deleted_at IS NULL")
            .param("id",commentId).param("knowledge",issueId).query(UUID.class).optional()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Comment not found"));
        if (!author.equals(identity.userId(auth)) && !identity.isAdmin(auth))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only comment author or admin");
    }
    @PatchMapping("/comments/{commentId}")
    public ResponseEntity<?> edit(@PathVariable UUID issueId,@PathVariable UUID commentId,
        @RequestBody CommentInput input,Authentication auth) {
        issues.active(issueId); canModify(issueId,commentId,auth);
        db.sql("UPDATE comments SET body=:body,updated_at=now() WHERE id=:id")
            .param("body",valid(input)).param("id",commentId).update();
        return ResponseEntity.noContent().build();
    }
    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<?> delete(@PathVariable UUID issueId,@PathVariable UUID commentId,Authentication auth) {
        issues.get(issueId); canModify(issueId,commentId,auth);
        db.sql("UPDATE comments SET deleted_at=now(),updated_at=now() WHERE id=:id")
            .param("id",commentId).update();
        return ResponseEntity.noContent().build();
    }
}
