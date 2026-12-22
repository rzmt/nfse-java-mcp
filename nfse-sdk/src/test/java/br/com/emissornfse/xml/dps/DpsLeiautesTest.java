package br.com.emissornfse.xml.dps;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.api.EmitirNfseRequest;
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

    // chSubstda e uma TSChaveNFSe: vai em maiusculas, e a chave que o esquema do leiaute recusaria para
    // antes, com a causa.
    @Test
    void chaveSubstituidaVaiEmMaiusculasEComOFormatoDoLeiaute() {
        String alfanumerica = "31186012112abc34501de350000000000000000000001abcd5";
        String xml102 = builder.build(DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> DpsFixtures.comSubstituicao(inf, substituicao(" " + alfanumerica + " "))));
        assertTrue(xml102.contains("<chSubstda>31186012112ABC34501DE350000000000000000000001ABCD5</chSubstda>"),
            xml102);
        assertValido(xml102, Leiaute.V1_02);

        String comLetrasNo101 = recusa(DpsFixtures.pjComEndereco(), alfanumerica);
        assertTrue(comLetrasNo101.contains("so existe no leiaute 1.02"), comLetrasNo101);
        assertTrue(comLetrasNo101.contains("--leiaute 1.02"), comLetrasNo101);

        String curta = recusa(DpsFixtures.pjComEndereco(), DpsFixtures.CHAVE_NFSE.substring(1));
        assertTrue(curta.contains("fora do formato do leiaute 1.01: 50 digitos (recebido: 49 posicoes)"), curta);

        // Letra fora do CNPJ e das posicoes 46 a 49: nem o 1.02 aceita.
        String letraNoMunicipio = recusa(DpsFixtures.leiaute102ComIbsCbs(), "A" + DpsFixtures.CHAVE_NFSE.substring(1));
        assertTrue(letraNoMunicipio.contains("fora do formato do leiaute 1.02"), letraNoMunicipio);

        String semChave = recusa(DpsFixtures.leiaute102ComIbsCbs(), " ");
        assertTrue(semChave.contains("Informe a chave da NFS-e substituida"), semChave);
    }

    private static Dps.Substituicao substituicao(String chave) {
        return new Dps.Substituicao(chave, "99", "Valor do servico informado errado");
    }

    private String recusa(Dps base, String chave) {
        return assertThrows(DpsXmlException.class, () -> builder.build(
            DpsFixtures.com(base, inf -> DpsFixtures.comSubstituicao(inf, substituicao(chave))))).getMessage();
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
        // A dica cobre as tres entradas, e o emitir-de-exemplo, que nao le o --leiaute.
        for (String entrada : List.of("versaoDps \"1.02\" no payload (quando vem, ele prevalece)",
                "Leiaute.V1_02 no SDK", "--leiaute 1.02 no emitir", "no emitir-de-exemplo, --versao 1.02")) {
            assertTrue(recusa.getMessage().contains(entrada), recusa.getMessage());
        }

        Dps mascarado101 = DpsFixtures.com(DpsFixtures.cpfSemEndereco(),
            inf -> DpsFixtures.comPrestador(inf, "12.abc.345/01de-35"));
        Dps tomadorMascarado101 = DpsFixtures.com(DpsFixtures.cpfSemEndereco(), inf -> comTomador(inf,
            new Dps.Tomador("12.abc.345/01de-35", null, "EMPRESA FICTICIA", null, null, null)));
        assertTrue(assertThrows(DpsXmlException.class, () -> builder.build(mascarado101)).getMessage()
            .startsWith("CNPJ alfanumerico do prestador"));
        assertTrue(assertThrows(DpsXmlException.class, () -> builder.build(tomadorMascarado101)).getMessage()
            .startsWith("CNPJ alfanumerico do tomador"));
    }

    // Com mascara ou em minusculas, CPF e CNPJ vao para o XML normalizados, como no Id da DPS. Vale para
    // a Dps montada a mao (e pelo --tomador-cnpj da CLI) e para a montada pelo payload.
    @Test
    void cpfECnpjComMascaraOuMinusculasSaemNormalizados() {
        Dps alfanumerico = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(), inf -> comTomador(
            DpsFixtures.comPrestador(inf, "12.abc.345/01de-35"),
            new Dps.Tomador("11.222.333/0001-81", null, "EMPRESA FICTICIA", null, null, null)));
        Dps comCpf = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> comTomador(inf, new Dps.Tomador(null, "111.444.777-35", "FULANO DE TAL", null, null, null)));
        Dps numerico101 = DpsFixtures.com(DpsFixtures.cpfSemEndereco(),
            inf -> DpsFixtures.comPrestador(inf, "11.222.333/0001-81"));

        String xml = builder.build(alfanumerico);
        String xmlCpf = builder.build(comCpf);
        String xml101 = builder.build(numerico101);

        assertTrue(xml.contains("<prest><CNPJ>12ABC34501DE35</CNPJ>"), xml);
        assertTrue(xml.contains("<toma><CNPJ>11222333000181</CNPJ>"), xml);
        assertValido(xml, Leiaute.V1_02);
        assertTrue(xmlCpf.contains("<toma><CPF>11144477735</CPF>"), xmlCpf);
        assertValido(xmlCpf, Leiaute.V1_02);
        assertTrue(xml101.contains("<prest><CNPJ>11222333000181</CNPJ>"), xml101);
        assertValido(xml101, Leiaute.V1_01);
    }

    @Test
    void payloadComCnpjMascaradoGeraXmlValido() {
        EmitirNfseRequest pedido = new EmitirNfseRequest(null, "3118601", "1", 7L, null, new BigDecimal("100.00"),
            new EmitirNfseRequest.PrestadorRequest("12.abc.345/01de-35", null, null, null, null, 2, null, 0),
            new EmitirNfseRequest.TomadorRequest("12.ABC.345/01DE-35", null, "EMPRESA FICTICIA"),
            new EmitirNfseRequest.ServicoRequest(null, "010101", null, "Servico de teste", null),
            new EmitirNfseRequest.TributacaoRequest(1, 1, 0, null));

        String xml = builder.build(pedido.toDps("99999999000191", Leiaute.V1_02));

        assertTrue(xml.contains("<prest><CNPJ>12ABC34501DE35</CNPJ>"), xml);
        assertTrue(xml.contains("<toma><CNPJ>12ABC34501DE35</CNPJ>"), xml);
        assertValido(xml, Leiaute.V1_02);
    }

    // Fora do formato, o esquema 1.02 deixaria passar um CNPJ com letras no DV; o SDK recusa antes.
    @Test
    void documentoForaDoFormatoERecusadoComMensagemClara() {
        Dps cnpjSemDv = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> comTomador(inf, new Dps.Tomador("12ABC34501DEXX", null, "EMPRESA FICTICIA", null, null, null)));
        Dps cpfCurto = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> comTomador(inf, new Dps.Tomador(null, "123", "FULANO DE TAL", null, null, null)));

        DpsXmlException cnpj = assertThrows(DpsXmlException.class, () -> builder.build(cnpjSemDv));
        DpsXmlException cpf = assertThrows(DpsXmlException.class, () -> builder.build(cpfCurto));

        assertTrue(cnpj.getMessage().startsWith("CNPJ do tomador invalido"), cnpj.getMessage());
        assertTrue(cnpj.getMessage().contains("recebido: 14 posicoes"), cnpj.getMessage());
        assertFalse(cnpj.getMessage().contains("12ABC34501DEXX"), cnpj.getMessage());
        assertTrue(cpf.getMessage().startsWith("CPF do tomador invalido"), cpf.getMessage());
        assertTrue(cpf.getMessage().contains("recebido: 3 posicoes"), cpf.getMessage());
    }

    // As mesmas recusas valem para o prestador (numa Dps montada a mao, com Id valido) e no leiaute 1.01.
    @Test
    void documentoDoPrestadorEDo101TambemSaoConferidos() {
        Dps prestadorComOsDois = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> comDocumentosDoPrestador(inf, "11222333000181", "11144477735"));
        Dps prestadorCnpjSemDv = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> comDocumentosDoPrestador(inf, "12ABC34501DEXX", null));
        Dps prestadorCpfCurto = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(),
            inf -> comDocumentosDoPrestador(inf, null, "123"));
        Dps tomadorCpfCurto101 = DpsFixtures.com(DpsFixtures.cpfSemEndereco(),
            inf -> comTomador(inf, new Dps.Tomador(null, "111.444.777", "FULANO DE TAL", null, null, null)));

        assertTrue(assertThrows(DpsXmlException.class, () -> builder.build(prestadorComOsDois)).getMessage()
            .startsWith("Informe um documento so do prestador"));
        assertTrue(assertThrows(DpsXmlException.class, () -> builder.build(prestadorCnpjSemDv)).getMessage()
            .startsWith("CNPJ do prestador invalido"));
        assertTrue(assertThrows(DpsXmlException.class, () -> builder.build(prestadorCpfCurto)).getMessage()
            .startsWith("CPF do prestador invalido"));
        assertTrue(assertThrows(DpsXmlException.class, () -> builder.build(tomadorCpfCurto101)).getMessage()
            .startsWith("CPF do tomador invalido"));
    }

    // Troca so os documentos do prestador e mantem o Id, para o builder ser o primeiro a conferir.
    private static Dps.InfDps comDocumentosDoPrestador(Dps.InfDps inf, String cnpj, String cpf) {
        Dps.Prestador atual = inf.prestador();
        Dps.Prestador novo = new Dps.Prestador(cnpj, cpf, atual.inscricaoMunicipal(), atual.telefone(),
            atual.email(), atual.regimeTributario());
        return new Dps.InfDps(inf.id(), inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(),
            inf.serie(), inf.numero(), inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(),
            inf.substituicao(), novo, inf.tomador(), inf.servico(), inf.valores(), inf.ibsCbs());
    }

    // Sem documento do prestador no payload, o do certificado vai para o campo do tipo dele: o de um
    // e-CPF no <CPF>. Com o CPF no payload, o CNPJ do certificado nao entra.
    @Test
    void cpfDoPrestadorVaiParaOCampoCpf() {
        EmitirNfseRequest.PrestadorRequest semDocumento =
            new EmitirNfseRequest.PrestadorRequest(null, null, null, null, null, 2, null, 0);
        EmitirNfseRequest.PrestadorRequest comCpf =
            new EmitirNfseRequest.PrestadorRequest(null, "111.444.777-35", null, null, null, 2, null, 0);

        String doCertificado = builder.build(pedido(semDocumento).toDps("111.444.777-35", Leiaute.V1_02));
        String semGrupoPrestador = builder.build(pedido(null).toDps("111.444.777-35", Leiaute.V1_02));
        String doPayload = builder.build(pedido(comCpf).toDps("99999999000191", Leiaute.V1_02));

        for (String xml : List.of(doCertificado, semGrupoPrestador, doPayload)) {
            assertTrue(xml.contains("Id=\"DPS311860110001114447773500001000000000000007\""), xml);
            assertTrue(xml.contains("<prest><CPF>11144477735</CPF>"), xml);
            assertFalse(xml.contains("<prest><CNPJ>"), xml);
            assertValido(xml, Leiaute.V1_02);
        }
    }

    // O esquema aceita um documento so por pessoa (choice): com os dois, o SDK recusa antes de assinar.
    @Test
    void cnpjECpfJuntosSaoRecusados() {
        Dps tomadorComOsDois = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(), inf -> comTomador(inf,
            new Dps.Tomador("11222333000181", "11144477735", "EMPRESA FICTICIA", null, null, null)));

        DpsXmlException recusa = assertThrows(DpsXmlException.class, () -> builder.build(tomadorComOsDois));

        assertTrue(recusa.getMessage().startsWith("Informe um documento so do tomador"), recusa.getMessage());
    }

    private static EmitirNfseRequest pedido(EmitirNfseRequest.PrestadorRequest prestador) {
        return new EmitirNfseRequest(null, "3118601", "1", 7L, null, new BigDecimal("100.00"), prestador,
            new EmitirNfseRequest.TomadorRequest("11.222.333/0001-81", null, "EMPRESA FICTICIA"),
            new EmitirNfseRequest.ServicoRequest(null, "010101", null, "Servico de teste", null),
            new EmitirNfseRequest.TributacaoRequest(1, 1, 0, null));
    }

    private static Dps.InfDps comTomador(Dps.InfDps inf, Dps.Tomador tomador) {
        return new Dps.InfDps(inf.id(), inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(),
            inf.serie(), inf.numero(), inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(),
            inf.substituicao(), inf.prestador(), tomador, inf.servico(), inf.valores(), inf.ibsCbs());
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
