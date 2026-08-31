package com.zerodha.backtester.web;

import com.zerodha.backtester.kite.KiteAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * Blocks every screen until a Kite access token exists. Only the login flow and
 * static assets are reachable while logged out.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/login",
            "/kite/login",
            "/kite/callback",
            "/kite/exchange",
            "/kite/logout",
            "/error",
            "/favicon.ico"
    );

    private final KiteAuthService authService;

    public AuthInterceptor(KiteAuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (authService.isLoggedIn() || isPublic(request.getRequestURI())) {
            return true;
        }
        String path = request.getRequestURI();
        if (path.startsWith("/api/")) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Kite login required");
            return false;
        }
        response.sendRedirect(request.getContextPath() + "/login");
        return false;
    }

    private static boolean isPublic(String path) {
        return PUBLIC_PATHS.contains(path)
                || path.startsWith("/css/")
                || path.startsWith("/js/")
                || path.startsWith("/webjars/");
    }
}
