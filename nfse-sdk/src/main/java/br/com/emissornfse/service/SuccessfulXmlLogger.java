package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Grava em disco a DPS assinada de cada emissao, para a CLI. O diretorio vem da propriedade de
 * sistema {@code nfse.xml.log.dir} ou, na falta dela, da variavel de ambiente
 * {@code NFSE_XML_SUCCESS_LOG_DIR} (padrao {@code nfse-success-xml}, na pasta atual).
 */
public final class SuccessfulXmlLogger {
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private SuccessfulXmlLogger() {
    }

    public static Optional<Path> saveIfSuccessful(String operation, NfseHttpResponse response, String signedXml) {
        if (!response.isSuccessful()) {
            return Optional.empty();
        }
        RespostaSefin resposta = RespostaSefin.de(response);
        String referencia = resposta.chaveAcesso() != null ? resposta.chaveAcesso()
            : resposta.idDps() != null ? resposta.idDps() : "sem-chave";
        return Optional.of(save(operation, referencia, signedXml));
    }

    /** Grava a DPS assinada com a referencia informada (chave de acesso ou Id da DPS). */
    public static Path save(String operation, String referencia, String signedXml) {
        try {
            Path directory = diretorio();
            Files.createDirectories(directory);
            String timestamp = FILE_TIMESTAMP.format(OffsetDateTime.now());
            Path path = directory.resolve(timestamp + "-" + sanitize(operation) + "-" + sanitize(referencia) + ".xml");
            Files.writeString(path, signedXml);
            return path;
        } catch (IOException exception) {
            throw new IllegalStateException("Nao foi possivel gravar o XML da DPS assinada.", exception);
        }
    }

    private static Path diretorio() {
        String propriedade = System.getProperty("nfse.xml.log.dir");
        if (propriedade != null && !propriedade.isBlank()) {
            return Path.of(propriedade);
        }
        return Path.of(envOr("NFSE_XML_SUCCESS_LOG_DIR", "nfse-success-xml"));
    }

    private static String sanitize(String value) {
        return value.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static String envOr(String name, String defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value;
    }
}
