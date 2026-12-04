package com.lautung.lingshu.oa.security.password;

/**
 * 密码哈希与校验端口：与具体安全框架解耦，业务模块只依赖本接口。
 */
public interface PasswordCodec {

    String encode(CharSequence rawPassword);

    boolean matches(CharSequence rawPassword, String encodedPassword);

    default boolean upgradeEncoding(String encodedPassword) {
        return false;
    }
}
