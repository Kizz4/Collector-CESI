package shop.collector.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.amqp.core.Message;
import shop.collector.catalog.support.Contracts;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;

/** US2, ce que le catalogue fait du verdict. Les règles elles-mêmes sont testées dans moderation-service. */
class ScreeningTest extends IntegrationTest {

    private static final String DLQ = "catalog-service.events.dlq";

    @ParameterizedTest(name = "{0} le verdict « {1} » donne {2}")
    @CsvSource({
        "US2.1/US2.2, article-screened.rejected.v1, REJECTED",
        "US2.3, article-screened.needs-review.v1, NEEDS_REVIEW",
        "US2.4, article-screened.approved.v1, ONLINE"
    })
    void contract_example_is_applied(String criterion, String example, String status) {
        Contracts.assertMatchesSchema(Contracts.example(example), "article-screened");
        String id = submitted(Tokens.camille(), "Figurine");

        publishVerdict(example, id, 1);

        awaitStatus(id, status);
        List<String> expected = new ArrayList<>();
        JSON.readTree(Contracts.example(example)).get("payload").get("reasons")
                .forEach(reason -> expected.add(reason.asString()));
        var reasons = get("/api/me/articles/" + id, Tokens.camille()).json().get("reasons");
        assertThat(reasons).hasSize(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            assertThat(reasons.get(i).asString()).isEqualTo(expected.get(i));
        }
    }

    @Test
    @DisplayName("US2 un verdict en retard, rejoué ou sur un article inconnu est ignoré")
    void stale_and_replayed_verdicts_are_ignored() {
        String id = submitted(Tokens.camille(), "Figurine");

        publishVerdict("article-screened.rejected.v1", id, 2);
        publishVerdict("article-screened.approved.v1", "11111111-2222-3333-4444-555555555555", 1);
        publishVerdict("article-screened.approved.v1", id, 1);
        awaitStatus(id, "ONLINE");
        publishVerdict("article-screened.rejected.v1", id, 1);

        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3))
                .until(() -> statusOf(id).equals("ONLINE"));
        assertThat(admin.getQueueInfo(DLQ).getMessageCount()).isZero();
    }

    @ParameterizedTest(name = "un message refusé va tout de suite dans la DLQ : {0}")
    @CsvSource(delimiter = '|', value = {
        "\"eventType\": \"ArticleScreened\" | \"eventType\": \"Other\"",
        "\"eventVersion\": 1 | \"eventVersion\": 2",
        "\"verdict\": \"APPROVED\" | \"verdict\": \"MAYBE\"",
        "\"reasons\": [] | \"reasons\": [\"EMAIL_FOUND\"]",
        "\"revision\": 1 | \"revision\": 0",
        "\"correlationId\" | \"other\"",
        "{ | not json {"
    })
    void unreadable_message_is_dead_lettered(String valid, String broken) {
        String example = Contracts.example("article-screened.approved.v1");
        assertThat(example).contains(valid);

        publish(example.replaceFirst(java.util.regex.Pattern.quote(valid), broken));

        Message dead = rabbit.receive(DLQ, WAIT.toMillis());
        assertThat(dead).isNotNull();
        String reason = dead.getMessageProperties().getHeader("x-error");
        assertThat(reason).isNotBlank();
        Object retries = dead.getMessageProperties().getHeader("x-retry-count");
        assertThat(retries).isNull();
    }

    @Test
    @DisplayName("une erreur passagère : trois nouveaux essais, puis la DLQ")
    void transient_failure_is_retried_then_dead_lettered() {
        jdbc.sql("alter table article rename to article_away").update();
        try {
            publish(Contracts.example("article-screened.approved.v1"));

            Message dead = rabbit.receive(DLQ, WAIT.toMillis());

            assertThat(dead).isNotNull();
            Number retries = dead.getMessageProperties().getHeader("x-retry-count");
            assertThat(retries.intValue()).isEqualTo(3);
        } finally {
            jdbc.sql("alter table article_away rename to article").update();
        }
    }

    @Test
    @DisplayName("une erreur passagère réparée : le verdict passe au nouvel essai")
    void retried_message_succeeds_once_the_failure_is_gone() {
        String id = submitted(Tokens.camille(), "Figurine");
        jdbc.sql("alter table article rename to article_away").update();
        try {
            publishVerdict("article-screened.approved.v1", id, 1);
            await().atMost(WAIT).until(() -> admin.getQueueInfo("catalog-service.events.retry").getMessageCount() == 1);
        } finally {
            jdbc.sql("alter table article_away rename to article").update();
        }

        awaitStatus(id, "ONLINE");
    }
}
