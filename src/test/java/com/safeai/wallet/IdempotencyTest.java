package com.safeai.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyTest extends ApiTestSupport {

    @Test
    void sameTransferSentTwiceMovesMoneyOnce() {
        long alice = createAccount("alice", 10_000);
        long bob = createAccount("bob", 0);
        String key = UUID.randomUUID().toString();

        ResponseEntity<JsonNode> first = transfer(alice, bob, 2_500, key);
        ResponseEntity<JsonNode> second = transfer(alice, bob, 2_500, key);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(second.getBody()).isEqualTo(first.getBody()); // same transferId, same balances
        assertThat(balance(alice)).isEqualTo(7_500);
        assertThat(balance(bob)).isEqualTo(2_500);
    }

    @Test
    void sameDepositSentTwiceCreditsOnce() {
        long alice = createAccount("alice", 0);
        String key = UUID.randomUUID().toString();

        deposit(alice, 1_000, key);
        deposit(alice, 1_000, key);

        assertThat(balance(alice)).isEqualTo(1_000);
    }

    @Test
    void reusingAKeyForADifferentRequestIsRejected() {
        long alice = createAccount("alice", 10_000);
        long bob = createAccount("bob", 0);
        String key = UUID.randomUUID().toString();

        assertThat(transfer(alice, bob, 1_000, key).getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<JsonNode> reused = transfer(alice, bob, 9_000, key);

        assertThat(reused.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(reused.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(balance(alice)).isEqualTo(9_000);
    }

    @Test
    void refusedTransferIsNotRememberedSoItCanBeRetriedAfterTopUp() {
        long alice = createAccount("alice", 100);
        long bob = createAccount("bob", 0);
        String key = UUID.randomUUID().toString();

        assertThat(transfer(alice, bob, 500, key).getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        deposit(alice, 400, null);
        assertThat(transfer(alice, bob, 500, key).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(balance(alice)).isZero();
        assertThat(balance(bob)).isEqualTo(500);
    }

    @Test
    void sameKeySentConcurrentlyMovesMoneyOnce() throws Exception {
        long alice = createAccount("alice", 10_000);
        long bob = createAccount("bob", 0);
        String key = UUID.randomUUID().toString();
        int requests = 10;

        ExecutorService pool = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ResponseEntity<JsonNode>>> results = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return transfer(alice, bob, 1_000, key);
            }));
        }
        start.countDown();

        List<JsonNode> bodies = new ArrayList<>();
        for (Future<ResponseEntity<JsonNode>> result : results) {
            ResponseEntity<JsonNode> response = result.get(30, TimeUnit.SECONDS);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            bodies.add(response.getBody());
        }
        pool.shutdown();

        assertThat(bodies).allMatch(body -> body.equals(bodies.get(0)));
        assertThat(balance(alice)).isEqualTo(9_000);
        assertThat(balance(bob)).isEqualTo(1_000);
    }
}
