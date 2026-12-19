package com.lexiontech.lexpunch.security;

import com.lexiontech.lexpunch.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private record WindowBucket(long windowEpochMinute, AtomicInteger count) {}

    private final AppProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final Map<String, WindowBucket> localBuckets = new ConcurrentHashMap<>();

    public RateLimitingFilter(AppProperties properties, ObjectProvider<StringRedisTemplate> redisProvider) {
        this.properties = properties;
        this.redisTemplate = redisProvider.getIfAvailable();
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        if (!properties.rateLimit().enabled() || request.getRequestURI().startsWith("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        int limit = properties.rateLimit().requestsPerMinute();
        String clientIp = request.getRemoteAddr();
        long currentMinute = Instant.now().getEpochSecond() / 60;
        String key = "rl:" + clientIp + ":" + currentMinute;

        long count = incrementCounter(key, currentMinute);
        if (count > limit) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"success\":false,\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests. Please slow down.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private long incrementCounter(String key, long currentMinute) {
        if (redisTemplate != null) {
            try {
                Long val = redisTemplate.opsForValue().increment(key);
                if (val != null && val == 1L) {
                    redisTemplate.expire(key, Duration.ofSeconds(65));
                }
                if (val != null) {
                    return val;
                }
            } catch (Exception ignored) {
                // Fall back to in-memory window bucket if Redis is unreachable
            }
        }
        WindowBucket bucket = localBuckets.compute(key, (k, existing) -> {
            if (existing == null || existing.windowEpochMinute() != currentMinute) {
                return new WindowBucket(currentMinute, new AtomicInteger(1));
            }
            existing.count().incrementAndGet();
            return existing;
        });
        if (localBuckets.size() > 5000) {
            localBuckets.entrySet().removeIf(e -> e.getValue().windowEpochMinute() < currentMinute);
        }
        return bucket.count().get();
    }
}
