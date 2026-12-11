package br.com.emissornfse.certificate;

import br.com.emissornfse.Documentos;
import br.com.emissornfse.certificate.CertificadoA1Exception.Motivo;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;

/**
 * Certificado digital A1 (PKCS#12). Pode vir de um arquivo, de bytes guardados em banco ou cofre, ou
 * de um stream. A senha nao e retida: a chave privada fica so em memoria.
 *
 * <p>A instancia e imutavel e pode ser compartilhada entre threads. Carregue uma vez por emitente.
 */
public final class CertificadoA1 {
    // CNPJ numerico ou alfanumerico (12 posicoes + 2 digitos verificadores) ou CPF, isolados no texto.
    private static final Pattern CPF_CNPJ_PATTERN =
        Pattern.compile("(?<![A-Z0-9])([A-Z0-9]{12}[0-9]{2}|[0-9]{11})(?![A-Z0-9])");

    private final Path path;
    private final String alias;
    private final X509Certificate certificate;
    private final PrivateKey privateKey;
    private final KeyStore keyStore;

    private CertificadoA1(Path path, String alias, X509Certificate certificate, PrivateKey privateKey,
                          KeyStore keyStore) {
        this.path = path;
        this.alias = alias;
        this.certificate = certificate;
        this.privateKey = privateKey;
        this.keyStore = keyStore;
    }

    public static CertificadoA1 fromFile(Path path, char[] password) {
        Objects.requireNonNull(path, "path is required");
        Objects.requireNonNull(password, "password is required");

        byte[] conteudo;
        try {
            conteudo = Files.readAllBytes(path);
        } catch (NoSuchFileException exception) {
            throw new CertificadoA1Exception(Motivo.ARQUIVO_NAO_ENCONTRADO,
                "Certificado A1 nao encontrado: " + path, exception);
        } catch (IOException exception) {
            throw new CertificadoA1Exception(Motivo.ARQUIVO_ILEGIVEL,
                "Nao foi possivel ler o arquivo do certificado A1: " + path, exception);
        }
        try {
            return carregar(conteudo, password, path.toAbsolutePath().normalize());
        } finally {
            Arrays.fill(conteudo, (byte) 0);
        }
    }

    /** Carrega o certificado a partir do conteudo do .pfx/.p12, por exemplo guardado em banco. */
    public static CertificadoA1 fromBytes(byte[] pkcs12, char[] password) {
        Objects.requireNonNull(pkcs12, "pkcs12 is required");
        Objects.requireNonNull(password, "password is required");
        return carregar(pkcs12, password, null);
    }

    /** Carrega o certificado lendo o stream ate o fim. Quem chama fecha o stream. */
    public static CertificadoA1 fromInputStream(InputStream input, char[] password) {
        Objects.requireNonNull(input, "input is required");
        Objects.requireNonNull(password, "password is required");

        byte[] conteudo;
        try {
            conteudo = input.readAllBytes();
        } catch (IOException exception) {
            throw new CertificadoA1Exception(Motivo.ARQUIVO_ILEGIVEL,
                "Nao foi possivel ler o conteudo do certificado A1.", exception);
        }
        try {
            return carregar(conteudo, password, null);
        } finally {
            Arrays.fill(conteudo, (byte) 0);
        }
    }

