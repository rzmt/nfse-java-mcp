package br.com.emissornfse.api;

import br.com.emissornfse.Ambiente;
import br.com.emissornfse.Leiaute;
import br.com.emissornfse.Nfse;
import br.com.emissornfse.NfseContext;
import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.http.EndpointResolver;
import br.com.emissornfse.http.NfseBinaryResponse;
import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.service.Rejeicao;
import br.com.emissornfse.service.ResultadoEmissao;
import br.com.emissornfse.service.SuccessfulXmlLogger;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsReemissao;
import br.com.emissornfse.xml.dps.DpsXmlReader;
import br.com.emissornfse.xml.evento.CancelamentoNfse;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Facade de alto nivel da SDK: uma chamada por operacao de NFS-e, usada pela CLI.
 * Centraliza a trava de producao: operacoes de escrita em PRODUCAO exigem confirmacao explicita.
 * Sem dependencias externas (mantem a SDK zero-dep).
 */
public final class NfseRunner {

    private NfseRunner() {
    }

    /**
     * @param statusHttp status da resposta que decidiu o resultado; numa emissao pendente, o da ultima
     *     resposta ao envio, ou 0 se o envio nao teve resposta
     * @param sucesso a NFS-e foi autorizada
     * @param corpo corpo da mesma resposta de {@code statusHttp}; {@code null} se nao houve resposta
     * @param pendente nao deu para confirmar se a nota foi criada; reenvie o arquivo de
     *     {@code xmlLogPath} com {@link #retomar}, sem montar outra DPS
     * @param erros rejeicoes da Sefin, quando a DPS foi recusada
     * @param xmlLogPath arquivo com a DPS assinada (gravado quando autorizada ou pendente)
     * @param nfseXml XML autorizado da NFS-e, ja descompactado; {@code null} se nao foi obtido
     * @param consulta numa emissao pendente, a resposta da consulta pelo Id da DPS; {@code null} se
     *     a consulta nao foi feita ou nao teve resposta
     */
    public record EmissaoResult(int statusHttp, boolean sucesso, String ambiente,
                                String chaveAcesso, String corpo, String xmlLogPath,
                                boolean pendente, String idDps, List<Rejeicao> erros, String motivoPendencia,
                                String nfseXml, RespostaSimples consulta) {
    }

    public record RespostaSimples(int statusHttp, boolean sucesso, String ambiente, String corpo) {
    }

    public record PdfResult(int statusHttp, boolean sucesso, String ambiente,
                            String caminho, int bytes, String corpo) {
    }

    public record CertInfo(String alias, String cpfCnpj, String subject, String issuer,
                           String validoDe, String validoAte, boolean expirado) {
    }

    public static CertInfo cert(CertificadoA1 cert) {
        return new CertInfo(
            cert.alias(),
            cert.cpfCnpj().orElse(null),
            cert.subject(),
            cert.issuer(),
            cert.validFrom().toString(),
            cert.validUntil().toString(),
            cert.isExpired(Clock.systemUTC())
        );
    }

    /** Emite no leiaute 1.01, salvo se o payload pedir outro em {@code versaoDps}. */
    public static EmissaoResult emitir(EmitirNfseRequest request, Ambiente ambiente,
                                       CertificadoA1 cert, boolean confirmarProducao) {
        return emitir(request, ambiente, Leiaute.V1_01, cert, confirmarProducao);
    }

    /**
     * Emite a partir do payload. O leiaute informado vale quando o payload nao traz {@code versaoDps};
     * se trouxer, a versao do payload decide o leiaute e o endereco.
     */
    public static EmissaoResult emitir(EmitirNfseRequest request, Ambiente ambiente, Leiaute leiautePadrao,
                                       CertificadoA1 cert, boolean confirmarProducao) {
        exigirConfirmacaoProducao(ambiente, confirmarProducao);
        validarCertificado(cert);
        // Quando o prestador nao informa documento, herdamos o do certificado — que precisa existir.
        String cpfCnpjPrestador = cert.cpfCnpj().orElseThrow(() -> new IllegalStateException(
            "Nao foi possivel extrair CPF/CNPJ do certificado; informe o documento do prestador no payload."));
        Dps dps = request.toDps(cpfCnpjPrestador, leiautePadrao);
        return emitirDps(dps, ambiente, cert, "emitir");
    }

    public static EmissaoResult emitirDeExemplo(String xmlExemplo, DpsReemissao.Overrides overrides,
                                                Ambiente ambiente, CertificadoA1 cert, boolean confirmarProducao) {
        exigirConfirmacaoProducao(ambiente, confirmarProducao);
        validarCertificado(cert);
        Dps exemplo = DpsXmlReader.read(xmlExemplo);
        Dps dps = DpsReemissao.reemitir(exemplo, overrides);
        return emitirDps(dps, ambiente, cert, "emitir-de-exemplo");
    }

