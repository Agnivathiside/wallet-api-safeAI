package com.safeai.wallet.idempotency;

/** An HTTP status plus a JSON body, in a form that can be saved and replayed exactly. */
public record StoredResponse(int status, String jsonBody) {
}
