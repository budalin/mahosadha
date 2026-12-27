package dev.mahosadha.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IdentityService implements ApplicationRunner {
    private final JdbcClient db;
    private final String adminEmails;
    private final boolean localAdminEnabled;
    private final String localAdminUsername;
    private final String localAdminPassword;
    private final String localAdminEmail;
    private final String localAdminName;

    public IdentityService(JdbcClient db,
                           @Value("${app.admin-emails:}") String adminEmails,
                           @Value("${app.local-admin.enabled:false}") boolean localAdminEnabled,
                           @Value("${app.local-admin.username:admin}") String localAdminUsername,
                           @Value("${app.local-admin.password:}") String localAdminPassword,
                           @Value("${app.local-admin.email:local-admin@localhost}") String localAdminEmail,
                           @Value("${app.local-admin.name:Local Admin}") String localAdminName) {
        this.db = db;
        this.adminEmails = adminEmails;
        this.localAdminEnabled = localAdminEnabled;
        this.localAdminUsername = localAdminUsername;
        this.localAdminPassword = localAdminPassword;
        this.localAdminEmail = localAdminEmail;
        this.localAdminName = localAdminName;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String raw : adminEmails.split(",")) {
            String email = raw.trim().toLowerCase(Locale.ROOT);
            if (!email.isEmpty()) {
                db.sql("INSERT INTO invites(id,email,role) VALUES (:id,:email,'ADMIN') ON CONFLICT(email) DO NOTHING")
                    .param("id", UUID.randomUUID()).param("email", email).update();
            }
        }
        ensureLocalAdmin();
    }

    public boolean localLoginEnabled() {
        return localAdminEnabled;
    }

    private String localSub() {
        return "local:" + localAdminUsername;
    }

    @Transactional
    public void ensureLocalAdmin() {
        if (!localAdminEnabled) {
            return;
        }
        String email = localAdminEmail.toLowerCase(Locale.ROOT);
        db.sql("INSERT INTO invites(id,email,role) VALUES (:id,:email,'ADMIN') ON CONFLICT(email) DO NOTHING")
            .param("id", UUID.randomUUID()).param("email", email).update();
        db.sql("""
            INSERT INTO users(id,google_sub,email,display_name,role)
            VALUES (:id,:sub,:email,:name,'ADMIN')
            ON CONFLICT(google_sub) DO UPDATE SET email=excluded.email,
              display_name=excluded.display_name,role='ADMIN',active=true,updated_at=now()
            """).param("id", UUID.randomUUID()).param("sub", localSub()).param("email", email)
            .param("name", localAdminName).update();
    }

    public LocalPrincipal localLogin(String username, String password) {
        if (!localAdminEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Local sign-in is disabled");
        }
        if (localAdminPassword.length() < 8) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Local admin password is not configured");
        }
        if (username == null || password == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username and password required");
        }
        boolean usernameOk = MessageDigest.isEqual(username.getBytes(StandardCharsets.UTF_8),
            localAdminUsername.getBytes(StandardCharsets.UTF_8));
        boolean passwordOk = MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8),
            localAdminPassword.getBytes(StandardCharsets.UTF_8));
        if (!usernameOk || !passwordOk) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        ensureLocalAdmin();
        var active = db.sql("""
            SELECT u.email::text AS email,u.display_name AS name FROM users u
            JOIN invites i ON i.email=u.email AND i.active=true
            WHERE u.google_sub=:sub AND u.active=true
            """).param("sub", localSub()).query((rs, row) -> Map.of(
                "email", rs.getString("email"), "name", rs.getString("name"))).optional();
        if (active.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Local admin access is disabled");
        }
        return new LocalPrincipal(localSub(), active.get().get("email"), active.get().get("name"));
    }

    @Transactional
    public void login(OidcUser google) {
        String email = google.getEmail() == null ? "" : google.getEmail().toLowerCase(Locale.ROOT);
        if (!Boolean.TRUE.equals(google.getEmailVerified()) || google.getSubject() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verified Google email required");
        }
        var invitation = db.sql("SELECT role FROM invites WHERE email=:email AND active=true")
            .param("email", email).query(String.class).optional();
        if (invitation.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not invited");
        }
        var existing = db.sql("SELECT google_sub FROM users WHERE email=:email").param("email", email)
            .query(String.class).optional();
        if (existing.isPresent() && !existing.get().equals(google.getSubject())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Email is linked to a different Google account");
        }
        var existingEmail = db.sql("SELECT email::text FROM users WHERE google_sub=:sub")
            .param("sub",google.getSubject()).query(String.class).optional();
        if (existingEmail.isPresent() && !existingEmail.get().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Google account email changed; ask an admin");
        }
        db.sql("""
            INSERT INTO users(id,google_sub,email,display_name,avatar_url,role)
            VALUES (:id,:sub,:email,:name,:avatar,:role)
            ON CONFLICT(google_sub) DO UPDATE SET display_name=excluded.display_name,
              avatar_url=excluded.avatar_url,updated_at=now()
            """).param("id", UUID.randomUUID()).param("sub", google.getSubject()).param("email", email)
            .param("name", google.getFullName() == null ? email : google.getFullName())
            .param("avatar", google.getPicture()).param("role", invitation.get()).update();
    }

    public Map<String, Object> current(Authentication authentication) {
        Object principal = authentication == null ? null : authentication.getPrincipal();
        String subject;
        if (principal instanceof OidcUser google) {
            subject = google.getSubject();
        } else if (principal instanceof LocalPrincipal local) {
            subject = local.sub();
        } else {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
        }
        return db.sql("""
            SELECT u.id,u.email,u.display_name,u.role,u.active FROM users u
            JOIN invites i ON i.email=u.email AND i.active=true
            WHERE u.google_sub=:sub
            """)
            .param("sub", subject).query((rs, row) -> Map.<String, Object>of(
                "id", rs.getObject("id", UUID.class), "email", rs.getString("email"),
                "name", rs.getString("display_name"), "role", rs.getString("role"),
                "active", rs.getBoolean("active"))).optional()
            .filter(user -> Boolean.TRUE.equals(user.get("active")))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Account disabled"));
    }

    public UUID userId(Authentication authentication) {
        return (UUID) current(authentication).get("id");
    }

    public boolean isAdmin(Authentication authentication) {
        return "ADMIN".equals(current(authentication).get("role"));
    }

    public void admin(Authentication authentication) {
        if (!isAdmin(authentication)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin required");
    }

    public List<Map<String, Object>> invites() {
        return db.sql("SELECT id,email,role,active FROM invites ORDER BY email")
            .query((rs, row) -> Map.<String, Object>of("id",rs.getObject("id",UUID.class),
                "email",rs.getString("email"),"role",rs.getString("role"),"active",rs.getBoolean("active"))).list();
    }
    public List<Map<String,Object>> users() {
        return db.sql("SELECT id,email,display_name,role,active FROM users ORDER BY email")
            .query((rs,row) -> Map.<String,Object>of("id",rs.getObject("id",UUID.class),
                "email",rs.getString("email"),"name",rs.getString("display_name"),
                "role",rs.getString("role"),"active",rs.getBoolean("active"))).list();
    }

    public void invite(String email, String role, UUID inviter) {
        if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") ||
            !List.of("ADMIN", "DEVELOPER").contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valid email and role required");
        }
        db.sql("""
            INSERT INTO invites(id,email,role,invited_by) VALUES (:id,:email,:role,:inviter)
            ON CONFLICT(email) DO UPDATE SET role=excluded.role,active=true
            """).param("id", UUID.randomUUID()).param("email", email.toLowerCase(Locale.ROOT))
            .param("role",role).param("inviter",inviter).update();
    }

    public void updateInvite(UUID id, boolean active, Authentication auth) {
        UUID ownId = userId(auth);
        int changed = db.sql("UPDATE invites SET active=:active WHERE id=:id AND email NOT IN (SELECT email FROM users WHERE id=:own)")
            .param("id",id).param("active",active).param("own",ownId).update();
        if (changed == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invitation missing or cannot revoke own access");
    }

    public void updateRole(UUID id, String role, Authentication auth) {
        if (!List.of("ADMIN","DEVELOPER").contains(role) || id.equals(userId(auth)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid role or cannot change own role");
        int changed = db.sql("UPDATE users SET role=:role,updated_at=now() WHERE id=:id")
            .param("role",role).param("id",id).update();
        if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"User not found");
    }
}
