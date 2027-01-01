package shop.collector.catalog.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.InputFormat;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Les fichiers du dossier contracts/, à la racine du dépôt. */
public final class Contracts {

    private Contracts() {
    }

    public static String file(String path) {
        try {
            return Files.readString(Path.of("../../contracts", path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String example(String name) {
        return file("events/examples/" + name + ".json");
    }

    public static void assertMatchesSchema(String event, String schemaName) {
        SchemaRegistryConfig checkingFormats = SchemaRegistryConfig.builder().formatAssertionsEnabled(true).build();
        var schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12, registry -> registry
                        .schemas((String url) -> file("events/" + url.substring(url.lastIndexOf('/') + 1)))
                        .schemaRegistryConfig(checkingFormats))
                .getSchema(SchemaLocation.of("https://collector.example/events/" + schemaName + ".v1.schema.json"));
        assertThat(schema.validate(event, InputFormat.JSON)).isEmpty();
    }
}
