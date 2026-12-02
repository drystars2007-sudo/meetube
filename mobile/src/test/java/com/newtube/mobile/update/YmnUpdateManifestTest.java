package com.newtube.mobile.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONException;
import org.junit.Test;

public class YmnUpdateManifestTest {
    private static final String PACKAGE = "ymn.ymntube.studio";
    private static final String SHA256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    public void parsesYmnFeedAndKeepsModeNotesAndDownloadMetadata() throws Exception {
        YmnUpdateManifest manifest = YmnUpdateManifest.parse(json(PACKAGE, 25, "force",
                "https://example.com/update.apk", SHA256), PACKAGE);

        assertEquals("1.2.4", manifest.versionName);
        assertEquals(25, manifest.versionCode);
        assertEquals(YmnUpdateManifest.Mode.FORCE, manifest.mode);
        assertEquals(SHA256, manifest.sha256);
        assertEquals("Fixed playback\nImproved startup", manifest.releaseNotes);
        assertEquals("https://example.com/release", manifest.releaseUrl);
        assertTrue(manifest.isNewerThan(24));
        assertEquals("Fixed playback", manifest.releaseNotesList().get(0).lines.get(0));
    }

    @Test
    public void rejectsWrongPackageAndNonNewerCodesRemainNotAnUpdate() throws Exception {
        try {
            YmnUpdateManifest.parse(json("another.package", 25, "optional",
                    "https://example.com/update.apk", SHA256), PACKAGE);
            fail("wrong package should be rejected");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage().contains("package"));
        }

        YmnUpdateManifest sameCode = YmnUpdateManifest.parse(json(PACKAGE, 24, "optional",
                "https://example.com/update.apk", SHA256), PACKAGE);
        assertFalse(sameCode.isNewerThan(24));
        assertFalse(sameCode.isNewerThan(126));
        assertEquals(YmnUpdateManifest.Mode.OPTIONAL, sameCode.mode);
    }

    @Test
    public void rejectsInsecureDownloadUrlAndMalformedDigest() throws Exception {
        assertInvalid(json(PACKAGE, 25, "optional", "http://example.com/update.apk", SHA256));
        assertInvalid(json(PACKAGE, 25, "optional", "https://example.com/update.apk", "not-a-hash"));
    }

    @Test
    public void rejectsUnknownMode() throws Exception {
        assertInvalid(json(PACKAGE, 25, "required", "https://example.com/update.apk", SHA256));
    }

    private static void assertInvalid(String json) throws Exception {
        try {
            YmnUpdateManifest.parse(json, PACKAGE);
            fail("invalid manifest should be rejected");
        } catch (JSONException expected) {
            // Invalid feed data must not be surfaced as an update.
        }
    }

    private static String json(String packageName, int versionCode, String mode, String downloadUrl, String sha256) {
        return "{\"packageName\":\"" + packageName + "\",\"versionName\":\"1.2.4\","
                + "\"versionCode\":" + versionCode + ",\"mode\":\"" + mode + "\","
                + "\"downloadUrl\":\"" + downloadUrl + "\",\"sha256\":\"" + sha256 + "\","
                + "\"releaseNotes\":\"Fixed playback\\n\\nImproved startup\","
                + "\"releaseUrl\":\"https://example.com/release\",\"apkSize\":1234}";
    }
}
