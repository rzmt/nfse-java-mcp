package br.com.emissornfse.api;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.xml.XsdValidador;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsXmlBuilder;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tomador opcional, substituicao, IBSCBS e retencoes no payload de emissao. */
class EmitirNfseRequestGruposTest {
    private static final String CNPJ = "11222333000181";
    private static final String CHAVE = "31298062211222333000181000000000004226039876543210";

    private static EmitirNfseRequest.Builder base() {
        return EmitirNfseRequest.builder()
            .codigoMunicipio("3118601")
            .serie("1")
            .numero(10)
            .dataCompetencia(LocalDate.parse("2026-03-10"))
            .valorServico(new BigDecimal("89.90"))
            .prestador(new EmitirNfseRequest.PrestadorRequest(CNPJ, null, null, null, null, 3, 1, 0))
            .tomador(new EmitirNfseRequest.TomadorRequest(null, "11144477735", "FULANO DE TAL"))
            .servico(new EmitirNfseRequest.ServicoRequest(null, "150307", null, "Recarga de veiculo eletrico", "1.1101.90.00"))
            .tributacao(new EmitirNfseRequest.TributacaoRequest(1, 1, null, new BigDecimal("6.00")));
    }

    @Test
    void semTomadorGeraDpsSemOGrupoToma() {
        Dps dps = base().semTomador().build().toDps(CNPJ);

        assertNull(dps.infDps().tomador());
        assertEquals(List.of(), XsdValidador.validar(
            new DpsXmlBuilder().build(dps), XsdValidador.Documento.DPS, Leiaute.V1_01));
    }

    @Test
    void tomadorTodoEmBrancoValeComoSemTomador() {
        Dps dps = base().tomador(new EmitirNfseRequest.TomadorRequest("", " ", null)).build().toDps(CNPJ);

        assertNull(dps.infDps().tomador());
    }

    @Test
    void tomadorSemDocumentoOuSemNomeERecusado() {
        IllegalArgumentException semDocumento = assertThrows(IllegalArgumentException.class,
            () -> base().tomador(new EmitirNfseRequest.TomadorRequest(null, null, "FULANO")).build().toDps(CNPJ));
        IllegalArgumentException semNome = assertThrows(IllegalArgumentException.class,
            () -> base().tomador(new EmitirNfseRequest.TomadorRequest(null, "11144477735", null)).build().toDps(CNPJ));

        assertTrue(semDocumento.getMessage().contains("omita o grupo tomador"), semDocumento.getMessage());
        assertEquals("tomador.nome e obrigatorio.", semNome.getMessage());
    }

    @Test
    void nbsComPontosViraNoveDigitos() {
        assertEquals("111019000", base().build().toDps(CNPJ).infDps().servico().codigoNbs());
    }

    @Test
    void versaoSaiDoLeiauteQuandoOPayloadNaoInforma() {
        assertEquals("1.00", base().build().toDps(CNPJ).versao());
        assertEquals("1.00", base().build().toDps(CNPJ, Leiaute.V1_01).versao());
        assertEquals("1.02", base().build().toDps(CNPJ, Leiaute.V1_02).versao());
        assertEquals("1.01", base().versaoDps("1.01").build().toDps(CNPJ, Leiaute.V1_02).versao());
        assertEquals("1.02", base().leiaute(Leiaute.V1_02).build().toDps(CNPJ).versao());
    }

    @Test
    void ibsCbsNoLeiaute102SegueOEsquemaOficial() {
        Dps dps = base()
            .leiaute(Leiaute.V1_02)
            .ibsCbs(new EmitirNfseRequest.IbsCbsRequest(1, "050101", "000", "000001"))
            .build().toDps(CNPJ);

        assertEquals(new Dps.IbsCbs(1, "050101", "000", "000001"), dps.infDps().ibsCbs());
        assertEquals(List.of(), XsdValidador.validar(
            new DpsXmlBuilder().build(dps), XsdValidador.Documento.DPS, Leiaute.V1_02));
    }

