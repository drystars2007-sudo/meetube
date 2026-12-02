package com.newtube.mobile.update;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;

public class YmnApkVerifierTest {
    @Test
    public void verifiesDigestAndApkIdentity() throws Exception {
        File file = File.createTempFile("ymn-update-", ".apk");
        try {
            try (FileOutputStream output = new FileOutputStream(file)) {
                output.write("test-apk-content".getBytes("UTF-8"));
            }

            assertTrue(YmnApkVerifier.matchesSha256(file,
                    "313ef6c40e605eb594685c8571c5a6e69f4eee80ef871b5a4443ccc01881686d"));
            assertFalse(YmnApkVerifier.matchesSha256(file,
                    "0000000000000000000000000000000000000000000000000000000000000000"));
            assertTrue(YmnApkVerifier.matchesIdentity("ymn.ymntube.studio", 25,
                    "ymn.ymntube.studio", 25));
            assertFalse(YmnApkVerifier.matchesIdentity("other.package", 25,
                    "ymn.ymntube.studio", 25));
            assertFalse(YmnApkVerifier.matchesIdentity("ymn.ymntube.studio", 24,
                    "ymn.ymntube.studio", 25));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
