package VitaFortis.demo.v1.service;

import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

final class PoliticaSenha {
    private static final Set<String> COMUNS = carregarLista();
    private static final Set<String> PREVISIVEIS = Set.of("minhasenha123456", "senhavitafortis", "vitafortis123456",
            "vitafortissuplementos", "passwordpassword", "123456789012345", "1234567890123456");

    private PoliticaSenha() {}

    static void validar(String senha) {
        String normalizada = senha == null ? "" : Normalizer.normalize(senha, Normalizer.Form.NFC);
        int tamanho = normalizada.codePointCount(0, normalizada.length());
        if (tamanho < 15 || tamanho > 256) {
            throw new IllegalArgumentException("Use uma senha de 15 a 256 caracteres. Você pode usar uma frase com espaços.");
        }
        String inteira = normalizada.toLowerCase(Locale.ROOT);
        if (inteira.codePoints().distinct().limit(2).count() < 2 || PREVISIVEIS.contains(inteira)
                || COMUNS.contains(hash(inteira))) {
            throw new IllegalArgumentException("Essa senha é comum, previsível ou já apareceu em vazamentos. Escolha outra frase.");
        }
    }

    private static Set<String> carregarLista() {
        var recurso = new ClassPathResource("seguranca/senhas-comuns.sha256");
        try (var leitor = new BufferedReader(new InputStreamReader(recurso.getInputStream(), StandardCharsets.UTF_8))) {
            return leitor.lines().filter(linha -> !linha.isBlank() && !linha.startsWith("#"))
                    .collect(Collectors.toUnmodifiableSet());
        } catch (IOException erro) {
            throw new UncheckedIOException("Lista de senhas comuns indisponível.", erro);
        }
    }

    private static String hash(String senha) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(senha.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException erro) {
            throw new IllegalStateException(erro);
        }
    }
}
