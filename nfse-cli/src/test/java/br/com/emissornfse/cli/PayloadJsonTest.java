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
