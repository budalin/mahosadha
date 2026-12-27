package dev.mahosadha.discovery;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class DiscoveryController {
    private final JdbcClient db;
    public DiscoveryController(JdbcClient db) { this.db = db; }

    private Map<String,Object> card(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String,Object> value = new LinkedHashMap<>();
        value.put("id",rs.getObject("id",UUID.class));
        value.put("title",rs.getString("title"));
        value.put("type",rs.getString("type_id"));
        value.put("category",rs.getString("category_id"));
        value.put("environment",rs.getString("environment_id"));
        value.put("creatorId",rs.getObject("creator_id",UUID.class));
        value.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class));
        value.put("updatedAt",rs.getObject("updated_at",java.time.OffsetDateTime.class));
        value.put("excerpt",rs.getString("excerpt"));
        value.put("likes",rs.getLong("likes"));
        value.put("commentCount",rs.getLong("comments"));
        return value;
    }

    @GetMapping("/issues")
    public Map<String,Object> search(@RequestParam(required=false) String q,
        @RequestParam(required=false) List<String> type, @RequestParam(required=false) List<String> category,
        @RequestParam(required=false) List<String> environment, @RequestParam(required=false) List<String> label,
        @RequestParam(required=false) UUID serviceId, @RequestParam(required=false) UUID creatorId,
        @RequestParam(required=false) Instant createdFrom, @RequestParam(required=false) Instant createdTo,
        @RequestParam(required=false) Instant updatedFrom, @RequestParam(required=false) Instant updatedTo,
        @RequestParam(defaultValue="created") String sort, @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        if (page < 0 || page > 10000 || size < 1 || size > 50 || (q != null && q.length() > 200))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid pagination or query");
        String order = switch(sort) {
            case "created" -> "i.created_at DESC,i.id DESC";
            case "updated" -> "i.updated_at DESC,i.id DESC";
            case "popular" -> "likes DESC,i.updated_at DESC,i.id DESC";
            case "relevance" -> q == null || q.isBlank() ? "i.created_at DESC,i.id DESC" :
                "ts_rank(i.search_vector,websearch_to_tsquery('english',:q)) DESC,i.id DESC";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid sort");
        };
        StringBuilder where = new StringBuilder(" WHERE i.status='ACTIVE'");
        Map<String,Object> params = new HashMap<>();
        if (q != null && !q.isBlank()) {
            where.append(" AND i.search_vector @@ websearch_to_tsquery('english',:q)");
            params.put("q",q);
        }
        if (type != null && !type.isEmpty()) { where.append(" AND i.type_id IN (:type)"); params.put("type",type); }
        if (category != null && !category.isEmpty()) { where.append(" AND i.category_id IN (:category)"); params.put("category",category); }
        if (environment != null && !environment.isEmpty()) { where.append(" AND i.environment_id IN (:environment)"); params.put("environment",environment); }
        if (creatorId != null) { where.append(" AND i.creator_id=:creator"); params.put("creator",creatorId); }
        if (serviceId != null) {
            where.append(" AND EXISTS(SELECT 1 FROM issue_microservices im WHERE im.issue_id=i.id AND im.microservice_id=:service)");
            params.put("service",serviceId);
        }
        if (label != null && !label.isEmpty()) {
            where.append(" AND EXISTS(SELECT 1 FROM issue_labels il JOIN labels l ON l.id=il.label_id WHERE il.issue_id=i.id AND l.normalized_name IN (:labels))");
            params.put("labels",label.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList());
        }
        for (var filter : Map.of("createdFrom",createdFrom == null ? "" : createdFrom.toString(),
            "createdTo",createdTo == null ? "" : createdTo.toString(),
            "updatedFrom",updatedFrom == null ? "" : updatedFrom.toString(),
            "updatedTo",updatedTo == null ? "" : updatedTo.toString()).entrySet()) {
            if (!filter.getValue().isEmpty()) {
                String col = filter.getKey().startsWith("created") ? "created_at" : "updated_at";
                where.append(" AND i.").append(col).append(filter.getKey().endsWith("From") ? " >= :" : " <= :").append(filter.getKey());
                params.put(filter.getKey(),OffsetDateTime.ofInstant(Instant.parse(filter.getValue()),ZoneOffset.UTC));
            }
        }
        long total = db.sql("SELECT count(*) FROM issues i" + where).params(params).query(Long.class).single();
        params.put("limit",size); params.put("offset",(long) page * size);
        var items = db.sql("""
            SELECT i.id,i.title,i.type_id,i.category_id,i.environment_id,i.creator_id,i.created_at,i.updated_at,
            left(i.search_text,220) excerpt,
            (SELECT count(*) FROM likes k WHERE k.issue_id=i.id) likes,
            (SELECT count(*) FROM comments c WHERE c.issue_id=i.id AND c.deleted_at IS NULL) comments
            FROM issues i
            """ + where + " ORDER BY " + order + " LIMIT :limit OFFSET :offset")
            .params(params).query((rs,n) -> card(rs)).list();
        return Map.of("items",items,"total",total,"page",page,"size",size);
    }

    @GetMapping("/dashboard")
    public Map<String,Object> dashboard() {
        String base = """
            SELECT i.id,i.title,i.type_id,i.category_id,i.environment_id,i.creator_id,i.created_at,i.updated_at,
            left(i.search_text,220) excerpt,
            (SELECT count(*) FROM likes k WHERE k.issue_id=i.id) likes,
            (SELECT count(*) FROM comments c WHERE c.issue_id=i.id AND c.deleted_at IS NULL) comments
            FROM issues i WHERE i.status='ACTIVE'
            """;
        return Map.of(
            "recent",db.sql(base + " ORDER BY i.created_at DESC,i.id DESC LIMIT 6").query((rs,n) -> card(rs)).list(),
            "popular",db.sql(base + " ORDER BY likes DESC,i.updated_at DESC,i.id DESC LIMIT 6").query((rs,n) -> card(rs)).list(),
            "frequentlyAccessed",db.sql(base + """
                ORDER BY (SELECT count(*) FROM issue_views v WHERE v.issue_id=i.id AND v.view_date >= current_date-30) DESC,
                i.updated_at DESC,i.id DESC LIMIT 6
                """).query((rs,n) -> card(rs)).list());
    }

    @GetMapping("/reference-data")
    public Map<String,Object> reference() {
        return Map.of(
            "types",db.sql("SELECT slug,name FROM issue_types ORDER BY name").query((rs,n) -> Map.of("slug",rs.getString(1),"name",rs.getString(2))).list(),
            "categories",db.sql("SELECT slug,name FROM categories ORDER BY name").query((rs,n) -> Map.of("slug",rs.getString(1),"name",rs.getString(2))).list(),
            "environments",db.sql("SELECT slug,name FROM environments ORDER BY name").query((rs,n) -> Map.of("slug",rs.getString(1),"name",rs.getString(2))).list());
    }
}
