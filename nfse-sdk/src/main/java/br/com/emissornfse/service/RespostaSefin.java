package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpResponse;
import br.com.emissornfse.internal.Json;
import br.com.emissornfse.xml.XmlPayloadCodec;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Resposta da Sefin ja interpretada: chave de acesso, XML autorizado e mensagens de erro, sem que a
 * aplicacao precise fazer parse do corpo JSON.
 *
 * @param statusHttp codigo HTTP da resposta
 * @param chaveAcesso chave da NFS-e, quando a resposta traz uma
 * @param idDps Id da DPS a que a resposta se refere, quando informado
 * @param nfseXml XML autorizado da NFS-e (ja descompactado), quando a resposta o traz
 * @param dataHoraProcessamento instante em que a Sefin processou o pedido, quando informado
 * @param erros rejeicoes devolvidas pela Sefin; lista vazia quando nao ha
 * @param alertas alertas que acompanham uma resposta de sucesso; lista vazia quando nao ha
 * @param corpo corpo original da resposta
 */
public record RespostaSefin(
    int statusHttp,
    String chaveAcesso,
    String idDps,
    String nfseXml,
    OffsetDateTime dataHoraProcessamento,
    List<Rejeicao> erros,
    List<Rejeicao> alertas,
    String corpo
) {

    public RespostaSefin {
        erros = List.copyOf(erros);
        alertas = List.copyOf(alertas);
    }

    public static RespostaSefin de(NfseHttpResponse resposta) {
        Objects.requireNonNull(resposta, "resposta is required");
        Map<String, Object> corpo = Json.objetoOuVazio(resposta.body());

        List<Rejeicao> erros = new ArrayList<>(mensagens(Json.campo(corpo, "erros")));
        // Algumas respostas (como o 404 da consulta de DPS) trazem um unico objeto "erro".
        Object erroUnico = Json.campo(corpo, "erro");
        if (erroUnico instanceof Map<?, ?>) {
            erros.add(mensagem(Json.objeto(erroUnico)));
        }

        return new RespostaSefin(
            resposta.statusCode(),
            textoOuNull(Json.campo(corpo, "chaveAcesso")),
            textoOuNull(Json.campo(corpo, "idDps", "idDPS")),
            xml(textoOuNull(Json.campo(corpo, "nfseXmlGZipB64"))),
            dataHora(textoOuNull(Json.campo(corpo, "dataHoraProcessamento"))),
            erros,
            mensagens(Json.campo(corpo, "alertas")),
            resposta.body()
        );
    }

    public boolean sucessoHttp() {
        return statusHttp >= 200 && statusHttp < 300;
    }

    /** A Sefin respondeu com sucesso e devolveu a chave de acesso: a NFS-e existe. */
    public boolean autorizada() {
        return sucessoHttp() && chaveAcesso != null;
    }

    public boolean temErro(String codigo) {
        return erros.stream().anyMatch(erro -> codigo.equals(erro.codigo()));
    }

    /** {@code true} quando a resposta traz exatamente um erro e ele tem o codigo informado. */
    public boolean erroUnico(String codigo) {
        return erros.size() == 1 && codigo.equals(erros.get(0).codigo());
    }

    private static List<Rejeicao> mensagens(Object valor) {
        List<Rejeicao> mensagens = new ArrayList<>();
        for (Object item : Json.lista(valor)) {
            if (item instanceof Map<?, ?>) {
                mensagens.add(mensagem(Json.objeto(item)));
            }
        }
        return mensagens;
    }

    private static Rejeicao mensagem(Map<String, Object> objeto) {
        return new Rejeicao(
            textoOuNull(Json.campo(objeto, "codigo")),
            textoOuNull(Json.campo(objeto, "descricao", "mensagem")),
            textoOuNull(Json.campo(objeto, "complemento"))
        );
    }

    private static String textoOuNull(Object valor) {
        String texto = Json.texto(valor);
        return texto == null || texto.isBlank() ? null : texto;
    }

    private static String xml(String gzipBase64) {
        if (gzipBase64 == null) {
            return null;
        }
        try {
            return XmlPayloadCodec.ungzipBase64(gzipBase64);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static OffsetDateTime dataHora(String valor) {
        if (valor == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(valor);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
