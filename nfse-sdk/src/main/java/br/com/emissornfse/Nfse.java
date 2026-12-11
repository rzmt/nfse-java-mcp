package br.com.emissornfse;

import br.com.emissornfse.service.ContribuinteService;
import br.com.emissornfse.service.DanfseService;
import br.com.emissornfse.service.TransmissorDps;

/**
 * Ponto de entrada da SDK para um emitente: emissao, consulta, cancelamento e transmissao segura.
 *
 * <p>Crie uma instancia por emitente (certificado) e reutilize: ela mantem o cliente HTTP, com as
 * conexoes e a sessao TLS ja abertas, e pode ser usada por varias threads ao mesmo tempo. Criar uma
 * instancia nova a cada nota refaz o TLS e abre um cliente HTTP por chamada.
 */
@SuppressWarnings("deprecation")
public final class Nfse {
    private final ContribuinteService contribuinteService;
    private final DanfseService danfseService;

    public Nfse(NfseContext context) {
        this.contribuinteService = new ContribuinteService(context);
        this.danfseService = new DanfseService(context);
    }

    public ContribuinteService contribuinte() {
        return contribuinteService;
    }

    /** Transmissor que reenvia uma DPS assinada sem duplicar a nota. */
    public TransmissorDps transmissor() {
        return contribuinteService.transmissor();
    }

    /**
     * Download do DANFSe pela API oficial, que a NT 008/2026 mandou desligar. Para gerar o PDF a
     * partir do XML, use a biblioteca xml-danfse-br.
     *
     * @deprecated use a biblioteca xml-danfse-br
     */
    @Deprecated
    public DanfseService danfse() {
        return danfseService;
    }
}
