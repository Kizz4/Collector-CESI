package shop.collector.catalog.submission;

import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import shop.collector.catalog.article.ArticleDetails;
import shop.collector.catalog.article.CategoryRepository;
import shop.collector.catalog.errors.FieldError;
import shop.collector.catalog.errors.ValidationException;
import shop.collector.catalog.photo.PhotoEncoder;
import shop.collector.catalog.photo.PhotoRefusedException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Vérifie le formulaire de dépôt en entier et rend toutes les erreurs ensemble (US1.2). */
@Component
class ArticleForm {

    static final int MIN_PHOTOS = 2;
    static final int MAX_PHOTOS = 6;
    static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999.99");

    private final JsonMapper json;
    private final CategoryRepository categories;
    private final PhotoEncoder encoder;

    ArticleForm(JsonMapper json, CategoryRepository categories, PhotoEncoder encoder) {
        this.json = json;
        this.categories = categories;
        this.encoder = encoder;
    }

    /** Le formulaire accepté : la saisie et les photos déjà réencodées. */
    record Submission(ArticleDetails details, List<byte[]> photos) {
        Submission {
            photos = List.copyOf(photos);
        }
    }

    private record Input(
            String title, String description, String categoryCode, BigDecimal price, BigDecimal shippingCost) {
    }

    Submission read(Part article, List<Part> photos) {
        List<FieldError> errors = new ArrayList<>();
        Input input = readArticle(article, errors);
        List<byte[]> encoded = readPhotos(photos == null ? List.of() : photos, errors);
        if (!errors.isEmpty() || input == null) {
            throw new ValidationException(errors);
        }
        ArticleDetails details = new ArticleDetails(
                input.title(), input.description(), input.categoryCode(), input.price(), input.shippingCost());
        return new Submission(details, encoded);
    }

    private Input readArticle(Part part, List<FieldError> errors) {
        if (part == null) {
            errors.add(new FieldError("article", "REQUIRED"));
            return null;
        }
        Input input;
        try (InputStream content = part.getInputStream()) {
            input = json.readValue(content, Input.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (JacksonException unreadable) {
            errors.add(new FieldError("article", "INVALID"));
            return null;
        }
        if (input == null) {
            errors.add(new FieldError("article", "REQUIRED"));
            return null;
        }
        checkText("title", input.title(), 3, 120, errors);
        checkText("description", input.description(), 1, 5000, errors);
        checkCategory(input.categoryCode(), errors);
        checkAmount("price", input.price(), false, errors);
        checkAmount("shippingCost", input.shippingCost(), true, errors);
        return input;
    }

    private static void checkText(String field, String value, int min, int max, List<FieldError> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new FieldError(field, "REQUIRED"));
        } else if (value.length() < min) {
            errors.add(new FieldError(field, "TOO_SHORT"));
        } else if (value.length() > max) {
            errors.add(new FieldError(field, "TOO_LONG"));
        } else if (value.indexOf('\0') >= 0) {
            // PostgreSQL refuse ce caractère : sans ce contrôle, la réponse serait une erreur 500.
            errors.add(new FieldError(field, "INVALID"));
        }
    }

    private void checkCategory(String code, List<FieldError> errors) {
        if (code == null || code.isBlank()) {
            errors.add(new FieldError("categoryCode", "REQUIRED"));
        } else if (code.length() > 32 || code.indexOf('\0') >= 0 || !categories.existsById(code)) {
            errors.add(new FieldError("categoryCode", "UNKNOWN_CATEGORY"));
        }
    }

    private static void checkAmount(String field, BigDecimal amount, boolean zeroAllowed, List<FieldError> errors) {
        if (amount == null) {
            errors.add(new FieldError(field, "REQUIRED"));
        } else if (amount.signum() < 0
                || (amount.signum() == 0 && !zeroAllowed)
                || amount.compareTo(MAX_AMOUNT) > 0
                || amount.stripTrailingZeros().scale() > 2) {
            errors.add(new FieldError(field, "OUT_OF_RANGE"));
        }
    }

    private List<byte[]> readPhotos(List<Part> photos, List<FieldError> errors) {
        if (photos.size() < MIN_PHOTOS) {
            errors.add(new FieldError("photos", "TOO_FEW_PHOTOS"));
        } else if (photos.size() > MAX_PHOTOS) {
            // Sans les lire : le nombre suffit à refuser.
            errors.add(new FieldError("photos", "TOO_MANY_PHOTOS"));
            return List.of();
        }
        List<byte[]> encoded = new ArrayList<>();
        for (int i = 0; i < photos.size(); i++) {
            Part photo = photos.get(i);
            String field = "photos[" + i + "]";
            if (photo.getSize() > MAX_PHOTO_BYTES) {
                errors.add(new FieldError(field, "FILE_TOO_LARGE"));
                continue;
            }
            try (InputStream content = photo.getInputStream()) {
                encoded.add(encoder.toJpeg(content.readAllBytes()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (PhotoRefusedException refused) {
                errors.add(new FieldError(field, refused.code()));
            }
        }
        return encoded;
    }
}
