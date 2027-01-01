package shop.collector.catalog.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Le service entier, avec un vrai PostgreSQL et un vrai RabbitMQ, appelé par HTTP avec des jetons signés.
 * Les conteneurs et le contexte Spring servent à toutes les classes de test.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            // Au lieu de 5 minutes : les nouveaux essais tiennent dans deux secondes.
            "collector.screening.retry-delay=300ms",
            "collector.screening.max-retries=3",
            // Essayée à part, par CatalogueWarmUpTest.
            "collector.warm-up=0s",
            "management.server.port=0",
            "spring.test.metrics.export=true"
        })
public abstract class IntegrationTest {

    public static final String MODERATION_QUEUE = "moderation-service.events";
    public static final Duration WAIT = Duration.ofSeconds(20);
    protected static final JsonMapper JSON = JsonMapper.shared();

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine");
    private static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4.4.2-management-alpine");
    private static final String KEYS_URL;

    static {
        POSTGRES.start();
        RABBIT.start();
        KEYS_URL = serveKeys();
    }

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected RabbitTemplate rabbit;

    @Autowired
    protected AmqpAdmin admin;

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.rabbitmq.host", RABBIT::getHost);
        registry.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
        registry.add("KEYCLOAK_ISSUER", () -> Tokens.ISSUER);
        registry.add("KEYCLOAK_JWKS_URI", () -> KEYS_URL);
    }

    @BeforeEach
    void emptyDatabaseAndQueues() {
        jdbc.sql("delete from article").update();
        jdbc.sql("delete from outbox_event").update();
        admin.deleteQueue(MODERATION_QUEUE);
        admin.purgeQueue("catalog-service.events.dlq");
    }

    /** Joue le rôle du contrôle : sa file, liée comme le dit le contrat. */
    protected void declareModerationQueue() {
        var queue = QueueBuilder.durable(MODERATION_QUEUE).quorum().build();
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue)
                .to(new TopicExchange("collector.events"))
                .with("article.submitted"));
    }

    /** Publie le verdict comme le fait moderation-service, à partir d'un exemple du contrat. */
    protected void publishVerdict(String exampleName, String articleId, int revision) {
        String event = Contracts.example(exampleName)
                .replace("6d0c1a52-3b0e-4a57-9a53-2f7f1f5b8c10", articleId)
                .replace("\"revision\": 1", "\"revision\": " + revision);
        publish(event);
    }

    protected void publish(String body) {
        Message message = MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json")
                .build();
        rabbit.send("collector.events", "article.screened", message);
    }

    protected void awaitStatus(String articleId, String status) {
        await().atMost(WAIT).untilAsserted(() -> assertThat(statusOf(articleId)).isEqualTo(status));
    }

    protected String statusOf(String articleId) {
        return jdbc.sql("select status from article where id = ?")
                .param(UUID.fromString(articleId))
                .query(String.class)
                .single();
    }

    protected long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }

    // Appels HTTP

    public record Reply(int status, byte[] bytes, java.net.http.HttpHeaders headers) {
        public JsonNode json() {
            return JSON.readTree(bytes);
        }

        public String header(String name) {
            return headers.firstValue(name).orElse(null);
        }
    }

    protected Reply get(String path, String token) {
        return send(request(path, token).GET());
    }

    protected Reply postJson(String path, String token, String body) {
        return send(request(path, token)
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body)));
    }

    protected Reply send(HttpRequest.Builder request) {
        try {
            HttpResponse<byte[]> response = http.send(request.build(), BodyHandlers.ofByteArray());
            return new Reply(response.statusCode(), response.body(), response.headers());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected HttpRequest.Builder request(String path, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return request;
    }

    // Formulaire de dépôt

    public static String article(String title, String price) {
        return """
                {"title": "%s", "description": "Figurine de 1978, avec son arme et sa cape, peinture d'origine.",
                 "categoryCode": "FIGURINE", "price": %s, "shippingCost": 0}""".formatted(title, price);
    }

    public static List<byte[]> twoPhotos() {
        return List.of(Images.jpeg(200, 100), Images.png(100, 200));
    }

    protected Reply submit(String token, String article, List<byte[]> photos) {
        return sendForm("POST", "/api/articles", token, article, photos);
    }

    /** Un article accepté, rendu avec son identifiant. */
    protected String submitted(String token, String title) {
        Reply reply = submit(token, article(title, "80"), twoPhotos());
        assertThat(reply.status()).isEqualTo(201);
        return reply.json().get("id").asString();
    }

    protected Reply sendForm(String method, String path, String token, String article, List<byte[]> photos) {
        String boundary = "test-" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        if (article != null) {
            part(body, boundary, "article\"", "application/json", article.getBytes(StandardCharsets.UTF_8));
        }
        for (byte[] file : photos) {
            // Le nom et le type annoncés mentent exprès : le service ne regarde que le contenu.
            part(body, boundary, "photos\"; filename=\"photo.jpg\"", "image/jpeg", file);
        }
        body.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return send(request(path, token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .method(method, BodyPublishers.ofByteArray(body.toByteArray())));
    }

    private static void part(ByteArrayOutputStream body, String boundary, String name, String type, byte[] content) {
        body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name
                + "\r\nContent-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.writeBytes(content);
        body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static String serveKeys() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] keys = Tokens.publishedKeys().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, keys.length);
                exchange.getResponseBody().write(keys);
                exchange.close();
            });
            server.start();
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/certs";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
