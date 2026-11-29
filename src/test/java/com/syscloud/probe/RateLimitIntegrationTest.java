package com.syscloud.probe;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 限流集成测试（对应 TC-08）。
 * <p>通过独立属性启动独立 Spring 上下文，令牌桶容量为 1 且几乎不补充，
 * 从而与其他测试类的上下文状态完全隔离。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "probe.rate-limit.capacity=1",
                "probe.rate-limit.refill-rate=0.0001"
        })
class RateLimitIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void exceedingRateLimitShouldReturn429WithRetryAfter() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"target": {"host": "127.0.0.1", "port": 8080, "timeoutMs": 3000}}
                """;

        ResponseEntity<Map> first = restTemplate.postForEntity(
                "/api/probes", new HttpEntity<>(body, headers), Map.class);
        assertThat(first.getStatusCode().value()).isEqualTo(202);

        ResponseEntity<Map> second = restTemplate.postForEntity(
                "/api/probes", new HttpEntity<>(body, headers), Map.class);
        assertThat(second.getStatusCode().value()).isEqualTo(429);
        assertThat(second.getHeaders().getFirst("Retry-After")).isEqualTo("1");
        assertThat(second.getBody()).containsKey("errors");
    }
}
