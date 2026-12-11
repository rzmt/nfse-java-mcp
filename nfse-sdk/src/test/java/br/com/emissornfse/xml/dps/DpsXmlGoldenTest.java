package br.com.emissornfse.xml.dps;

import br.com.emissornfse.api.EmitirNfseRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Trava o XML que o SDK gera hoje. Qualquer mudanca de bytes na DPS precisa ser proposital e vir com
 * a referencia regravada (ver {@link GoldenFile}).
 */
class DpsXmlGoldenTest {

    @Test
    void pessoaJuridicaComEndereco() {
        GoldenFile.assertMatches("dps-pj-com-endereco-v1.00.xml",
            new DpsXmlBuilder().build(DpsFixtures.pjComEndereco()));
    }

    @Test
    void pessoaFisicaSemEndereco() {
        GoldenFile.assertMatches("dps-cpf-sem-endereco-v1.01.xml",
            new DpsXmlBuilder().build(DpsFixtures.cpfSemEndereco()));
    }

    @Test
    void aPartirDoPayloadDeEmissao() {
        EmitirNfseRequest request = new EmitirNfseRequest(
            null,
            DpsFixtures.MUNICIPIO,
            "00001",
            15L,
            LocalDate.parse("2026-03-09"),
            new BigDecimal("120.00"),
            new EmitirNfseRequest.PrestadorRequest(DpsFixtures.CNPJ_PRESTADOR, null, null, "3133334444",
                "prestador@example.test", 2, null, 0),
            new EmitirNfseRequest.TomadorRequest(null, "11144477735", "FULANO DE TAL", "3106200", "30130000",
                "RUA EXEMPLO", "S/N", null, "CENTRO", null, "fulano@example.test"),
            new EmitirNfseRequest.ServicoRequest(null, "141001", null, "Lavagem a seco", null),
            new EmitirNfseRequest.TributacaoRequest(1, 1, 0, null)
        );

        Dps gerada = request.toDps(DpsFixtures.CNPJ_PRESTADOR);
        Dps.InfDps inf = gerada.infDps();
        Dps comDataFixa = new Dps(gerada.versao(), new Dps.InfDps(
            inf.id(), inf.tipoAmbiente(), DpsFixtures.EMISSAO, inf.versaoAplicativo(), inf.serie(), inf.numero(),
            inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(), inf.prestador(), inf.tomador(),
            inf.servico(), inf.valores()));

        GoldenFile.assertMatches("dps-payload-emissao-v1.00.xml", new DpsXmlBuilder().build(comDataFixa));
    }
}
