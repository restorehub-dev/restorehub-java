package com.example.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.restorehub.sdk.WebhookVerificationException;
import net.restorehub.sdk.Webhooks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

/** Set RESTOREHUB_WEBHOOK_SECRET and point the widget's webhookUrl at https://your-host/webhooks/restorehub. */
@SpringBootApplication
@RestController
public class WebhookApplication {
    public static void main(String[] args) {
        SpringApplication.run(WebhookApplication.class, args);
    }

    /** Verifies the signature on the raw body before any JSON parsing; rejects with 400. */
    static class RestoreHubSignatureFilter extends OncePerRequestFilter {
        private final String secret;

        RestoreHubSignatureFilter(String secret) {
            this.secret = secret;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                throws ServletException, IOException {
            byte[] raw = req.getInputStream().readAllBytes();
            try {
                JsonNode event = Webhooks.constructEvent(secret, raw, req.getHeader(Webhooks.SIGNATURE_HEADER));
                req.setAttribute("restorehubEvent", event);
            } catch (WebhookVerificationException e) {
                res.sendError(400, "invalid signature");
                return;
            }
            chain.doFilter(req, res);
        }
    }

    @Bean
    FilterRegistrationBean<RestoreHubSignatureFilter> restoreHubFilter(@Value("${RESTOREHUB_WEBHOOK_SECRET}") String secret) {
        FilterRegistrationBean<RestoreHubSignatureFilter> bean = new FilterRegistrationBean<>(new RestoreHubSignatureFilter(secret));
        bean.addUrlPatterns("/webhooks/restorehub");
        return bean;
    }

    // shortcut: in-memory de-dup, use a database or Redis when running more than one instance.
    private final Set<String> seen = ConcurrentHashMap.newKeySet();

    @PostMapping("/webhooks/restorehub")
    public void handle(@RequestAttribute("restorehubEvent") JsonNode event) {
        if (!seen.add(event.path("id").asText())) return;
        switch (event.path("type").asText()) {
            case "member.verified" -> System.out.println("verified " + event.path("data").path("discordUserId").asText());
            case "pull.failed" -> System.out.println("pull failed: " + event.path("data").path("reason").asText());
            default -> { }
        }
    }
}
