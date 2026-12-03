package com.safeai.wallet.error;

import org.springframework.http.HttpStatus;

public class InsufficientFundsException extends ApiException {

    public InsufficientFundsException(long accountId, long balancePaise, long requestedPaise) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS",
                "Account " + accountId + " has " + balancePaise + " paise, cannot debit " + requestedPaise);
    }
}
