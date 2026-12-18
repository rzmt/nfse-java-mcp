package br.com.emissornfse.xml.dps;

import br.com.emissornfse.Documentos;
import br.com.emissornfse.internal.FormatoDocumento;
import java.util.Objects;

public final class DpsIdGenerator {

    private DpsIdGenerator() {
    }

    /**
     * Monta o Id da DPS: "DPS" + municipio (7) + tipo de inscricao (1 CPF, 2 CNPJ) + inscricao (14,
     * CPF com zeros a esquerda) + serie (5) + numero (15). Aceita CNPJ alfanumerico, que so o
     * leiaute 1.02 valida.
     */
    public static String generate(String cpfCnpj, String codigoMunicipio, String serie, long numeroDps) {
        String documento = Documentos.normalizar(cpfCnpj);
        String municipio = onlyDigits(codigoMunicipio);
        String normalizedSerie = Objects.requireNonNull(serie, "serie is required");

        boolean cnpj = Documentos.ehCnpj(documento);
        if (!cnpj && !Documentos.ehCpf(documento)) {
            throw new IllegalArgumentException("CPF/CNPJ do emitente invalido: " + FormatoDocumento.CPF + ", e "
                + FormatoDocumento.CNPJ + " (recebido: " + documento.length() + " posicoes, sem a mascara).");
        }
        if (municipio.length() != 7) {
            throw new IllegalArgumentException("Codigo do municipio deve ter 7 digitos.");
        }
        if (normalizedSerie.length() > 5) {
            throw new IllegalArgumentException("Serie da DPS deve ter no maximo 5 caracteres.");
        }
        if (numeroDps < 0) {
            throw new IllegalArgumentException("Numero da DPS nao pode ser negativo.");
        }

        return "DPS"
            + municipio
            + (cnpj ? "2" : "1")
            + leftPad(documento, 14)
            + leftPad(normalizedSerie, 5)
            + leftPad(Long.toString(numeroDps), 15);
    }

    private static String onlyDigits(String value) {
        Objects.requireNonNull(value, "value is required");
        return value.replaceAll("\\D", "");
    }

    private static String leftPad(String value, int size) {
        if (value.length() > size) {
            throw new IllegalArgumentException("Valor excede tamanho maximo de " + size + " caracteres.");
        }
        return "0".repeat(size - value.length()) + value;
    }
}
