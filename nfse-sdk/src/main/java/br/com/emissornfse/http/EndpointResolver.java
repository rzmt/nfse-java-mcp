package br.com.emissornfse.http;

import br.com.emissornfse.Ambiente;
import br.com.emissornfse.Leiaute;
import java.net.URI;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Enderecos da Sefin Nacional por ambiente e leiaute. Em producao os dois leiautes tem enderecos
 * diferentes: o 1.01 atende em {@code /SefinNacional} (Ambiente 1) e o 1.02 em {@code /v2}
 * (Ambiente 2). A producao restrita tem um endereco so.
 *
 * <p>Na producao restrita a pagina oficial lista {@code /API/SefinNacional}; esta classe usa
 * {@code /SefinNacional}, que e o endereco de sempre e continua respondendo. Se ele deixar de
 * funcionar, troque com {@link #comSefin(Ambiente, Leiaute, URI)}.
 *
 * <p>Fonte: <a href="https://www.gov.br/nfse/pt-br/biblioteca/documentacao-tecnica/apis-prod-restrita-e-producao">
 * enderecos das APIs em producao restrita e em producao</a>, conferida em 11/12/2026.
 */
public final class EndpointResolver {
    private static final URI SEFIN_HOMOLOGACAO = URI.create(
        "https://sefin.producaorestrita.nfse.gov.br/SefinNacional"
    );
    private static final URI SEFIN_PRODUCAO_V1_01 = URI.create("https://sefin.nfse.gov.br/SefinNacional");
    private static final URI SEFIN_PRODUCAO_V1_02 = URI.create("https://sefin.nfse.gov.br/v2");
    private static final URI DANFSE_HOMOLOGACAO = URI.create("https://adn.producaorestrita.nfse.gov.br/danfse");
    private static final URI DANFSE_PRODUCAO = URI.create("https://adn.nfse.gov.br/danfse");

    private final Map<Leiaute, Map<Ambiente, URI>> sefinEndpoints;
    private final Map<Ambiente, URI> danfseEndpoints;

    private EndpointResolver(Map<Leiaute, Map<Ambiente, URI>> sefinEndpoints, Map<Ambiente, URI> danfseEndpoints) {
        EnumMap<Leiaute, Map<Ambiente, URI>> copia = new EnumMap<>(Leiaute.class);
        sefinEndpoints.forEach((leiaute, enderecos) -> copia.put(leiaute, new EnumMap<>(enderecos)));
        this.sefinEndpoints = copia;
        this.danfseEndpoints = new EnumMap<>(danfseEndpoints);
    }

    public static EndpointResolver defaultResolver() {
        EnumMap<Leiaute, Map<Ambiente, URI>> sefin = new EnumMap<>(Leiaute.class);
        sefin.put(Leiaute.V1_01, enderecos(SEFIN_HOMOLOGACAO, SEFIN_PRODUCAO_V1_01));
        sefin.put(Leiaute.V1_02, enderecos(SEFIN_HOMOLOGACAO, SEFIN_PRODUCAO_V1_02));
        return new EndpointResolver(sefin, enderecos(DANFSE_HOMOLOGACAO, DANFSE_PRODUCAO));
    }

    /** Usa os mesmos enderecos da Sefin para os dois leiautes (util em testes e proxies). */
    public static EndpointResolver withSefinEndpoints(URI homologacao, URI producao) {
        Objects.requireNonNull(homologacao, "homologacao is required");
        Objects.requireNonNull(producao, "producao is required");

        return defaultResolver().withSefin(homologacao, producao);
    }

    public static EndpointResolver withEndpoints(
        URI sefinHomologacao,
        URI sefinProducao,
        URI danfseHomologacao,
        URI danfseProducao
    ) {
        Objects.requireNonNull(sefinHomologacao, "sefinHomologacao is required");
        Objects.requireNonNull(sefinProducao, "sefinProducao is required");
        Objects.requireNonNull(danfseHomologacao, "danfseHomologacao is required");
        Objects.requireNonNull(danfseProducao, "danfseProducao is required");

        EnumMap<Leiaute, Map<Ambiente, URI>> sefin = new EnumMap<>(Leiaute.class);
        for (Leiaute leiaute : Leiaute.values()) {
            sefin.put(leiaute, enderecos(sefinHomologacao, sefinProducao));
        }
        return new EndpointResolver(sefin, enderecos(danfseHomologacao, danfseProducao));
    }

    /** Copia deste resolvedor trocando o endereco da Sefin de um ambiente e leiaute. */
    public EndpointResolver comSefin(Ambiente ambiente, Leiaute leiaute, URI endereco) {
        Objects.requireNonNull(ambiente, "ambiente is required");
        Objects.requireNonNull(leiaute, "leiaute is required");
        Objects.requireNonNull(endereco, "endereco is required");

        EndpointResolver copia = new EndpointResolver(sefinEndpoints, danfseEndpoints);
        copia.sefinEndpoints.get(leiaute).put(ambiente, endereco);
        return copia;
    }

    public URI sefin(Ambiente ambiente, Leiaute leiaute) {
        Objects.requireNonNull(ambiente, "ambiente is required");
        Objects.requireNonNull(leiaute, "leiaute is required");
        URI endpoint = sefinEndpoints.get(leiaute).get(ambiente);
        if (endpoint == null) {
            throw new IllegalArgumentException(
                "Sem endpoint SEFIN configurado para " + ambiente + " no leiaute " + leiaute.versao());
        }
        return endpoint;
    }

    /** Endereco da Sefin no leiaute 1.01. Prefira {@link #sefin(Ambiente, Leiaute)}. */
    public URI sefin(Ambiente ambiente) {
        return sefin(ambiente, Leiaute.V1_01);
    }

    public URI danfse(Ambiente ambiente) {
        URI endpoint = danfseEndpoints.get(Objects.requireNonNull(ambiente, "ambiente is required"));
        if (endpoint == null) {
            throw new IllegalArgumentException("Ambiente sem endpoint DANFSe configurado: " + ambiente);
        }
        return endpoint;
    }

    private EndpointResolver withSefin(URI homologacao, URI producao) {
        EnumMap<Leiaute, Map<Ambiente, URI>> sefin = new EnumMap<>(Leiaute.class);
        for (Leiaute leiaute : Leiaute.values()) {
            sefin.put(leiaute, enderecos(homologacao, producao));
        }
        return new EndpointResolver(sefin, danfseEndpoints);
    }

    private static Map<Ambiente, URI> enderecos(URI homologacao, URI producao) {
        EnumMap<Ambiente, URI> enderecos = new EnumMap<>(Ambiente.class);
        enderecos.put(Ambiente.HOMOLOGACAO, homologacao);
        enderecos.put(Ambiente.PRODUCAO, producao);
        return enderecos;
    }
}
