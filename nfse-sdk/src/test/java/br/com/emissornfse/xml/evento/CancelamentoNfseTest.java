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
}
