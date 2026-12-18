package br.com.emissornfse;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * CPF e CNPJ como a NFS-e Nacional os recebe: sem mascara e, no CNPJ alfanumerico (IN RFB
 * 2.229/2024), com as letras em maiusculas.
 */
public final class Documentos {
    private static final Pattern CPF = Pattern.compile("[0-9]{11}");
    private static final Pattern CNPJ = Pattern.compile("[0-9A-Z]{12}[0-9]{2}");
    private static final Pattern SO_DIGITOS = Pattern.compile("[0-9]+");

    /** O formato do CPF, para mensagens de erro. */
    public static final String FORMATO_CPF = "o CPF tem 11 digitos";
    /** O formato do CNPJ, numerico ou alfanumerico (IN RFB 2.229/2024), para mensagens de erro. */
    public static final String FORMATO_CNPJ = "o CNPJ tem 12 letras ou digitos seguidos de 2 digitos verificadores";

    private Documentos() {
    }

    /** Tira pontos, barras, tracos e espacos e passa as letras para maiusculas. Nao valida. */
    public static String normalizar(String cpfCnpj) {
        Objects.requireNonNull(cpfCnpj, "cpfCnpj is required");
        return cpfCnpj.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    /** {@code true} para 11 digitos. Recebe o documento ja normalizado. */
    public static boolean ehCpf(String documento) {
        return documento != null && CPF.matcher(documento).matches();
    }

    /**
     * {@code true} para 14 posicoes no formato do CNPJ: 12 alfanumericas e 2 digitos verificadores.
     * Vale tanto para o CNPJ numerico quanto para o alfanumerico. Recebe o documento ja normalizado.
     */
    public static boolean ehCnpj(String documento) {
        return documento != null && CNPJ.matcher(documento).matches();
    }

    /** {@code true} quando o CNPJ (ja normalizado) tem ao menos uma letra. */
    public static boolean ehCnpjAlfanumerico(String documento) {
        return ehCnpj(documento) && !SO_DIGITOS.matcher(documento).matches();
    }
}
