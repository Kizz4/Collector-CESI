package shop.collector.catalog.photo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Component;

/**
 * Réencode une photo reçue en JPEG de 1600 px au plus. Le fichier d'origine n'est jamais gardé : ses métadonnées
 * (position GPS) et tout ce qui serait caché dedans disparaissent.
 */
@Component
public class PhotoEncoder {

    static final int MAX_SIDE = 1600;
    static final long MAX_PIXELS = 40_000_000L;

    public byte[] toJpeg(byte[] file) {
        String format = formatOf(file);
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format);
        ImageReader reader = readers.next();
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(file))) {
            reader.setInput(input);
            // Les dimensions sont dans l'en-tête : un petit fichier qui annonce une image géante est refusé avant décodage.
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            if ((long) width * height > MAX_PIXELS) {
                throw new PhotoRefusedException("IMAGE_TOO_LARGE");
            }
            ImageReadParam param = reader.getDefaultReadParam();
            // Une très grande image n'est pas décodée en entier : un point sur n suffit avant la réduction.
            int step = Math.max(1, Math.max(width, height) / MAX_SIDE);
            param.setSourceSubsampling(step, step, 0, 0);
            // Les dimensions finales viennent de l'image d'origine : le saut de points les arrondirait de travers.
            return encode(shrink(reader.read(0, param), width, height));
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException unreadable) {
            throw new PhotoRefusedException("NOT_AN_IMAGE");
        } finally {
            reader.dispose();
        }
    }

    /** Le type est reconnu par les premiers octets, jamais par le nom ni par l'en-tête envoyés. */
    private static String formatOf(byte[] file) {
        if (startsWith(file, 0xFF, 0xD8, 0xFF)) {
            return "jpeg";
        }
        if (startsWith(file, 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n')) {
            return "png";
        }
        throw new PhotoRefusedException("NOT_AN_IMAGE");
    }

    private static boolean startsWith(byte[] file, int... signature) {
        if (file.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((file[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    private static BufferedImage shrink(BufferedImage source, int originalWidth, int originalHeight) {
        double ratio = Math.min(1.0, (double) MAX_SIDE / Math.max(originalWidth, originalHeight));
        int width = Math.max(1, (int) Math.round(originalWidth * ratio));
        int height = Math.max(1, (int) Math.round(originalHeight * ratio));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            // Fond blanc : le JPEG n'a pas de transparence.
            graphics.drawImage(source, 0, 0, width, height, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private static byte[] encode(BufferedImage image) {
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "jpeg", jpeg);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return jpeg.toByteArray();
    }
}
