package com.zerodha.backtester.kite;

import com.zerodha.backtester.config.KiteProperties;
import com.zerodhatech.kiteconnect.KiteConnect;
import com.zerodhatech.kiteconnect.kitehttp.exceptions.KiteException;
import com.zerodhatech.kiteconnect.kitehttp.exceptions.TokenException;
import com.zerodhatech.models.HistoricalData;
import com.zerodhatech.models.User;
import org.json.JSONException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

@Component
public class KiteGateway {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final KiteProperties properties;
    private final KiteConnect kite;

    public KiteGateway(KiteProperties properties) {
        this.properties = properties;
        this.kite = new KiteConnect(blankToEmpty(properties.getApiKey()));
    }

    public synchronized String loginUrl() {
        ensureCredentials();
        return kite.getLoginURL();
    }

    public synchronized KiteSession generateSession(String requestToken) {
        ensureCredentials();
        try {
            User user = kite.generateSession(requestToken, properties.getApiSecret());
            kite.setAccessToken(user.accessToken);
            kite.setPublicToken(user.publicToken);
            return new KiteSession(
                    user.accessToken,
                    user.publicToken,
                    user.userId,
                    user.userName,
                    user.loginTime == null ? null : user.loginTime.toString()
            );
        } catch (KiteException | IOException | JSONException e) {
            throw new IllegalStateException("Failed to exchange request token: " + e.getMessage(), e);
        }
    }

    public synchronized void applySession(KiteSession session) {
        if (session == null || !session.isPresent()) {
            return;
        }
        kite.setAccessToken(session.accessToken());
        kite.setPublicToken(session.publicToken());
    }

    public synchronized HistoricalData historical(String instrumentToken, LocalDate from, LocalDate to, String interval) {
        Date fromDate = Date.from(from.atStartOfDay(IST).toInstant());
        Date toDate = Date.from(to.atTime(23, 59, 59).atZone(IST).toInstant());
        try {
            return kite.getHistoricalData(fromDate, toDate, instrumentToken, interval, false, false);
        } catch (TokenException e) {
            throw new KiteAuthException(
                    "Kite rejected the session (" + e.getMessage() + "). Log in again to refresh the access token.",
                    e
            );
        } catch (KiteException | IOException | JSONException e) {
            throw new IllegalStateException(
                    "Historical fetch failed for token " + instrumentToken + " " + from + " to " + to + ": " + e.getMessage(),
                    e
            );
        }
    }

    private void ensureCredentials() {
        if (!properties.hasCredentials()) {
            throw new IllegalStateException(
                    "Set KITE_API_KEY and KITE_API_SECRET before logging in. See .env.example."
            );
        }
    }

    private static String blankToEmpty(String value) {
        return value == null ? "" : value;
    }
}
