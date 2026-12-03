package com.safeai.wallet.api.dto;

import com.safeai.wallet.service.WalletService.TransferResult;

public record TransferResponse(long transferId, long amountPaise, AccountResponse from, AccountResponse to) {

    public static TransferResponse from(TransferResult result) {
        return new TransferResponse(
                result.transferId(),
                result.amountPaise(),
                AccountResponse.from(result.from()),
                AccountResponse.from(result.to()));
    }
}
