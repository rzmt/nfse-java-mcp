package br.com.emissornfse.xml;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.certificate.TestPkcs12Factory;
import br.com.emissornfse.xml.dps.DpsFixtures;
import br.com.emissornfse.xml.dps.DpsXmlBuilder;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XsdValidadorTest {
    private final DpsXmlBuilder builder = new DpsXmlBuilder();

    @Test
    void dpsDeReferenciaSeguemOEsquemaOficial101() {
        assertEquals(List.of(), XsdValidador.validar(
            builder.build(DpsFixtures.pjComEndereco()), XsdValidador.Documento.DPS, Leiaute.V1_01));
        assertEquals(List.of(), XsdValidador.validar(
            builder.build(DpsFixtures.cpfSemEndereco()), XsdValidador.Documento.DPS, Leiaute.V1_01));
    }

    @Test
    void dpsAssinadaSegueOEsquemaOficial(@TempDir Path pasta) throws Exception {
        Path pfx = pasta.resolve("teste.p12");
        char[] senha = "senha-de-teste".toCharArray();
        TestPkcs12Factory.create(pfx, senha, "teste", DpsFixtures.CNPJ_PRESTADOR);
        CertificadoA1 certificado = CertificadoA1.fromFile(pfx, senha);

        String assinada = XmlSigner.signInfDps(builder.build(DpsFixtures.pjComEndereco()), certificado);

        assertEquals(List.of(), XsdValidador.validar(assinada, XsdValidador.Documento.DPS, Leiaute.V1_01));
    }

    @Test
    void apontaOErroDeEsquema() {
        String invalida = builder.build(DpsFixtures.pjComEndereco()).replace("<tpAmb>2</tpAmb>", "<tpAmb>9</tpAmb>");

        List<String> erros = XsdValidador.validar(invalida, XsdValidador.Documento.DPS, Leiaute.V1_01);

        assertFalse(erros.isEmpty());
        assertTrue(String.join(" ", erros).contains("tpAmb"), erros.toString());
        XsdInvalidoException excecao = assertThrows(XsdInvalidoException.class,
            () -> XsdValidador.exigirValido(invalida, XsdValidador.Documento.DPS, Leiaute.V1_01));
        assertEquals(erros, excecao.erros());
    }

    @Test
    void xmlMalFormadoViraErroENaoExcecao() {
        List<String> erros = XsdValidador.validar("<DPS", XsdValidador.Documento.DPS, Leiaute.V1_01);

        assertEquals(1, erros.size());
        assertTrue(erros.get(0).startsWith("XML mal formado"), erros.toString());
    }

    @Test
    void recusaDoctypeNoXml() {
        String comDoctype = "<?xml version=\"1.0\"?><!DOCTYPE DPS [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
            + "<DPS xmlns=\"http://www.sped.fazenda.gov.br/nfse\" versao=\"1.01\">&x;</DPS>";

        List<String> erros = XsdValidador.validar(comDoctype, XsdValidador.Documento.DPS, Leiaute.V1_01);

        assertEquals(1, erros.size());
        assertTrue(erros.get(0).startsWith("XML mal formado"), erros.toString());
    }
}
