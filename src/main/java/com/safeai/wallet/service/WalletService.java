package com.safeai.wallet.service;

import com.safeai.wallet.account.Account;
import com.safeai.wallet.account.AccountRepository;
import com.safeai.wallet.error.ApiException;
import com.safeai.wallet.ledger.LedgerEntry;
import com.safeai.wallet.ledger.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * All money movement goes through here. Every method that changes a balance:
 * <ol>
 *   <li>runs in one database transaction,</li>
 *   <li>locks the affected account rows (SELECT ... FOR UPDATE) before reading balances, and</li>
 *   <li>locks them in ascending id order, so A->B and B->A at the same time cannot deadlock.</li>
 * </ol>
 * The balance check happens after the lock is held, so two transfers cannot both see the same
 * "enough money" balance and overdraw the account together.
 */
@Service
public class WalletService {

    private final AccountRepository accounts;
    private final LedgerEntryRepository ledger;

    public WalletService(AccountRepository accounts, LedgerEntryRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    @Transactional
    public Account createAccount(String name) {
        return accounts.save(new Account(name));
    }

    @Transactional(readOnly = true)
    public Account getAccount(long accountId) {
        return accounts.findById(accountId).orElseThrow(() -> ApiException.accountNotFound(accountId));
    }

    @Transactional
    public Account deposit(long accountId, long amountPaise) {
        requirePositive(amountPaise);
        Account account = lockAccount(accountId);
        account.credit(amountPaise);
        ledger.save(LedgerEntry.deposit(accountId, amountPaise));
        return account;
    }

    @Transactional
    public TransferResult transfer(long fromAccountId, long toAccountId, long amountPaise) {
        requirePositive(amountPaise);
        if (fromAccountId == toAccountId) {
            throw ApiException.badRequest("Cannot transfer to the same account");
        }

        // Always lock the lower id first (consistent lock order, so no deadlocks).
        Account first = lockAccount(Math.min(fromAccountId, toAccountId));
        Account second = lockAccount(Math.max(fromAccountId, toAccountId));
        Account from = first.getId() == fromAccountId ? first : second;
        Account to = from == first ? second : first;

        from.debit(amountPaise); // throws InsufficientFundsException: the whole transaction rolls back
        to.credit(amountPaise);
        LedgerEntry entry = ledger.save(LedgerEntry.transfer(fromAccountId, toAccountId, amountPaise));

        return new TransferResult(entry.getId(), from, to, amountPaise);
    }

    private Account lockAccount(long accountId) {
        return accounts.findByIdForUpdate(accountId).orElseThrow(() -> ApiException.accountNotFound(accountId));
    }

    private static void requirePositive(long amountPaise) {
        if (amountPaise <= 0) {
            throw ApiException.badRequest("amountPaise must be positive");
        }
    }

    public record TransferResult(long transferId, Account from, Account to, long amountPaise) {
    }
}
