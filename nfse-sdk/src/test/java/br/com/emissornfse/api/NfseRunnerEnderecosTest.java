package br.com.emissornfse.api;

import br.com.emissornfse.Ambiente;
import br.com.emissornfse.Leiaute;
import br.com.emissornfse.http.EndpointResolver;
import java.net.URI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NfseRunnerEnderecosTest {

    @AfterEach
    void limparPropriedade() {
        System.clearProperty("nfse.sefin.url");
    }

    @Test
    void semTrocaUsaOsEnderecosPadrao() {
        EndpointResolver padrao = EndpointResolver.defaultResolver();
        EndpointResolver usado = NfseRunner.enderecos(Ambiente.PRODUCAO, Leiaute.V1_02);

        for (Ambiente ambiente : Ambiente.values()) {
            for (Leiaute leiaute : Leiaute.values()) {
                assertEquals(padrao.sefin(ambiente, leiaute), usado.sefin(ambiente, leiaute));
            }
        }
    }

    @Test
    void trocaSoOEnderecoDoAmbienteEDoLeiauteEmUso() {
        System.setProperty("nfse.sefin.url", " https://sefin.producaorestrita.nfse.gov.br/API/SefinNacional ");

        EndpointResolver usado = NfseRunner.enderecos(Ambiente.HOMOLOGACAO, Leiaute.V1_02);

        assertEquals(URI.create("https://sefin.producaorestrita.nfse.gov.br/API/SefinNacional"),
            usado.sefin(Ambiente.HOMOLOGACAO, Leiaute.V1_02));
        assertEquals(URI.create("https://sefin.producaorestrita.nfse.gov.br/SefinNacional"),
            usado.sefin(Ambiente.HOMOLOGACAO, Leiaute.V1_01));
        assertEquals(URI.create("https://sefin.nfse.gov.br/v2"), usado.sefin(Ambiente.PRODUCAO, Leiaute.V1_02));
    }
}
