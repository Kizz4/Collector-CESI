package shop.collector.catalog.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Passe avant la sécurité : un refus porte aussi son identifiant. Journalise les écritures et les refus. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(CorrelationIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = CorrelationId.acceptOrCreate(request.getHeader(CorrelationId.HEADER));
        response.setHeader(CorrelationId.HEADER, correlationId);
        MDC.put(CorrelationId.LOG_FIELD, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            // Les sondes et Prometheus passent toutes les quelques secondes : pas de ligne pour eux.
            if (!request.getRequestURI().startsWith("/actuator")) {
                // En charge, les lectures réussies chassaient les erreurs des journaux en une minute.
                boolean successfulRead = "GET".equals(request.getMethod()) && response.getStatus() < 400;
                // Le chemin sans ses paramètres : ils pourraient porter un jeton.
                log.atLevel(successfulRead ? Level.DEBUG : Level.INFO)
                        .log("{} {} {}", request.getMethod(), request.getRequestURI(), response.getStatus());
            }
            MDC.remove(CorrelationId.LOG_FIELD);
        }
    }
}
