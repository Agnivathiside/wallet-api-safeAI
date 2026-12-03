package com.safeai.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TransferTest extends ApiTestSupport {

    @Test
    void transferSucceeds() {
        long alice = createAccount("alice", 10_000);
        long bob = createAccount("bob", 0);

        ResponseEntity<JsonNode> response = transfer(alice, bob, 3_000, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().get("from").get("balancePaise").asLong()).isEqualTo(7_000);
        assertThat(response.getBody().get("to").get("balancePaise").asLong()).isEqualTo(3_000);
        assertThat(balance(alice)).isEqualTo(7_000);
        assertThat(balance(bob)).isEqualTo(3_000);
    }

    @Test
    void transferIsRefusedWhenItWouldTakeBalanceBelowZero() {
        long alice = createAccount("alice", 1_000);
        long bob = createAccount("bob", 500);

        ResponseEntity<JsonNode> response = transfer(alice, bob, 1_001, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().get("code").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        // Nothing moved.
        assertThat(balance(alice)).isEqualTo(1_000);
        assertThat(balance(bob)).isEqualTo(500);
    }

    @Test
    void transferOfEntireBalanceIsAllowed() {
        long alice = createAccount("alice", 1_000);
        long bob = createAccount("bob", 0);

        assertThat(transfer(alice, bob, 1_000, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(balance(alice)).isZero();
        assertThat(balance(bob)).isEqualTo(1_000);
    }

    @Test
    void invalidTransfersAreRejected() {
        long alice = createAccount("alice", 1_000);
        long bob = createAccount("bob", 0);

        assertThat(transfer(alice, alice, 100, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(transfer(alice, bob, 0, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(transfer(alice, bob, -5, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(post("/transfers", Map.of("fromAccountId", alice), null).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<JsonNode> unknown = transfer(alice, 999_999, 100, null);
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(unknown.getBody().get("code").asText()).isEqualTo("ACCOUNT_NOT_FOUND");

        assertThat(balance(alice)).isEqualTo(1_000);
        assertThat(balance(bob)).isZero();
    }

    @Test
    void depositRejectsNonPositiveAmountsAndUnknownAccounts() {
        long alice = createAccount("alice", 0);

        assertThat(deposit(alice, 0, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(deposit(alice, -100, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(deposit(999_999, 100, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(http.getForEntity("/accounts/999999", JsonNode.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(balance(alice)).isZero();
    }
}
