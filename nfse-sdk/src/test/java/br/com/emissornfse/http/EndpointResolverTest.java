package br.com.emissornfse.http;

import br.com.emissornfse.Ambiente;
import java.net.URI;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EndpointResolverTest {

    @Test
    void shouldResolveOfficialSefinEndpoints() {
        EndpointResolver resolver = EndpointResolver.defaultResolver();

        assertEquals(
            URI.create("https://sefin.producaorestrita.nfse.gov.br/SefinNacional"),
            resolver.sefin(Ambiente.HOMOLOGACAO)
        );
        assertEquals(
            URI.create("https://sefin.nfse.gov.br/SefinNacional"),
            resolver.sefin(Ambiente.PRODUCAO)
        );
    }

    @Test
    void shouldAllowCustomSefinEndpointsForTests() {
        EndpointResolver resolver = EndpointResolver.withSefinEndpoints(
            URI.create("https://homologacao.example.test"),
            URI.create("https://producao.example.test")
        );

        assertEquals(URI.create("https://homologacao.example.test"), resolver.sefin(Ambiente.HOMOLOGACAO));
        assertEquals(URI.create("https://producao.example.test"), resolver.sefin(Ambiente.PRODUCAO));
    }

    @Test
    void producaoTemUmEnderecoPorLeiauteEAProducaoRestritaUmSo() {
        EndpointResolver resolver = EndpointResolver.defaultResolver();

        assertEquals(URI.create("https://sefin.nfse.gov.br/SefinNacional"),
            resolver.sefin(Ambiente.PRODUCAO, br.com.emissornfse.Leiaute.V1_01));
        assertEquals(URI.create("https://sefin.nfse.gov.br/v2"),
            resolver.sefin(Ambiente.PRODUCAO, br.com.emissornfse.Leiaute.V1_02));
        assertEquals(resolver.sefin(Ambiente.HOMOLOGACAO, br.com.emissornfse.Leiaute.V1_01),
            resolver.sefin(Ambiente.HOMOLOGACAO, br.com.emissornfse.Leiaute.V1_02));
    }

    @Test
    void trocaOEnderecoDeUmLeiauteSemAfetarOOutro() {
        EndpointResolver padrao = EndpointResolver.defaultResolver();
        EndpointResolver ajustado = padrao.comSefin(
            Ambiente.PRODUCAO, br.com.emissornfse.Leiaute.V1_02, URI.create("https://proxy.example.test/v2"));

        assertEquals(URI.create("https://proxy.example.test/v2"),
            ajustado.sefin(Ambiente.PRODUCAO, br.com.emissornfse.Leiaute.V1_02));
        assertEquals(URI.create("https://sefin.nfse.gov.br/SefinNacional"),
            ajustado.sefin(Ambiente.PRODUCAO, br.com.emissornfse.Leiaute.V1_01));
        assertEquals(URI.create("https://sefin.nfse.gov.br/v2"),
            padrao.sefin(Ambiente.PRODUCAO, br.com.emissornfse.Leiaute.V1_02));
    }
}
