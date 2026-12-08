package VitaFortis.demo.config;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

import java.text.Normalizer;
import java.util.Map;

/** NFC é aplicado somente no novo formato. Hashes BCrypt legados verificam a entrada original. */
final class EncoderSenha implements PasswordEncoder {
    private static final String FORMATO = "pbkdf2-sha256-v1";
    private final DelegatingPasswordEncoder encoder;

    EncoderSenha() {
        var pbkdf2 = new Pbkdf2PasswordEncoder("", 16, 600_000,
                Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
        encoder = new DelegatingPasswordEncoder(FORMATO, Map.of(FORMATO, pbkdf2));
        encoder.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());
    }

    @Override
    public String encode(CharSequence senha) {
        return encoder.encode(Normalizer.normalize(senha, Normalizer.Form.NFC));
    }

    @Override
    public boolean matches(CharSequence senha, String hash) {
        if (senha == null || hash == null) return false;
        return encoder.matches(hash.startsWith("{" + FORMATO + "}")
                ? Normalizer.normalize(senha, Normalizer.Form.NFC) : senha, hash);
    }
}
