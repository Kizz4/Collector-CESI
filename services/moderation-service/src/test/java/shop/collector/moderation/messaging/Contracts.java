package shop.collector.moderation.messaging;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Lit les contrats à la racine du dépôt. */
final class Contracts {

    private Contracts() {}

    static String example(String name) {
        return read("events/examples/" + name + ".v1.json");
    }

    /** Les erreurs du message par rapport au schéma ; vide quand il est valide. */
    static List<?> errors(String eventName, String json) {
        return schema(eventName).validate(json, InputFormat.JSON);
    }

    private static Schema schema(String eventName) {
        SchemaRegistryConfig checkingFormats = SchemaRegistryConfig.builder().formatAssertionsEnabled(true).build();
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12, registry -> registry
                        // L'adresse d'un schéma n'existe pas sur Internet : son nom de fichier suffit.
                        .schemas(url -> read("events/" + url.substring(url.lastIndexOf('/') + 1)))
                        .schemaRegistryConfig(checkingFormats))
                .getSchema(SchemaLocation.of("https://collector.example/events/" + eventName + ".v1.schema.json"));
    }

    private static String read(String path) {
        try {
            return Files.readString(Path.of("../../contracts", path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
