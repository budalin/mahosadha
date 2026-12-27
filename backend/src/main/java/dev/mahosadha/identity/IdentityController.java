package dev.mahosadha.identity;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class IdentityController {
    private final IdentityService identity;
    public IdentityController(IdentityService identity) { this.identity = identity; }

    @GetMapping("/me")
    public Map<String,Object> me(Authentication auth) { return identity.current(auth); }

    @GetMapping("/csrf")
    public Map<String,String> csrf(CsrfToken token) { return Map.of("token", token.getToken()); }

    @GetMapping("/admin/invites")
    public List<Map<String,Object>> invites(Authentication auth) {
        identity.admin(auth);
        return identity.invites();
    }
    @GetMapping("/admin/users")
    public List<Map<String,Object>> users(Authentication auth) {
        identity.admin(auth);
        return identity.users();
    }

    @PostMapping("/admin/invites")
    public ResponseEntity<?> invite(@RequestBody InviteRequest request, Authentication auth) {
        identity.admin(auth);
        identity.invite(request.email(), request.role(), identity.userId(auth));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/admin/invites/{id}")
    public ResponseEntity<?> inviteStatus(@PathVariable UUID id,@RequestBody InviteStatus request,Authentication auth) {
        identity.admin(auth);
        identity.updateInvite(id,request.active(),auth);
        return ResponseEntity.noContent().build();
    }
    @PatchMapping("/admin/users/{id}/role")
    public ResponseEntity<?> role(@PathVariable UUID id,@RequestBody RoleRequest request,Authentication auth) {
        identity.admin(auth);
        identity.updateRole(id,request.role(),auth);
        return ResponseEntity.noContent().build();
    }
    public record InviteRequest(String email, String role) {}
    public record InviteStatus(boolean active) {}
    public record RoleRequest(String role) {}
}
