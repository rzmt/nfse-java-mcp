package br.com.emissornfse.xml.dps;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.certificate.TestPkcs12Factory;
import br.com.emissornfse.xml.XmlSigner;
import br.com.emissornfse.xml.XsdValidador;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cada grupo novo da DPS, gerado e conferido contra o esquema XSD oficial do leiaute correspondente. */
class DpsLeiautesTest {
    private static final Dps.Substituicao SUBSTITUICAO =
        new Dps.Substituicao(DpsFixtures.CHAVE_NFSE, "99", "Valor do servico informado errado");
    private static final Dps.TributacaoFederal RETENCOES = new Dps.TributacaoFederal(
        new Dps.PisCofins("01", new BigDecimal("250.00"), new BigDecimal("0.65"), new BigDecimal("3.00"),
            new BigDecimal("1.63"), new BigDecimal("7.50"), 4),
        null, new BigDecimal("3.75"), new BigDecimal("2.50"));

    private final DpsXmlBuilder builder = new DpsXmlBuilder();

    @Test
    void leiaute102ComIbsCbsSegueOEsquemaOficial() {
        String xml = builder.build(DpsFixtures.leiaute102ComIbsCbs());

        assertValido(xml, Leiaute.V1_02);
        assertTrue(xml.contains("<tpEmit>1</tpEmit><finNFSe>0</finNFSe><cLocEmi>"), xml);
        assertTrue(xml.contains("</toma><indDest>0</indDest><serv>"), xml);
        assertTrue(xml.contains("<IBSCBS><indFinal>1</indFinal><cIndOp>050101</cIndOp><valores><trib>"
            + "<CST>000</CST><cClassTrib>000001</cClassTrib></trib></valores></IBSCBS>"), xml);
        GoldenFile.assertMatches("dps-ibscbs-v1.02.xml", xml);
    }

    @Test
    void dpsDoLeiaute102NaoPassaNoEsquema101ENemOContrario() {
        assertFalse(XsdValidador.validar(builder.build(DpsFixtures.leiaute102ComIbsCbs()),
            XsdValidador.Documento.DPS, Leiaute.V1_01).isEmpty());
        assertFalse(XsdValidador.validar(builder.build(DpsFixtures.cpfSemEndereco()),
            XsdValidador.Documento.DPS, Leiaute.V1_02).isEmpty());
    }

    @Test
    void leiaute102AssinadoSegueOEsquemaOficial(@TempDir Path pasta) throws Exception {
        Path pfx = pasta.resolve("teste.p12");
        char[] senha = "senha-de-teste".toCharArray();
        TestPkcs12Factory.create(pfx, senha, "teste", DpsFixtures.CNPJ_PRESTADOR);

        String assinada = XmlSigner.signInfDps(
            builder.build(DpsFixtures.leiaute102ComIbsCbs()), CertificadoA1.fromFile(pfx, senha));

        assertValido(assinada, Leiaute.V1_02);
    }

    @Test
    void ibsCbsSemIndicadoresOpcionaisSegueOEsquema() {
        Dps dps = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> DpsFixtures.comIbsCbs(inf, new Dps.IbsCbs(null, null, "000", "000001")));

        String xml = builder.build(dps);

