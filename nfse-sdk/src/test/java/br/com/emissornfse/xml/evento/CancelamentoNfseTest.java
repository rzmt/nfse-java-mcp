package br.com.emissornfse.xml.evento;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.xml.XsdValidador;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Autor do cancelamento: os quatro primeiros casos vieram do PR #2. */
class CancelamentoNfseTest {

    private static final String CHAVE = "31129806211222333000181000000000000001234567890123";

    private static CancelamentoNfse cancelamento(String cpfCnpjAutor) {
        return new CancelamentoNfse(
            CHAVE,
            cpfCnpjAutor,
            OffsetDateTime.of(2026, 1, 15, 10, 0, 0, 0, ZoneOffset.ofHours(-3)),
            1,
            "1",
            "Cancelamento por erro na emissao",
            "1.0.0");
    }

    @Test
    void shouldAcceptAlphanumericCnpj() {
        CancelamentoNfse evento = cancelamento("12ABC34501DE35");

        assertEquals("12ABC34501DE35", evento.cpfCnpjAutor());
        assertTrue(evento.autorPessoaJuridica());
    }

    @Test
    void shouldNormalizeMaskAndCase() {
        assertEquals("12ABC34501DE35", cancelamento("12.abc.345/01de-35").cpfCnpjAutor());
    }

    @Test
    void shouldAcceptNumericCnpjAndCpf() {
        assertEquals("11222333000181", cancelamento("11.222.333/0001-81").cpfCnpjAutor());
        assertEquals("11144477735", cancelamento("111.444.777-35").cpfCnpjAutor());
    }

    @Test
    void shouldRejectDocumentWithWrongLength() {
        assertThrows(IllegalArgumentException.class, () -> cancelamento("123"));
    }

    // Chave e autor com o CNPJ alfanumerico (o autor com mascara e em minusculas): o pedido 1.02 segue o
    // esquema oficial, e o autor sai normalizado.
    @Test
    void pedidoDeCancelamentoComCnpjAlfanumericoSegueOEsquema102() {
        CancelamentoNfse cancelamento = new CancelamentoNfse(
            "31186012112ABC34501DE350000000000000000000001ABCD5", "12.abc.345/01de-35",
            OffsetDateTime.of(2026, 1, 15, 10, 0, 0, 0, ZoneOffset.ofHours(-3)), 1, "1",
            "Cancelamento por erro na emissao", "1.0.0");

        String xml = new PedidoRegistroEventoXmlBuilder().buildCancelamento(2, Leiaute.V1_02, cancelamento);

        assertTrue(xml.contains("<CNPJAutor>12ABC34501DE35</CNPJAutor>"), xml);
        assertEquals(List.of(),
            XsdValidador.validar(xml, XsdValidador.Documento.PEDIDO_REGISTRO_EVENTO, Leiaute.V1_02));
    }

    // Com 14 posicoes mas letras no DV, o tamanho bate e o formato nao: a mensagem diz o formato.
    @Test
    void recusaLetrasNoDigitoVerificadorComOFormatoNaMensagem() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
            () -> cancelamento("12ABC34501DEXX"));

        assertTrue(erro.getMessage().contains("12 letras ou digitos seguidos de 2 digitos verificadores"),
            erro.getMessage());
        assertTrue(erro.getMessage().contains("recebido: 14 posicoes"), erro.getMessage());
    }

    // No 1.01 a chave so tem digitos: a chave com letras para antes de assinar, com a causa, mesmo com o
    // autor numerico. No 1.02 a mesma chave segue o esquema.
    @Test
    void chaveComLetrasNoCancelamento101TemRecusaClara() {
        CancelamentoNfse cancelamento = comChave("31186012112abc34501de350000000000000000000001abcd5");

        PedidoRegistroEventoXmlException erro = assertThrows(PedidoRegistroEventoXmlException.class,
            () -> new PedidoRegistroEventoXmlBuilder().buildCancelamento(2, Leiaute.V1_01, cancelamento));

        assertTrue(erro.getMessage().contains("so existe no leiaute 1.02"), erro.getMessage());
        assertTrue(erro.getMessage().contains("--leiaute 1.02"), erro.getMessage());
        String xml102 = new PedidoRegistroEventoXmlBuilder().buildCancelamento(2, Leiaute.V1_02, cancelamento);
        assertTrue(xml102.contains("<chNFSe>31186012112ABC34501DE350000000000000000000001ABCD5</chNFSe>"), xml102);
        assertEquals(List.of(),
            XsdValidador.validar(xml102, XsdValidador.Documento.PEDIDO_REGISTRO_EVENTO, Leiaute.V1_02));
    }

    @Test
    void chaveComSimboloDizOCaractereEAPosicao() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
            () -> comChave(CHAVE.substring(0, 49) + "-"));

        assertEquals("Chave de acesso da NFS-e aceita so digitos e letras (recebido: '-' na posicao 50).",
            erro.getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> comChave(CHAVE.substring(1)))
            .getMessage().contains("deve ter 50 posicoes (recebido: 49)"));
    }

    @Test
    void chaveComLetraForaDoLugarERecusadaNo102() {
        CancelamentoNfse cancelamento = comChave("A" + CHAVE.substring(1));

        PedidoRegistroEventoXmlException erro = assertThrows(PedidoRegistroEventoXmlException.class,
            () -> new PedidoRegistroEventoXmlBuilder().buildCancelamento(2, Leiaute.V1_02, cancelamento));

        assertTrue(erro.getMessage().contains("fora do formato do leiaute 1.02"), erro.getMessage());
    }

    @Test
    void autorComCnpjAlfanumericoNo101CitaOLeiaute() {
        PedidoRegistroEventoXmlException erro = assertThrows(PedidoRegistroEventoXmlException.class,
            () -> new PedidoRegistroEventoXmlBuilder().buildCancelamento(2, Leiaute.V1_01, cancelamento("12ABC34501DE35")));

        assertTrue(erro.getMessage().endsWith("use o leiaute 1.02 (Leiaute.V1_02 no SDK, --leiaute 1.02 na CLI)."),
            erro.getMessage());
    }

    private static CancelamentoNfse comChave(String chave) {
        return new CancelamentoNfse(
            chave,
            "11.222.333/0001-81",
            OffsetDateTime.of(2026, 1, 15, 10, 0, 0, 0, ZoneOffset.ofHours(-3)),
            1,
            "1",
            "Cancelamento por erro na emissao",
            "1.0.0");
    }
}
