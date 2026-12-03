package com.safeai.wallet.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safeai.wallet.api.dto.AccountResponse;
import com.safeai.wallet.api.dto.CreateAccountRequest;
import com.safeai.wallet.api.dto.DepositRequest;
import com.safeai.wallet.api.dto.TransferRequest;
import com.safeai.wallet.api.dto.TransferResponse;
import com.safeai.wallet.idempotency.IdempotencyService;
import com.safeai.wallet.idempotency.StoredResponse;
import com.safeai.wallet.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class WalletController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final WalletService wallet;
    private final IdempotencyService idempotency;
    private final ObjectMapper json;

    public WalletController(WalletService wallet, IdempotencyService idempotency, ObjectMapper json) {
        this.wallet = wallet;
        this.idempotency = idempotency;
        this.json = json;
    }

    @PostMapping("/accounts")
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse account = AccountResponse.from(wallet.createAccount(request.name().trim()));
        return ResponseEntity.created(URI.create("/accounts/" + account.id())).body(account);
    }

    @GetMapping("/accounts/{id}")
    public AccountResponse getAccount(@PathVariable long id) {
        return AccountResponse.from(wallet.getAccount(id));
    }

    @PostMapping("/accounts/{id}/deposits")
    public ResponseEntity<String> deposit(
            @PathVariable long id,
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {

        String requestHash = IdempotencyService.fingerprint("POST /accounts/" + id + "/deposits", toJson(request));
        StoredResponse response = idempotency.execute(idempotencyKey, requestHash, () ->
                stored(HttpStatus.OK, AccountResponse.from(wallet.deposit(id, request.amountPaise()))));
        return toHttp(response);
    }

    @PostMapping("/transfers")
    public ResponseEntity<String> transfer(
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {

        String requestHash = IdempotencyService.fingerprint("POST /transfers", toJson(request));
        StoredResponse response = idempotency.execute(idempotencyKey, requestHash, () ->
                stored(HttpStatus.OK, TransferResponse.from(wallet.transfer(
                        request.fromAccountId(), request.toAccountId(), request.amountPaise()))));
        return toHttp(response);
    }

    // Responses for money-moving endpoints are built as JSON text, so a replayed response
    // is byte-for-byte the same as the original.

    private StoredResponse stored(HttpStatus status, Object body) {
        return new StoredResponse(status.value(), toJson(body));
    }

    private static ResponseEntity<String> toHttp(StoredResponse response) {
        return ResponseEntity.status(response.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response.jsonBody());
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize " + value.getClass().getSimpleName(), e);
        }
    }
}
