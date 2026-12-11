package br.com.emissornfse;

import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.http.EndpointResolver;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Configuracao de uma conexao com a Sefin Nacional: ambiente, leiaute e certificado. Cada emitente
 * (certificado) tem o seu contexto; um contexto pode ser reutilizado e compartilhado entre threads.
 */
public final class NfseContext {
    private static final Duration TEMPO_LIMITE_PADRAO = Duration.ofSeconds(30);

    private final Ambiente ambiente;
    private final Leiaute leiaute;
    private final CertificadoA1 certificado;
    private final String certificatePath;
    private final EndpointResolver endpointResolver;
    private final boolean validarEsquema;
    private final Duration tempoLimite;

    private NfseContext(Builder builder) {
        this.ambiente = Objects.requireNonNull(builder.ambiente, "ambiente is required");
        this.leiaute = Objects.requireNonNullElse(builder.leiaute, Leiaute.V1_01);
        this.certificado = builder.certificado;
        this.certificatePath = builder.certificatePath;
        this.endpointResolver = Objects.requireNonNullElseGet(
            builder.endpointResolver,
            EndpointResolver::defaultResolver
        );
        this.validarEsquema = builder.validarEsquema;
        this.tempoLimite = Objects.requireNonNullElse(builder.tempoLimite, TEMPO_LIMITE_PADRAO);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Ambiente ambiente() {
        return ambiente;
    }

    /** Leiaute das DPS e dos eventos deste contexto, que tambem define o endereco de producao. */
    public Leiaute leiaute() {
        return leiaute;
    }

    public Optional<CertificadoA1> certificado() {
        return Optional.ofNullable(certificado);
    }

    public String certificatePath() {
        return certificatePath;
    }

    public EndpointResolver endpointResolver() {
        return endpointResolver;
    }

    /** Se a SDK valida DPS e eventos contra o XSD oficial antes de enviar. */
    public boolean validarEsquema() {
        return validarEsquema;
    }

    /** Tempo limite de conexao e de cada requisicao. */
    public Duration tempoLimite() {
        return tempoLimite;
    }

    public static final class Builder {
        private Ambiente ambiente;
        private Leiaute leiaute;
        private CertificadoA1 certificado;
        private String certificatePath;
        private EndpointResolver endpointResolver;
        private boolean validarEsquema;
        private Duration tempoLimite;

        private Builder() {
        }

        public Builder ambiente(Ambiente ambiente) {
            this.ambiente = ambiente;
            return this;
        }

        /** Padrao: {@link Leiaute#V1_01}. */
        public Builder leiaute(Leiaute leiaute) {
            this.leiaute = leiaute;
            return this;
        }

        public Builder certificado(CertificadoA1 certificado) {
            this.certificado = certificado;
            return this;
        }

        public Builder certificatePath(String certificatePath) {
            this.certificatePath = certificatePath;
            return this;
        }

        public Builder endpointResolver(EndpointResolver endpointResolver) {
            this.endpointResolver = endpointResolver;
            return this;
        }

        /**
         * Valida DPS e eventos contra o XSD oficial antes de enviar, falhando com a mensagem do
         * esquema em vez da rejeicao generica da Sefin. Padrao: desligado.
         */
        public Builder validarEsquema(boolean validarEsquema) {
            this.validarEsquema = validarEsquema;
            return this;
        }

        /** Tempo limite de conexao e de cada requisicao. Padrao: 30 segundos. */
        public Builder tempoLimite(Duration tempoLimite) {
            this.tempoLimite = tempoLimite;
            return this;
        }

        public NfseContext build() {
            return new NfseContext(this);
        }
    }
}
