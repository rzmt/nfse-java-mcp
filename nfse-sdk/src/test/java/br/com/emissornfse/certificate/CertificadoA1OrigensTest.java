package br.com.emissornfse.certificate;

import br.com.emissornfse.certificate.CertificadoA1Exception.Motivo;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CertificadoA1OrigensTest {
    private static final char[] SENHA = "senha-de-teste".toCharArray();

    @TempDir
    Path pasta;

    @Test
    void carregaDeBytesEDeStreamSemArquivoDeOrigem() throws Exception {
        byte[] pfx = pfx("CN=NFSE TESTE 12345678000195,O=Teste,C=BR");

        CertificadoA1 deBytes = CertificadoA1.fromBytes(pfx, SENHA);
        CertificadoA1 deStream = CertificadoA1.fromInputStream(new ByteArrayInputStream(pfx), SENHA);

        assertEquals("12345678000195", deBytes.cpfCnpj().orElseThrow());
        assertNull(deBytes.path());
        assertNotNull(deBytes.privateKey());
        assertEquals(deBytes.subject(), deStream.subject());
        assertNotNull(SSLContextFactory.create(deBytes));
    }

    @Test
    void naoAlteraOsBytesRecebidos() throws Exception {
        byte[] pfx = pfx("CN=NFSE TESTE 12345678000195,O=Teste,C=BR");
        byte[] copia = pfx.clone();

        CertificadoA1.fromBytes(pfx, SENHA);

        assertEquals(java.util.Arrays.toString(copia), java.util.Arrays.toString(pfx));
    }

    @Test
    void distingueSenhaErradaDeArquivoInvalidoEDeArquivoAusente() throws Exception {
        byte[] pfx = pfx("CN=NFSE TESTE 12345678000195,O=Teste,C=BR");
        Path arquivo = pasta.resolve("titular.p12");

        assertEquals(Motivo.SENHA_INCORRETA, assertThrows(CertificadoA1Exception.class,
            () -> CertificadoA1.fromBytes(pfx, "outra-senha".toCharArray())).motivo());
        assertEquals(Motivo.SENHA_INCORRETA, assertThrows(CertificadoA1Exception.class,
            () -> CertificadoA1.fromFile(arquivo, "outra-senha".toCharArray())).motivo());
        assertEquals(Motivo.ARQUIVO_INVALIDO, assertThrows(CertificadoA1Exception.class,
            () -> CertificadoA1.fromBytes("isto nao e um pfx".getBytes(), SENHA)).motivo());
        assertEquals(Motivo.ARQUIVO_NAO_ENCONTRADO, assertThrows(CertificadoA1Exception.class,
            () -> CertificadoA1.fromFile(pasta.resolve("nao-existe.p12"), SENHA)).motivo());
    }

    @Test
    void mensagemDeSenhaErradaNaoVazaASenha() throws Exception {
        byte[] pfx = pfx("CN=NFSE TESTE 12345678000195,O=Teste,C=BR");

        CertificadoA1Exception erro = assertThrows(CertificadoA1Exception.class,
            () -> CertificadoA1.fromBytes(pfx, "senha-errada".toCharArray()));

        assertEquals("Senha do certificado A1 incorreta.", erro.getMessage());
        assertFalse(erro.getMessage().contains("senha-errada"));
    }

    @Test
    void leODocumentoDoNomeComumNoPadraoIcpBrasil() throws Exception {
        // No ICP-Brasil o CNPJ do titular vem depois dos dois-pontos no CN; o OU costuma trazer o
        // CNPJ da autoridade de registro, que nao pode ser confundido com o do titular.
        CertificadoA1 certificado = CertificadoA1.fromBytes(
            pfx("CN=EMPRESA TESTE LTDA:11222333000181,OU=12345678000195,O=ICP-Brasil,C=BR"), SENHA);

        assertEquals("11222333000181", certificado.cpfCnpj().orElseThrow());
    }

    @Test
    void leCnpjAlfanumericoECpf() throws Exception {
        assertEquals("12ABC34501DE35", CertificadoA1.fromBytes(
            pfx("CN=EMPRESA NOVA LTDA:12ABC34501DE35,O=ICP-Brasil,C=BR"), SENHA).cpfCnpj().orElseThrow());
        assertEquals("11144477735", CertificadoA1.fromBytes(
            pfx("CN=FULANO DE TAL:11144477735,O=ICP-Brasil,C=BR"), SENHA).cpfCnpj().orElseThrow());
        assertEquals("12ABC34501DE35", CertificadoA1.fromBytes(
            pfx("CN=EMPRESA SEM DOIS PONTOS 12ABC34501DE35,O=Teste,C=BR"), SENHA).cpfCnpj().orElseThrow());
        assertFalse(CertificadoA1.fromBytes(pfx("CN=SEM DOCUMENTO,O=Teste,C=BR"), SENHA).cpfCnpj().isPresent());
    }

    @Test
    void acusaCertificadoForaDaValidade() throws Exception {
        Path vencido = pasta.resolve("vencido.p12");
        TestPkcs12Factory.createExpired(vencido, SENHA, "teste", "12345678000195");
        CertificadoA1 certificado = CertificadoA1.fromFile(vencido, SENHA);

        CertificadoA1Exception erro = assertThrows(CertificadoA1Exception.class,
            () -> certificado.exigirDentroDaValidade(Clock.systemUTC()));

        assertEquals(Motivo.FORA_DA_VALIDADE, erro.motivo());
        assertDoesNotThrow(() -> CertificadoA1.fromBytes(pfx("CN=NFSE TESTE 12345678000195,O=Teste,C=BR"), SENHA)
            .exigirDentroDaValidade(Clock.systemUTC()));
    }

    private byte[] pfx(String titular) throws Exception {
        Path arquivo = pasta.resolve("titular.p12");
        TestPkcs12Factory.createComTitular(arquivo, SENHA, "teste", titular);
        return Files.readAllBytes(arquivo);
    }
}
