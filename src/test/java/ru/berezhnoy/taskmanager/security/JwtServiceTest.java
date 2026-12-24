package ru.berezhnoy.taskmanager.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    @Test
    void rejectsPlaceholderAndShortKeys() {
        assertThatThrownBy(() -> JwtService.decodeSecret("replace-with-base64-encoded-256-bit-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("placeholder");
        assertThatThrownBy(() -> JwtService.decodeSecret(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing");
        assertThatThrownBy(() -> JwtService.decodeSecret("c2hvcnQ="))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void acceptsBase64KeyOf32Bytes() {
        assertThat(JwtService.decodeSecret("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")).hasSize(32);
    }
}
