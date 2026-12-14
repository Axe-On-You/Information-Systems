package com.lab.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SessionController {
    @GetMapping("/api/session")
    public SessionInfo session(HttpServletRequest request, CsrfToken csrf) {
        var principal = request.getUserPrincipal();
        return new SessionInfo(principal == null ? null : principal.getName(),
                request.isUserInRole("ADMIN"), csrf.getHeaderName(), csrf.getToken());
    }

    public record SessionInfo(String username, boolean admin, String csrfHeader, String csrfToken) {}
}
