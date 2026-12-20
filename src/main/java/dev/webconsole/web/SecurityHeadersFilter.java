package dev.webconsole.web;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Adds security HTTP headers to every response.
 */
public class SecurityHeadersFilter implements Filter {

    private final boolean hstsEnabled;

    public SecurityHeadersFilter() {
        this(false);
    }

    public SecurityHeadersFilter(boolean hstsEnabled) {
        this.hstsEnabled = hstsEnabled;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (response instanceof HttpServletResponse res) {
            res.setHeader("X-Content-Type-Options", "nosniff");
            res.setHeader("X-Frame-Options", "DENY");
            res.setHeader("X-XSS-Protection", "1; mode=block");
            res.setHeader("Referrer-Policy", "no-referrer");
            res.setHeader("Content-Security-Policy",
                    "default-src 'self'; " +
                    "script-src 'self'; object-src 'none'; base-uri 'self'; " +
                    "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; " +
                    "font-src 'self' https://fonts.gstatic.com data:; " +
                    "img-src 'self' data:; " +
                    "connect-src 'self'; " +
                    "frame-ancestors 'none';");
            res.setHeader("Permissions-Policy", "geolocation=(), camera=(), microphone=()");
            res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
            res.setHeader("Pragma", "no-cache");
            if (hstsEnabled) {
                res.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
            }
        }

        chain.doFilter(request, response);
    }
}