    @Test
    void ibsCbsValidaOsCodigos() {
        assertEquals("ibsCbs.cst e obrigatorio.", erro(new EmitirNfseRequest.IbsCbsRequest(1, null, null, "000001")));
        assertTrue(erro(new EmitirNfseRequest.IbsCbsRequest(1, null, "0", "000001")).contains("3 digitos"));
        assertTrue(erro(new EmitirNfseRequest.IbsCbsRequest(1, "5", "000", "000001")).contains("6 digitos"));
        assertTrue(erro(new EmitirNfseRequest.IbsCbsRequest(2, null, "000", "000001")).contains("0 ou 1"));
    }

    private static String erro(EmitirNfseRequest.IbsCbsRequest ibsCbs) {
        return assertThrows(IllegalArgumentException.class,
            () -> base().leiaute(Leiaute.V1_02).ibsCbs(ibsCbs).build().toDps(CNPJ)).getMessage();
    }

    @Test
    void substituicaoNormalizaOCodigoEValidaAChaveEADescricao() {
        Dps dps = base().substituicao(
            new EmitirNfseRequest.SubstituicaoRequest(CHAVE, "5", "  Tomador rejeitou a nota original ")).build().toDps(CNPJ);

        assertEquals(new Dps.Substituicao(CHAVE, "05", "Tomador rejeitou a nota original"), dps.infDps().substituicao());
        assertEquals(List.of(), XsdValidador.validar(
            new DpsXmlBuilder().build(dps), XsdValidador.Documento.DPS, Leiaute.V1_01));

        assertTrue(erroSubstituicao("123", "99", null).contains("50 posicoes"));
        assertTrue(erroSubstituicao(CHAVE, "07", null).contains("invalido"));
        assertTrue(erroSubstituicao(CHAVE, "99", "curta").contains("15 a 255"));
        assertNull(base().substituicao(new EmitirNfseRequest.SubstituicaoRequest(CHAVE, "01", " ")).build()
            .toDps(CNPJ).infDps().substituicao().descricaoMotivo());
    }

    private static String erroSubstituicao(String chave, String codigo, String descricao) {
        return assertThrows(IllegalArgumentException.class, () -> base()
            .substituicao(new EmitirNfseRequest.SubstituicaoRequest(chave, codigo, descricao)).build().toDps(CNPJ))
            .getMessage();
    }

    @Test
    void retencoesFederaisVaoParaADps() {
        EmitirNfseRequest.TributacaoFederalRequest federal = new EmitirNfseRequest.TributacaoFederalRequest(
            new EmitirNfseRequest.PisCofinsRequest("01", new BigDecimal("89.90"), null, null, null, null, 0),
            null, new BigDecimal("1.35"), null);
        Dps dps = base().tributacao(new EmitirNfseRequest.TributacaoRequest(1, 1, null, new BigDecimal("6.00"), federal))
            .build().toDps(CNPJ);

        Dps.TributacaoFederal lida = dps.infDps().valores().tributacao().federal();
        assertEquals(0, lida.pisCofins().tipoRetencao());
        assertEquals(new BigDecimal("1.35"), lida.valorRetidoIrrf());
        assertEquals(List.of(), XsdValidador.validar(
            new DpsXmlBuilder().build(dps), XsdValidador.Documento.DPS, Leiaute.V1_01));

        EmitirNfseRequest.TributacaoFederalRequest invalida = new EmitirNfseRequest.TributacaoFederalRequest(
            new EmitirNfseRequest.PisCofinsRequest("01", null, null, null, null, null, 12), null, null, null);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> base()
            .tributacao(new EmitirNfseRequest.TributacaoRequest(1, 1, null, new BigDecimal("6.00"), invalida))
            .build().toDps(CNPJ)).getMessage().contains("entre 0 e 9"));
    }

    @Test
    void cnpjAlfanumericoDoPrestadorEntraNoId() {
        Dps dps = base().leiaute(Leiaute.V1_02)
            .prestador(new EmitirNfseRequest.PrestadorRequest("12.ABC.345/01DE-35", null, null, null, null, 3, 1, 0))
            .build().toDps(CNPJ);

        assertEquals("DPS3118601212ABC34501DE3500001000000000000010", dps.infDps().id());
    }
}
