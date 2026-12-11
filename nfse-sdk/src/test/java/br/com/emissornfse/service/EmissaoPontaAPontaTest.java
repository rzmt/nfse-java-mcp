package br.com.emissornfse.service;

import br.com.emissornfse.Ambiente;
import br.com.emissornfse.Leiaute;
import br.com.emissornfse.Nfse;
import br.com.emissornfse.NfseContext;
import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.certificate.TestPkcs12Factory;
import br.com.emissornfse.http.EndpointResolver;
import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.xml.XmlPayloadCodec;
import br.com.emissornfse.xml.XsdInvalidoException;
import br.com.emissornfse.xml.XsdValidador;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsFixtures;
import br.com.emissornfse.xml.evento.CancelamentoNfse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Assinatura, validacao de esquema, endereco por leiaute e transmissao contra um servidor HTTP local. */
class EmissaoPontaAPontaTest {
    private static final String CHAVE = DpsFixtures.CHAVE_NFSE;
    private static final String XML_NOTA = "<NFSe><infNFSe Id=\"NFS" + CHAVE + "\"/></NFSe>";

    @TempDir
    Path pasta;

    private HttpServer servidor;
    private CertificadoA1 certificado;
    private final List<String> requisicoes = new CopyOnWriteArrayList<>();
    private final List<String> corpos = new CopyOnWriteArrayList<>();

    /** Decide a resposta de cada requisicao; {@code null} derruba a conexao sem responder. */
    @FunctionalInterface
    private interface Sefin {
        Resposta responder(String metodo, String caminho, String corpo);
    }

    private record Resposta(int status, String corpo) {
    }

    @BeforeEach
    void criarCertificado() throws Exception {
        char[] senha = "senha-de-teste".toCharArray();
        Path pfx = pasta.resolve("teste.p12");
        TestPkcs12Factory.create(pfx, senha, "teste", DpsFixtures.CNPJ_PRESTADOR);
        certificado = CertificadoA1.fromFile(pfx, senha);
    }

    @AfterEach
    void pararServidor() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    @Test
    void leiaute102AssinaValidaETransmiteNoEnderecoDoLeiaute() throws Exception {
        iniciar((metodo, caminho, corpo) -> new Resposta(201, autorizada()));
        Nfse nfse = new Nfse(contexto(Leiaute.V1_02, true));

        String assinada = nfse.contribuinte().assinar(DpsFixtures.leiaute102ComIbsCbs());
        ResultadoEmissao resultado = nfse.transmissor().enviar(assinada);

        ResultadoEmissao.Autorizada autorizada = assertInstanceOf(ResultadoEmissao.Autorizada.class, resultado);
        assertEquals(CHAVE, autorizada.chaveAcesso());
        assertEquals(XML_NOTA, autorizada.nfseXml());
        assertEquals(List.of("POST /v2/nfse"), requisicoes);
        String enviado = XmlPayloadCodec.ungzipBase64(campo(corpos.get(0), "dpsXmlGZipB64"));
        assertEquals(assinada, enviado);
        assertTrue(enviado.contains("<tpAmb>2</tpAmb>"), "o tpAmb segue o ambiente do contexto");
        assertEquals(List.of(), XsdValidador.validar(enviado, XsdValidador.Documento.DPS, Leiaute.V1_02));
    }

    @Test
    void leiaute101ContinuaNoEnderecoAntigo() throws Exception {
        iniciar((metodo, caminho, corpo) -> new Resposta(201, autorizada()));
        Nfse nfse = new Nfse(contexto(Leiaute.V1_01, true));

        ResultadoEmissao resultado =
            nfse.transmissor().enviar(nfse.contribuinte().assinar(DpsFixtures.pjComEndereco()));

        assertInstanceOf(ResultadoEmissao.Autorizada.class, resultado);
        assertEquals(List.of("POST /SefinNacional/nfse"), requisicoes);
    }

    @Test
    void recusaDpsDeOutroLeiauteAntesDeAssinar() throws Exception {
        iniciar((metodo, caminho, corpo) -> new Resposta(500, ""));
        ContribuinteService sefin = new ContribuinteService(contexto(Leiaute.V1_01, false));

        ContribuinteServiceException erro = assertThrows(ContribuinteServiceException.class,
            () -> sefin.assinar(DpsFixtures.leiaute102ComIbsCbs()));

        assertTrue(erro.getMessage().contains("leiaute 1.02") && erro.getMessage().contains("leiaute 1.01"),
            erro.getMessage());
        assertEquals(List.of(), requisicoes);
    }

    @Test
    void validacaoDeEsquemaBarraDpsInvalidaAntesDaRede() throws Exception {
        iniciar((metodo, caminho, corpo) -> new Resposta(500, ""));
        ContribuinteService sefin = new ContribuinteService(contexto(Leiaute.V1_02, true));
        Dps comCnbsInvalido = DpsFixtures.com(DpsFixtures.leiaute102ComIbsCbs(), inf -> new Dps.InfDps(
            inf.id(), inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(), inf.serie(), inf.numero(),
            inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(), inf.substituicao(), inf.prestador(),
            inf.tomador(),
            new Dps.Servico("3118601", "150307", null, "Recarga", "1.1101.90.00"),
            inf.valores(), inf.ibsCbs()));

        XsdInvalidoException erro = assertThrows(XsdInvalidoException.class, () -> sefin.assinar(comCnbsInvalido));

        assertTrue(erro.getMessage().contains("cNBS"), erro.getMessage());
        assertEquals(List.of(), requisicoes);
    }

