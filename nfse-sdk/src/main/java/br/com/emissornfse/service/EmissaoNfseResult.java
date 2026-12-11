package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpResponse;

public record EmissaoNfseResult(NfseHttpResponse response, String xml, String signedXml) {
}
