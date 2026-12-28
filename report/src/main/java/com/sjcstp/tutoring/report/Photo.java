package com.sjcstp.tutoring.report;

import com.deepoove.poi.data.PictureRenderData;
import com.deepoove.poi.data.PictureType;
import com.deepoove.poi.data.Pictures;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** 증빙 사진을 칸 크기에 맞춰 줄인다. */
final class Photo {

    private static final System.Logger LOG = System.getLogger(Photo.class.getName());
    /** 화면 크기의 3배(약 288dpi)면 인쇄해도 글씨가 읽힌다. */
    private static final int DENSITY = 3;

    /** 96dpi 픽셀 */
    record Box(int width, int height) {}

    private Photo() {}

    /** 사진이 없거나 읽을 수 없으면 null(빈칸). 사진 한 장 때문에 보고서를 못 받는 일은 없게 한다. */
    static PictureRenderData fit(byte[] raw, Box box) {
        if (raw == null || raw.length == 0) return null;
        try {
            BufferedImage source = read(raw, box);
            double scale = Math.min((double) box.width() / source.getWidth(), (double) box.height() / source.getHeight());
            double shown = Math.min(scale, 1.0);
            double stored = Math.min(scale * DENSITY, 1.0);
            byte[] jpeg = jpeg(resize(source, size(source.getWidth() * stored), size(source.getHeight() * stored)));
            return Pictures.ofBytes(jpeg, PictureType.JPEG)
                    .size(size(source.getWidth() * shown), size(source.getHeight() * shown))
                    .create();
        } catch (IOException | RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "보고서에 넣을 사진을 읽지 못해 빈칸으로 둡니다", e);
            return null;
        }
    }

    private static int size(double value) {
        return Math.max(1, (int) Math.round(value));
    }

    static BufferedImage read(byte[] raw, Box box) throws IOException {
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(raw))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("지원하지 않는 이미지 형식");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // 큰 사진을 통째로 메모리에 펼치지 않도록, 필요한 크기의 2배까지만 읽는다
                // 사진은 더 많이 줄여야 하는 변에 맞춰지므로 큰 쪽 비율을 쓴다
                int step = (int) Math.max(1, Math.max(
                        reader.getWidth(0) / (2.0 * DENSITY * box.width()),
                        reader.getHeight(0) / (2.0 * DENSITY * box.height())));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage resize(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(source, 0, 0, width, height, Color.WHITE, null);
        g.dispose();
        return target;
    }

    private static byte[] jpeg(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
