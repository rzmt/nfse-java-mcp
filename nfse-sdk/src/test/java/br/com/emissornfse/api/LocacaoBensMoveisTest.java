package br.com.emissornfse.api;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.xml.XsdValidador;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsReemissao;
import br.com.emissornfse.xml.dps.DpsXmlBuilder;
import br.com.emissornfse.xml.dps.DpsXmlException;
import br.com.emissornfse.xml.dps.DpsXmlReader;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Codigo 99.04.01 (locacao de bens moveis, NT 009) e os campos do Simples que a Release 4 traz
 * ({@code regApIBSCBSSN} e {@code cAtvSN}). Dados ficticios.
 */
class LocacaoBensMoveisTest {
    private static final String CNPJ = "11222333000181";
    private static final List<EmitirNfseRequest.BemMovelRequest> BENS = List.of(
        new EmitirNfseRequest.BemMovelRequest("8471.30.12", " Notebook ", 2),
        new EmitirNfseRequest.BemMovelRequest("84713012", "Notebook reserva", 1));

    private static EmitirNfseRequest.Builder locacao() {
        return EmitirNfseRequest.builder()
            .leiaute(Leiaute.V1_02)
            .codigoMunicipio("3118601")
            .serie("1")
            .numero(20)
            .dataCompetencia(LocalDate.parse("2026-12-17"))
            .valorServico(new BigDecimal("150.00"))
            .prestador(new EmitirNfseRequest.PrestadorRequest(CNPJ, null, null, null, null, 3, 1, 0))
            .tomador(new EmitirNfseRequest.TomadorRequest(null, "11144477735", "FULANO DE TAL"))
            .servico(new EmitirNfseRequest.ServicoRequest(null, "990401", null, "Locacao de equipamento", "1.1101.90.00"))
            .tributacao(new EmitirNfseRequest.TributacaoRequest(null, 1, null, new BigDecimal("6.00")))
            .ibsCbs(new EmitirNfseRequest.IbsCbsRequest(1, "010101", "000", "000001", BENS));
    }

    @Test
    void locacaoGeraOGrupoBensMoveisValidoNoEsquemaOficial() {
        Dps dps = locacao().build().toDps(CNPJ);
        String xml = new DpsXmlBuilder().build(dps);

        assertEquals(List.of(
                new Dps.BemMovel("84713012", "Notebook", 2),
                new Dps.BemMovel("84713012", "Notebook reserva", 1)),
            dps.infDps().ibsCbs().bensMoveis());
        assertEquals(List.of(), XsdValidador.validar(xml, XsdValidador.Documento.DPS, Leiaute.V1_02));
        assertEquals(List.of("indFinal", "cIndOp", "bensMoveis", "bensMoveis", "valores"),
            filhos(xml, "IBSCBS"));
        assertEquals(List.of("cNCMBemMovel", "xNCMBemMovel", "qtdNCMBemMovel"), filhos(xml, "bensMoveis"));
        assertTrue(xml.contains("<bensMoveis><cNCMBemMovel>84713012</cNCMBemMovel>"
            + "<xNCMBemMovel>Notebook</xNCMBemMovel><qtdNCMBemMovel>2</qtdNCMBemMovel></bensMoveis>"), xml);
    }

    @Test
    void codigo99SaiComNaoIncidenciaDoIssqn() {
        Dps dps = locacao().build().toDps(CNPJ);

        assertEquals(4, dps.infDps().valores().tributacao().tributacaoIssqn());
        assertEquals(1, dps.infDps().valores().tributacao().tipoRetencaoIssqn());
        assertEquals(4, locacao()
            .tributacao(new EmitirNfseRequest.TributacaoRequest(4, 1, null, new BigDecimal("6.00")))
            .build().toDps(CNPJ).infDps().valores().tributacao().tributacaoIssqn());

        String erro = assertThrows(IllegalArgumentException.class, () -> locacao()
            .tributacao(new EmitirNfseRequest.TributacaoRequest(1, 1, null, new BigDecimal("6.00")))
            .build().toDps(CNPJ)).getMessage();
        assertTrue(erro.contains("deve ser 4") && erro.contains("E0532"), erro);
    }

    @Test
    void foraDosCodigos99OIssqnContinuaTributavelPorPadrao() {
        Dps dps = locacao()
            .servico(new EmitirNfseRequest.ServicoRequest(null, "150307", null, "Recarga", "1.1101.90.00"))
            .ibsCbs(new EmitirNfseRequest.IbsCbsRequest(1, "050101", "000", "000001"))
            .build().toDps(CNPJ);

        assertEquals(1, dps.infDps().valores().tributacao().tributacaoIssqn());
    }

