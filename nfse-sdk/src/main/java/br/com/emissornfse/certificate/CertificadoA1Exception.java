package br.com.emissornfse.certificate;

public class CertificadoA1Exception extends RuntimeException {

    /** Por que o certificado nao pode ser usado, para a aplicacao dar a mensagem certa. */
    public enum Motivo {
        /** O arquivo indicado nao existe. */
        ARQUIVO_NAO_ENCONTRADO,
        /** O arquivo existe, mas nao pode ser lido (permissao, erro de disco). */
        ARQUIVO_ILEGIVEL,
        /** A senha informada nao abre o certificado. */
        SENHA_INCORRETA,
        /** O conteudo nao e um PKCS#12 (.pfx/.p12) valido. */
        ARQUIVO_INVALIDO,
        /** O PKCS#12 abre, mas nao traz chave privada ou certificado X.509 utilizavel. */
        SEM_CHAVE_PRIVADA,
        /** O certificado esta fora do periodo de validade. */
        FORA_DA_VALIDADE,
        /** Outra falha ao acessar o certificado. */
        OUTRO
    }

    private final Motivo motivo;

    public CertificadoA1Exception(String message) {
        this(Motivo.OUTRO, message, null);
    }

    public CertificadoA1Exception(String message, Throwable cause) {
        this(Motivo.OUTRO, message, cause);
    }

    public CertificadoA1Exception(Motivo motivo, String message) {
        this(motivo, message, null);
    }

    public CertificadoA1Exception(Motivo motivo, String message, Throwable cause) {
        super(message, cause);
        this.motivo = motivo;
    }

    public Motivo motivo() {
        return motivo;
    }
}
