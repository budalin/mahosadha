package dev.mahosadha.identity;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain security(HttpSecurity http, IdentityService identity,
                                  @Value("${app.public-origin}") String publicOrigin) throws Exception {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookieCustomizer(cookie -> cookie.path("/").sameSite("Lax"));
        var handler = new CsrfTokenRequestAttributeHandler();
        http.csrf(c -> c.csrfTokenRepository(csrf).csrfTokenRequestHandler(handler))
            .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health", "/oauth2/**",
                "/login/oauth2/**", "/error", "/api/v1/csrf", "/api/v1/auth/**").permitAll()
                .anyRequest().access((supplier, context) -> {
                    Authentication authentication = supplier.get();
                    if (authentication == null || !authentication.isAuthenticated()) return new AuthorizationDecision(false);
                    try { identity.current(authentication); return new AuthorizationDecision(true); }
                    catch (Exception ex) { return new AuthorizationDecision(false); }
                }))
            .oauth2Login(o -> o.successHandler((request, response, authentication) -> {
                try {
                    identity.login((OidcUser) authentication.getPrincipal());
                    response.sendRedirect(publicOrigin + "/");
                } catch (Exception ex) {
                    request.getSession().invalidate();
                    response.sendRedirect(publicOrigin + "/?auth=denied");
                }
            }).failureHandler((request,response,exception) -> {
                request.getSession().invalidate();
                response.sendRedirect(publicOrigin + "/?auth=failed");
            }))
            .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) ->
                res.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
            .logout(l -> l.logoutUrl("/logout").logoutSuccessHandler((req,res,auth) ->
                res.setStatus(HttpServletResponse.SC_NO_CONTENT)))
            .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives(
                "default-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; style-src 'self' 'unsafe-inline'")));
        return http.build();
    }
}
