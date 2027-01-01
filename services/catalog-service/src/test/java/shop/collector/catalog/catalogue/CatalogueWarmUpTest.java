package shop.collector.catalog.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;

/** La lecture du catalogue faite par une copie avant de se dire prête. */
class CatalogueWarmUpTest extends IntegrationTest {

    private static final String PHOTO = "/api/articles/{articleId}/photos/{photoId}";

    @Autowired
    private Environment environment;

    @Autowired
    private MeterRegistry metrics;

    private long answered(String uri) {
        return metrics.find("http.server.requests").tag("uri", uri).tag("status", "200").timers().stream()
                .mapToLong(Timer::count)
                .sum();
    }

    @Test
    @DisplayName("la copie lit la liste, les fiches et leurs photos comme un visiteur")
    void reads_the_catalogue_like_a_visitor() {
        String id = submitted(Tokens.camille(), "Figurine");
        publishVerdict("article-screened.approved.v1", id, 1);
        awaitStatus(id, "ONLINE");
        long before = answered(PHOTO);

        new CatalogueWarmUp(environment, Duration.ofMillis(500)).run(null);

        assertThat(answered(PHOTO)).isGreaterThan(before);
    }

    @Test
    @DisplayName("une lecture impossible n'empêche pas la copie de démarrer")
    void failed_reading_does_not_stop_the_start() {
        // Port 1 : rien n'y répond.
        MockEnvironment closed = new MockEnvironment().withProperty("local.server.port", "1");

        assertThatCode(() -> new CatalogueWarmUp(closed, Duration.ofMillis(500)).run(null)).doesNotThrowAnyException();
    }
}
