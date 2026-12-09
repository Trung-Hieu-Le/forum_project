package com.forum.shared.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PiiTest {

    @Test
    void masksLocalPartButKeepsDomain() {
        assertThat(Pii.maskEmail("alice@example.com")).isEqualTo("a***@example.com");
    }

    @Test
    void masksNonAddressesAndNull() {
        assertThat(Pii.maskEmail("not-an-email")).isEqualTo("***");
        assertThat(Pii.maskEmail("@example.com")).isEqualTo("***");
        assertThat(Pii.maskEmail(null)).isEqualTo("null");
    }
}
