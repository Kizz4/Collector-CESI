package shop.collector.catalog.catalogue;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import shop.collector.catalog.catalogue.CatalogueController.ArticlePage;
import shop.collector.catalog.catalogue.CatalogueController.ArticleSummary;

/**
 * Lit le catalogue avant que la copie se dise prête : Spring attend la fin des ApplicationRunner pour l'annoncer.
 * Une copie ajoutée pendant un pic reçoit aussitôt sa part des visites. Sans cette lecture, Java n'a encore rien
 * compilé, les connexions à la base sont toutes prises et des visiteurs attendent plusieurs secondes.
 */
@Component
class CatalogueWarmUp implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogueWarmUp.class);
    private static final int READERS = 4;

    private final Environment environment;
    private final Duration duration;

    CatalogueWarmUp(Environment environment, @Value("${collector.warm-up}") Duration duration) {
        this.environment = environment;
        this.duration = duration;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        // Par HTTP, comme un visiteur : le serveur, la sécurité, la base et l'écriture du JSON s'échauffent ensemble.
        RestClient self = RestClient.create("http://localhost:" + environment.getRequiredProperty("local.server.port"));
        Instant end = Instant.now().plus(duration);
        try (ExecutorService readers = Executors.newFixedThreadPool(READERS)) {
            for (int reader = 0; reader < READERS; reader++) {
                readers.execute(() -> readUntil(end, self));
            }
        }
    }

    private static void readUntil(Instant end, RestClient self) {
        try {
            while (Instant.now().isBefore(end)) {
                readOnce(self);
            }
        } catch (RestClientException e) {
            // Une copie froide vaut mieux qu'une copie qui ne démarre pas.
            log.warn("Lecture du catalogue avant l'ouverture interrompue", e);
        }
    }

    private static void readOnce(RestClient self) {
        self.get().uri("/api/categories").retrieve().toBodilessEntity();
        ArticlePage page = self.get().uri("/api/articles").retrieve().requiredBody(ArticlePage.class);
        for (ArticleSummary article : page.items()) {
            self.get().uri("/api/articles/{id}", article.id()).retrieve().toBodilessEntity();
            self.get().uri(article.coverPhotoUrl()).retrieve().toBodilessEntity();
        }
    }
}
