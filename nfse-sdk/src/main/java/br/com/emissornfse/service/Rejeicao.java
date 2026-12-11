package br.com.emissornfse.service;

/**
 * Uma mensagem de erro ou alerta devolvida pela Sefin, como a rejeicao E0008.
 *
 * @param codigo codigo da mensagem (por exemplo "E0008"); pode ser {@code null} se a Sefin nao enviar
 * @param descricao texto da mensagem
 * @param complemento detalhe adicional, quando houver
 */
public record Rejeicao(String codigo, String descricao, String complemento) {

    @Override
    public String toString() {
        StringBuilder texto = new StringBuilder(codigo == null ? "(sem codigo)" : codigo);
        if (descricao != null && !descricao.isBlank()) {
            texto.append(": ").append(descricao);
        }
        if (complemento != null && !complemento.isBlank()) {
            texto.append(" (").append(complemento).append(")");
        }
        return texto.toString();
    }
}