    private static CertificadoA1 carregar(byte[] pkcs12, char[] password, Path origem) {
        char[] passwordCopy = password.clone();
        try {
            KeyStore source = KeyStore.getInstance("PKCS12");
            try (InputStream input = new ByteArrayInputStream(pkcs12)) {
                source.load(input, passwordCopy);
            } catch (IOException exception) {
                // O KeyStore sinaliza senha errada com uma IOException causada por UnrecoverableKeyException.
                if (exception.getCause() instanceof UnrecoverableKeyException) {
                    throw new CertificadoA1Exception(Motivo.SENHA_INCORRETA,
                        "Senha do certificado A1 incorreta.", exception);
                }
                throw new CertificadoA1Exception(Motivo.ARQUIVO_INVALIDO,
                    "O conteudo nao e um certificado A1 (PKCS#12) valido. Verifique o arquivo e a senha.", exception);
            }

            String alias = findPrivateKeyAlias(source, passwordCopy)
                .orElseThrow(() -> new CertificadoA1Exception(Motivo.SEM_CHAVE_PRIVADA,
                    "Certificado A1 nao contem chave privada."));

            Key key = source.getKey(alias, passwordCopy);
            if (!(key instanceof PrivateKey privateKey)) {
                throw new CertificadoA1Exception(Motivo.SEM_CHAVE_PRIVADA,
                    "Certificado A1 nao contem chave privada valida.");
            }

            Certificate[] chain = source.getCertificateChain(alias);
            if (chain == null || chain.length == 0 || !(chain[0] instanceof X509Certificate x509Certificate)) {
                throw new CertificadoA1Exception(Motivo.SEM_CHAVE_PRIVADA,
                    "Certificado A1 nao contem certificado X509 valido.");
            }

            KeyStore inMemory = KeyStore.getInstance("PKCS12");
            inMemory.load(null, null);
            inMemory.setKeyEntry(alias, privateKey, keyPassword(), chain);

            return new CertificadoA1(origem, alias, x509Certificate, privateKey, inMemory);
        } catch (CertificadoA1Exception exception) {
            throw exception;
        } catch (UnrecoverableKeyException exception) {
            throw new CertificadoA1Exception(Motivo.SENHA_INCORRETA,
                "Senha do certificado A1 incorreta.", exception);
        } catch (Exception exception) {
            throw new CertificadoA1Exception(Motivo.OUTRO,
                "Nao foi possivel carregar o certificado A1. Verifique o arquivo e a senha.",
                exception
            );
        } finally {
            Arrays.fill(passwordCopy, '\0');
        }
    }

    /** Arquivo de origem, ou {@code null} quando o certificado veio de bytes ou de um stream. */
    public Path path() {
        return path;
    }

    public String alias() {
        return alias;
    }

    public String subject() {
        return certificate.getSubjectX500Principal().getName();
    }

    public String issuer() {
        return certificate.getIssuerX500Principal().getName();
    }

    public Instant validFrom() {
        return certificate.getNotBefore().toInstant();
    }

    public Instant validUntil() {
        return certificate.getNotAfter().toInstant();
    }

    public boolean isExpired(Clock clock) {
        Instant now = clock.instant();
        return now.isBefore(validFrom()) || now.isAfter(validUntil());
    }

    /** Lanca {@link CertificadoA1Exception} com motivo {@code FORA_DA_VALIDADE} se o certificado nao vale agora. */
    public void exigirDentroDaValidade(Clock clock) {
        if (isExpired(clock)) {
            throw new CertificadoA1Exception(Motivo.FORA_DA_VALIDADE,
                "Certificado A1 fora da validade (valido de " + validFrom() + " a " + validUntil() + ").");
        }
    }

    /**
     * CPF ou CNPJ do titular, sem mascara. No padrao ICP-Brasil ele vem depois dos dois-pontos no
     * nome comum (CN) do certificado; se nao vier assim, procura no restante do titular.
     */
    public Optional<String> cpfCnpj() {
        Optional<String> doNomeComum = nomeComum()
            .filter(nome -> nome.contains(":"))
            .map(nome -> Documentos.normalizar(nome.substring(nome.lastIndexOf(':') + 1)))
            .filter(documento -> Documentos.ehCpf(documento) || Documentos.ehCnpj(documento));
        if (doNomeComum.isPresent()) {
            return doNomeComum;
        }
        Matcher matcher = CPF_CNPJ_PATTERN.matcher(subject().toUpperCase(Locale.ROOT));
        if (matcher.find()) {
            return Optional.of(matcher.group(1));
        }
        return Optional.empty();
    }

    private Optional<String> nomeComum() {
        try {
            for (Rdn rdn : new LdapName(subject()).getRdns()) {
                if ("CN".equalsIgnoreCase(rdn.getType()) && rdn.getValue() != null) {
                    return Optional.of(rdn.getValue().toString());
                }
            }
        } catch (Exception exception) {
            // titular fora do formato esperado: cai na busca pelo texto inteiro
        }
        return Optional.empty();
    }

    public X509Certificate certificate() {
        return certificate;
    }

    /** Chave privada, extraida uma vez na carga; pode ser usada por varias threads ao mesmo tempo. */
    public PrivateKey privateKey() {
        return privateKey;
    }

    KeyStore keyStore() {
        return keyStore;
    }

    static char[] keyPassword() {
        return new char[0];
    }

    private static Optional<String> findPrivateKeyAlias(KeyStore keyStore, char[] password) throws Exception {
        Enumeration<String> aliases = keyStore.aliases();
        while (aliases.hasMoreElements()) {
            String candidate = aliases.nextElement();
            if (keyStore.isKeyEntry(candidate) && keyStore.getKey(candidate, password) instanceof PrivateKey) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }
}
