package br.com.emissornfse.xml.dps;

import br.com.emissornfse.Leiaute;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Declaracao de Prestacao de Servicos. O atributo {@code versao} define o leiaute: "1.00" e "1.01"
 * seguem o leiaute 1.01; "1.02" segue o leiaute 1.02 (NT 009), o unico que leva o grupo IBSCBS.
 */
public record Dps(String versao, InfDps infDps) {

    public Dps {
        Objects.requireNonNull(versao, "versao is required");
        Objects.requireNonNull(infDps, "infDps is required");
    }

    /** Leiaute a que esta DPS pertence, pelo atributo {@code versao}. */
    public Leiaute leiaute() {
        return Leiaute.daVersao(versao);
    }

    /** Copia com outro {@code infDPS}, mantendo a versao. */
    public Dps withInfDps(InfDps novoInfDps) {
        return new Dps(versao, novoInfDps);
    }

    public record InfDps(
        String id,
        int tipoAmbiente,
        OffsetDateTime dataHoraEmissao,
        String versaoAplicativo,
        String serie,
        long numero,
        LocalDate dataCompetencia,
        int tipoEmitente,
        String codigoLocalEmissao,
        Substituicao substituicao,
        Prestador prestador,
        Tomador tomador,
        Servico servico,
        Valores valores,
        IbsCbs ibsCbs
    ) {
        /** DPS sem substituicao e sem IBSCBS. O tomador pode ser {@code null} (nota sem tomador). */
        public InfDps(
            String id,
            int tipoAmbiente,
            OffsetDateTime dataHoraEmissao,
            String versaoAplicativo,
            String serie,
            long numero,
            LocalDate dataCompetencia,
            int tipoEmitente,
            String codigoLocalEmissao,
            Prestador prestador,
            Tomador tomador,
            Servico servico,
            Valores valores
        ) {
            this(id, tipoAmbiente, dataHoraEmissao, versaoAplicativo, serie, numero, dataCompetencia,
                tipoEmitente, codigoLocalEmissao, null, prestador, tomador, servico, valores, null);
        }

        /** Copia trocando apenas o tpAmb. Usado pela SDK para casar o XML com o ambiente do endpoint. */
        public InfDps withTipoAmbiente(int novoTipoAmbiente) {
            return new InfDps(
                id, novoTipoAmbiente, dataHoraEmissao, versaoAplicativo, serie, numero, dataCompetencia,
                tipoEmitente, codigoLocalEmissao, substituicao, prestador, tomador, servico, valores, ibsCbs
            );
        }

        /** Copia trocando apenas a data/hora de emissao. */
        public InfDps withDataHoraEmissao(OffsetDateTime novaDataHora) {
            return new InfDps(
                id, tipoAmbiente, novaDataHora, versaoAplicativo, serie, numero, dataCompetencia,
                tipoEmitente, codigoLocalEmissao, substituicao, prestador, tomador, servico, valores, ibsCbs
            );
        }

        /** Copia trocando apenas o tomador; {@code null} gera a nota sem tomador. */
        public InfDps withTomador(Tomador novoTomador) {
            return new InfDps(
                id, tipoAmbiente, dataHoraEmissao, versaoAplicativo, serie, numero, dataCompetencia,
                tipoEmitente, codigoLocalEmissao, substituicao, prestador, novoTomador, servico, valores, ibsCbs
            );
        }
    }

    /**
     * Grupo {@code subst}: esta DPS substitui uma NFS-e ja emitida.
     *
     * @param chaveSubstituida chave de acesso (50 posicoes) da NFS-e substituida
     * @param codigoMotivo 01 desenquadramento do Simples; 02 enquadramento no Simples; 03 inclusao
     *     retroativa de imunidade/isencao; 04 exclusao retroativa de imunidade/isencao; 05 rejeicao
     *     pelo tomador ou intermediario; 99 outros
     * @param descricaoMotivo texto livre de 15 a 255 caracteres; pode ser {@code null}
     */
    public record Substituicao(String chaveSubstituida, String codigoMotivo, String descricaoMotivo) {
    }

