package com.safeai.wallet.account;

import com.safeai.wallet.error.InsufficientFundsException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Check;

import java.time.Instant;

/**
 * A wallet account. Money is stored as a whole number of paise (long), never as a float.
 * The database CHECK constraint is a final safety net: even a bug in the service
 * cannot commit a negative balance.
 */
@Entity
@Table(name = "accounts")
@Check(constraints = "balance_paise >= 0")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "balance_paise", nullable = false)
    private long balancePaise;

    @Column(nullable = false)
    private Instant createdAt;

    protected Account() {
        // for JPA
    }

    public Account(String name) {
        this.name = name;
        this.balancePaise = 0;
        this.createdAt = Instant.now();
    }

    public void credit(long amountPaise) {
        requirePositive(amountPaise);
        balancePaise = Math.addExact(balancePaise, amountPaise); // throws instead of silently overflowing
    }

    public void debit(long amountPaise) {
        requirePositive(amountPaise);
        if (balancePaise < amountPaise) {
            throw new InsufficientFundsException(id, balancePaise, amountPaise);
        }
        balancePaise -= amountPaise;
    }

    private static void requirePositive(long amountPaise) {
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getBalancePaise() {
        return balancePaise;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
