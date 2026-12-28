package com.sjcstp.tutoring.evidence;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.MetadataException;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.sjcstp.tutoring.common.ApiException;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Semaphore;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * 올린 사진을 실제로 풀어 보고, 바로 세워 워터마크를 넣은 새 JPEG 로 만든다.
 * 픽셀만 옮기므로 위치 같은 메타데이터는 남지 않는다.
 */
@Component
public class EvidenceImage {
    /** 작은 파일이 풀면 수 GB 가 되는 이미지를 막는다. 휴대폰 원본(약 5천만 화소)까지는 받는다. */
    private static final long MAX_PIXELS = 50_000_000;
    private static final int MIN_EDGE = 100;
    private static final int MAX_EDGE = 2560;

    // 큰 사진 여러 장을 한꺼번에 풀면 메모리가 모자랄 수 있다
    private final Semaphore slots = new Semaphore(2, true);
    private final Font font;

    public EvidenceImage() throws IOException, FontFormatException {
        try (var in = getClass().getResourceAsStream("/fonts/NanumGothic-Bold.ttf")) {
            font = Font.createFont(Font.TRUETYPE_FONT, in);
        }
    }

    public byte[] process(byte[] raw, List<String> watermark) {
        slots.acquireUninterruptibly();
        try {
            var upright = rotateAndFit(decode(raw), orientation(raw));
            draw(upright, watermark);
            return jpeg(upright);
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) throw api;
            throw ApiException.validation("사진을 읽을 수 없습니다. 다시 촬영해 주세요.");
        } finally {
            slots.release();
        }
    }

    private static BufferedImage decode(byte[] raw) throws IOException {
        try (var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(raw))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw ApiException.validation("JPEG 나 PNG 사진만 올릴 수 있습니다.");
            ImageReader reader = readers.next();
            try {
                var format = reader.getFormatName().toLowerCase();
                if (!format.equals("jpeg") && !format.equals("png")) throw ApiException.validation("JPEG 나 PNG 사진만 올릴 수 있습니다.");
                reader.setInput(in, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width * height > MAX_PIXELS) throw ApiException.validation("사진이 너무 큽니다.");
                if (Math.min(width, height) < MIN_EDGE) throw ApiException.validation("사진이 너무 작습니다.");
                // 필요한 크기의 2배까지만 풀어 메모리를 아낀다
                var step = (int) Math.max(1, Math.max(width, height) / (2 * MAX_EDGE));
                var param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        }
    }

    /** EXIF 방향(1~8). 없거나 읽을 수 없으면 1 */
    private static int orientation(byte[] raw) {
        try {
            var exif = ImageMetadataReader.readMetadata(new ByteArrayInputStream(raw)).getFirstDirectoryOfType(ExifIFD0Directory.class);
            return exif == null || !exif.containsTag(ExifIFD0Directory.TAG_ORIENTATION) ? 1 : exif.getInt(ExifIFD0Directory.TAG_ORIENTATION);
        } catch (IOException | ImageProcessingException | MetadataException e) {
            return 1;
        }
    }

    private static BufferedImage rotateAndFit(BufferedImage source, int orientation) {
        double w = source.getWidth();
        double h = source.getHeight();
        var upright = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
            default -> new AffineTransform();
        };
        var swapped = orientation >= 5 && orientation <= 8;
        var scale = Math.min(1, MAX_EDGE / Math.max(w, h));
        var target = new BufferedImage(
                Math.max(1, (int) Math.round((swapped ? h : w) * scale)),
                Math.max(1, (int) Math.round((swapped ? w : h) * scale)), BufferedImage.TYPE_INT_RGB);
        upright.preConcatenate(AffineTransform.getScaleInstance(scale, scale));
        var g = target.createGraphics();
        // 투명한 PNG 가 검게 나오지 않게 흰 바탕에 그린다
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, target.getWidth(), target.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, upright, null);
        g.dispose();
        return target;
    }

    private void draw(BufferedImage image, List<String> lines) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        var width = image.getWidth();
        var size = Math.max(12f, width / 36f);
        var pad = Math.round(size * 0.6f);
        var lineHeight = Math.round(size * 1.35f);
        var top = image.getHeight() - lineHeight * lines.size() - pad;
        g.setColor(new Color(0, 0, 0, 140));
        g.fillRect(0, top, width, image.getHeight() - top);
        g.setColor(Color.WHITE);
        for (var i = 0; i < lines.size(); i++) {
            var base = font.deriveFont(size);
            // 팀명이 길면 잘리지 않게 줄인다
            var textWidth = g.getFontMetrics(base).stringWidth(lines.get(i));
            var room = width - 2f * pad;
            g.setFont(textWidth > room ? font.deriveFont(size * room / textWidth) : base);
            g.drawString(lines.get(i), pad, top + pad / 2 + Math.round(size) + lineHeight * i);
        }
        g.dispose();
    }

    private static byte[] jpeg(BufferedImage image) throws IOException {
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes = new ByteArrayOutputStream();
        try (var out = new MemoryCacheImageOutputStream(bytes)) {
            var param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.88f);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
