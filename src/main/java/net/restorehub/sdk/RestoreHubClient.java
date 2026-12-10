package net.restorehub.sdk;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;

/**
 * Restore Hub API client. Thread-safe; build one and share it. Resource namespaces
 * ({@code servers()}, {@code backups()}, ...) come from {@link GeneratedClient}.
 *
 * <pre>{@code
 * RestoreHubClient client = RestoreHubClient.builder().apiKey(System.getenv("RESTOREHUB_API_KEY")).build();
 * JsonNode servers = client.servers().list();
 * }</pre>
 */
public final class RestoreHubClient extends GeneratedClient {
    public static final String VERSION = "1.0.0";
    public static final String DEFAULT_BASE_URL = "https://api.restorehub.net/api/v1";
    // Plan gates: retrying cannot help (AGENTS.md).
    private static final Set<String> NO_RETRY_CODES = Set.of("PLAN_READ_ONLY", "FEATURE_NOT_AVAILABLE",
            "MAX_SERVERS_REACHED", "MAX_BOTS_REACHED", "MAX_BACKUPS_REACHED");

    /** Sleeps between retries; swappable for tests. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration d) throws InterruptedException;
    }

    private final String baseUrl;
    private final String apiKey;
    private final HttpClient http;
    private final Duration timeout;
    private final int maxRetries;
    private final Duration maxRetryWait;
    private final Sleeper sleeper;
    private final ObjectMapper mapper;

    private RestoreHubClient(Builder b) {
        this.baseUrl = b.baseUrl.replaceAll("/+$", "");
        this.apiKey = b.apiKey;
        this.http = b.httpClient != null ? b.httpClient : HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.timeout = b.timeout;
        this.maxRetries = b.maxRetries;
        this.maxRetryWait = b.maxRetryWait;
        this.sleeper = b.sleeper;
        this.mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    public static Builder builder() {
        return new Builder();
    }

    public ObjectMapper mapper() {
        return mapper;
    }

    /** Converts a response node into a model, e.g. {@code client.convert(node.get("data"), WidgetConfig.class)}. */
    public <T> T convert(JsonNode node, Class<T> type) {
        return mapper.convertValue(node, type);
    }

    /** Low-level call: {@code path} is relative to the base URL (e.g. {@code /servers}). */
    public JsonNode request(String method, String path, Map<String, ?> query, Object body) {
        HttpRequest.BodyPublisher pub;
        String contentType = null;
        if (body == null) {
            pub = HttpRequest.BodyPublishers.noBody();
        } else {
            try {
                pub = HttpRequest.BodyPublishers.ofByteArray(body instanceof byte[] b ? b
                        : body instanceof String s ? s.getBytes(StandardCharsets.UTF_8) : mapper.writeValueAsBytes(body));
            } catch (IOException e) {
                throw new RestoreHubException("Could not serialize request body", e);
            }
            contentType = "application/json";
        }
        return send(method, path, query, pub, contentType);
    }

