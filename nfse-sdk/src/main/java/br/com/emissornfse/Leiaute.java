package br.com.emissornfse;

/**
 * Versao do leiaute da NFS-e Nacional. Cada versao tem esquema XSD, estrutura de DPS e endereco de
 * producao proprios, e as duas convivem em producao desde dezembro/2026.
 */
public enum Leiaute {
    /**
     * NT 004 + NT 007. A DPS leva {@code versao="1.00"} ou {@code "1.01"} e vai para o Ambiente 1
     * ({@code /SefinNacional}). CNPJ e chave de acesso sao somente numericos.
     */
    V1_01("1.01"),
    /**
     * NT 009. A DPS leva {@code versao="1.02"} e vai para o Ambiente 2 ({@code /v2}). Aceita CNPJ
     * alfanumerico e exige {@code finNFSe} e {@code indDest} na DPS.
     */
    V1_02("1.02");

    private final String versao;

    Leiaute(String versao) {
        this.versao = versao;
    }

    /** Valor do atributo {@code versao} que este leiaute grava na DPS e no pedido de evento. */
    public String versao() {
        return versao;
    }

    public boolean aceitaCnpjAlfanumerico() {
        return this == V1_02;
    }

    /** Leiaute que valida uma DPS com o atributo {@code versao} informado. */
    public static Leiaute daVersao(String versaoDps) {
        if (versaoDps == null || versaoDps.isBlank()) {
            throw new IllegalArgumentException("versao da DPS e obrigatoria.");
        }
        return switch (versaoDps.trim()) {
            case "1.00", "1.01" -> V1_01;
            case "1.02" -> V1_02;
            default -> throw new IllegalArgumentException(
                "Versao de DPS desconhecida: " + versaoDps + " (use 1.00, 1.01 ou 1.02).");
        };
    }
}
