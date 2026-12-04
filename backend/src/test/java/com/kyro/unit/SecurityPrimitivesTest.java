package com.kyro.unit;

import com.kyro.auth.PasswordPolicy;
import com.kyro.common.uploads.UploadValidator;
import com.kyro.security.SecretBox;
import com.kyro.security.Totp;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.*;

class SecurityPrimitivesTest {

    @Test
    void totpMatchesRfc6238Vector() {
        // RFC 6238 test secret "12345678901234567890" (base32 GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ), T=59s -> 94287082 (8 digits) -> 287082
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        assertThat(Totp.code(secret, 59 / 30)).isEqualTo("287082");
        assertThat(Totp.verify(secret, "287082", 59)).isTrue();
        assertThat(Totp.verify(secret, "287082", 59 + 120)).isFalse();
        assertThat(Totp.verify(secret, "abc", 59)).isFalse();
    }

    @Test
    void secretBoxRoundTripsAndRejectsTampering() {
        SecretBox box = new SecretBox("unit-test-secret-key-0123456789abcdef");
        String enc = box.encrypt("JBSWY3DPEHPK3PXP");
        assertThat(enc).startsWith("v1:").doesNotContain("JBSWY3DPEHPK3PXP");
        assertThat(box.decrypt(enc)).isEqualTo("JBSWY3DPEHPK3PXP");
        assertThat(box.encrypt("x")).isNotEqualTo(box.encrypt("x")); // random IV
        String tampered = enc.substring(0, enc.length() - 2) + (enc.endsWith("A") ? "BB" : "AA");
        assertThatThrownBy(() -> box.decrypt(tampered)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> new SecretBox("another-key-entirely-0123456789").decrypt(enc)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void passwordPolicy() {
        PasswordPolicy p = new PasswordPolicy();
        assertThat(p.problem("short1", null)).contains("at least");
        assertThat(p.problem("onlyletterslong", null)).contains("number");
        assertThat(p.problem("123456789012345", null)).contains("letter");
        assertThat(p.problem("password1234", null)).contains("common");
        assertThat(p.problem("johnsmith-2024-x", "johnsmith@example.com")).contains("email");
        assertThat(p.problem("a-fine-passphrase-9", "x@example.com")).isNull();
    }

    @Test
    void uploadValidatorChecksMagicBytes() {
        UploadValidator v = new UploadValidator();
        assertThatCode(() -> v.requirePdf(new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.7 ...".getBytes()))).doesNotThrowAnyException();
        assertThatThrownBy(() -> v.requirePdf(new MockMultipartFile("file", "a.pdf", "application/pdf", "<html>".getBytes())));
        assertThatThrownBy(() -> v.requireXlsx(new MockMultipartFile("file", "a.xlsx", "x", "%PDF".getBytes())));
        assertThatThrownBy(() -> v.requirePdf(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[5 * 1024 * 1024])));
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
        assertThat(v.requireImage(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg))).isEqualTo("image/jpeg");
    }
}
