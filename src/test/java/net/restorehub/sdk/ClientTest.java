package net.restorehub.sdk;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.restorehub.sdk.model.PlanError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientTest {
    StubServer stub;
    List<Duration> sleeps = new ArrayList<>();
    RestoreHubClient client;

    @BeforeEach
    void setUp() throws Exception {
        stub = new StubServer();
        client = RestoreHubClient.builder().apiKey("rh_test").baseUrl(stub.baseUrl()).sleeper(sleeps::add).build();
    }

    @AfterEach
    void tearDown() {
        stub.close();
    }

    @Test
    void sendsAuthPathAndBody() {
        stub.reply(200, "{\"data\":{\"ok\":true}}");
        JsonNode res = client.members().membersPull("srv 1", "m1");
        assertTrue(res.path("data").path("ok").asBoolean());
        StubServer.Seen s = stub.requests.get(0);
        assertEquals("POST", s.method());
        assertEquals("/api/v1/servers/srv%201/members/m1/pull", s.uri());
        assertEquals("Bearer rh_test", s.auth());

        client.servers().create(Map.of("guildId", "123"));
        assertEquals("{\"guildId\":\"123\"}", stub.requests.get(1).body());
        assertEquals("application/json", stub.requests.get(1).contentType());
    }

    @Test
    void retries429HonoringRetryAfterThen5xxBackoff() {
        stub.reply(429, "{\"error\":\"slow\",\"code\":\"RATE_LIMITED\"}", Map.of("Retry-After", "2"))
            .reply(503, "{\"error\":\"down\"}")
            .reply(200, "{\"items\":[]}");
        client.servers().list();
        assertEquals(3, stub.requests.size());
        assertEquals(Duration.ofSeconds(2), sleeps.get(0));
        assertEquals(2, sleeps.size());
    }

    @Test
    void postWith503IsNotRetried() {
        stub.reply(503, "{\"error\":\"down\"}");
        assertThrows(ServerException.class, () -> client.servers().create(Map.of()));
        assertEquals(1, stub.requests.size());
    }

    @Test
    void getWith503IsRetried() {
        stub.reply(503, "{\"error\":\"down\"}").reply(200, "{}");
        client.account().get();
        assertEquals(2, stub.requests.size());
    }

    @Test
    void postWith429IsRetried() {
        stub.reply(429, "{\"error\":\"slow\"}", Map.of("Retry-After", "1")).reply(201, "{}");
        client.servers().create(Map.of());
        assertEquals(2, stub.requests.size());
        assertEquals(Duration.ofSeconds(1), sleeps.get(0));
    }

    @Test
    void givesUpAfterMaxRetries() {
        for (int i = 0; i < 4; i++) stub.reply(500, "{\"error\":\"boom\"}");
        ServerException e = assertThrows(ServerException.class, () -> client.account().get());
        assertEquals(500, e.status());
        assertEquals(4, stub.requests.size());
    }

    @Test
    void planGateIsTypedAndNotRetried() {
        stub.reply(403, "{\"error\":\"Server limit reached (1/1).\",\"code\":\"MAX_SERVERS_REACHED\","
                + "\"limit\":{\"name\":\"maxServers\",\"value\":1,\"current\":1},\"plan\":\"FREE\",\"planSource\":\"account\","
                + "\"requiredPlan\":\"STARTER\",\"upgradeUrl\":\"https://restorehub.net/pricing\"}");
        PlanLimitException e = assertThrows(PlanLimitException.class, () -> client.servers().create(Map.of()));
        assertEquals("MAX_SERVERS_REACHED", e.code());
        assertEquals("maxServers", e.limitName());
        assertEquals(1L, e.limitValue());
        assertEquals("STARTER", e.requiredPlan());
        assertEquals("https://restorehub.net/pricing", e.upgradeUrl());
        assertEquals(1, stub.requests.size());
        PlanError model = client.convert(e.body(), PlanError.class);
        assertEquals("FREE", model.plan());
    }

    @Test
    void mapsStatusesToExceptions() {
        stub.reply(400, "{\"error\":\"bad\",\"details\":{\"issues\":[{\"path\":\"name\"}]}}")
            .reply(401, "{\"error\":\"no key\"}")
            .reply(403, "{\"error\":\"scope\",\"details\":{\"requiredScope\":\"servers:write\"}}")
            .reply(404, "{\"error\":\"nope\"}")
            .reply(409, "{\"error\":\"conflict\"}");
        assertEquals("name", assertThrows(ValidationException.class, () -> client.account().get()).issues().get(0).path("path").asText());
        assertThrows(AuthenticationException.class, () -> client.account().get());
        assertEquals("servers:write", assertThrows(PermissionException.class, () -> client.account().get()).requiredScope());
        assertThrows(NotFoundException.class, () -> client.account().get());
        assertThrows(ConflictException.class, () -> client.account().get());
    }

    @Test
    void cursorPagination() {
        stub.reply(200, "{\"items\":[{\"id\":1},{\"id\":2}],\"nextCursor\":\"c2\"}")
            .reply(200, "{\"items\":[{\"id\":3}],\"nextCursor\":null}");
        List<Integer> ids = new ArrayList<>();
        client.members().listPullsAutoPaging("s1", Map.of("source", "widget")).forEach(n -> ids.add(n.get("id").asInt()));
        assertEquals(List.of(1, 2, 3), ids);
        assertTrue(stub.requests.get(1).uri().contains("cursor=c2"));
    }

    @Test
    void pagePagination() {
        stub.reply(200, "{\"servers\":[{\"id\":\"a\"}],\"pagination\":{\"page\":1,\"totalPages\":2}}")
            .reply(200, "{\"servers\":[{\"id\":\"b\"}],\"pagination\":{\"page\":2,\"totalPages\":2}}");
        List<String> ids = new ArrayList<>();
        client.servers().listAutoPaging(null).forEach(n -> ids.add(n.get("id").asText()));
        assertEquals(List.of("a", "b"), ids);
        assertTrue(stub.requests.get(1).uri().contains("page=2"));
    }

    @Test
    void multipartUpload() {
        stub.reply(201, "{\"url\":\"x\"}");
        client.upload().create("hi".getBytes(), "a.png", "logos");
        StubServer.Seen s = stub.requests.get(0);
        assertTrue(s.contentType().startsWith("multipart/form-data; boundary="));
        assertTrue(s.body().contains("filename=\"a.png\"") && s.body().contains("logos"));
    }
}
