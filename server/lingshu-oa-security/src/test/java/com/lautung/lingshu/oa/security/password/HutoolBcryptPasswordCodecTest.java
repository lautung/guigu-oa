package com.lautung.lingshu.oa.security.password;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HutoolBcryptPasswordCodecTest {

    private static final String SEED_2B_HASH_111111 =
            "$2b$10$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa";
    private static final String SEED_2A_HASH_111111 =
            "$2a$10$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa";
    private static final String SEED_2Y_HASH_111111 =
            "$2y$10$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa";
    private static final String LEGACY_MD5_111111 =
            "96e79218965eb72c92a549dd5a330112";

    private final PasswordCodec codec = new HutoolBcryptPasswordCodec();

    @Test
    void encodesPasswordWithBcryptAndVerifiesMatches() {
        String encoded = codec.encode("111111");

        assertNotEquals("111111", encoded);
        assertTrue(encoded.startsWith("$2a$10$"));
        assertTrue(codec.matches("111111", encoded));
        assertFalse(codec.matches("wrong-password", encoded));
        assertFalse(codec.matches(null, encoded));
        assertFalse(codec.matches("111111", null));
        assertThrows(IllegalArgumentException.class, () -> codec.encode(null));
    }

    @Test
    void acceptsExisting2a2bAnd2yBcryptHashes() {
        assertTrue(codec.matches("111111", SEED_2B_HASH_111111));
        assertTrue(codec.matches("111111", SEED_2A_HASH_111111));
        assertTrue(codec.matches("111111", SEED_2Y_HASH_111111));
        assertFalse(codec.matches("111112", SEED_2B_HASH_111111));
        assertFalse(codec.matches("111111", "$2b$10$short"));
    }

    @Test
    void acceptsLegacyUnsaltedMd5HashesCaseInsensitively() {
        assertTrue(codec.matches("111111", LEGACY_MD5_111111));
        assertTrue(codec.matches("111111", LEGACY_MD5_111111.toUpperCase()));
        assertFalse(codec.matches("wrong-password", LEGACY_MD5_111111));
        assertFalse(codec.matches("111111", "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"));
    }

    @Test
    void flagsLegacyMd5AndLowCostBcryptHashesForUpgrade() {
        assertTrue(codec.upgradeEncoding(LEGACY_MD5_111111));
        assertTrue(codec.upgradeEncoding(LEGACY_MD5_111111.toUpperCase()));
        assertTrue(codec.upgradeEncoding("$2a$08$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa"));
        assertTrue(codec.upgradeEncoding("$2b$09$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa"));
        assertTrue(codec.upgradeEncoding("$2y$04$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa"));

        assertFalse(codec.upgradeEncoding(SEED_2B_HASH_111111));
        assertFalse(codec.upgradeEncoding("$2a$12$JF/wulA6oTURVNZYCgyNiuJFpnogF58MsYwPpO8dL/EWDQI4TuiGa"));
        assertFalse(codec.upgradeEncoding(null));
        assertFalse(codec.upgradeEncoding("not-a-hash"));
    }
}
