package br.com.emissornfse.service;

import java.util.List;

/**
 * Desfecho de uma transmissao de DPS feita pelo {@link TransmissorDps}. So ha tres:
 *
 * <ul>
 *   <li>{@link Autorizada}: a NFS-e existe na Sefin. Grave a chave e o XML.</li>
 *   <li>{@link Rejeitada}: a Sefin recusou a DPS. Nenhuma nota foi criada; corrija e emita de novo.</li>
 *   <li>{@link Pendente}: nao da para saber se a nota foi criada. Guarde a DPS assinada e chame
 *       {@link TransmissorDps#retomar(String)} mais tarde; nunca gere outra DPS para o mesmo servico
 *       antes disso.</li>
 * </ul>
 */
public sealed interface ResultadoEmissao {

    /**
     * @param chaveAcesso chave de acesso da NFS-e
     * @param nfseXml XML autorizado da NFS-e; {@code null} se a Sefin confirmou a nota mas o XML nao
     *     pode ser obtido agora (ele continua disponivel pela consulta da chave)
     * @param idDps Id da DPS transmitida
     * @param alertas alertas devolvidos junto com a autorizacao
     * @param resposta resposta da Sefin que confirmou a nota
     */
    record Autorizada(String chaveAcesso, String nfseXml, String idDps, List<Rejeicao> alertas,
                      RespostaSefin resposta) implements ResultadoEmissao {
        public Autorizada {
            alertas = List.copyOf(alertas);
        }

        public boolean temXml() {
            return nfseXml != null;
        }
    }

    /**
     * @param idDps Id da DPS recusada
     * @param rejeicoes erros devolvidos pela Sefin, com codigo e descricao
     * @param resposta resposta da Sefin com a recusa
     */
    record Rejeitada(String idDps, List<Rejeicao> rejeicoes, RespostaSefin resposta) implements ResultadoEmissao {
        public Rejeitada {
            rejeicoes = List.copyOf(rejeicoes);
        }

        public boolean tem(String codigo) {
            return rejeicoes.stream().anyMatch(rejeicao -> codigo.equals(rejeicao.codigo()));
        }

        /** Rejeicoes num texto so, para log ou mensagem ao usuario. */
        public String mensagem() {
            return rejeicoes.stream().map(Rejeicao::toString).reduce((a, b) -> a + "; " + b).orElse("sem detalhes");
        }
    }

    /**
     * @param idDps Id da DPS cujo desfecho esta em aberto
     * @param motivo o que impediu a confirmacao (falta de resposta, resposta inconclusiva...)
     * @param respostaEnvio ultima resposta que a Sefin deu ao envio da DPS, com status e corpo;
     *     {@code null} se nenhum envio teve resposta ou se nada foi enviado nesta chamada
     * @param respostaConsulta resposta da consulta pelo Id da DPS feita para conferir, com status e
     *     corpo; {@code null} se a consulta nao teve resposta ou nao chegou a ser feita
     */
    record Pendente(String idDps, String motivo, RespostaSefin respostaEnvio, RespostaSefin respostaConsulta)
        implements ResultadoEmissao {
    }
}