    /**
     * Retoma uma emissao que terminou pendente, a partir do arquivo da DPS assinada. Consulta a Sefin
     * antes de reenviar, para nao duplicar a nota.
     */
    public static EmissaoResult retomar(String dpsAssinada, Ambiente ambiente,
                                        CertificadoA1 cert, boolean confirmarProducao) {
        exigirConfirmacaoProducao(ambiente, confirmarProducao);
        validarCertificado(cert);
        Dps dps = DpsXmlReader.read(dpsAssinada);
        Nfse nfse = nfse(ambiente, dps.leiaute(), cert);
        return resultado(nfse.transmissor().retomar(dpsAssinada), dpsAssinada, ambiente, "retomar");
    }

    // Assina, grava a DPS e so entao transmite: se a resposta se perder, o arquivo permite retomar.
    private static EmissaoResult emitirDps(Dps dps, Ambiente ambiente, CertificadoA1 cert, String operacao) {
        Nfse nfse = nfse(ambiente, dps.leiaute(), cert);
        String assinada = nfse.contribuinte().assinar(dps);
        return resultado(nfse.transmissor().enviar(assinada), assinada, ambiente, operacao);
    }

    static EmissaoResult resultado(ResultadoEmissao resultado, String assinada, Ambiente ambiente,
                                   String operacao) {
        String rotulo = ambienteLabel(ambiente) + "-" + operacao;
        return switch (resultado) {
            case ResultadoEmissao.Autorizada autorizada -> new EmissaoResult(
                autorizada.resposta().statusHttp(), true, ambienteLabel(ambiente), autorizada.chaveAcesso(),
                autorizada.resposta().corpo(),
                caminho(SuccessfulXmlLogger.save(rotulo, autorizada.chaveAcesso(), assinada)),
                false, autorizada.idDps(), List.of(), null, autorizada.nfseXml(), null);
            case ResultadoEmissao.Rejeitada rejeitada -> new EmissaoResult(
                rejeitada.resposta().statusHttp(), false, ambienteLabel(ambiente), null,
                rejeitada.resposta().corpo(), null, false, rejeitada.idDps(), rejeitada.rejeicoes(), null, null,
                null);
            // Mesmo pendente, o que a Sefin respondeu ao envio e a consulta vai para a saida.
            case ResultadoEmissao.Pendente pendente -> new EmissaoResult(
                pendente.respostaEnvio() == null ? 0 : pendente.respostaEnvio().statusHttp(),
                false, ambienteLabel(ambiente), null,
                pendente.respostaEnvio() == null ? null : pendente.respostaEnvio().corpo(),
                caminho(SuccessfulXmlLogger.save(rotulo + "-PENDENTE", pendente.idDps(), assinada)),
                true, pendente.idDps(),
                pendente.respostaEnvio() == null ? List.of() : pendente.respostaEnvio().erros(),
                pendente.motivo(), null,
                pendente.respostaConsulta() == null ? null : new RespostaSimples(
                    pendente.respostaConsulta().statusHttp(), pendente.respostaConsulta().sucessoHttp(),
                    ambienteLabel(ambiente), pendente.respostaConsulta().corpo()));
        };
    }

    private static String caminho(Path arquivo) {
        return arquivo.toAbsolutePath().normalize().toString();
    }

    public static RespostaSimples consultar(String chaveAcesso, Ambiente ambiente, CertificadoA1 cert) {
        return consultar(chaveAcesso, ambiente, Leiaute.V1_01, cert);
    }

    public static RespostaSimples consultar(String chaveAcesso, Ambiente ambiente, Leiaute leiaute,
                                            CertificadoA1 cert) {
        NfseHttpResponse response = nfse(ambiente, leiaute, cert).contribuinte().consultarNfse(chaveAcesso);
        return new RespostaSimples(response.statusCode(), response.isSuccessful(), ambienteLabel(ambiente), response.body());
    }

    /** Consulta a NFS-e gerada a partir de uma DPS, pelo Id da DPS. */
    public static RespostaSimples consultarDps(String idDps, Ambiente ambiente, Leiaute leiaute,
                                               CertificadoA1 cert) {
        NfseHttpResponse response = nfse(ambiente, leiaute, cert).contribuinte().consultarDps(idDps);
        return new RespostaSimples(response.statusCode(), response.isSuccessful(), ambienteLabel(ambiente), response.body());
    }

    public static RespostaSimples cancelar(String chaveAcesso, String cpfCnpjAutor, int numeroPedido,
                                           String codigoMotivo, String descricaoMotivo,
                                           Ambiente ambiente, CertificadoA1 cert, boolean confirmarProducao) {
        return cancelar(chaveAcesso, cpfCnpjAutor, numeroPedido, codigoMotivo, descricaoMotivo, ambiente,
            Leiaute.V1_01, cert, confirmarProducao);
    }

