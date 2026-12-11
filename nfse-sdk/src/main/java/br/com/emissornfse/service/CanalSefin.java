package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpResponse;

/** O que o {@link TransmissorDps} precisa da Sefin. Existe para os testes trocarem a rede por um roteiro. */
interface CanalSefin {
    NfseHttpResponse emitirXml(String dpsXml);

    NfseHttpResponse consultarDps(String idDps);

    NfseHttpResponse consultarNfse(String chaveAcesso);
}
