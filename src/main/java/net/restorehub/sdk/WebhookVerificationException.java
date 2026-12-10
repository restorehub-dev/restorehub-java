package net.restorehub.sdk;

/** Webhook signature or timestamp check failed. Respond 400 and drop the event. */
public class WebhookVerificationException extends RestoreHubException {
    public WebhookVerificationException(String message) {
        super(message);
    }
}