    public static RespostaSimples cancelar(String chaveAcesso, String cpfCnpjAutor, int numeroPedido,
                                           String codigoMotivo, String descricaoMotivo,
                                           Ambiente ambiente, Leiaute leiaute, CertificadoA1 cert,
                                           boolean confirmarProducao) {
        exigirConfirmacaoProducao(ambiente, confirmarProducao);
        validarCertificado(cert);
        String autor = (cpfCnpjAutor == null || cpfCnpjAutor.isBlank()) ? cert.cpfCnpj().orElse(null) : cpfCnpjAutor;
        CancelamentoNfse cancelamento = new CancelamentoNfse(
            chaveAcesso, autor, OffsetDateTime.now(), numeroPedido, codigoMotivo, descricaoMotivo,
            EmitirNfseRequest.VERSAO_APLICATIVO);
        NfseHttpResponse response = nfse(ambiente, leiaute, cert).contribuinte().cancelar(cancelamento);
        return new RespostaSimples(response.statusCode(), response.isSuccessful(), ambienteLabel(ambiente), response.body());
    }

    /**
     * @deprecated a API oficial de download do DANFSe foi mandada desligar pela NT 008/2026; gere o
     *     PDF a partir do XML com a biblioteca xml-danfse-br.
     */
    @Deprecated
    @SuppressWarnings("deprecation")
    public static PdfResult baixarPdf(String chaveAcesso, Path saida, Ambiente ambiente, CertificadoA1 cert) {
        NfseBinaryResponse response = nfse(ambiente, Leiaute.V1_01, cert).danfse().baixarPdf(chaveAcesso, saida);
        return new PdfResult(
            response.statusCode(),
            response.isSuccessful(),
            ambienteLabel(ambiente),
            response.isSuccessful() ? saida.toAbsolutePath().normalize().toString() : null,
            response.body().length,
            response.isSuccessful() ? null : new String(response.body())
        );
    }

    public static CertificadoA1 carregarCertificado(String caminho, String senha) {
        return CertificadoA1.fromFile(Path.of(caminho), senha.toCharArray());
    }

    public static Ambiente ambiente(String valor) {
        if (valor == null || valor.isBlank() || valor.equalsIgnoreCase("homologacao")) {
            return Ambiente.HOMOLOGACAO;
        }
        if (valor.equalsIgnoreCase("producao")) {
            return Ambiente.PRODUCAO;
        }
        throw new IllegalArgumentException("Ambiente invalido: " + valor + " (use homologacao ou producao).");
    }

    /** Converte "1.01" ou "1.02" (ou vazio, que vale 1.01) no leiaute. */
    public static Leiaute leiaute(String valor) {
        if (valor == null || valor.isBlank()) {
            return Leiaute.V1_01;
        }
        return Leiaute.daVersao(valor);
    }

    // Assinar com certificado fora da validade gera documento invalido — falha cedo, antes da rede.
    private static void validarCertificado(CertificadoA1 cert) {
        if (cert.isExpired(Clock.systemUTC())) {
            throw new IllegalStateException(
                "Certificado A1 fora da validade (valido de " + cert.validFrom() + " a " + cert.validUntil()
                    + "); nao e possivel emitir/cancelar.");
        }
    }

    private static void exigirConfirmacaoProducao(Ambiente ambiente, boolean confirmarProducao) {
        if (ambiente == Ambiente.PRODUCAO && !confirmarProducao) {
            throw new IllegalStateException(
                "Emissao em PRODUCAO cria documento fiscal REAL. Confirme explicitamente "
                    + "(CLI: --confirmar-producao).");
        }
    }

    private static Nfse nfse(Ambiente ambiente, Leiaute leiaute, CertificadoA1 cert) {
        return new Nfse(NfseContext.builder()
            .ambiente(ambiente)
            .leiaute(leiaute)
            .certificado(cert)
            .endpointResolver(enderecos(ambiente, leiaute))
            .build());
    }

    /**
     * Enderecos padrao, salvo se a propriedade de sistema {@code nfse.sefin.url} ou a variavel de
     * ambiente {@code NFSE_SEFIN_URL} indicar outra URL base da Sefin para o ambiente e o leiaute
     * em uso (por exemplo, para testar um endereco novo antes de ele virar padrao).
     */
    static EndpointResolver enderecos(Ambiente ambiente, Leiaute leiaute) {
        String url = System.getProperty("nfse.sefin.url");
        if (url == null || url.isBlank()) {
            url = System.getenv("NFSE_SEFIN_URL");
        }
        EndpointResolver padrao = EndpointResolver.defaultResolver();
        if (url == null || url.isBlank()) {
            return padrao;
        }
        return padrao.comSefin(ambiente, leiaute, URI.create(url.trim()));
    }

    private static String ambienteLabel(Ambiente ambiente) {
        return ambiente.name().toLowerCase();
    }
}
