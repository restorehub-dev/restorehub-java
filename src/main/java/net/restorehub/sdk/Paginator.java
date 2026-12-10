package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/** Lazy auto-paging over list endpoints. Pages are fetched one at a time, never in parallel. */
public final class Paginator {
    /** CURSOR follows {@code nextCursor}; PAGE increments {@code page} until {@code totalPages} or a short page. */
    public enum Mode { CURSOR, PAGE }

    private Paginator() {}

    public static Iterable<JsonNode> iterable(RestoreHubClient client, String path, Map<String, ?> query, Mode mode) {
        return () -> new It(client, path, query, mode);
    }

    /** First array in the body: {@code items}, {@code data}, {@code data.<array>}, or any other array field. */
    static JsonNode items(JsonNode body) {
        if (body == null) return null;
        if (body.isArray()) return body;
        for (String k : new String[] {"items", "data"}) {
            JsonNode n = body.get(k);
            if (n != null && n.isArray()) return n;
        }
        JsonNode data = body.get("data");
        if (data != null && data.isObject()) {
            JsonNode inner = items(data);
            if (inner != null) return inner;
        }
        for (Iterator<JsonNode> it = body.elements(); it.hasNext(); ) {
            JsonNode n = it.next();
            if (n.isArray()) return n;
        }
        return null;
    }

    private static JsonNode find(JsonNode body, String field) {
        JsonNode n = body == null ? null : body.findValue(field);
        return n == null || n.isNull() ? null : n;
    }

    private static final class It implements Iterator<JsonNode> {
        private final RestoreHubClient client;
        private final String path;
        private final Map<String, Object> query;
        private final Mode mode;
        private final Deque<JsonNode> buffer = new ArrayDeque<>();
        private boolean done;
        private int page;

        It(RestoreHubClient client, String path, Map<String, ?> query, Mode mode) {
            this.client = client;
            this.path = path;
            this.query = query == null ? new LinkedHashMap<>() : new LinkedHashMap<>(query);
            this.mode = mode;
            Object p = this.query.get("page");
            this.page = p == null ? 1 : Integer.parseInt(p.toString());
        }

        @Override
        public boolean hasNext() {
            while (buffer.isEmpty() && !done) fetch();
            return !buffer.isEmpty();
        }

        @Override
        public JsonNode next() {
            if (!hasNext()) throw new NoSuchElementException();
            return buffer.poll();
        }

        private void fetch() {
            if (mode == Mode.PAGE) query.put("page", page);
            JsonNode body = client.request("GET", path, query, null);
            JsonNode items = items(body);
            if (items == null || items.isEmpty()) {
                done = true;
                return;
            }
            items.forEach(buffer::add);
            if (mode == Mode.CURSOR) {
                JsonNode next = find(body, "nextCursor");
                if (next == null || next.asText().isEmpty()) done = true;
                else query.put("cursor", next.asText());
            } else {
                JsonNode totalPages = find(body, "totalPages");
                Object limit = query.get("limit");
                if (totalPages != null) done = page >= totalPages.asInt();
                else if (limit != null) done = items.size() < Integer.parseInt(limit.toString());
                page++;
            }
        }
    }
}
