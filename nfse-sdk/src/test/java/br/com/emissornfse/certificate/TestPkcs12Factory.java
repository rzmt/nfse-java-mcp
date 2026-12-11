package br.com.emissornfse.certificate;

import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

public final class TestPkcs12Factory {

    private TestPkcs12Factory() {
    }

    public static void create(Path path, char[] password, String alias, String cnpj) throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        create(path, password, alias, cnpj,
            Date.from(now.minus(1, ChronoUnit.DAYS)),
            Date.from(now.plus(365, ChronoUnit.DAYS)));
    }

    /** Cria um PKCS12 ja expirado (notAfter no passado), para testar bloqueios de validade. */
    public static void createExpired(Path path, char[] password, String alias, String cnpj) throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        create(path, password, alias, cnpj,
            Date.from(now.minus(30, ChronoUnit.DAYS)),
            Date.from(now.minus(1, ChronoUnit.DAYS)));
    }

    public static void create(Path path, char[] password, String alias, String cnpj,
                              Date notBefore, Date notAfter) throws Exception {
        createComTitular(path, password, alias, "CN=NFSE TESTE " + cnpj + ",O=NFSE Nacional Kit,C=BR",
            notBefore, notAfter);
    }

    /** Cria um PKCS12 valido por um ano com o titular (DN) informado, como nos certificados ICP-Brasil. */
    public static void createComTitular(Path path, char[] password, String alias, String titular) throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        createComTitular(path, password, alias, titular,
            Date.from(now.minus(1, ChronoUnit.DAYS)),
            Date.from(now.plus(365, ChronoUnit.DAYS)));
    }

    public static void createComTitular(Path path, char[] password, String alias, String titular,
                                        Date notBefore, Date notAfter) throws Exception {
        ensureBouncyCastleProvider();

        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048, new SecureRandom());
        KeyPair keyPair = keyPairGenerator.generateKeyPair();

        X500Name subject = new X500Name(titular);
        BigInteger serial = new BigInteger(160, new SecureRandom()).abs();

        X509v3CertificateBuilder certificateBuilder = new JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.getPublic()
        );
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .build(keyPair.getPrivate());
        X509Certificate certificate = new JcaX509CertificateConverter()
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .getCertificate(certificateBuilder.build(signer));

        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        keyStore.load(null, null);
        keyStore.setKeyEntry(alias, keyPair.getPrivate(), password, new Certificate[] {certificate});

        try (OutputStream output = Files.newOutputStream(path)) {
            keyStore.store(output, password);
        }
    }

    private static void ensureBouncyCastleProvider() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }
}
