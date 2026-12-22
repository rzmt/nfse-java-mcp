package br.com.emissornfse.xml.evento;

import br.com.emissornfse.Documentos;
import br.com.emissornfse.internal.FormatoDocumento;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Objects;

/**
 * Pedido de cancelamento de NFS-e (evento 101101).
 *
 * @param chaveAcesso chave da NFS-e a cancelar (50 posicoes)
 * @param cpfCnpjAutor documento de quem pede o cancelamento, com ou sem mascara
 * @param codigoMotivo 1 erro na emissao; 2 servico nao prestado; 9 outros
 * @param descricaoMotivo justificativa de 15 a 255 caracteres
 */
public record CancelamentoNfse(
    String chaveAcesso,
    String cpfCnpjAutor,
    OffsetDateTime dataHoraEvento,
    int numeroPedido,
    String codigoMotivo,
    String descricaoMotivo,
    String versaoAplicativo
) {
    public static final String TIPO_EVENTO = "101101";
    public static final String DESCRICAO_EVENTO = "Cancelamento de NFS-e";

    public CancelamentoNfse {
        Objects.requireNonNull(chaveAcesso, "chaveAcesso is required");
        Objects.requireNonNull(cpfCnpjAutor, "cpfCnpjAutor is required");
        Objects.requireNonNull(dataHoraEvento, "dataHoraEvento is required");
        Objects.requireNonNull(codigoMotivo, "codigoMotivo is required");
        Objects.requireNonNull(descricaoMotivo, "descricaoMotivo is required");
        Objects.requireNonNull(versaoAplicativo, "versaoAplicativo is required");

        chaveAcesso = chaveAcesso.trim().toUpperCase(Locale.ROOT);
        if (chaveAcesso.isEmpty()) {
            throw new IllegalArgumentException("Chave de acesso da NFS-e e obrigatoria.");
        }
        if (chaveAcesso.length() != 50) {
            throw new IllegalArgumentException(
                "Chave de acesso da NFS-e deve ter 50 posicoes (recebido: " + chaveAcesso.length() + ").");
        }
        // O formato de cada leiaute (letras so no 1.02, e so em certas posicoes) fica no pedido de evento.
        for (int i = 0; i < chaveAcesso.length(); i++) {
            char c = chaveAcesso.charAt(i);
            if ((c < '0' || c > '9') && (c < 'A' || c > 'Z')) {
                throw new IllegalArgumentException("Chave de acesso da NFS-e aceita so digitos e letras (recebido: '"
                    + c + "' na posicao " + (i + 1) + ").");
            }
        }
        String documento = Documentos.normalizar(cpfCnpjAutor);
        if (!Documentos.ehCpf(documento) && !Documentos.ehCnpj(documento)) {
            throw new IllegalArgumentException("CPF/CNPJ do autor invalido: " + FormatoDocumento.CPF + ", e "
                + FormatoDocumento.CNPJ + " (recebido: " + documento.length() + " posicoes, sem a mascara).");
        }
        cpfCnpjAutor = documento;
        if (numeroPedido < 1 || numeroPedido > 999) {
            throw new IllegalArgumentException("Numero do pedido de evento deve estar entre 1 e 999.");
        }
        if (codigoMotivo.isBlank()) {
            throw new IllegalArgumentException("Codigo do motivo de cancelamento e obrigatorio.");
        }
        descricaoMotivo = descricaoMotivo.trim();
        if (descricaoMotivo.isEmpty()) {
            throw new IllegalArgumentException("Descricao do motivo de cancelamento e obrigatoria.");
        }
        if (descricaoMotivo.length() < 15 || descricaoMotivo.length() > 255) {
            throw new IllegalArgumentException(
                "Descricao do motivo de cancelamento deve ter de 15 a 255 caracteres (recebido: "
                    + descricaoMotivo.length() + ").");
        }
        if (versaoAplicativo.isBlank()) {
            throw new IllegalArgumentException("Versao do aplicativo e obrigatoria.");
        }
    }

    public String idPedidoRegistroEvento() {
        // A partir de jan/2026 o nPedRegEvento foi REMOVIDO do Id do pedido de evento.
        // TSIdPedRegEvt e "PRE" + chave de acesso (50) + tipo do evento (6), com maxLength 59.
        // Anexar o numeroPedido gerava 62 chars e era rejeitado pela SEFIN com E1235 (falha no
        // esquema XML). numeroPedido permanece no record por compatibilidade de API, mas nao
        // compoe mais o Id.
        return "PRE" + chaveAcesso + TIPO_EVENTO;
    }

    public boolean autorPessoaJuridica() {
        return cpfCnpjAutor.length() == 14;
    }
}
