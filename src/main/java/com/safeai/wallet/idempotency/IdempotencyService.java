package com.safeai.wallet.idempotency;

import com.safeai.wallet.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;

/**
 * Runs an operation at most once per Idempotency-Key.
 *
 * <ul>
 *   <li>No key: the operation just runs.</li>
 *   <li>Key seen before, same request: the stored response is returned and nothing runs.</li>
 *   <li>Key seen before, different request: 422 IDEMPOTENCY_KEY_REUSED.</li>
 *   <li>New key: the operation runs and its response is saved <b>in the same transaction</b>,
 *       so the money movement and the key are committed together or not at all.</li>
 * </ul>
 *
 * When two requests with the same new key race, both may run the operation, but only one can
 * insert the key (it is the primary key). The loser's transaction, including its money movement,
 * is rolled back, and the loser returns the winner's stored response.
 * <p>
 * Failed operations (for example insufficient funds) throw, roll back, and are not stored,
 * so the client may retry the same key once the problem is fixed.
 */
@Service
public class IdempotencyService {

    static final int MAX_KEY_LENGTH = 255;

    private final IdempotencyRecordRepository records;
    private final TransactionTemplate transaction;

    public IdempotencyService(IdempotencyRecordRepository records, TransactionTemplate transaction) {
        this.records = records;
        this.transaction = transaction;
    }

    public StoredResponse execute(String key, String requestHash, Supplier<StoredResponse> operation) {
        if (key == null) {
            return transaction.execute(status -> operation.get());
        }
        if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw ApiException.badRequest("Idempotency-Key must be 1-" + MAX_KEY_LENGTH + " characters");
        }

        try {
            return transaction.execute(status -> {
                var existing = records.findById(key);
                if (existing.isPresent()) {
                    return replay(existing.get(), key, requestHash);
                }
                StoredResponse response = operation.get();
                records.saveAndFlush(new IdempotencyRecord(key, requestHash, response.status(), response.jsonBody()));
                return response;
            });
        } catch (DataIntegrityViolationException raceLost) {
            // Another request with the same key committed first; ours was rolled back entirely.
            return transaction.execute(status -> replay(
                    records.findById(key).orElseThrow(() -> raceLost), key, requestHash));
        }
    }

    private static StoredResponse replay(IdempotencyRecord record, String key, String requestHash) {
        if (!record.getRequestHash().equals(requestHash)) {
            throw ApiException.idempotencyKeyReused(key);
        }
        return new StoredResponse(record.getResponseStatus(), record.getResponseBody());
    }

    /** A stable fingerprint of "what was asked": the endpoint plus the JSON request body. */
    public static String fingerprint(String endpoint, String canonicalBody) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] hash = sha256.digest((endpoint + "\n" + canonicalBody).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