    @Test
    void bensMoveisValidaCadaCampo() {
        assertTrue(erroBem(new EmitirNfseRequest.BemMovelRequest("8471301", "Notebook", 1)).contains("8 digitos"));
        assertTrue(erroBem(new EmitirNfseRequest.BemMovelRequest("8471A3012", "Notebook", 1)).contains("8 digitos"));
        assertTrue(erroBem(new EmitirNfseRequest.BemMovelRequest("NCM-DO-BEM", "Notebook", 1)).contains("8 digitos"));
        assertEquals("ibsCbs.bensMoveis[0].ncm e obrigatorio.",
            erroBem(new EmitirNfseRequest.BemMovelRequest(" ", "Notebook", 1)));
        assertEquals("ibsCbs.bensMoveis[0].descricao e obrigatorio.",
            erroBem(new EmitirNfseRequest.BemMovelRequest("84713012", "", 1)));
        assertTrue(erroBem(new EmitirNfseRequest.BemMovelRequest("84713012", "x".repeat(151), 1)).contains("150"));
        assertEquals("ibsCbs.bensMoveis[0].quantidade e obrigatorio.",
            erroBem(new EmitirNfseRequest.BemMovelRequest("84713012", "Notebook", null)));
        assertTrue(erroBem(new EmitirNfseRequest.BemMovelRequest("84713012", "Notebook", 0)).contains("entre 1 e 999"));
        assertTrue(erroBem(new EmitirNfseRequest.BemMovelRequest("84713012", "Notebook", 1000)).contains("entre 1 e 999"));

        List<EmitirNfseRequest.BemMovelRequest> demais = Collections.nCopies(1001, BENS.get(1));
        assertTrue(erroBens(demais).contains("ate 1000"));
    }

    private static String erroBem(EmitirNfseRequest.BemMovelRequest bem) {
        return erroBens(List.of(bem));
    }

    private static String erroBens(List<EmitirNfseRequest.BemMovelRequest> bens) {
        return assertThrows(IllegalArgumentException.class, () -> locacao()
            .ibsCbs(new EmitirNfseRequest.IbsCbsRequest(1, "010101", "000", "000001", bens))
            .build().toDps(CNPJ)).getMessage();
    }

    @Test
    void bensMoveisSoNoCodigo990401() {
        Dps semBens = locacao().ibsCbs(new EmitirNfseRequest.IbsCbsRequest(1, "010101", "000", "000001"))
            .build().toDps(CNPJ);
        Dps semIbsCbs = locacao().ibsCbs(null).build().toDps(CNPJ);
        Dps outroCodigo = locacao()
            .servico(new EmitirNfseRequest.ServicoRequest(null, "150307", null, "Recarga", "1.1101.90.00"))
            .build().toDps(CNPJ);

        assertTrue(erroXml(semBens).contains("E0963"));
        assertTrue(erroXml(semIbsCbs).contains("E0963"));
        assertTrue(erroXml(outroCodigo).contains("E0967"));
    }

    private static String erroXml(Dps dps) {
        return assertThrows(DpsXmlException.class, () -> new DpsXmlBuilder().build(dps)).getMessage();
    }

    @Test
    void camposDoSimplesDaRelease4SaemNaPosicaoDoAnexoVI() {
        Dps dps = comCamposDoSimples("11").build().toDps(CNPJ);
        String xml = new DpsXmlBuilder().build(dps);

        assertEquals(1, dps.infDps().prestador().regimeTributario().regimeApuracaoIbsCbsSimplesNacional());
        assertEquals("11", dps.infDps().servico().codigoAtividadeSimplesNacional());
        assertEquals(List.of("opSimpNac", "regApTribSN", "regApIBSCBSSN", "regEspTrib"), filhos(xml, "regTrib"));
        assertEquals(List.of("cTribNac", "cNBS", "cAtvSN", "xDescServ"), filhos(xml, "cServ"));

        // Sem os dois campos, a DPS e valida no esquema oficial de 08/12/2026.
        assertEquals(List.of(), XsdValidador.validar(
            semElementos(xml, "regApIBSCBSSN", "cAtvSN"), XsdValidador.Documento.DPS, Leiaute.V1_02));
    }

    // Alarme para a troca do esquema: o de 08/12/2026 ainda nao conhece os campos da Release 4.
    // Quando este teste falhar, o esquema embutido mudou: confira a posicao dos dois campos no
    // esquema novo, ajuste o DpsXmlBuilder se preciso e troque este teste por uma validacao completa.
    @Test
    void esquemaEmbutidoAindaNaoTemOsCamposDaRelease4() {
        String xml = new DpsXmlBuilder().build(comCamposDoSimples("11").build().toDps(CNPJ));

        List<String> erros = XsdValidador.validar(xml, XsdValidador.Documento.DPS, Leiaute.V1_02);

        assertEquals(2, erros.size(), erros.toString());
        assertTrue(erros.get(0).contains("regApIBSCBSSN"), erros.toString());
        assertTrue(erros.get(1).contains("cAtvSN"), erros.toString());
    }

