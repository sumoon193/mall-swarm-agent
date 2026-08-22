import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class HealthCheck {
    private HealthCheck() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.exit(1);
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + args[0] + "/actuator/health"))
                .timeout(Duration.ofSeconds(4))
                .GET()
                .build();
        int status = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .build()
                .send(request, HttpResponse.BodyHandlers.discarding())
                .statusCode();
        System.exit(status == 200 ? 0 : 1);
    }
}
