package shop.collector.moderation;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("moderation")
public record ModerationProperties(Duration retryDelay, int maxRetries, Map<String, BigDecimal> priceCeilings) {

    public ModerationProperties {
        priceCeilings = Map.copyOf(priceCeilings);
    }
}
