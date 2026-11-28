package com.kyro.web.helper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class FlashService {

    public static final String FLASHES_SESSION_KEY = "KYRO_FLASHES";

    public record FlashMessage(String message, String category) implements Serializable {}

    public void addFlash(HttpServletRequest request, String message, String category) {
        HttpSession session = request.getSession(true);
        synchronized (session) {
            @SuppressWarnings("unchecked")
            List<FlashMessage> flashes = (List<FlashMessage>) session.getAttribute(FLASHES_SESSION_KEY);
            if (flashes == null) {
                flashes = new ArrayList<>();
                session.setAttribute(FLASHES_SESSION_KEY, flashes);
            }
            flashes.add(new FlashMessage(message, category));
        }
    }

    public List<FlashMessage> getAndClearFlashes(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Collections.emptyList();
        }
        synchronized (session) {
            @SuppressWarnings("unchecked")
            List<FlashMessage> flashes = (List<FlashMessage>) session.getAttribute(FLASHES_SESSION_KEY);
            if (flashes != null) {
                List<FlashMessage> copy = new ArrayList<>(flashes);
                session.removeAttribute(FLASHES_SESSION_KEY);
                return copy;
            }
            return Collections.emptyList();
        }
    }
}
