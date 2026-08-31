package com.zerodha.backtester.kite;

public record KiteSession(
        String accessToken,
        String publicToken,
        String userId,
        String userName,
        String loginTime
) {
    public boolean isPresent() {
        return accessToken != null && !accessToken.isBlank();
    }
}
