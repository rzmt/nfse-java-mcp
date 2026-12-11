package br.com.emissornfse.service;

import br.com.emissornfse.NfseContext;
import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.http.SefinClient;
import br.com.emissornfse.xml.XmlSigner;
import br.com.emissornfse.xml.XsdValidador;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsXmlBuilder;
import br.com.emissornfse.xml.evento.CancelamentoNfse;
import br.com.emissornfse.xml.evento.PedidoRegistroEventoXmlBuilder;

/** Operacoes do contribuinte na Sefin Nacional: emitir, consultar e cancelar NFS-e. */
public final class ContribuinteService implements CanalSefin {
    private final NfseContext context;
    private final SefinClient sefinClient;
    private final DpsXmlBuilder dpsXmlBuilder;
    private final PedidoRegistroEventoXmlBuilder eventoXmlBuilder;

    public ContribuinteService(NfseContext context) {
        this.context = context;
        this.sefinClient = new SefinClient(context);
        this.dpsXmlBuilder = new DpsXmlBuilder();
        this.eventoXmlBuilder = new PedidoRegistroEventoXmlBuilder();
    }

    public String consultar(String chaveAcesso) {
        return consultarNfse(chaveAcesso).body();
    }

    public NfseHttpResponse emitir(Dps dps) {
        return emitirDetalhado(dps).response();
    }

    /**
     * Gera, assina e envia a DPS numa chamada so. Para nao duplicar a nota quando a resposta se
     * perde, prefira {@link #assinar(Dps)} + {@link #transmissor()}.
     */
    public EmissaoNfseResult emitirDetalhado(Dps dps) {
        String xml = gerarXml(dps);
        String signedXml = assinarXml(xml);
        NfseHttpResponse response = sefinClient.emitirNfseXml(signedXml);
        return new EmissaoNfseResult(response, xml, signedXml);
    }

    /**
     * Gera e assina a DPS, sem enviar. O XML devolvido e o que deve ser gravado pela aplicacao antes
     * da transmissao e entregue ao {@link TransmissorDps}.
     */
    public String assinar(Dps dps) {
        return assinarXml(gerarXml(dps));
    }

    /** Transmissor que reenvia sem duplicar a nota. */
    public TransmissorDps transmissor() {
        return new TransmissorDps(this);
    }

    private String gerarXml(Dps dps) {
        if (dps.leiaute() != context.leiaute()) {
            throw new ContribuinteServiceException(
                "A DPS esta no leiaute " + dps.leiaute().versao() + " (versao=\"" + dps.versao()
                    + "\"), mas o contexto usa o leiaute " + context.leiaute().versao()
                    + ". Ajuste NfseContext.leiaute(...) ou a versao da DPS.");
        }
        return dpsXmlBuilder.build(comTipoAmbienteDoContexto(dps));
    }

    private String assinarXml(String xml) {
        String assinado = XmlSigner.signInfDps(xml, certificado("emitir DPS"));
        if (context.validarEsquema()) {
            XsdValidador.exigirValido(assinado, XsdValidador.Documento.DPS, context.leiaute());
        }
        return assinado;
    }

    private CertificadoA1 certificado(String operacao) {
        return context.certificado().orElseThrow(
            () -> new ContribuinteServiceException("Certificado A1 e obrigatorio para " + operacao + "."));
    }

    // O tpAmb da DPS sempre segue o ambiente do contexto (= o endpoint usado). Sem isso,
    // um tpAmb divergente do endpoint faz a SEFIN rejeitar com E0006.
    private Dps comTipoAmbienteDoContexto(Dps dps) {
        int tpAmb = context.ambiente().tipoAmbiente();
        if (dps.infDps().tipoAmbiente() == tpAmb) {
            return dps;
        }
        return new Dps(dps.versao(), dps.infDps().withTipoAmbiente(tpAmb));
    }

    /** Envia uma DPS ja assinada. */
    @Override
    public NfseHttpResponse emitirXml(String dpsXml) {
        if (context.validarEsquema()) {
            XsdValidador.exigirValido(dpsXml, XsdValidador.Documento.DPS, context.leiaute());
        }
        return sefinClient.emitirNfseXml(dpsXml);
    }

    public NfseHttpResponse cancelar(CancelamentoNfse cancelamento) {
        String xml = eventoXmlBuilder.buildCancelamento(
            context.ambiente().tipoAmbiente(), context.leiaute(), cancelamento);
        String signedXml = XmlSigner.signElement(xml, "infPedReg", certificado("cancelar NFS-e"));
        if (context.validarEsquema()) {
            XsdValidador.exigirValido(signedXml, XsdValidador.Documento.PEDIDO_REGISTRO_EVENTO, context.leiaute());
        }
        return sefinClient.registrarEventoXml(cancelamento.chaveAcesso(), signedXml);
    }

    @Override
    public NfseHttpResponse consultarNfse(String chaveAcesso) {
        return sefinClient.consultarNfse(chaveAcesso);
    }

    /** Consulta a NFS-e gerada a partir de uma DPS, pelo Id da DPS. */
    @Override
    public NfseHttpResponse consultarDps(String idDps) {
        return sefinClient.consultarDps(idDps);
    }

    public boolean verificarDps(String idDps) {
        return sefinClient.verificarDps(idDps);
    }

    public NfseHttpResponse registrarEventoXml(String chaveAcesso, String eventoXml) {
        return sefinClient.registrarEventoXml(chaveAcesso, eventoXml);
    }
}
