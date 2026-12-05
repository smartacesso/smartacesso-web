package br.com.startjob.acesso.entrypoint.api.security.password;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Senhas no mesmo formato do legado (EncryptionUtils do ControleAcesso): grava PBKDF2
 * ({@code PBKDF2$iteracoes$sal$hash}, Base64 URL sem padding) e verifica PBKDF2, SHA-256 hex
 * (senhas antigas) e BCrypt (gravadas por versões anteriores deste projeto).
 *
 * <p>Gravar no formato do legado é o que permite trocar a senha aqui e entrar pelo legado, e
 * vice-versa, enquanto os dois rodam no mesmo MySQL. Upgrade automático fica desligado enquanto o
 * token desktop embute o hash armazenado.
 */
@Component
public class PasswordHasher {

    static final String PBKDF2_PREFIX = "PBKDF2$";
    static final int PBKDF2_ITERACOES = 120_000;
    private static final int SAL_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);

    public boolean matches(String rawPassword, String stored) {
        if (rawPassword == null || stored == null || stored.isBlank()) {
            return false;
        }
        if (isPbkdf2(stored)) {
            return matchesPbkdf2(rawPassword, stored);
        }
        if (isBcrypt(stored)) {
            return bcrypt.matches(rawPassword, stored);
        }
        return sha256Hex(rawPassword).equalsIgnoreCase(stored);
    }

    /**
     * {@code /login/do} envia senha em claro e o servidor aplica SHA-256.
     * {@code /login/interno} envia o hash SHA-256 já calculado (contrato legado).
     * Se o stored for BCrypt ou PBKDF2, só a senha em claro serve.
     */
    public boolean matchesPreHashedOrRaw(String presented, String stored, boolean presentedIsSha256) {
        if (presented == null || stored == null || stored.isBlank()) {
            return false;
        }
        if (isPbkdf2(stored)) {
            return !presentedIsSha256 && matchesPbkdf2(presented, stored);
        }
        if (isBcrypt(stored)) {
            return bcrypt.matches(presented, stored);
        }
        if (presentedIsSha256) {
            return presented.equalsIgnoreCase(stored);
        }
        return sha256Hex(presented).equalsIgnoreCase(stored);
    }

    /** Senha nova no formato PBKDF2 do legado. */
    public String hash(String rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("senha nula");
        }
        byte[] sal = new byte[SAL_BYTES];
        RANDOM.nextBytes(sal);
        byte[] hash = pbkdf2(rawPassword.toCharArray(), sal, PBKDF2_ITERACOES, HASH_BYTES);
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        return PBKDF2_PREFIX + PBKDF2_ITERACOES + "$" + b64.encodeToString(sal) + "$" + b64.encodeToString(hash);
    }

    public String sha256Hex(String value) {
        try {
            MessageDigest algorithm = MessageDigest.getInstance("SHA-256");
            byte[] digest = algorithm.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02X", 0xFF & b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    public static boolean isBcrypt(String stored) {
        return stored != null && (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$"));
    }

    public static boolean isPbkdf2(String stored) {
        return stored != null && stored.startsWith(PBKDF2_PREFIX);
    }

    private static boolean matchesPbkdf2(String raw, String stored) {
        String[] partes = stored.split("\\$");
        if (partes.length != 4) {
            return false;
        }
        try {
            int iteracoes = Integer.parseInt(partes[1]);
            byte[] sal = Base64.getUrlDecoder().decode(partes[2]);
            byte[] esperado = Base64.getUrlDecoder().decode(partes[3]);
            if (iteracoes <= 0 || sal.length == 0 || esperado.length == 0) {
                return false;
            }
            return MessageDigest.isEqual(esperado, pbkdf2(raw.toCharArray(), sal, iteracoes, esperado.length));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] pbkdf2(char[] senha, byte[] sal, int iteracoes, int bytes) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(senha, sal, iteracoes, bytes * 8)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 indisponível", e);
        }
    }
}
