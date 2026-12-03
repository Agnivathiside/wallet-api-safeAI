package com.safeai.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the real app on a random port (with an in-memory DB) and talks to it over HTTP.
 * Each test creates its own accounts, so tests don't interfere with each other.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class ApiTestSupport {

    @Autowired
    protected TestRestTemplate http;

    protected long createAccount(String name, long initialDepositPaise) {
        ResponseEntity<JsonNode> created = http.postForEntity("/accounts", Map.of("name", name), JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long id = created.getBody().get("id").asLong();
        if (initialDepositPaise > 0) {
            assertThat(deposit(id, initialDepositPaise, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        return id;
    }

    protected ResponseEntity<JsonNode> deposit(long accountId, long amountPaise, String idempotencyKey) {
        return post("/accounts/" + accountId + "/deposits", Map.of("amountPaise", amountPaise), idempotencyKey);
    }

    protected ResponseEntity<JsonNode> transfer(long from, long to, long amountPaise, String idempotencyKey) {
        return post("/transfers",
                Map.of("fromAccountId", from, "toAccountId", to, "amountPaise", amountPaise),
                idempotencyKey);
    }

    protected long balance(long accountId) {
        ResponseEntity<JsonNode> response = http.getForEntity("/accounts/" + accountId, JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().get("balancePaise").asLong();
    }

    protected ResponseEntity<JsonNode> post(String path, Object body, String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        return http.postForEntity(path, new HttpEntity<>(body, headers), JsonNode.class);
    }
}