    @Test
    void camposDoSimplesSaoValidadosEGravadosComoVieram() {
        assertEquals("07", comCamposDoSimples(" 07 ").build().toDps(CNPJ).infDps().servico()
            .codigoAtividadeSimplesNacional());
        assertTrue(assertThrows(IllegalArgumentException.class,
            () -> comCamposDoSimples("111").build().toDps(CNPJ)).getMessage().contains("um ou dois digitos"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> locacao()
            .prestador(new EmitirNfseRequest.PrestadorRequest(CNPJ, null, null, null, null, 3, 1, 0, 4))
            .build().toDps(CNPJ)).getMessage().contains("1, 2 ou 3"));
    }

    @Test
    void camposDoSimplesNaoExistemNoLeiaute101() {
        EmitirNfseRequest.Builder base = EmitirNfseRequest.builder()
            .codigoMunicipio("3118601").numero(21).valorServico(new BigDecimal("89.90"))
            .tributacao(new EmitirNfseRequest.TributacaoRequest(1, 1, null, new BigDecimal("6.00")));
        Dps comRegime = base
            .prestador(new EmitirNfseRequest.PrestadorRequest(CNPJ, null, null, null, null, 3, 1, 0, 1))
            .servico(new EmitirNfseRequest.ServicoRequest(null, "150307", null, "Recarga", null))
            .build().toDps(CNPJ);
        Dps comAtividade = base
            .prestador(new EmitirNfseRequest.PrestadorRequest(CNPJ, null, null, null, null, 3, 1, 0))
            .servico(new EmitirNfseRequest.ServicoRequest(null, "150307", null, "Recarga", null, "7"))
            .build().toDps(CNPJ);

        assertTrue(erroXml(comRegime).contains("regApIBSCBSSN so existe no leiaute 1.02"));
        assertTrue(erroXml(comAtividade).contains("cAtvSN so existe no leiaute 1.02"));
    }

    @Test
    void leitorEReemissaoPreservamOsCamposNovos() {
        Dps original = comCamposDoSimples("11").build().toDps(CNPJ);

        Dps lido = DpsXmlReader.read(new DpsXmlBuilder().build(original));
        Dps reemitido = DpsReemissao.reemitir(lido, new DpsReemissao.Overrides(
            22L, null, null, "Locacao de equipamento - dezembro", null, null, null));

        for (Dps dps : List.of(lido, reemitido)) {
            assertEquals(original.infDps().ibsCbs(), dps.infDps().ibsCbs());
            assertEquals(original.infDps().prestador().regimeTributario(), dps.infDps().prestador().regimeTributario());
            assertEquals("11", dps.infDps().servico().codigoAtividadeSimplesNacional());
            assertEquals(4, dps.infDps().valores().tributacao().tributacaoIssqn());
        }
        assertEquals("Locacao de equipamento - dezembro", reemitido.infDps().servico().descricao());
        assertFalse(reemitido.infDps().ibsCbs().bensMoveis().isEmpty());
    }

    private static EmitirNfseRequest.Builder comCamposDoSimples(String codigoAtividade) {
        return locacao()
            .prestador(new EmitirNfseRequest.PrestadorRequest(CNPJ, null, null, null, null, 3, 1, 0, 1))
            .servico(new EmitirNfseRequest.ServicoRequest(
                null, "990401", null, "Locacao de equipamento", "1.1101.90.00", codigoAtividade));
    }

    private static List<String> filhos(String xml, String elemento) {
        Element pai = (Element) documento(xml).getElementsByTagNameNS("*", elemento).item(0);
        List<String> nomes = new ArrayList<>();
        NodeList filhos = pai.getChildNodes();
        for (int indice = 0; indice < filhos.getLength(); indice++) {
            if (filhos.item(indice) instanceof Element filho) {
                nomes.add(filho.getLocalName());
            }
        }
        return nomes;
    }

    private static String semElementos(String xml, String... nomes) {
        try {
            Document documento = documento(xml);
            for (String nome : nomes) {
                NodeList encontrados = documento.getElementsByTagNameNS("*", nome);
                while (encontrados.getLength() > 0) {
                    Node node = encontrados.item(0);
                    node.getParentNode().removeChild(node);
                }
            }
            StringWriter saida = new StringWriter();
            TransformerFactory.newInstance().newTransformer().transform(new DOMSource(documento), new StreamResult(saida));
            return saida.toString();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Document documento(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
