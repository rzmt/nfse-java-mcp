package br.com.emissornfse.internal;

import br.com.emissornfse.Leiaute;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A chave de acesso da NFS-e (tipo TSChaveNFSe dos esquemas), na nota substituida e no cancelamento.
 * Uso interno: a API pode mudar sem aviso.
 */
public final class ChaveAcesso {
    private static final Pattern V1_01 = Pattern.compile("[0-9]{50}");
    // No 1.02 podem ter letras o CPF ou CNPJ do emitente (posicoes 10 a 23) e as posicoes 46 a 49.
    private static final Pattern V1_02 = Pattern.compile("[0-9]{9}[0-9A-Z]{14}[0-9]{22}[0-9A-Z]{4}[0-9]");

    private ChaveAcesso() {
    }

    /** A chave como o esquema a aceita: sem espacos nas pontas e em maiusculas. */
    public static String normalizar(String chave) {
        return chave == null ? null : chave.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * A causa da recusa, ou {@code null} se o esquema do leiaute aceita a chave (ja normalizada).
     *
     * @param campo o nome da chave na mensagem, como "A chave da NFS-e substituida (chSubstda)"
     * @param comoUsarO102 como pedir o leiaute 1.02, para a chave com letras no 1.01
     */
    public static String problema(String chave, Leiaute leiaute, String campo, String comoUsarO102) {
        if (padrao(leiaute).matcher(chave).matches()) {
            return null;
        }
        if (leiaute != Leiaute.V1_02 && V1_02.matcher(chave).matches()) {
            return campo + " tem letras, e chave com letras so existe no leiaute 1.02: " + comoUsarO102;
        }
        return campo + " esta fora do formato do leiaute " + leiaute.versao() + ": "
            + (leiaute == Leiaute.V1_02
                ? "50 posicoes, com letras so nas posicoes 10 a 23 e 46 a 49"
                : "50 digitos")
            + " (recebido: " + chave.length() + " posicoes).";
    }

    private static Pattern padrao(Leiaute leiaute) {
        return leiaute == Leiaute.V1_02 ? V1_02 : V1_01;
    }
}
