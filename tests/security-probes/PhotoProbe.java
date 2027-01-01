import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import javax.imageio.ImageIO;
import shop.collector.catalog.photo.PhotoEncoder;
import shop.collector.catalog.photo.PhotoRefusedException;

/**
 * Envoie 30 000 images abîmées au réencodeur. Un refus doit être une PhotoRefusedException : toute autre erreur
 * donnerait une réponse 500, et le programme finit alors en échec.
 */
public class PhotoProbe {

    private static final int DAMAGED_COPIES = 5000;
    /** Les tailles et les profils d'une image sont au début du fichier. */
    private static final int HEADER_BYTES = 700;
    private static final int SIGNATURE_BYTES = 8;

    // Graine fixe : deux lancements abîment les images de la même façon.
    private static final Random RANDOM = new Random(20270101);

    public static void main(String[] args) throws IOException {
        PhotoEncoder encoder = new PhotoEncoder();
        Map<String, Integer> outcomes = new TreeMap<>();
        boolean unexpected = false;
        double slowest = 0;
        for (String format : new String[] {"jpeg", "png"}) {
            for (int type : new int[] {
                BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_BYTE_GRAY, BufferedImage.TYPE_BYTE_INDEXED}) {
                byte[] valid = draw(format, type);
                encoder.toJpeg(valid);
                for (int copy = 0; copy < DAMAGED_COPIES; copy++) {
                    byte[] damaged = damage(valid, copy % 5 == 0);
                    long start = System.nanoTime();
                    String outcome;
                    try {
                        encoder.toJpeg(damaged);
                        outcome = "acceptée";
                    } catch (PhotoRefusedException refused) {
                        outcome = "refusée, " + refused.code();
                    } catch (RuntimeException | Error escaped) {
                        outcome = "ERREUR INATTENDUE " + escaped;
                        unexpected = true;
                    }
                    slowest = Math.max(slowest, (System.nanoTime() - start) / 1e6);
                    outcomes.merge(format + " " + outcome, 1, Integer::sum);
                }
            }
        }
        outcomes.forEach((outcome, count) -> System.out.printf("%6d  %s%n", count, outcome));
        System.out.printf("Image la plus lente : %.1f ms%n", slowest);
        if (unexpected) {
            System.exit(1);
        }
    }

    private static byte[] draw(String format, int type) throws IOException {
        BufferedImage image = new BufferedImage(300, 200, type);
        for (int i = 0; i < 4000; i++) {
            image.setRGB(RANDOM.nextInt(300), RANDOM.nextInt(200), RANDOM.nextInt());
        }
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        ImageIO.write(image, format, file);
        return file.toByteArray();
    }

    /** Change 1 à 8 octets, une fois sur deux dans l'en-tête ; coupe aussi le fichier si demandé. */
    private static byte[] damage(byte[] valid, boolean cut) {
        byte[] damaged = valid.clone();
        int end = RANDOM.nextBoolean() ? Math.min(HEADER_BYTES, damaged.length) : damaged.length;
        int changes = 1 + RANDOM.nextInt(8);
        for (int i = 0; i < changes; i++) {
            damaged[SIGNATURE_BYTES + RANDOM.nextInt(end - SIGNATURE_BYTES)] = (byte) RANDOM.nextInt(256);
        }
        return cut
                ? Arrays.copyOf(damaged, SIGNATURE_BYTES + RANDOM.nextInt(damaged.length - SIGNATURE_BYTES))
                : damaged;
    }
}
