package com.newtube.mobile.update;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Streaming integrity and package identity checks for a downloaded update APK. */
final class YmnApkVerifier {
    private static final int BUFFER_SIZE = 32 * 1024;

    private YmnApkVerifier() {
    }

    static boolean matchesIdentity(String actualPackageName, long actualVersionCode,
                                   String expectedPackageName, int expectedVersionCode) {
        return expectedPackageName.equals(actualPackageName) && actualVersionCode == expectedVersionCode;
    }

    static boolean matchesSha256(File file, String expectedSha256) throws IOException {
        if (file == null || !file.isFile() || expectedSha256 == null || expectedSha256.length() != 64) {
            return false;
        }

        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }

        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream input = new FileInputStream(file)) {
            int count;
            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
        }

        StringBuilder actual = new StringBuilder(64);
        for (byte value : digest.digest()) {
            actual.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        }
        return actual.toString().equalsIgnoreCase(expectedSha256);
    }
}
