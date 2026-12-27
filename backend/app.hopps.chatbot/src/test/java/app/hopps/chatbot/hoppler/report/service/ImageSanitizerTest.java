package app.hopps.chatbot.hoppler.report.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageSanitizerTest {

    static byte[] image(String format, int width, int height) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    @Test
    void pngAndJpegAreRecognizedByTheirFirstBytes() throws IOException {
        assertTrue(ImageSanitizer.isSupported(image("png", 10, 10)));
        assertTrue(ImageSanitizer.isSupported(image("jpg", 10, 10)));
        assertTrue(ImageSanitizer.isSupported("RIFF....WEBPVP8 ".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void otherFilesAreNotSupportedWhateverTheirName() {
        assertFalse(ImageSanitizer.isSupported("<svg></svg> and more text".getBytes(StandardCharsets.UTF_8)));
        assertFalse(ImageSanitizer.isSupported("%PDF-1.7 and more text".getBytes(StandardCharsets.UTF_8)));
        assertFalse(ImageSanitizer.isSupported(new byte[0]));
    }

    @Test
    void aJpegIsWrittenAgainAsPng() throws IOException {
        var result = ImageSanitizer.reencode(image("jpg", 40, 30));

        assertEquals(40, result.width());
        assertEquals(30, result.height());
        assertEquals("PNG", ImageIO.getImageReaders(
                ImageIO.createImageInputStream(new ByteArrayInputStream(result.png())))
                .next()
                .getFormatName()
                .toUpperCase());
    }

    @Test
    void aLargeImageIsScaledToTheLongestEdge() throws IOException {
        var result = ImageSanitizer.reencode(image("png", 5120, 1280));

        assertEquals(ImageSanitizer.MAX_EDGE, result.width());
        assertEquals(640, result.height());
    }

    @Test
    void bytesThatAreNoImageFail() {
        byte[] fake = new byte[64];
        fake[0] = (byte) 0x89;
        fake[1] = 'P';
        fake[2] = 'N';
        fake[3] = 'G';

        assertThrows(IOException.class, () -> ImageSanitizer.reencode(fake));
    }
}
