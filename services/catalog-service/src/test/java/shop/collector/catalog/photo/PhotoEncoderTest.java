package shop.collector.catalog.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import shop.collector.catalog.support.Images;

class PhotoEncoderTest {

    private final PhotoEncoder encoder = new PhotoEncoder();

    @ParameterizedTest(name = "une image {0}x{1} sort en {2}x{3}")
    @CsvSource({
        "200, 100, 200, 100",
        "1599, 10, 1599, 10",
        "1600, 10, 1600, 10",
        "1601, 10, 1600, 10",
        "4000, 2000, 1600, 800",
        "1000, 5000, 320, 1600"
    })
    void image_is_reduced_to_1600_pixels_at_most(int width, int height, int expectedWidth, int expectedHeight)
            throws IOException {
        BufferedImage result = read(encoder.toJpeg(Images.jpeg(width, height)));

        assertThat(result.getWidth()).isEqualTo(expectedWidth);
        assertThat(result.getHeight()).isEqualTo(expectedHeight);
    }

    @Test
    @DisplayName("un PNG sort en JPEG")
    void png_becomes_jpeg() {
        byte[] result = encoder.toJpeg(Images.png(50, 50));

        assertThat(result).startsWith((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
    }

    @Test
    @DisplayName("les métadonnées (position GPS) sont retirées")
    void metadata_is_removed() {
        byte[] jpeg = Images.jpeg(50, 50);
        byte[] secret = "Exif\0\0GPS-48.8566,2.3522".getBytes(StandardCharsets.US_ASCII);
        // Un segment APP1, là où un téléphone range la position, juste après le début du fichier.
        ByteArrayOutputStream tagged = new ByteArrayOutputStream();
        tagged.write(jpeg, 0, 2);
        tagged.write(0xFF);
        tagged.write(0xE1);
        tagged.write((secret.length + 2) >> 8);
        tagged.write((secret.length + 2) & 0xFF);
        tagged.writeBytes(secret);
        tagged.write(jpeg, 2, jpeg.length - 2);

        byte[] result = encoder.toJpeg(tagged.toByteArray());

        assertThat(new String(result, StandardCharsets.ISO_8859_1)).doesNotContain("GPS-48", "Exif");
    }

    @ParameterizedTest(name = "« {0} » n'est pas une image")
    @CsvSource({"''", "texte", "GIF89a", "<svg></svg>"})
    void other_content_is_refused(String content) {
        assertThatThrownBy(() -> encoder.toJpeg(content.getBytes(StandardCharsets.UTF_8)))
                .extracting("code").isEqualTo("NOT_AN_IMAGE");
    }

    @Test
    @DisplayName("un fichier coupé avec les bons premiers octets est refusé")
    void truncated_file_is_refused() {
        byte[] truncated = Arrays.copyOf(Images.png(50, 50), 20);

        assertThatThrownBy(() -> encoder.toJpeg(truncated)).extracting("code").isEqualTo("NOT_AN_IMAGE");
    }

    @Test
    @DisplayName("au-delà de 40 millions de pixels annoncés, refusé avant le décodage")
    void giant_image_is_refused_from_its_header() {
        // Quelques dizaines d'octets qui annoncent 8000 x 8000 = 64 millions de pixels.
        byte[] bomb = pngHeader(8000, 8000);

        assertThatThrownBy(() -> encoder.toJpeg(bomb)).extracting("code").isEqualTo("IMAGE_TOO_LARGE");
    }

    private static byte[] pngHeader(int width, int height) {
        byte[] chunk = java.nio.ByteBuffer.allocate(17)
                .put("IHDR".getBytes(StandardCharsets.US_ASCII))
                .putInt(width)
                .putInt(height)
                .put(new byte[] {8, 2, 0, 0, 0})
                .array();
        CRC32 crc = new CRC32();
        crc.update(chunk);
        return java.nio.ByteBuffer.allocate(8 + 4 + 17 + 4)
                .put(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})
                .putInt(13)
                .put(chunk)
                .putInt((int) crc.getValue())
                .array();
    }

    private static BufferedImage read(byte[] file) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(file));
    }
}
