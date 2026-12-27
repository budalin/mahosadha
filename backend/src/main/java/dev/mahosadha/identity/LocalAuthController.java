package dev.mahosadha.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class LocalAuthController {
    private final IdentityService identity;

    public LocalAuthController(IdentityService identity) {
        this.identity = identity;
    }

    public record LocalLoginRequest(String username, String password) {}

    @GetMapping("/methods")
    public Map<String, Object> methods() {
        return Map.of("google", true, "local", identity.localLoginEnabled());
    }

    @PostMapping("/local")
    public ResponseEntity<Void> local(@RequestBody LocalLoginRequest request, HttpServletRequest httpRequest) {
        LocalPrincipal principal = identity.localLogin(request.username(), request.password());
        var token = new UsernamePasswordAuthenticationToken(principal, null,
            List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        HttpSession oldSession = httpRequest.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }
        HttpSession session = httpRequest.getSession(true);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(token);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        SecurityContextHolder.setContext(context);
        return ResponseEntity.noContent().build();
    }
}
