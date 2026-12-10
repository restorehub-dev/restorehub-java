import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import net.restorehub.sdk.PlanLimitException;
import net.restorehub.sdk.RestoreHubClient;

/** Run with the SDK on the classpath: java -cp restorehub-sdk.jar:... Quickstart.java */
public class Quickstart {
    public static void main(String[] args) {
        RestoreHubClient client = RestoreHubClient.builder().apiKey(System.getenv("RESTOREHUB_API_KEY")).build();
        System.out.println(client.apiKeys().getMe());
        for (JsonNode server : client.servers().listAutoPaging(Map.of("limit", 25))) {
            System.out.println(server.path("id").asText() + " " + server.path("name").asText());
        }
        try {
            client.servers().create(Map.of("guildId", "123456789012345678"));
        } catch (PlanLimitException e) {
            System.out.println("Upgrade needed: " + e.upgradeUrl());
        }
    }
}
