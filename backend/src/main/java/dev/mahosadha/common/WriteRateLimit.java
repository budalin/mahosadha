package dev.mahosadha.common;

import dev.mahosadha.identity.IdentityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.server.ResponseStatusException;

@Component
public class WriteRateLimit implements HandlerInterceptor, WebMvcConfigurer {
    private final JdbcClient db;
    private final IdentityService identity;
    public WriteRateLimit(JdbcClient db, IdentityService identity) { this.db=db;this.identity=identity; }
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/v1/**")
            .excludePathPatterns("/api/v1/auth/**");
    }
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!java.util.Set.of("POST","PUT","PATCH","DELETE").contains(request.getMethod())) return true;
        long window=Instant.now().getEpochSecond()/60;
        int count=db.sql("""
            INSERT INTO write_rate_limits(user_id,window_start,request_count) VALUES (:user,:window,1)
            ON CONFLICT(user_id,window_start) DO UPDATE SET request_count=write_rate_limits.request_count+1
            RETURNING request_count
            """).param("user",identity.userId(SecurityContextHolder.getContext().getAuthentication()))
            .param("window",window).query(Integer.class).single();
        if (count>60) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Write limit exceeded; retry next minute");
        return true;
    }
    @Scheduled(fixedDelay=86_400_000)
    public void purgeOldWindows() {
        db.sql("DELETE FROM write_rate_limits WHERE window_start < :old")
            .param("old",Instant.now().getEpochSecond()/60-2880).update();
    }
}
