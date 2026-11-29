package com.syscloud.probe;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 骨架冒烟测试：上下文可启动，接口路由与校验分支可用。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProbeApplicationTests {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void submitSingleShouldReturn202WithTaskId() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"target": {"host": "127.0.0.1", "port": 8080, "timeoutMs": 3000}}
                """;
        ResponseEntity<Map> response = restTemplate.postForEntity(
                url("/api/probes"), new HttpEntity<>(body, headers), Map.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody()).containsKeys("taskId", "status", "totalCount");
        assertThat(response.getBody().get("status")).isEqualTo("PENDING");
        assertThat(response.getBody().get("totalCount")).isEqualTo(1);
    }

    @Test
    void submitInvalidShouldReturn400() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"target": {"host": "", "port": 70000, "timeoutMs": 3000}}
                """;
        ResponseEntity<Map> response = restTemplate.postForEntity(
                url("/api/probes"), new HttpEntity<>(body, headers), Map.class);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void submitBatchShouldReturn202WithTotalCount() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"targets": [
                    {"host": "127.0.0.1", "port": 8080, "timeoutMs": 3000},
                    {"host": "127.0.0.1", "port": 9090, "timeoutMs": 3000}
                ]}
                """;
        ResponseEntity<Map> response = restTemplate.postForEntity(
                url("/api/probes/batch"), new HttpEntity<>(body, headers), Map.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody().get("totalCount")).isEqualTo(2);
    }

    @Test
    void queryUnknownTaskIdShouldReturn404() {
        ResponseEntity<Map> response = restTemplate.getForEntity(
                url("/api/probes/tasks/not-exist"), Map.class);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