    public record Prestador(
        String cnpj,
        String cpf,
        String inscricaoMunicipal,
        String telefone,
        String email,
        RegimeTributario regimeTributario
    ) {
        public Prestador(String cnpj, String cpf, String telefone, String email, RegimeTributario regimeTributario) {
            this(cnpj, cpf, null, telefone, email, regimeTributario);
        }
    }

    public record RegimeTributario(
        Integer opcaoSimplesNacional,
        Integer regimeApuracaoSimplesNacional,
        Integer regimeEspecialTributacao
    ) {
        public RegimeTributario(Integer opcaoSimplesNacional, Integer regimeEspecialTributacao) {
            this(opcaoSimplesNacional, null, regimeEspecialTributacao);
        }
    }

    public record Tomador(String cnpj, String cpf, String nome, Endereco endereco, String telefone, String email) {
    }

    public record Endereco(
        String codigoMunicipio,
        String cep,
        String logradouro,
        String numero,
        String complemento,
        String bairro
    ) {
    }

    public record Servico(
        String codigoLocalPrestacao,
        String codigoTributacaoNacional,
        String codigoTributacaoMunicipal,
        String descricao,
        String codigoNbs
    ) {
        public Servico(String codigoLocalPrestacao, String codigoTributacaoNacional, String descricao) {
            this(codigoLocalPrestacao, codigoTributacaoNacional, null, descricao, null);
        }
    }

    public record Valores(BigDecimal valorServico, Tributacao tributacao) {
    }

    public record Tributacao(
        Integer tributacaoIssqn,
        Integer tipoRetencaoIssqn,
        Integer indicadorTotalTributos,
        BigDecimal percentualTotalTributosSimplesNacional,
        TributacaoFederal federal
    ) {
        public Tributacao(Integer tributacaoIssqn, Integer tipoRetencaoIssqn, Integer indicadorTotalTributos) {
            this(tributacaoIssqn, tipoRetencaoIssqn, indicadorTotalTributos, null, null);
        }

        public Tributacao(Integer tributacaoIssqn, Integer tipoRetencaoIssqn, Integer indicadorTotalTributos,
                          BigDecimal percentualTotalTributosSimplesNacional) {
            this(tributacaoIssqn, tipoRetencaoIssqn, indicadorTotalTributos,
                percentualTotalTributosSimplesNacional, null);
        }
    }

    /** Grupo {@code tribFed}: PIS/COFINS e retencoes federais. Todos os campos sao opcionais. */
    public record TributacaoFederal(
        PisCofins pisCofins,
        BigDecimal valorRetidoCp,
        BigDecimal valorRetidoIrrf,
        BigDecimal valorRetidoCsll
    ) {
    }

    /**
     * Grupo {@code piscofins}.
     *
     * @param cst codigo de situacao tributaria do PIS/COFINS, com dois digitos (obrigatorio no grupo)
     * @param tipoRetencao {@code tpRetPisCofins}: 0 nada retido; 3 PIS/COFINS/CSLL retidos; 4
     *     PIS/COFINS retidos; 5 PIS retido; 6 COFINS retido; 7 COFINS/CSLL retidos; 8 CSLL retido; 9
     *     PIS/CSLL retidos. Os valores 1 e 2 foram descontinuados pela NT 007
     */
    public record PisCofins(
        String cst,
        BigDecimal baseCalculo,
        BigDecimal aliquotaPis,
        BigDecimal aliquotaCofins,
        BigDecimal valorPis,
        BigDecimal valorCofins,
        Integer tipoRetencao
    ) {
    }

    /**
     * Grupo {@code IBSCBS} do leiaute 1.02. A DPS so declara a classificacao; os valores de IBS e CBS
     * quem calcula e a Sefin.
     *
     * @param indicadorConsumoFinal {@code indFinal}: 1 uso ou consumo pessoal (pessoa fisica); 0 demais
     * @param codigoIndicadorOperacao {@code cIndOp}, seis digitos; pode ser {@code null}
     * @param cst codigo de situacao tributaria do IBS/CBS, tres digitos
     * @param codigoClassificacaoTributaria {@code cClassTrib}, seis digitos
     */
    public record IbsCbs(
        Integer indicadorConsumoFinal,
        String codigoIndicadorOperacao,
        String cst,
        String codigoClassificacaoTributaria
    ) {
    }
}
