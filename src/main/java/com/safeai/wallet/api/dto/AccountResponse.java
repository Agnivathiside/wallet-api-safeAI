package com.safeai.wallet.api.dto;

import com.safeai.wallet.account.Account;

public record AccountResponse(long id, String name, long balancePaise) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getName(), account.getBalancePaise());
    }
}