    @Test
    void semRespostaNoEnvioConsultaADpsERecuperaANota() throws Exception {
        iniciar((metodo, caminho, corpo) -> {
            if (metodo.equals("POST")) {
                return null;
            }
            if (caminho.startsWith("/SefinNacional/dps/")) {
                return new Resposta(200, "{\"chaveAcesso\":\"" + CHAVE + "\"}");
            }
            return new Resposta(200, autorizada());
        });
        Nfse nfse = new Nfse(contexto(Leiaute.V1_01, false));
        Dps dps = DpsFixtures.pjComEndereco();

        ResultadoEmissao resultado = nfse.transmissor().enviar(nfse.contribuinte().assinar(dps));

        ResultadoEmissao.Autorizada autorizada = assertInstanceOf(ResultadoEmissao.Autorizada.class, resultado);
        assertEquals(XML_NOTA, autorizada.nfseXml());
        assertEquals(List.of(
            "POST /SefinNacional/nfse",
            "GET /SefinNacional/dps/" + dps.infDps().id(),
            "GET /SefinNacional/nfse/" + CHAVE), requisicoes);
    }

    @Test
    void semRespostaESemNotaFicaPendente() throws Exception {
        iniciar((metodo, caminho, corpo) -> metodo.equals("POST")
            ? null
            : new Resposta(404, "{\"erro\":{\"codigo\":\"E2404\"}}"));
        Nfse nfse = new Nfse(contexto(Leiaute.V1_01, false));

        ResultadoEmissao resultado =
            nfse.transmissor().enviar(nfse.contribuinte().assinar(DpsFixtures.pjComEndereco()));

        ResultadoEmissao.Pendente pendente = assertInstanceOf(ResultadoEmissao.Pendente.class, resultado);
        assertTrue(pendente.motivo().contains("sem resposta"), pendente.motivo());
    }

    @Test
    void cancelamentoSegueOEsquemaNosDoisLeiautes() throws Exception {
        iniciar((metodo, caminho, corpo) -> new Resposta(201, "{}"));
        List<String> eventos = new ArrayList<>();

        for (Leiaute leiaute : Leiaute.values()) {
            NfseHttpResponse resposta = new ContribuinteService(contexto(leiaute, true)).cancelar(new CancelamentoNfse(
                CHAVE, DpsFixtures.CNPJ_PRESTADOR, OffsetDateTime.parse("2026-03-10T15:00:00-03:00"), 1, "1",
                "Erro na emissao da nota", "teste-referencia"));
            assertEquals(201, resposta.statusCode());
            String evento = XmlPayloadCodec.ungzipBase64(
                campo(corpos.get(corpos.size() - 1), "pedidoRegistroEventoXmlGZipB64"));
            assertEquals(List.of(),
                XsdValidador.validar(evento, XsdValidador.Documento.PEDIDO_REGISTRO_EVENTO, leiaute));
            eventos.add(evento);
        }

        assertTrue(eventos.get(0).contains("versao=\"1.00\""), eventos.get(0));
        assertTrue(eventos.get(1).contains("versao=\"1.02\""), eventos.get(1));
        assertEquals(List.of(
            "POST /SefinNacional/nfse/" + CHAVE + "/eventos",
            "POST /v2/nfse/" + CHAVE + "/eventos"), requisicoes);
    }

    private NfseContext contexto(Leiaute leiaute, boolean validarEsquema) {
        String base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        EndpointResolver enderecos = EndpointResolver.defaultResolver()
            .comSefin(Ambiente.HOMOLOGACAO, Leiaute.V1_01, URI.create(base + "/SefinNacional"))
            .comSefin(Ambiente.HOMOLOGACAO, Leiaute.V1_02, URI.create(base + "/v2"));
        return NfseContext.builder()
            .ambiente(Ambiente.HOMOLOGACAO)
            .leiaute(leiaute)
            .certificado(certificado)
            .endpointResolver(enderecos)
            .validarEsquema(validarEsquema)
            .tempoLimite(Duration.ofSeconds(5))
            .build();
    }

    private void iniciar(Sefin sefin) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", exchange -> {
            try {
                String corpo = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String caminho = exchange.getRequestURI().getPath();
                requisicoes.add(exchange.getRequestMethod() + " " + caminho);
                corpos.add(corpo);
                Resposta resposta = sefin.responder(exchange.getRequestMethod(), caminho, corpo);
                if (resposta != null) {
                    responder(exchange, resposta);
                }
            } finally {
                exchange.close();
            }
        });
        servidor.setExecutor(Executors.newSingleThreadExecutor());
        servidor.start();
    }

    private static void responder(HttpExchange exchange, Resposta resposta) throws IOException {
        byte[] bytes = resposta.corpo().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(resposta.status(), bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
    }

    private static String autorizada() {
        return "{\"chaveAcesso\":\"" + CHAVE + "\",\"nfseXmlGZipB64\":\"" + XmlPayloadCodec.gzipBase64(XML_NOTA) + "\"}";
    }

    private static String campo(String json, String nome) {
        String prefixo = "\"" + nome + "\":\"";
        int inicio = json.indexOf(prefixo);
        if (inicio < 0) {
            throw new AssertionError("JSON sem o campo " + nome + ": " + json);
        }
        inicio += prefixo.length();
        return json.substring(inicio, json.indexOf('"', inicio));
    }
}
