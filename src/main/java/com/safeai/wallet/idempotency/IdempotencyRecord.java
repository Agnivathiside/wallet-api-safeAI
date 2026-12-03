package com.safeai.wallet.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

/**
 * Remembers the response we gave for an Idempotency-Key, so a repeat of the same request
 * gets the same answer without moving money again.
 * <p>
 * The key is the primary key, so the database refuses a second record with the same key.
 * That is what makes two simultaneous requests with one key safe.
 */
@Entity
@Table(name = "idempotency_records")
public class IdempotencyRecord implements Persistable<String> {

    @Id
    @Column(name = "idempotency_key", length = 255)
    private String key;

    /** SHA-256 of endpoint + body, so the same key sent with a different request is caught. */
    @Column(nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false)
    private int responseStatus;

    @Lob
    @Column(nullable = false)
    private String responseBody;

    @Column(nullable = false)
    private Instant createdAt;

    @Transient
    private boolean isNew = false;

    protected IdempotencyRecord() {
        // for JPA
    }

    public IdempotencyRecord(String key, String requestHash, int responseStatus, String responseBody) {
        this.key = key;
        this.requestHash = requestHash;
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
        this.createdAt = Instant.now();
        this.isNew = true; // always INSERT (never merge), so a duplicate key fails loudly
    }

    @Override
    public String getId() {
        return key;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public int getResponseStatus() {
        return responseStatus;
    }

    public String getResponseBody() {
        return responseBody;
    }
}
