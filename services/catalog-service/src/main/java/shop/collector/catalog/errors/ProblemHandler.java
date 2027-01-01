package shop.collector.catalog.errors;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Toutes les erreurs de l'API en problem+json. La cause va au journal, jamais dans la réponse. */
@RestControllerAdvice
public class ProblemHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);

    @ExceptionHandler
    ResponseEntity<ProblemDetail> refusal(ApiException e) {
        return respond(Problems.of(e.status(), e.code(), e.getMessage()));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalidInput(ValidationException e) {
        return respond(validationProblem(e.errors()));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> concurrentChange(OptimisticLockingFailureException e) {
        return respond(Problems.of(HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION", "L'article a changé entre-temps"));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> failure(Exception e) {
        log.error("Erreur non prévue", e);
        return respond(Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Erreur interne"));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(validationProblem(List.of(new FieldError("body", "INVALID"))));
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (e instanceof MethodArgumentTypeMismatchException mismatch) {
            // Un identifiant mal formé dans l'adresse ne désigne aucun article : « introuvable » (US5.3).
            if (mismatch.getParameter().hasParameterAnnotation(PathVariable.class)) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Problems.of(HttpStatus.NOT_FOUND, "ARTICLE_NOT_FOUND", "Article introuvable"));
            }
            return ResponseEntity.badRequest()
                    .body(validationProblem(List.of(new FieldError(mismatch.getName(), "INVALID"))));
        }
        return super.handleTypeMismatch(e, headers, status, request);
    }

    /** Les refus écrits par Spring (405, 413, 415...) reçoivent aussi un code. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            HttpStatus known = HttpStatus.resolve(status.value());
            problem.setProperty("code", known == null ? "REQUEST_REFUSED" : known.name());
        }
        return response;
    }

    private static ProblemDetail validationProblem(List<FieldError> errors) {
        ProblemDetail problem = Problems.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Saisie refusée");
        problem.setProperty("errors", errors);
        return problem;
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
