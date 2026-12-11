package br.com.emissornfse.api;

import br.com.emissornfse.Ambiente;
import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.service.Rejeicao;
import br.com.emissornfse.service.RespostaSefin;
import br.com.emissornfse.service.ResultadoEmissao;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O que a CLI imprime em cada desfecho da transmissao. */
class NfseRunnerResultadoTest {
    private static final String CHAVE = "31298062211222333000181000000000004226039876543210";
    private static final String DPS_ASSINADA = "<DPS><infDPS Id=\"DPS1\"/></DPS>";

    @TempDir
    Path pasta;

    @BeforeEach
    void apontarPastaDeXml() {
        System.setProperty("nfse.xml.log.dir", pasta.toString());
    }

    @AfterEach
    void limparPropriedade() {
        System.clearProperty("nfse.xml.log.dir");
    }

    @Test
    void autorizadaTrazChaveXmlEGravaADpsAssinada() throws Exception {
        RespostaSefin resposta = resposta(201, "{\"chaveAcesso\":\"" + CHAVE + "\"}");
        NfseRunner.EmissaoResult saida = NfseRunner.resultado(
            new ResultadoEmissao.Autorizada(CHAVE, "<NFSe/>", "DPS1", List.of(), resposta),
            DPS_ASSINADA, Ambiente.HOMOLOGACAO, "emitir");

        assertTrue(saida.sucesso());
        assertFalse(saida.pendente());
        assertEquals(201, saida.statusHttp());
        assertEquals(CHAVE, saida.chaveAcesso());
        assertEquals("<NFSe/>", saida.nfseXml());
        assertEquals("homologacao", saida.ambiente());
        assertEquals(DPS_ASSINADA, Files.readString(Path.of(saida.xmlLogPath())));
        assertTrue(saida.xmlLogPath().endsWith("-homologacao-emitir-" + CHAVE + ".xml"), saida.xmlLogPath());
    }

    @Test
    void rejeitadaTrazOsErrosENaoGravaArquivo() throws Exception {
        String corpo = "{\"erros\":[{\"Codigo\":\"E0206\",\"Descricao\":\"CPF invalido\"}]}";
        RespostaSefin resposta = resposta(400, corpo);
        NfseRunner.EmissaoResult saida = NfseRunner.resultado(
            new ResultadoEmissao.Rejeitada("DPS1", resposta.erros(), resposta),
            DPS_ASSINADA, Ambiente.HOMOLOGACAO, "emitir");

        assertFalse(saida.sucesso());
        assertFalse(saida.pendente());
        assertEquals(400, saida.statusHttp());
        assertEquals(corpo, saida.corpo());
        assertEquals(List.of(new Rejeicao("E0206", "CPF invalido", null)), saida.erros());
        assertNull(saida.xmlLogPath());
        try (var arquivos = Files.list(pasta)) {
            assertEquals(0, arquivos.count());
        }
    }

    @Test
    void pendenteMostraOQueASefinRespondeuEGravaADpsParaRetomar() throws Exception {
        String corpoEnvio = "{\"mensagem\":\"Leiaute nao suportado neste ambiente\"}";
        String corpoConsulta = "{\"erro\":{\"codigo\":\"E2404\"}}";
        NfseRunner.EmissaoResult saida = NfseRunner.resultado(
            new ResultadoEmissao.Pendente("DPS1", "resposta inconclusiva da Sefin ao enviar a DPS (HTTP 400)",
                resposta(400, corpoEnvio), resposta(404, corpoConsulta)),
            DPS_ASSINADA, Ambiente.PRODUCAO, "emitir");

        assertFalse(saida.sucesso());
        assertTrue(saida.pendente());
        assertEquals(400, saida.statusHttp());
        assertEquals(corpoEnvio, saida.corpo());
        assertEquals("resposta inconclusiva da Sefin ao enviar a DPS (HTTP 400)", saida.motivoPendencia());
        assertEquals(404, saida.consulta().statusHttp());
        assertEquals(corpoConsulta, saida.consulta().corpo());
        assertEquals(DPS_ASSINADA, Files.readString(Path.of(saida.xmlLogPath())));
        assertTrue(saida.xmlLogPath().endsWith("-producao-emitir-PENDENTE-DPS1.xml"), saida.xmlLogPath());
    }

    @Test
    void pendenteSemRespostaNenhuma() {
        NfseRunner.EmissaoResult saida = NfseRunner.resultado(
            new ResultadoEmissao.Pendente("DPS1", "sem resposta da Sefin ao enviar a DPS", null, null),
            DPS_ASSINADA, Ambiente.HOMOLOGACAO, "retomar");

        assertTrue(saida.pendente());
        assertEquals(0, saida.statusHttp());
        assertNull(saida.corpo());
        assertNull(saida.consulta());
        assertEquals(List.of(), saida.erros());
    }

    private static RespostaSefin resposta(int status, String corpo) {
        return RespostaSefin.de(new NfseHttpResponse(status, corpo, Map.of()));
    }
}
