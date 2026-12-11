package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpException;
import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.xml.XmlPayloadCodec;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsXmlReader;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roteiros portados dos testes do Lavio (TransmissaoDpsTest e NfseEmissaoIntegrationTest), que
 * exercitaram esta logica em producao antes de ela vir para a SDK.
 */
class TransmissorDpsTest {
    private static final String ID = "DPS56";
    private static final String XML = """
        <DPS><infDPS Id="DPS56"><dhEmi>2026-12-05T15:23:50-03:00</dhEmi><nDPS>56</nDPS></infDPS></DPS>""";
    private static final String CHAVE = "1".repeat(50);
    private static final String XML_NOTA = "<NFSe><infNFSe Id=\"NFS" + CHAVE + "\"/></NFSe>";
    private static final NfseHttpResponse AUTORIZADA = resposta(201, """
        {"chaveAcesso":"%s","nfseXmlGZipB64":"%s"}
        """.formatted(CHAVE, XmlPayloadCodec.gzipBase64(XML_NOTA)));
    private static final NfseHttpResponse SO_A_CHAVE = resposta(200, "{\"chaveAcesso\":\"" + CHAVE + "\"}");
    private static final NfseHttpResponse NAO_ENCONTRADA = resposta(404, """
        {"erro":{"codigo":"E2404"}}
        """);

    private final Dps.InfDps dps = DpsXmlReader.read(XML).infDps();
    private final Roteiro sefin = new Roteiro();
    private final List<Duration> pausas = new ArrayList<>();
    private final TransmissorDps transmissor = new TransmissorDps(sefin, pausas::add);

