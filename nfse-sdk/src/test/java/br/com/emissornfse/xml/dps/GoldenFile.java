package br.com.emissornfse.xml.dps;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Compara um XML gerado com o arquivo de referencia em {@code src/test/resources/golden}. Para
 * regravar as referencias de proposito, rode os testes com {@code -Dgolden.update=true}.
 */
public final class GoldenFile {
    private static final Path PASTA = Path.of("src", "test", "resources", "golden");

    private GoldenFile() {
    }

    public static void assertMatches(String nome, String atual) {
        Path arquivo = PASTA.resolve(nome);
        try {
            if (Boolean.getBoolean("golden.update")) {
                Files.createDirectories(PASTA);
                Files.writeString(arquivo, atual, StandardCharsets.UTF_8);
                return;
            }
            if (!Files.exists(arquivo)) {
                fail("Referencia ausente: " + arquivo + " (rode com -Dgolden.update=true para criar).");
            }
            assertEquals(Files.readString(arquivo, StandardCharsets.UTF_8), atual,
                "XML diferente da referencia " + nome);
        } catch (IOException exception) {
            throw new IllegalStateException("Nao foi possivel ler/gravar a referencia " + arquivo, exception);
        }
    }
}
