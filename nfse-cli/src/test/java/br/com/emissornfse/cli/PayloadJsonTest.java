package br.com.emissornfse.cli;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.api.EmitirNfseRequest;
import br.com.emissornfse.xml.XsdValidador;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsXmlBuilder;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Os exemplos de payload da documentacao viram DPS validas no esquema oficial. */
class PayloadJsonTest {
    // Mesma configuracao do mapeador da CLI.
    private static final ObjectMapper JSON = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private static final Path EXEMPLOS = Path.of("..", "docs", "exemplos");

    @Test
    void exemploBasicoNoLeiaute101() throws Exception {
        Dps dps = ler("emitir.request.json").toDps("11222333000181");

        assertEquals("1.00", dps.versao());
        assertValida(dps, Leiaute.V1_01);
    }

    @Test
    void exemploSemTomador() throws Exception {
        Dps dps = ler("emitir-sem-tomador.request.json").toDps("11222333000181");

        assertNull(dps.infDps().tomador());
        assertValida(dps, Leiaute.V1_01);
    }

    @Test
    void exemploComIbsCbsNoLeiaute102() throws Exception {
        Dps dps = ler("emitir-ibscbs.request.json").toDps("11222333000181");

        assertEquals(new Dps.IbsCbs(1, "050101", "000", "000001"), dps.infDps().ibsCbs());
        assertEquals("111019000", dps.infDps().servico().codigoNbs());
        assertValida(dps, Leiaute.V1_02);
    }

    // A CLI ignora propriedades desconhecidas: o teste confere que cada campo novo chegou a DPS.
    @Test
    void exemploDeLocacaoDeBensMoveis() throws Exception {
        Dps dps = ler("emitir-locacao-bens-moveis.request.json").toDps("11222333000181");

        assertEquals(List.of(new Dps.BemMovel("84713012", "Notebook", 1)), dps.infDps().ibsCbs().bensMoveis());
        assertEquals("010101", dps.infDps().ibsCbs().codigoIndicadorOperacao());
        assertEquals(4, dps.infDps().valores().tributacao().tributacaoIssqn());
        assertEquals(1, dps.infDps().prestador().regimeTributario().regimeApuracaoIbsCbsSimplesNacional());
        assertEquals("11", dps.infDps().servico().codigoAtividadeSimplesNacional());

        String xml = new DpsXmlBuilder().build(dps);
        assertTrue(xml.contains("<regApIBSCBSSN>1</regApIBSCBSSN>"), xml);
        assertTrue(xml.contains("<cAtvSN>11</cAtvSN>"), xml);
        // O esquema oficial de 08/12/2026 ainda nao tem os dois campos da Release 4 da NT 009.
        assertEquals(List.of(), XsdValidador.validar(
            xml.replace("<regApIBSCBSSN>1</regApIBSCBSSN>", "").replace("<cAtvSN>11</cAtvSN>", ""),
            XsdValidador.Documento.DPS, Leiaute.V1_02));
    }

    @Test
    void exemploDeSubstituicao() throws Exception {
        Dps dps = ler("emitir-substituicao.request.json").toDps("11222333000181");

        assertEquals("99", dps.infDps().substituicao().codigoMotivo());
        assertValida(dps, Leiaute.V1_01);
    }

    private static EmitirNfseRequest ler(String arquivo) throws Exception {
        return JSON.readValue(Files.readString(EXEMPLOS.resolve(arquivo)), EmitirNfseRequest.class);
    }

    private static void assertValida(Dps dps, Leiaute leiaute) {
        assertEquals(List.of(),
            XsdValidador.validar(new DpsXmlBuilder().build(dps), XsdValidador.Documento.DPS, leiaute));
    }
}