    @Test
    void calculaEsperaPeloHorarioEfetivamenteAssinadoComMargemDeUmSegundo() {
        RespostaSefin resposta = RespostaSefin.de(resposta(400, """
            {"idDPS":"DPS56","dataHoraProcessamento":"2026-12-05T18:23:49.1182604Z","erros":[{"Codigo":"E0008"}]}
            """));

        assertEquals(Duration.ofNanos(1_881_739_600L), TransmissorDps.esperaParaReenvio(dps, resposta));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"idDPS\":\"DPS56\",\"dataHoraProcessamento\":\"2026-12-05T15:23:49-03:00\",\"erros\":[{\"Codigo\":\"E0999\",\"Descricao\":\"E0008\"}]}",
        "{\"idDPS\":\"DPS56\",\"dataHoraProcessamento\":\"2026-12-05T15:23:49-03:00\",\"erros\":[{\"Codigo\":\"E0008\"},{\"Codigo\":\"E0999\"}]}",
        "{\"idDPS\":\"DPS57\",\"dataHoraProcessamento\":\"2026-12-05T15:23:49-03:00\",\"erros\":[{\"Codigo\":\"E0008\"}]}",
        "{\"idDPS\":\"DPS56\",\"dataHoraProcessamento\":\"inválida\",\"erros\":[{\"Codigo\":\"E0008\"}]}",
        "{\"idDPS\":\"DPS56\",\"dataHoraProcessamento\":\"2026-12-05T15:20:00-03:00\",\"erros\":[{\"Codigo\":\"E0008\"}]}"
    })
    void devolveRejeicaoSemReenvio(String corpo) {
        sefin.aoEmitir(() -> resposta(400, corpo));

        ResultadoEmissao resultado = transmissor.enviar(XML);

        ResultadoEmissao.Rejeitada rejeitada = assertInstanceOf(ResultadoEmissao.Rejeitada.class, resultado);
        assertEquals(ID, rejeitada.idDps());
        assertFalse(rejeitada.rejeicoes().isEmpty());
        assertEquals(List.of("emitir"), sefin.chamadas);
        assertTrue(pausas.isEmpty());
    }

    @Test
    void reenviaExatamenteOMesmoXmlAssinadoQuandoORelogioEstaAdiantado() {
        sefin.aoEmitir(() -> erroRelogio(1)).aoEmitir(() -> AUTORIZADA);

        ResultadoEmissao.Autorizada autorizada =
            assertInstanceOf(ResultadoEmissao.Autorizada.class, transmissor.enviar(XML));

        assertEquals(CHAVE, autorizada.chaveAcesso());
        assertEquals(XML_NOTA, autorizada.nfseXml());
        assertEquals(ID, autorizada.idDps());
        assertEquals(List.of("emitir", "emitir"), sefin.chamadas);
        assertEquals(List.of(XML, XML), sefin.xmlsEnviados);
        assertEquals(List.of(Duration.ofSeconds(2)), pausas);
    }

    @Test
    void segundaRejeicaoE0008EncerraTentativa() {
        sefin.aoEmitir(() -> erroRelogio(0)).aoEmitir(() -> erroRelogio(0));

        ResultadoEmissao.Rejeitada rejeitada =
            assertInstanceOf(ResultadoEmissao.Rejeitada.class, transmissor.enviar(XML));

        assertTrue(rejeitada.tem("E0008"));
        assertTrue(rejeitada.mensagem().contains("E0008"));
        assertEquals(List.of("emitir", "emitir"), sefin.chamadas);
    }

    @Test
    void timeoutNoReenvioRecuperaChaveSemTerceiroPost() {
        sefin.aoEmitir(() -> erroRelogio(0)).aoEmitir(() -> {
            throw new NfseHttpException("timeout", null);
        });
        sefin.aoConsultarDps(() -> SO_A_CHAVE);
        sefin.aoConsultarNfse(() -> AUTORIZADA);

        ResultadoEmissao.Autorizada autorizada =
            assertInstanceOf(ResultadoEmissao.Autorizada.class, transmissor.enviar(XML));

        assertEquals(CHAVE, autorizada.chaveAcesso());
        assertEquals(XML_NOTA, autorizada.nfseXml());
        assertEquals(List.of("emitir", "emitir", "consultarDps:" + ID, "consultarNfse:" + CHAVE), sefin.chamadas);
    }

    @Test
    void perdaDeRespostaFicaPendenteEAoRetomarRecuperaNotaSemOutroPost() {
        sefin.aoEmitir(() -> {
            throw new NfseHttpException("timeout", null);
        });
        sefin.aoConsultarDps(() -> NAO_ENCONTRADA).aoConsultarDps(() -> SO_A_CHAVE);
        sefin.aoConsultarNfse(() -> resposta(503, ""));

        ResultadoEmissao.Pendente pendente = assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.enviar(XML));
        assertEquals(ID, pendente.idDps());

        ResultadoEmissao.Autorizada autorizada =
            assertInstanceOf(ResultadoEmissao.Autorizada.class, transmissor.retomar(XML));

        assertEquals(CHAVE, autorizada.chaveAcesso());
        assertNull(autorizada.nfseXml());
        assertFalse(autorizada.temXml());
        assertEquals(1, sefin.xmlsEnviados.size());
        assertEquals(
            List.of("emitir", "consultarDps:" + ID, "consultarDps:" + ID, "consultarNfse:" + CHAVE), sefin.chamadas);
    }

    @Test
    void consultaInconclusivaImpedeEnvioAteQueASefinConfirmeAusencia() {
        sefin.aoEmitir(() -> {
            throw new NfseHttpException("timeout", null);
        }).aoEmitir(() -> AUTORIZADA);
        sefin.aoConsultarDps(() -> resposta(503, ""))
            .aoConsultarDps(() -> resposta(404, "<html/>"))
            .aoConsultarDps(() -> NAO_ENCONTRADA);

        assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.enviar(XML));
        assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.retomar(XML));
        assertEquals(1, sefin.xmlsEnviados.size());

        ResultadoEmissao.Autorizada autorizada =
            assertInstanceOf(ResultadoEmissao.Autorizada.class, transmissor.retomar(XML));

        assertEquals(CHAVE, autorizada.chaveAcesso());
        assertEquals(2, sefin.xmlsEnviados.size());
    }

    @Test
    void consultaSemRespostaTambemFicaPendente() {
        sefin.aoEmitir(() -> resposta(502, "<html>Bad Gateway</html>"));
        sefin.aoConsultarDps(() -> {
            throw new NfseHttpException("timeout", null);
        });

        ResultadoEmissao.Pendente pendente = assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.enviar(XML));

        assertTrue(pendente.motivo().contains("consultar"), pendente.motivo());
    }

    @Test
    void respostaForaDoFormatoEsperadoFicaPendenteMasExpoeStatusECorpo() {
        // Um 400 sem a lista "erros" nao e uma rejeicao reconhecivel: o resultado e pendente, mas quem
        // chamou precisa ver o que a Sefin respondeu ao envio e a consulta.
        String corpoEnvio = "{\"mensagem\":\"Leiaute nao suportado neste ambiente\"}";
        sefin.aoEmitir(() -> resposta(400, corpoEnvio));
        sefin.aoConsultarDps(() -> NAO_ENCONTRADA);

        ResultadoEmissao.Pendente pendente = assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.enviar(XML));

        assertEquals("resposta inconclusiva da Sefin ao enviar a DPS (HTTP 400)", pendente.motivo());
        assertEquals(400, pendente.respostaEnvio().statusHttp());
        assertEquals(corpoEnvio, pendente.respostaEnvio().corpo());
        assertEquals(404, pendente.respostaConsulta().statusHttp());
        assertTrue(pendente.respostaConsulta().erroUnico("E2404"));
    }

    @Test
    void pendenteJuntaOMotivoDoEnvioEODaConsulta() {
        sefin.aoEmitir(() -> resposta(500, "erro interno"));
        sefin.aoConsultarDps(() -> resposta(403, "<html>Forbidden</html>"));

        ResultadoEmissao.Pendente pendente = assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.enviar(XML));

        assertEquals("resposta inconclusiva da Sefin ao enviar a DPS (HTTP 500); "
            + "consulta inconclusiva da DPS (HTTP 403)", pendente.motivo());
        assertEquals("erro interno", pendente.respostaEnvio().corpo());
        assertEquals("<html>Forbidden</html>", pendente.respostaConsulta().corpo());
    }

    @Test
    void semRespostaNenhumaOPendenteVemSemRespostas() {
        sefin.aoEmitir(() -> {
            throw new NfseHttpException("timeout", null);
        });
        sefin.aoConsultarDps(() -> {
            throw new NfseHttpException("timeout", null);
        });

        ResultadoEmissao.Pendente pendente = assertInstanceOf(ResultadoEmissao.Pendente.class, transmissor.enviar(XML));

        assertNull(pendente.respostaEnvio());
        assertNull(pendente.respostaConsulta());
    }

    @Test
    void aoRetomarRejeicaoNovaConfereSeANotaJaExistia() {
        // A consulta inicial nao acha a nota, o reenvio e rejeitado como duplicado, e a segunda
        // consulta mostra que a primeira transmissao tinha sido autorizada.
        sefin.aoConsultarDps(() -> NAO_ENCONTRADA).aoConsultarDps(() -> SO_A_CHAVE);
        sefin.aoEmitir(() -> resposta(400, "{\"erros\":[{\"Codigo\":\"E0014\",\"Descricao\":\"DPS ja informada\"}]}"));
        sefin.aoConsultarNfse(() -> AUTORIZADA);

        ResultadoEmissao.Autorizada autorizada =
            assertInstanceOf(ResultadoEmissao.Autorizada.class, transmissor.retomar(XML));

        assertEquals(CHAVE, autorizada.chaveAcesso());
        assertEquals(XML_NOTA, autorizada.nfseXml());
    }

    @Test
    void aoRetomarRejeicaoConfirmadaContinuaRejeicao() {
        sefin.aoConsultarDps(() -> NAO_ENCONTRADA).aoConsultarDps(() -> NAO_ENCONTRADA);
        sefin.aoEmitir(() -> resposta(400, "{\"erros\":[{\"Codigo\":\"E0206\",\"Descricao\":\"CPF invalido\"}]}"));

        ResultadoEmissao.Rejeitada rejeitada =
            assertInstanceOf(ResultadoEmissao.Rejeitada.class, transmissor.retomar(XML));

        assertTrue(rejeitada.tem("E0206"));
        assertEquals("E0206: CPF invalido", rejeitada.mensagem());
    }

    @Test
    void interrupcaoDuranteAEsperaFicaPendente() {
        sefin.aoEmitir(() -> erroRelogio(1));
        TransmissorDps interrompido = new TransmissorDps(sefin, duracao -> {
            throw new InterruptedException("parando");
        });

        ResultadoEmissao resultado = interrompido.enviar(XML);

        assertInstanceOf(ResultadoEmissao.Pendente.class, resultado);
        assertTrue(Thread.interrupted(), "a interrupcao deve ser preservada para quem chamou");
    }

    private NfseHttpResponse erroRelogio(int atrasoSegundos) {
        return resposta(400, """
            {"idDPS":"%s","dataHoraProcessamento":"%s","erros":[{"Codigo":"E0008"}]}
            """.formatted(dps.id(), dps.dataHoraEmissao().minusSeconds(atrasoSegundos)));
    }

    private static NfseHttpResponse resposta(int status, String corpo) {
        return new NfseHttpResponse(status, corpo, Map.of());
    }

    /** Sefin de mentira: devolve as respostas na ordem em que foram roteirizadas e anota as chamadas. */
    private static final class Roteiro implements CanalSefin {
        private final Deque<Supplier<NfseHttpResponse>> emissoes = new ArrayDeque<>();
        private final Deque<Supplier<NfseHttpResponse>> consultasDps = new ArrayDeque<>();
        private final Deque<Supplier<NfseHttpResponse>> consultasNfse = new ArrayDeque<>();
        private final List<String> chamadas = new ArrayList<>();
        private final List<String> xmlsEnviados = new ArrayList<>();

        Roteiro aoEmitir(Supplier<NfseHttpResponse> resposta) {
            emissoes.add(resposta);
            return this;
        }

        Roteiro aoConsultarDps(Supplier<NfseHttpResponse> resposta) {
            consultasDps.add(resposta);
            return this;
        }

        Roteiro aoConsultarNfse(Supplier<NfseHttpResponse> resposta) {
            consultasNfse.add(resposta);
            return this;
        }

        @Override
        public NfseHttpResponse emitirXml(String dpsXml) {
            chamadas.add("emitir");
            xmlsEnviados.add(dpsXml);
            return proxima(emissoes, "emitirXml");
        }

        @Override
        public NfseHttpResponse consultarDps(String idDps) {
            chamadas.add("consultarDps:" + idDps);
            return proxima(consultasDps, "consultarDps");
        }

        @Override
        public NfseHttpResponse consultarNfse(String chaveAcesso) {
            chamadas.add("consultarNfse:" + chaveAcesso);
            return proxima(consultasNfse, "consultarNfse");
        }

        private static NfseHttpResponse proxima(Deque<Supplier<NfseHttpResponse>> fila, String operacao) {
            Supplier<NfseHttpResponse> resposta = fila.poll();
            if (resposta == null) {
                throw new AssertionError("Chamada nao roteirizada: " + operacao);
            }
            return resposta.get();
        }
    }
}
