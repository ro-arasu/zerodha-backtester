package com.zerodha.backtester.kite;

import com.zerodha.backtester.config.KiteProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class KiteAuthService {

    private static final Logger log = LoggerFactory.getLogger(KiteAuthService.class);

    private final KiteProperties properties;
    private final KiteGateway gateway;
    private final KiteSessionStore sessionStore;

    private volatile KiteSession current;

    public KiteAuthService(KiteProperties properties, KiteGateway gateway, KiteSessionStore sessionStore) {
        this.properties = properties;
        this.gateway = gateway;
        this.sessionStore = sessionStore;
    }

    @PostConstruct
    public void restoreOrExchange() {
        KiteSession stored = sessionStore.load();
        if (stored != null && stored.isPresent()) {
            current = stored;
            gateway.applySession(stored);
            return;
        }
        if (properties.getRequestToken() != null && !properties.getRequestToken().isBlank()) {
            try {
                exchange(properties.getRequestToken());
            } catch (RuntimeException e) {
                log.warn("Could not exchange KITE_REQUEST_TOKEN at startup (it expires in minutes): {}", e.getMessage());
            }
        }
    }

    public String loginUrl() {
        return gateway.loginUrl();
    }

    public synchronized KiteSession exchange(String requestToken) {
        KiteSession session = gateway.generateSession(requestToken);
        current = session;
        sessionStore.save(session);
        return session;
    }

    public synchronized void logout() {
        current = null;
        sessionStore.clear();
    }

    public KiteSession session() {
        return current;
    }

    public boolean isLoggedIn() {
        return current != null && current.isPresent();
    }

    public boolean hasCredentials() {
        return properties.hasCredentials();
    }
}
