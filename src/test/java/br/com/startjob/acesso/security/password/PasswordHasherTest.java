package br.com.startjob.acesso.security.password;

import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordHasherTest {

    /** Gerado pelo EncryptionUtils.hashPassword("123456") do legado (ControleAcesso). */
    private static final String PBKDF2_DO_LEGADO =
            "PBKDF2$120000$RxpJDOybEKdKkDbjyLDcJA$X61QXAYoOl84-PXyT0TO3Swl70jBsm5pHs_Xm8giOQY";

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void sha256Of123456MatchesLegacyEncryptionUtils() {
        assertThat(hasher.sha256Hex("123456"))
                .isEqualTo("8D969EEF6ECAD3C29A3A629280E686CF0C3F5D5A86AFF3CA12020C923ADC6C92");
    }

    @Test
    void matchesLegacySha256StoredHash() {
        String stored = hasher.sha256Hex("123456");
        assertThat(hasher.matches("123456", stored)).isTrue();
        assertThat(hasher.matches("wrong", stored)).isFalse();
    }

    @Test
    void verificaSenhaGravadaPeloLegado() {
        assertThat(hasher.matches("123456", PBKDF2_DO_LEGADO)).isTrue();
        assertThat(hasher.matches("1234567", PBKDF2_DO_LEGADO)).isFalse();
        assertThat(hasher.matchesPreHashedOrRaw("123456", PBKDF2_DO_LEGADO, false)).isTrue();
        assertThat(hasher.matchesPreHashedOrRaw(hasher.sha256Hex("123456"), PBKDF2_DO_LEGADO, true)).isFalse();
    }

    @Test
    void gravaNoFormatoDoLegado() {
        String stored = hasher.hash("secret-pass");
        assertThat(PasswordHasher.isPbkdf2(stored)).isTrue();
        assertThat(stored).matches("PBKDF2\\$120000\\$[A-Za-z0-9_-]{22}\\$[A-Za-z0-9_-]{43}");
        assertThat(hasher.matches("secret-pass", stored)).isTrue();
        assertThat(hasher.matches("other", stored)).isFalse();
        assertThat(hasher.hash("secret-pass")).isNotEqualTo(stored);
    }

    @Test
    void aindaVerificaBcryptGravadoAntes() {
        String stored = new BCryptPasswordEncoder(4).encode("secret-pass");
        assertThat(PasswordHasher.isBcrypt(stored)).isTrue();
        assertThat(hasher.matches("secret-pass", stored)).isTrue();
        assertThat(hasher.matches("other", stored)).isFalse();
    }

    @Test
    void desktopDoHashesPlainPassword() {
        String stored = hasher.sha256Hex("123456");
        assertThat(hasher.matchesPreHashedOrRaw("123456", stored, false)).isTrue();
        assertThat(hasher.matchesPreHashedOrRaw(stored, stored, true)).isTrue();
        assertThat(hasher.matchesPreHashedOrRaw("123456", stored, true)).isFalse();
    }
}
