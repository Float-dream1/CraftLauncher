package com.craftlauncher.debug;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

/// Minimal PNG writer for developer preview snapshots, so screenshots can be produced without
/// screen-capture tools while the window is covered by other windows.
///
/// The encoder writes a color type 6 (RGBA) PNG using a single deflate stream. It is only used by
/// the `CRAFT_SNAPSHOT` preview hook and is not part of the launcher's normal behaviour.
public final class SnapshotWriter {

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private SnapshotWriter() {
    }

    /// Writes the given image to `path` as a PNG file.
    ///
    /// @param image the image to encode
    /// @param path the destination file path
    /// @throws IOException when the file cannot be written
    public static void write(WritableImage image, Path path) throws IOException {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);

        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        byte[] header = new byte[13];
        putInt(header, 0, width);
        putInt(header, 4, height);
        header[8] = 8;  // bit depth
        header[9] = 6;  // color type RGBA
        header[10] = 0; // compression
        header[11] = 0; // filter
        header[12] = 0; // interlace

        try (OutputStream out = Files.newOutputStream(path)) {
            out.write(SIGNATURE);
            writeChunk(out, "IHDR", header);
            writeChunk(out, "IDAT", compressedScanlines(pixels, width, height));
            writeChunk(out, "IEND", new byte[0]);
        }
    }

    /// Compresses raw scanlines (one filter byte plus RGBA pixels per row).
    private static byte[] compressedScanlines(int[] pixels, int width, int height) throws IOException {
        java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
        for (int y = 0; y < height; y++) {
            raw.write(0);
            for (int x = 0; x < width; x++) {
                int argb = pixels[y * width + x];
                raw.write((argb >> 16) & 0xFF);
                raw.write((argb >> 8) & 0xFF);
                raw.write(argb & 0xFF);
                raw.write((argb >>> 24) & 0xFF);
            }
        }
        java.io.ByteArrayOutputStream compressed = new java.io.ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed, new Deflater(Deflater.BEST_SPEED))) {
            raw.writeTo(deflater);
        }
        return compressed.toByteArray();
    }

    /// Emits one length + type + data + CRC chunk.
    private static void writeChunk(OutputStream out, String type, byte[] data) throws IOException {
        byte[] length = new byte[4];
        putInt(length, 0, data.length);
        out.write(length);
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.write(typeBytes);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        byte[] crcBytes = new byte[4];
        putInt(crcBytes, 0, (int) crc.getValue());
        out.write(crcBytes);
    }

    /// Writes a big-endian 32-bit integer.
    private static void putInt(byte[] target, int offset, int value) {
        target[offset] = (byte) (value >>> 24);
        target[offset + 1] = (byte) (value >>> 16);
        target[offset + 2] = (byte) (value >>> 8);
        target[offset + 3] = (byte) value;
    }
}
