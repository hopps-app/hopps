package app.hopps.chatbot.hoppler.report.service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Checks a screenshot and writes it again as PNG. Decoding and encoding drops EXIF and every other metadata, the
 * file type comes from the first bytes and not from the name or the header of the request.
 */
final class ImageSanitizer {

    /** Longest edge in pixels; larger images are scaled down. */
    static final int MAX_EDGE = 2560;

    record Result(byte[] png, int width, int height) {
    }

    private ImageSanitizer() {
    }

    /** PNG, JPEG or WebP by magic bytes. */
    static boolean isSupported(byte[] bytes) {
        return isPng(bytes) || isJpeg(bytes) || isWebp(bytes);
    }

    /**
     * @throws IOException
     *             when the bytes do not decode as an image
     */
    static Result reencode(byte[] bytes) throws IOException {
        BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
        if (image == null) {
            throw new IOException("not an image");
        }
        image = scaled(image);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", out)) {
            throw new IOException("cannot write png");
        }
        return new Result(out.toByteArray(), image.getWidth(), image.getHeight());
    }

    private static BufferedImage scaled(BufferedImage image) {
        int longest = Math.max(image.getWidth(), image.getHeight());
        if (longest <= MAX_EDGE) {
            return image;
        }
        double factor = (double) MAX_EDGE / longest;
        int width = Math.max(1, (int) Math.round(image.getWidth() * factor));
        int height = Math.max(1, (int) Math.round(image.getHeight() * factor));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isWebp(byte[] b) {
        return b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W'
                && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }
}
