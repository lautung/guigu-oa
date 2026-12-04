package com.lautung.lingshu.oa.security.config;

import com.lautung.lingshu.oa.security.password.PasswordCodec;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebSecurityConfigPasswordAdapterTest {

    private final WebSecurityConfig config = new WebSecurityConfig();

    @Test
    void delegatesPasswordEncoderMethodsToPasswordCodec() {
        PasswordCodec codec = mock(PasswordCodec.class);
        when(codec.encode("secret")).thenReturn("hashed");
        when(codec.matches("secret", "hashed")).thenReturn(true);
        when(codec.upgradeEncoding("legacy")).thenReturn(true);

        PasswordEncoder adapter = config.passwordEncoder(codec);

        assertEquals("hashed", adapter.encode("secret"));
        assertTrue(adapter.matches("secret", "hashed"));
        assertTrue(adapter.upgradeEncoding("legacy"));
        verify(codec).encode("secret");
        verify(codec).matches("secret", "hashed");
        verify(codec).upgradeEncoding("legacy");
    }
}
