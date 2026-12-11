package br.com.emissornfse.xml;

import br.com.emissornfse.Leiaute;
import java.util.List;

/** O XML nao segue o esquema XSD oficial do leiaute informado. */
public class XsdInvalidoException extends RuntimeException {
    private final XsdValidador.Documento documento;
    private final Leiaute leiaute;
    private final List<String> erros;

    public XsdInvalidoException(XsdValidador.Documento documento, Leiaute leiaute, List<String> erros) {
        super(mensagem(documento, leiaute, erros));
        this.documento = documento;
        this.leiaute = leiaute;
        this.erros = List.copyOf(erros);
    }

    public XsdValidador.Documento documento() {
        return documento;
    }

    public Leiaute leiaute() {
        return leiaute;
    }

    /** Mensagens do validador, uma por erro de esquema. */
    public List<String> erros() {
        return erros;
    }

    private static String mensagem(XsdValidador.Documento documento, Leiaute leiaute, List<String> erros) {
        return "XML de " + documento + " invalido para o leiaute " + leiaute.versao() + " ("
            + erros.size() + " erro(s)): " + String.join(" | ", erros);
    }
}
