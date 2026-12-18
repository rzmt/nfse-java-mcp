package br.com.emissornfse.internal;

/** O formato do CPF e do CNPJ, para as mensagens de erro. Uso interno: a API pode mudar sem aviso. */
public final class FormatoDocumento {

    /** O formato do CPF. */
    public static final String CPF = "o CPF tem 11 digitos";

    /** O formato do CNPJ, numerico ou alfanumerico (IN RFB 2.229/2024). */
    public static final String CNPJ = "o CNPJ tem 12 letras ou digitos seguidos de 2 digitos verificadores";

    private FormatoDocumento() {
    }
}
