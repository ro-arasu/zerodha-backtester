package com.zerodha.backtester.kite;

/** Raised when Kite rejects the api_key/access_token pair, which retrying cannot fix. */
public class KiteAuthException extends IllegalStateException {

    public KiteAuthException(String message, Throwable cause) {
        super(message, cause);
    }
}