    /** multipart/form-data upload (used by {@code upload()}). */
    public JsonNode multipart(String path, byte[] file, String filename, String folder) {
        Objects.requireNonNull(file, "file");
        String boundary = "rh" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String name = filename == null ? "file" : filename.replaceAll("[\"\r\n]", "");
        write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name
                + "\"\r\nContent-Type: application/octet-stream\r\n\r\n");
        out.writeBytes(file);
        write(out, "\r\n");
        if (folder != null) {
            write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"folder\"\r\n\r\n" + folder + "\r\n");
        }
        write(out, "--" + boundary + "--\r\n");
        return send("POST", path, null, HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()),
                "multipart/form-data; boundary=" + boundary);
    }

    private static void write(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode send(String method, String path, Map<String, ?> query, HttpRequest.BodyPublisher pub, String contentType) {
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(baseUrl + path + queryString(query)))
                .timeout(timeout)
                .method(method, pub)
                .header("Accept", "application/json")
                .header("User-Agent", "restorehub-java/" + VERSION);
        if (apiKey != null) rb.header("Authorization", "Bearer " + apiKey);
        if (contentType != null) rb.header("Content-Type", contentType);
        HttpRequest req = rb.build();

        for (int attempt = 0; ; attempt++) {
            HttpResponse<String> res;
            try {
                res = http.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                // Writes are not idempotent (AGENTS.md): only GET/HEAD are retried after a network error.
                if (idempotent(method) && attempt < maxRetries) {
                    pause(backoff(attempt));
                    continue;
                }
                throw new RestoreHubException("Request failed: " + method + " " + path, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RestoreHubException("Interrupted", e);
            }
            int status = res.statusCode();
            if (status < 300) return parse(res.body());
            ApiException err = ApiException.from(status, parse(res.body()), res.headers().firstValue("Retry-After").orElse(null));
            if (attempt < maxRetries && retryable(err, method)) {
                Duration wait = err.retryAfter() != null ? err.retryAfter() : backoff(attempt);
                if (wait.compareTo(maxRetryWait) <= 0) {
                    pause(wait);
                    continue;
                }
            }
            throw err;
        }
    }

    private static boolean idempotent(String method) {
        return method.equals("GET") || method.equals("HEAD");
    }

    /** 429 (not plan gates) on any method; 5xx only on GET/HEAD. Same rules in every Restore Hub SDK. */
    private static boolean retryable(ApiException e, String method) {
        if (e.status() >= 500) return idempotent(method);
        return e.status() == 429 && (e.code() == null || !NO_RETRY_CODES.contains(e.code()));
    }

    private static Duration backoff(int attempt) {
        long ms = 500L << attempt;
        return Duration.ofMillis(ms + (long) (Math.random() * ms / 2));
    }

    private void pause(Duration d) {
        try {
            sleeper.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RestoreHubException("Interrupted", e);
        }
    }

    private JsonNode parse(String body) {
        if (body == null || body.isBlank()) return NullNode.getInstance();
        try {
            return mapper.readTree(body);
        } catch (IOException e) {
            return mapper.getNodeFactory().textNode(body);
        }
    }

    static String queryString(Map<String, ?> query) {
        if (query == null || query.isEmpty()) return "";
        StringJoiner j = new StringJoiner("&", "?", "");
        query.forEach((k, v) -> {
            if (v == null) return;
            if (v instanceof Collection<?> c) {
                for (Object item : c) j.add(encode(k) + "=" + encode(String.valueOf(item)));
            } else {
                j.add(encode(k) + "=" + encode(String.valueOf(v)));
            }
        });
        return j.length() == 1 ? "" : j.toString();
    }

    /** URL-encodes a path or query component. */
    public static String encode(String s) {
        return URLEncoder.encode(Objects.requireNonNull(s, "path parameter"), StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static final class Builder {
        private String baseUrl = DEFAULT_BASE_URL;
        private String apiKey;
        private HttpClient httpClient;
        private Duration timeout = Duration.ofSeconds(30);
        private int maxRetries = 3;
        private Duration maxRetryWait = Duration.ofSeconds(60);
        private Sleeper sleeper = d -> Thread.sleep(d.toMillis());

        public Builder apiKey(String apiKey) { this.apiKey = apiKey; return this; }
        public Builder baseUrl(String baseUrl) { this.baseUrl = Objects.requireNonNull(baseUrl); return this; }
        public Builder httpClient(HttpClient httpClient) { this.httpClient = httpClient; return this; }
        public Builder timeout(Duration timeout) { this.timeout = Objects.requireNonNull(timeout); return this; }
        /** Max retries on 429/5xx (default 3). */
        public Builder maxRetries(int maxRetries) { this.maxRetries = Math.max(0, maxRetries); return this; }
        /** A Retry-After longer than this is thrown instead of waited out (default 60s). */
        public Builder maxRetryWait(Duration maxRetryWait) { this.maxRetryWait = Objects.requireNonNull(maxRetryWait); return this; }
        public Builder sleeper(Sleeper sleeper) { this.sleeper = Objects.requireNonNull(sleeper); return this; }

        public RestoreHubClient build() {
            return new RestoreHubClient(this);
        }
    }
}
