package shop.collector.catalog.submission;

import jakarta.servlet.http.Part;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import shop.collector.catalog.article.SellerArticle;

/** US1 (déposer) et US4.2 (corriger), en multipart : la partie « article » et les parties « photos ». */
@RestController
public class SubmissionController {

    private static final int MAX_NAME_LENGTH = 100;

    private final ArticleForm form;
    private final SubmissionService submissions;

    SubmissionController(ArticleForm form, SubmissionService submissions) {
        this.form = form;
        this.submissions = submissions;
    }

    @PostMapping(path = "/api/articles", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SellerArticle> submit(
            @RequestPart(name = "article", required = false) Part article,
            @RequestPart(name = "photos", required = false) List<Part> photos,
            @AuthenticationPrincipal Jwt token) {
        SellerArticle created = submissions.submit(token.getSubject(), pseudonym(token), form.read(article, photos));
        return ResponseEntity.created(URI.create("/api/me/articles/" + created.id())).body(created);
    }

    @PutMapping(path = "/api/me/articles/{articleId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SellerArticle correct(
            @PathVariable UUID articleId,
            @RequestPart(name = "article", required = false) Part article,
            @RequestPart(name = "photos", required = false) List<Part> photos,
            @AuthenticationPrincipal Jwt token) {
        submissions.requireOwned(articleId, token.getSubject());
        return submissions.correct(articleId, token.getSubject(), form.read(article, photos));
    }

    private static String pseudonym(Jwt token) {
        String name = token.getClaimAsString("preferred_username");
        if (name == null || name.isBlank()) {
            return "vendeur";
        }
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
    }
}
