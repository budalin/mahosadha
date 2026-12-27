package dev.mahosadha.issues;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mahosadha.identity.IdentityService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IssueService {
    private final JdbcClient db;
    private final IdentityService identity;
    private final ObjectMapper json;
    public IssueService(JdbcClient db, IdentityService identity, ObjectMapper json) {
        this.db = db; this.identity = identity; this.json = json;
    }

    public record Input(String title, JsonNode description, JsonNode rootCause, JsonNode resolution,
        JsonNode troubleshooting, JsonNode prevention, String type, String category, String environment,
        List<String> labels, List<UUID> serviceIds, List<UUID> relatedIds, Long version) {}

    private String content(JsonNode node) {
        return node == null ? null : node.toString();
    }
    private JsonNode document(String text) {
        if (text == null) return null;
        try { return json.readTree(text); }
        catch (Exception e) { throw new IllegalStateException("Stored document is invalid", e); }
    }
    String plain(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return "";
        if (node.isTextual()) return node.asText();
        if (node.isArray()) {
            StringJoiner result = new StringJoiner(" ");
            node.forEach(item -> result.add(plain(item)));
            return result.toString();
        }
        if (node.isObject() && node.has("text")) return node.path("text").asText();
        return node.has("content") ? plain(node.get("content")) : "";
    }
    void safeDocument(JsonNode node, UUID issueId) {
        if (node == null || node.isNull()) return;
        if (node.isArray()) { node.forEach(child -> safeDocument(child,issueId)); return; }
        if (!node.isObject()) return;
        String type = node.path("type").asText("");
        if (type.equals("image")) {
            String src=node.path("attrs").path("src").asText("");
            if (issueId == null || !src.matches("/api/v1/issues/"+issueId+"/images/[0-9a-fA-F-]{36}"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only images attached to this knowledge are allowed");
        }
        if (node.has("marks")) for (JsonNode mark : node.path("marks")) {
            if (mark.path("type").asText().equals("link") &&
                !mark.path("attrs").path("href").asText("").matches("^https?://[^\\s]+$"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only HTTP(S) links are allowed");
        }
        if (node.has("content")) safeDocument(node.get("content"),issueId);
    }
    private void validate(Input input, UUID issueId) {
        if (input == null || input.title() == null || input.title().isBlank() ||
            input.title().length() > 200 || input.description() == null ||
            plain(input.description()).isBlank() || input.type() == null ||
            input.category() == null || input.environment() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title, description, type, category and environment required");
        }
        if (documents(input).stream().anyMatch(n -> n != null && n.toString().length() > 100_000)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document too large");
        }
        documents(input).forEach(node -> safeDocument(node,issueId));
        for (UUID related : input.relatedIds() == null ? List.<UUID>of() : new HashSet<>(input.relatedIds())) {
            if (related.equals(issueId))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cannot relate an knowledge to itself");
            int found = db.sql("SELECT count(*) FROM issues WHERE id=:id").param("id",related)
                .query(Integer.class).single();
            if (found == 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Related knowledge not found: " + related);
        }
        for (UUID service : input.serviceIds() == null ? List.<UUID>of() : new HashSet<>(input.serviceIds())) {
            int found = db.sql("SELECT count(*) FROM microservices WHERE id=:id").param("id",service)
                .query(Integer.class).single();
            if (found == 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Microservice not found: " + service);
        }
    }
    private List<JsonNode> documents(Input input) {
        return Arrays.asList(input.description(), input.rootCause(), input.resolution(), input.troubleshooting(), input.prevention());
    }
    private String search(Input input) {
        return String.join(" ", documents(input).stream().map(this::plain).toList());
    }
    private Map<String,Object> row(ResultSet rs) throws SQLException {
        Map<String,Object> knowledge = new LinkedHashMap<>();
        knowledge.put("id",rs.getObject("id",UUID.class)); knowledge.put("title",rs.getString("title"));
        for (String field : List.of("description","root_cause","resolution","troubleshooting","prevention")) {
            knowledge.put(field.equals("root_cause") ? "rootCause" : field,document(rs.getString(field)));
        }
        knowledge.put("type",rs.getString("type_id")); knowledge.put("category",rs.getString("category_id"));
        knowledge.put("environment",rs.getString("environment_id"));
        knowledge.put("status",rs.getString("status")); knowledge.put("creatorId",rs.getObject("creator_id",UUID.class));
        knowledge.put("modifiedBy",rs.getObject("modified_by",UUID.class));
        knowledge.put("createdAt",rs.getObject("created_at", java.time.OffsetDateTime.class));
        knowledge.put("updatedAt",rs.getObject("updated_at", java.time.OffsetDateTime.class));
        knowledge.put("version",rs.getLong("version"));
        return knowledge;
    }
    public Map<String,Object> get(UUID id) {
        Map<String,Object> knowledge = db.sql("SELECT * FROM issues WHERE id=:id").param("id",id)
            .query((rs,n) -> row(rs)).optional()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Knowledge not found"));
        knowledge.put("labels",db.sql("SELECT l.name FROM labels l JOIN issue_labels il ON il.label_id=l.id WHERE il.issue_id=:id ORDER BY l.name")
            .param("id",id).query(String.class).list());
        knowledge.put("serviceIds",db.sql("SELECT microservice_id FROM issue_microservices WHERE issue_id=:id")
            .param("id",id).query(UUID.class).list());
        knowledge.put("relatedIds",db.sql("SELECT CASE WHEN issue_id=:id THEN related_issue_id ELSE issue_id END FROM related_issues WHERE issue_id=:id OR related_issue_id=:id")
            .param("id",id).query(UUID.class).list());
        knowledge.put("likes",db.sql("SELECT count(*) FROM likes WHERE issue_id=:id").param("id",id).query(Long.class).single());
        knowledge.put("commentCount",db.sql("SELECT count(*) FROM comments WHERE issue_id=:id AND deleted_at IS NULL").param("id",id).query(Long.class).single());
        return knowledge;
    }
    public Map<String,Object> getForUser(UUID id, Authentication auth) {
        var knowledge=get(id);
        knowledge.put("liked",db.sql("SELECT EXISTS(SELECT 1 FROM likes WHERE issue_id=:id AND user_id=:user)")
            .param("id",id).param("user",identity.userId(auth)).query(Boolean.class).single());
        return knowledge;
    }
    public void writable(UUID id, Authentication auth) {
        var knowledge = get(id);
        if (!knowledge.get("creatorId").equals(identity.userId(auth)) && !identity.isAdmin(auth))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the author or an admin may edit this knowledge");
    }
    public void active(UUID id) {
        if (!"ACTIVE".equals(get(id).get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Knowledge is archived");
    }
    private void revisions(UUID id, String action, UUID actor) {
        String snapshot = db.sql("SELECT to_jsonb(i)::text FROM issues i WHERE id=:id").param("id",id).query(String.class).single();
        long version = db.sql("SELECT version FROM issues WHERE id=:id").param("id",id).query(Long.class).single();
        db.sql("INSERT INTO issue_revisions(id,issue_id,version,actor_id,action,snapshot) VALUES (:rev,:id,:version,:actor,:action,cast(:snapshot as jsonb))")
            .param("rev",UUID.randomUUID()).param("id",id).param("version",version).param("actor",actor)
            .param("action",action).param("snapshot",snapshot).update();
    }
    private void relations(UUID id, Input input) {
        db.sql("DELETE FROM issue_labels WHERE issue_id=:id").param("id",id).update();
        for (String label : input.labels() == null ? List.<String>of() : input.labels()) {
            String name = label.trim();
            if (name.isBlank() || name.length() > 40) continue;
            UUID labelId = db.sql("""
                INSERT INTO labels(id,name,normalized_name) VALUES (:id,:name,:normalized)
                ON CONFLICT(normalized_name) DO UPDATE SET name=labels.name RETURNING id
                """).param("id",UUID.randomUUID()).param("name",name)
                .param("normalized",name.toLowerCase(Locale.ROOT)).query(UUID.class).single();
            db.sql("INSERT INTO issue_labels(issue_id,label_id) VALUES (:knowledge,:label)")
                .param("knowledge",id).param("label",labelId).update();
        }
        db.sql("DELETE FROM issue_microservices WHERE issue_id=:id").param("id",id).update();
        for (UUID service : input.serviceIds() == null ? List.<UUID>of() : new HashSet<>(input.serviceIds())) {
            db.sql("INSERT INTO issue_microservices(issue_id,microservice_id) VALUES (:id,:service)")
                .param("id",id).param("service",service).update();
        }
        db.sql("DELETE FROM related_issues WHERE issue_id=:id OR related_issue_id=:id").param("id",id).update();
        for (UUID related : input.relatedIds() == null ? List.<UUID>of() : new HashSet<>(input.relatedIds())) {
            if (related.equals(id)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cannot relate an knowledge to itself");
            boolean ordered = id.toString().compareTo(related.toString()) < 0;
            UUID low = ordered ? id : related;
            UUID high = ordered ? related : id;
            db.sql("INSERT INTO related_issues(issue_id,related_issue_id) VALUES (:low,:high) ON CONFLICT DO NOTHING")
                .param("low",low).param("high",high).update();
        }
    }
    @Transactional
    public Map<String,Object> create(Input input, Authentication auth) {
        validate(input,null);
        UUID id = UUID.randomUUID(), actor = identity.userId(auth);
        db.sql("""
            INSERT INTO issues(id,title,description,root_cause,resolution,troubleshooting,prevention,type_id,category_id,environment_id,creator_id,modified_by,search_text)
            VALUES (:id,:title,cast(:description as jsonb),cast(:root as jsonb),cast(:resolution as jsonb),cast(:steps as jsonb),cast(:prevention as jsonb),:type,:category,:environment,:actor,:actor,:search)
            """).param("id",id).param("title",input.title().trim()).param("description",content(input.description()))
            .param("root",content(input.rootCause())).param("resolution",content(input.resolution()))
            .param("steps",content(input.troubleshooting())).param("prevention",content(input.prevention()))
            .param("type",input.type()).param("category",input.category()).param("environment",input.environment())
            .param("actor",actor).param("search",search(input)).update();
        relations(id,input); revisions(id,"CREATED",actor);
        return get(id);
    }
    @Transactional
    public Map<String,Object> update(UUID id, Input input, Authentication auth) {
        writable(id,auth); active(id); validate(input,id);
        if (input.version() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Version required");
        int changed = db.sql("""
            UPDATE issues SET title=:title,description=cast(:description as jsonb),
              root_cause=cast(:root as jsonb),resolution=cast(:resolution as jsonb),
              troubleshooting=cast(:steps as jsonb),prevention=cast(:prevention as jsonb),
              type_id=:type,category_id=:category,environment_id=:environment,
              search_text=:search,modified_by=:actor,updated_at=now(),version=version+1
            WHERE id=:id AND version=:version
            """).param("id",id).param("title",input.title().trim()).param("description",content(input.description()))
            .param("root",content(input.rootCause())).param("resolution",content(input.resolution()))
            .param("steps",content(input.troubleshooting())).param("prevention",content(input.prevention()))
            .param("type",input.type()).param("category",input.category()).param("environment",input.environment())
            .param("search",search(input)).param("actor",identity.userId(auth)).param("version",input.version()).update();
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Knowledge changed; reload before saving");
        relations(id,input); revisions(id,"UPDATED",identity.userId(auth));
        return get(id);
    }
    @Transactional
    public Map<String,Object> status(UUID id, String status, Authentication auth) {
        writable(id,auth);
        int changed = db.sql("""
            UPDATE issues SET status=:status,archived_at=CASE WHEN :status='ARCHIVED' THEN now() ELSE NULL END,
              modified_by=:actor,updated_at=now(),version=version+1
            WHERE id=:id AND status<>:status
            """).param("id",id).param("status",status).param("actor",identity.userId(auth)).update();
        if (changed != 0) revisions(id,status,identity.userId(auth));
        return get(id);
    }
    public List<Map<String,Object>> history(UUID id) {
        get(id);
        return db.sql("SELECT version,actor_id,action,snapshot::text,created_at FROM issue_revisions WHERE issue_id=:id ORDER BY created_at DESC")
            .param("id",id).query((rs,n) -> Map.<String,Object>of(
                "version",rs.getLong(1),"actorId",rs.getObject(2,UUID.class),"action",rs.getString(3),
                "snapshot",document(rs.getString(4)),"createdAt",rs.getObject(5,java.time.OffsetDateTime.class))).list();
    }
}