        assertValido(xml, Leiaute.V1_02);
        assertTrue(xml.contains("<IBSCBS><valores><trib><CST>000</CST>"), xml);
    }

    @Test
    void leiaute102SemIbsCbsSegueOEsquema() {
        Dps dps = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(), inf -> DpsFixtures.comIbsCbs(inf, null));

        assertValido(builder.build(dps), Leiaute.V1_02);
    }

    @Test
    void notaSemTomadorSegueOEsquemaNosDoisLeiautes() {
        String xml101 = builder.build(DpsFixtures.com(DpsFixtures.cpfSemEndereco(), inf -> inf.withTomador(null)));
        String xml102 = builder.build(DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(), inf -> inf.withTomador(null)));

        assertFalse(xml101.contains("<toma>"), xml101);
        assertValido(xml101, Leiaute.V1_01);
        assertTrue(xml102.contains("</prest><indDest>0</indDest><serv>"), xml102);
        assertValido(xml102, Leiaute.V1_02);
        GoldenFile.assertMatches("dps-sem-tomador-v1.01.xml", xml101);
    }

    @Test
    void substituicaoSegueOEsquemaNosDoisLeiautes() {
        String xml101 = builder.build(DpsFixtures.com(DpsFixtures.pjComEndereco(),
            inf -> DpsFixtures.comSubstituicao(inf, SUBSTITUICAO)));
        String xml102 = builder.build(DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> DpsFixtures.comSubstituicao(inf, SUBSTITUICAO)));

        assertTrue(xml101.contains("<cLocEmi>3129806</cLocEmi><subst><chSubstda>" + DpsFixtures.CHAVE_NFSE
            + "</chSubstda><cMotivo>99</cMotivo><xMotivo>Valor do servico informado errado</xMotivo></subst><prest>"),
            xml101);
        assertValido(xml101, Leiaute.V1_01);
        assertValido(xml102, Leiaute.V1_02);
        GoldenFile.assertMatches("dps-substituicao-v1.00.xml", xml101);
    }

    @Test
    void retencoesFederaisSeguemOEsquemaNosDoisLeiautes() {
        Dps.Tributacao comRetencoes = new Dps.Tributacao(1, 2, 0, null, RETENCOES);
        String xml101 = builder.build(DpsFixtures.com(DpsFixtures.pjComEndereco(),
            inf -> DpsFixtures.comValores(inf, new Dps.Valores(new BigDecimal("250.00"), comRetencoes))));
        Dps.Tributacao simples = new Dps.Tributacao(1, 2, null, new BigDecimal("6.00"), RETENCOES);
        String xml102 = builder.build(DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> DpsFixtures.comValores(inf, new Dps.Valores(new BigDecimal("250.00"), simples))));

        assertTrue(xml101.contains("</tribMun><tribFed><piscofins><CST>01</CST><vBCPisCofins>250.00</vBCPisCofins>"
            + "<pAliqPis>0.65</pAliqPis><pAliqCofins>3.00</pAliqCofins><vPis>1.63</vPis><vCofins>7.50</vCofins>"
            + "<tpRetPisCofins>4</tpRetPisCofins></piscofins><vRetIRRF>3.75</vRetIRRF><vRetCSLL>2.50</vRetCSLL>"
            + "</tribFed><totTrib>"), xml101);
        assertValido(xml101, Leiaute.V1_01);
        assertValido(xml102, Leiaute.V1_02);
    }

    @Test
    void cnpjAlfanumericoSoNoLeiaute102() {
        Dps dps102 = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> DpsFixtures.comPrestador(inf, DpsFixtures.CNPJ_ALFANUMERICO));
        Dps dps101 = DpsFixtures.com(DpsFixtures.cpfSemEndereco(),
            inf -> DpsFixtures.comPrestador(inf, DpsFixtures.CNPJ_ALFANUMERICO));

        String xml = builder.build(dps102);

        assertTrue(xml.contains("Id=\"DPS3118601212ABC34501DE3500001000000000000101\""), xml);
        assertTrue(xml.contains("<prest><CNPJ>12ABC34501DE35</CNPJ>"), xml);
        assertValido(xml, Leiaute.V1_02);
        DpsXmlException recusa = assertThrows(DpsXmlException.class, () -> builder.build(dps101));
        assertTrue(recusa.getMessage().contains("leiaute 1.02"), recusa.getMessage());
    }

    @Test
    void ibsCbsNoLeiaute101ERecusadoComMensagemClara() {
        Dps dps = DpsFixtures.com(DpsFixtures.cpfSemEndereco(),
            inf -> DpsFixtures.comIbsCbs(inf, new Dps.IbsCbs(1, null, "000", "000001")));

        DpsXmlException recusa = assertThrows(DpsXmlException.class, () -> builder.build(dps));

        assertTrue(recusa.getMessage().contains("IBSCBS"), recusa.getMessage());
    }

    @Test
    void leitorRecuperaOsGruposNovos() {
        Dps.Tributacao simples = new Dps.Tributacao(1, 2, null, new BigDecimal("6.00"), RETENCOES);
        Dps original = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(), inf -> DpsFixtures.comSubstituicao(
            DpsFixtures.comValores(inf, new Dps.Valores(new BigDecimal("250.00"), simples)), SUBSTITUICAO));

        Dps lida = DpsXmlReader.read(builder.build(original));

        assertEquals(Leiaute.V1_02, lida.leiaute());
        assertEquals(original.infDps().ibsCbs(), lida.infDps().ibsCbs());
        assertEquals(SUBSTITUICAO, lida.infDps().substituicao());
        assertEquals(RETENCOES, lida.infDps().valores().tributacao().federal());
        assertEquals(builder.build(original), builder.build(lida));
    }

    @Test
    void reemissaoHerdaIbsCbsMasNuncaASubstituicao() {
        Dps exemplo = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> DpsFixtures.comSubstituicao(inf, SUBSTITUICAO));

        Dps nova = DpsReemissao.reemitir(exemplo,
            new DpsReemissao.Overrides(102L, null, null, null, new BigDecimal("50.00"), null, null));

        assertEquals(exemplo.infDps().ibsCbs(), nova.infDps().ibsCbs());
        assertEquals(null, nova.infDps().substituicao());
        assertValido(builder.build(nova), Leiaute.V1_02);
    }

    @Test
    void reemissaoRecusaValorNovoQuandoOExemploTemTributosEmReais() {
        Dps.Tributacao comRetencoes = new Dps.Tributacao(1, 2, 0, null, RETENCOES);
        Dps exemplo = DpsFixtures.com(DpsFixtures.pjComEndereco(),
            inf -> DpsFixtures.comValores(inf, new Dps.Valores(new BigDecimal("250.00"), comRetencoes)));

        DpsXmlException recusa = assertThrows(DpsXmlException.class, () -> DpsReemissao.reemitir(exemplo,
            new DpsReemissao.Overrides(43L, null, null, null, new BigDecimal("300.00"), null, null)));

        assertTrue(recusa.getMessage().contains("tributos federais"), recusa.getMessage());
        // Sem trocar o valor, a reemissao segue normalmente.
        DpsReemissao.reemitir(exemplo, new DpsReemissao.Overrides(43L, null, null, null, null, null, null));
    }

    private static void assertValido(String xml, Leiaute leiaute) {
        assertEquals(List.of(), XsdValidador.validar(xml, XsdValidador.Documento.DPS, leiaute), xml);
    }
}
