package com.safeai.wallet.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** An append-only record of every money movement, kept for auditing. */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

    public enum Type { DEPOSIT, TRANSFER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Type type;

    /** Null for deposits (the money comes from outside the system). */
    private Long fromAccountId;

    @Column(nullable = false)
    private Long toAccountId;

    @Column(nullable = false)
    private long amountPaise;

    @Column(nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    private LedgerEntry(Type type, Long fromAccountId, Long toAccountId, long amountPaise) {
        this.type = type;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amountPaise = amountPaise;
        this.createdAt = Instant.now();
    }

    public static LedgerEntry deposit(long toAccountId, long amountPaise) {
        return new LedgerEntry(Type.DEPOSIT, null, toAccountId, amountPaise);
    }

    public static LedgerEntry transfer(long fromAccountId, long toAccountId, long amountPaise) {
        return new LedgerEntry(Type.TRANSFER, fromAccountId, toAccountId, amountPaise);
    }

    public Long getId() {
        return id;
    }

    public Type getType() {
        return type;
    }

    public Long getFromAccountId() {
        return fromAccountId;
    }

    public Long getToAccountId() {
        return toAccountId;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
