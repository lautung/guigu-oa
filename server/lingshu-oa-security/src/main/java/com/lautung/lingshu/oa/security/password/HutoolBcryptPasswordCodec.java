package com.lautung.lingshu.oa.security.password;

import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.crypto.digest.DigestUtil;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基于 Hutool BCrypt 的密码编码实现，兼容存量 BCrypt（$2a$/$2b$/$2y$）与历史未加盐 MD5 透明升级。
 */
public final class HutoolBcryptPasswordCodec implements PasswordCodec {

    private static final int DEFAULT_COST = 10;
    private static final Pattern BCRYPT_HASH =
            Pattern.compile("^\\$2[aby]\\$(\\d{2})\\$[./A-Za-z0-9]{53}$");
    private static final Pattern LEGACY_MD5_HASH = Pattern.compile("^[0-9a-fA-F]{32}$");

    @Override
    public String encode(CharSequence rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("rawPassword cannot be null");
        }
        return BCrypt.hashpw(rawPassword.toString(), BCrypt.gensalt(DEFAULT_COST));
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        if (BCRYPT_HASH.matcher(encodedPassword).matches()) {
            return BCrypt.checkpw(rawPassword.toString(), encodedPassword);
        }
        if (!LEGACY_MD5_HASH.matcher(encodedPassword).matches()) {
            return false;
        }

        byte[] expected = DigestUtil.md5Hex(rawPassword.toString(), Charset.defaultCharset())
                .getBytes(StandardCharsets.US_ASCII);
        byte[] stored = encodedPassword.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, stored);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        if (encodedPassword == null) {
            return false;
        }
        if (LEGACY_MD5_HASH.matcher(encodedPassword).matches()) {
            return true;
        }
        Matcher matcher = BCRYPT_HASH.matcher(encodedPassword);
        return matcher.matches() && Integer.parseInt(matcher.group(1)) < DEFAULT_COST;
    }
}
