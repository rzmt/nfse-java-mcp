package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.xml.XmlPayloadCodec;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Os formatos de corpo seguem os campos das respostas reais da Sefin, com valores ficticios. */
class RespostaSefinTest {
    private static final String CHAVE = "31298062211222333000181000000000004226039876543210";
    private static final String XML_NOTA = "<NFSe><infNFSe Id=\"NFS" + CHAVE + "\"/></NFSe>";

    @Test
    void emissaoAutorizada() {
        RespostaSefin resposta = RespostaSefin.de(resposta(201, """
            {"tipoAmbiente":1,"versaoAplicativo":"SefinNacional_1.5.0","dataHoraProcessamento":"2026-03-10T14:30:05.1234567-03:00",
             "idDps":"DPS312980621122233300018100001000000000000042","chaveAcesso":"%s","nfseXmlGZipB64":"%s","alertas":null}
            """.formatted(CHAVE, XmlPayloadCodec.gzipBase64(XML_NOTA))));

        assertTrue(resposta.autorizada());
        assertEquals(CHAVE, resposta.chaveAcesso());
        assertEquals(XML_NOTA, resposta.nfseXml());
        assertEquals("DPS312980621122233300018100001000000000000042", resposta.idDps());
        assertEquals(OffsetDateTime.parse("2026-03-10T14:30:05.1234567-03:00"), resposta.dataHoraProcessamento());
        assertEquals(List.of(), resposta.erros());
        assertEquals(List.of(), resposta.alertas());
    }

    @Test
    void rejeicaoComCodigoDescricaoEComplemento() {
        RespostaSefin resposta = RespostaSefin.de(resposta(400, """
            {"tipoAmbiente":2,"dataHoraProcessamento":"2026-03-10T17:30:05Z","idDPS":"DPS1",
             "erros":[{"Codigo":"E0206","Descricao":"CPF do tomador invalido","Complemento":"toma/CPF"},
                      {"codigo":"E0233","descricao":"Nome do tomador obrigatorio"}]}
            """));

        assertFalse(resposta.autorizada());
        assertEquals("DPS1", resposta.idDps());
        assertEquals(List.of(
            new Rejeicao("E0206", "CPF do tomador invalido", "toma/CPF"),
            new Rejeicao("E0233", "Nome do tomador obrigatorio", null)), resposta.erros());
        assertTrue(resposta.temErro("E0233"));
        assertFalse(resposta.erroUnico("E0206"));
        assertEquals("E0206: CPF do tomador invalido (toma/CPF)", resposta.erros().get(0).toString());
    }

    @Test
    void erroUnicoEmObjetoComoNaConsultaDeDps() {
        RespostaSefin resposta = RespostaSefin.de(resposta(404, "{\"erro\":{\"codigo\":\"E2404\",\"descricao\":\"NFS-e nao encontrada\"}}"));

        assertTrue(resposta.erroUnico("E2404"));
        assertNull(resposta.chaveAcesso());
    }

    @Test
    void alertasAcompanhamAAutorizacao() {
        RespostaSefin resposta = RespostaSefin.de(resposta(201,
            "{\"chaveAcesso\":\"" + CHAVE + "\",\"alertas\":[{\"Codigo\":\"A0001\",\"Descricao\":\"Aviso\"}]}"));

        assertTrue(resposta.autorizada());
        assertEquals(List.of(new Rejeicao("A0001", "Aviso", null)), resposta.alertas());
        assertNull(resposta.nfseXml());
    }

    @Test
    void corpoQueNaoEJsonNaoQuebra() {
        RespostaSefin html = RespostaSefin.de(resposta(502, "<html>Bad Gateway</html>"));
        RespostaSefin vazio = RespostaSefin.de(resposta(503, ""));
        RespostaSefin nulo = RespostaSefin.de(resposta(200, null));

        assertFalse(html.autorizada());
        assertEquals(List.of(), html.erros());
        assertEquals("<html>Bad Gateway</html>", html.corpo());
        assertFalse(vazio.autorizada());
        assertFalse(nulo.autorizada(), "sucesso HTTP sem chave de acesso nao e autorizacao");
    }

    @Test
    void xmlCorrompidoEDataInvalidaViramNulo() {
        RespostaSefin resposta = RespostaSefin.de(resposta(200,
            "{\"chaveAcesso\":\"" + CHAVE + "\",\"nfseXmlGZipB64\":\"nao-e-gzip\",\"dataHoraProcessamento\":\"ontem\"}"));

        assertTrue(resposta.autorizada());
        assertNull(resposta.nfseXml());
        assertNull(resposta.dataHoraProcessamento());
    }

    private static NfseHttpResponse resposta(int status, String corpo) {
        return new NfseHttpResponse(status, corpo, Map.of());
    }
}
