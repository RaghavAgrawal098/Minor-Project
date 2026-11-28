package com.kyro.web;

import com.kyro.security.UserPrincipal;
import com.kyro.web.helper.FlashService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

@ControllerAdvice
@RequiredArgsConstructor
public class GlobalControllerAdvice {

    private final FlashService flashService;

    public record AnonymousUser() {
        public boolean isAuthenticated() { return false; }
        public boolean is_authenticated() { return false; }
        public boolean isStaff() { return false; }
        public boolean is_staff() { return false; }
        public String getName() { return ""; }
        public String getRole() { return ""; }
        public String getDashboardEndpoint() { return "/auth/login"; }
        public String getDashboard_endpoint() { return "/auth/login"; }
    }

    private static final AnonymousUser ANONYMOUS = new AnonymousUser();

    @ModelAttribute("current_user")
    public Object currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        return ANONYMOUS;
    }

    @ModelAttribute("flashes")
    public List<FlashService.FlashMessage> flashes(HttpServletRequest request) {
        return flashService.getAndClearFlashes(request);
    }

    @ModelAttribute("request_uri")
    public String requestUri(HttpServletRequest request) {
        return request.getRequestURI();
    }
}
