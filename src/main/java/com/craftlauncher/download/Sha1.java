package com.craftlauncher.download;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/// SHA-1 helpers used to verify downloaded files.
public final class Sha1 {
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Sha1() {
    }

    /// Computes the SHA-1 of a file.
    ///
    /// @param path file to hash
    /// @return lowercase hexadecimal digest
    /// @throws IOException when the file cannot be read
    public static String of(Path path) throws IOException {
        MessageDigest digest = newDigest();
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return toHex(digest.digest());
    }

    /// Checks a file against an expected hash.
    ///
    /// @param path file to check
    /// @param expected expected lowercase or uppercase SHA-1, or `null` to only check existence
    /// @return `true` when the file exists and matches (or no hash was given)
    public static boolean matches(Path path, String expected) {
        if (!Files.isRegularFile(path)) {
            return false;
        }
        if (expected == null || expected.isBlank()) {
            return true;
        }
        try {
            return of(path).equalsIgnoreCase(expected);
        } catch (IOException exception) {
            return false;
        }
    }

    /// Builds a fresh SHA-1 message digest.
    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-1 is always available", exception);
        }
    }

    /// Formats a digest as lowercase hexadecimal.
    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int index = 0; index < bytes.length; index++) {
            int value = bytes[index] & 0xFF;
            out[index * 2] = HEX[value >>> 4];
            out[index * 2 + 1] = HEX[value & 0x0F];
        }
        return new String(out);
    }
}
