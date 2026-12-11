package br.com.emissornfse.api;

import br.com.emissornfse.Leiaute;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsIdGenerator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Set;

/**
 * Modelo de payload de emissao, mapeado para {@link Dps}. E um record simples (sem dependencia de
 * JSON): as camadas de I/O (CLI, aplicacoes) usam o mapeador delas para preenche-lo, ou o
 * {@link #builder()}.
 *
 * <p>O tomador e opcional: sem ele, a nota sai sem o grupo {@code toma}. O tpAmb nao e definido aqui:
 * a SDK ajusta conforme o ambiente do contexto na hora de emitir.
 */
public record EmitirNfseRequest(
    String versaoDps,
    String codigoMunicipio,
    String serie,
    Long numero,
    LocalDate dataCompetencia,
    BigDecimal valorServico,
    PrestadorRequest prestador,
    TomadorRequest tomador,
    ServicoRequest servico,
    TributacaoRequest tributacao,
    SubstituicaoRequest substituicao,
    IbsCbsRequest ibsCbs
) {
    /** Valor gravado em {@code verAplic} nas DPS montadas por este payload. */
    public static final String VERSAO_APLICATIVO = "emissor-nfse-br";

    private static final Set<String> MOTIVOS_SUBSTITUICAO = Set.of("01", "02", "03", "04", "05", "99");

    /** Payload sem substituicao e sem IBSCBS. */
    public EmitirNfseRequest(
        String versaoDps,
        String codigoMunicipio,
        String serie,
        Long numero,
        LocalDate dataCompetencia,
        BigDecimal valorServico,
        PrestadorRequest prestador,
        TomadorRequest tomador,
        ServicoRequest servico,
        TributacaoRequest tributacao
    ) {
        this(versaoDps, codigoMunicipio, serie, numero, dataCompetencia, valorServico, prestador, tomador,
            servico, tributacao, null, null);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Monta a DPS no leiaute 1.01, salvo se {@code versaoDps} pedir outro. */
    public Dps toDps(String cpfCnpjCertificado) {
        return toDps(cpfCnpjCertificado, Leiaute.V1_01);
    }

    /**
     * Monta a DPS. Quando o payload nao traz {@code versaoDps}, a versao sai do leiaute informado:
     * "1.00" para o leiaute 1.01 e "1.02" para o leiaute 1.02.
     */
    public Dps toDps(String cpfCnpjCertificado, Leiaute leiautePadrao) {
        String prestadorCnpj = valueOr(prestador == null ? null : prestador.cnpj(), cpfCnpjCertificado);
        String prestadorCpf = prestador == null ? null : prestador.cpf();
        String municipio = required(codigoMunicipio, "codigoMunicipio");
        String serieDps = valueOr(serie, "1");
        long numeroDps = required(numero, "numero");
        if (numeroDps <= 0) {
            throw new IllegalArgumentException("numero deve ser maior que zero (recebido: " + numeroDps + ").");
        }
        LocalDate competencia = valueOr(dataCompetencia, LocalDate.now());
        String versao = valueOr(versaoDps, leiautePadrao == Leiaute.V1_02 ? "1.02" : "1.00");

        return new Dps(
            versao,
            new Dps.InfDps(
                DpsIdGenerator.generate(valueOr(prestadorCnpj, prestadorCpf), municipio, serieDps, numeroDps),
                2,
                OffsetDateTime.now(),
                VERSAO_APLICATIVO,
                serieDps,
                numeroDps,
                competencia,
                1,
                municipio,
                substituicaoDps(),
                prestadorDps(prestadorCnpj, prestadorCpf),
                tomadorDps(),
                servicoDps(municipio),
                new Dps.Valores(required(valorServico, "valorServico"), tributacaoDps()),
                ibsCbsDps()
            )
        );
    }

    private Dps.Prestador prestadorDps(String prestadorCnpj, String prestadorCpf) {
        return new Dps.Prestador(
            prestadorCnpj,
            prestadorCpf,
            prestador == null ? null : prestador.inscricaoMunicipal(),
            prestador == null ? null : prestador.telefone(),
            prestador == null ? null : prestador.email(),
            new Dps.RegimeTributario(
                prestador == null ? 2 : valueOr(prestador.opcaoSimplesNacional(), 2),
                prestador == null ? null : prestador.regimeApuracaoSimplesNacional(),
                prestador == null ? 0 : valueOr(prestador.regimeEspecialTributacao(), 0)
            )
        );
    }

    // Sem tomador (ou com o grupo todo em branco), a nota sai sem o grupo toma. Com tomador, o
    // esquema exige um documento, e a Sefin exige o nome (rejeicao E0233).
    private Dps.Tomador tomadorDps() {
        if (tomador == null || tomador.vazio()) {
            return null;
        }
        if (!hasText(tomador.cnpj()) && !hasText(tomador.cpf())) {
            throw new IllegalArgumentException(
                "tomador.cnpj ou tomador.cpf e obrigatorio; para emitir sem tomador, omita o grupo tomador.");
        }
        return new Dps.Tomador(
            tomador.cnpj(),
            tomador.cpf(),
            required(tomador.nome(), "tomador.nome"),
            enderecoDps(),
            tomador.telefone(),
            tomador.email()
        );
    }

    // Endereco do tomador e opcional; so exige os campos obrigatorios quando algum for informado.
    private Dps.Endereco enderecoDps() {
        boolean algumCampoEndereco = hasText(tomador.codigoMunicipio())
            || hasText(tomador.cep())
            || hasText(tomador.logradouro())
            || hasText(tomador.numero())
            || hasText(tomador.bairro())
            || hasText(tomador.complemento());
        if (!algumCampoEndereco) {
            return null;
        }
        return new Dps.Endereco(
            required(tomador.codigoMunicipio(), "tomador.codigoMunicipio"),
            required(tomador.cep(), "tomador.cep"),
            required(tomador.logradouro(), "tomador.logradouro"),
            required(tomador.numero(), "tomador.numero"),
            tomador.complemento(),
            required(tomador.bairro(), "tomador.bairro")
        );
    }

    private Dps.Servico servicoDps(String codigoMunicipio) {
        if (servico == null) {
            throw new IllegalArgumentException("servico e obrigatorio.");
        }
        return new Dps.Servico(
            valueOr(servico.codigoLocalPrestacao(), codigoMunicipio),
            required(servico.codigoTributacaoNacional(), "servico.codigoTributacaoNacional"),
            servico.codigoTributacaoMunicipal(),
            required(servico.descricao(), "servico.descricao"),
            soDigitos(servico.codigoNbs())
        );
    }

    private Dps.Tributacao tributacaoDps() {
        if (tributacao == null) {
            throw new IllegalArgumentException("tributacao e obrigatoria.");
        }
        Integer indicadorTotalTributos = tributacao.indicadorTotalTributos();
        BigDecimal percentual = tributacao.percentualTotalTributosSimplesNacional();
        Integer opcaoSimples = prestador == null ? 2 : valueOr(prestador.opcaoSimplesNacional(), 2);

        if (opcaoSimples == 3 && indicadorTotalTributos != null) {
            throw new IllegalArgumentException(
                "Para ME/EPP, nao informe tributacao.indicadorTotalTributos; informe percentualTotalTributosSimplesNacional.");
        }
        if (indicadorTotalTributos == null && percentual == null) {
            throw new IllegalArgumentException(
                "Informe tributacao.indicadorTotalTributos ou tributacao.percentualTotalTributosSimplesNacional.");
        }

        return new Dps.Tributacao(
            valueOr(tributacao.tributacaoIssqn(), 1),
            valueOr(tributacao.tipoRetencaoIssqn(), 1),
            indicadorTotalTributos,
            percentual,
            federalDps()
        );
    }

    private Dps.TributacaoFederal federalDps() {
        TributacaoFederalRequest federal = tributacao.federal();
        if (federal == null) {
            return null;
        }
        PisCofinsRequest origem = federal.pisCofins();
        Dps.PisCofins pisCofins = null;
        if (origem != null) {
            Integer tipoRetencao = origem.tipoRetencao();
            if (tipoRetencao != null && (tipoRetencao < 0 || tipoRetencao > 9)) {
                throw new IllegalArgumentException(
                    "tributacao.federal.pisCofins.tipoRetencao deve estar entre 0 e 9 (recebido: " + tipoRetencao + ").");
            }
            pisCofins = new Dps.PisCofins(
                required(origem.cst(), "tributacao.federal.pisCofins.cst"),
                origem.baseCalculo(),
                origem.aliquotaPis(),
                origem.aliquotaCofins(),
                origem.valorPis(),
                origem.valorCofins(),
                tipoRetencao
            );
        }
        return new Dps.TributacaoFederal(
            pisCofins, federal.valorRetidoCp(), federal.valorRetidoIrrf(), federal.valorRetidoCsll());
    }

    private Dps.Substituicao substituicaoDps() {
        if (substituicao == null) {
            return null;
        }
        String chave = required(substituicao.chaveSubstituida(), "substituicao.chaveSubstituida").trim();
        if (chave.length() != 50) {
            throw new IllegalArgumentException(
                "substituicao.chaveSubstituida deve ter 50 posicoes (recebido: " + chave.length() + ").");
        }
        String codigo = required(substituicao.codigoMotivo(), "substituicao.codigoMotivo").trim();
        if (codigo.length() == 1) {
            codigo = "0" + codigo;
        }
        if (!MOTIVOS_SUBSTITUICAO.contains(codigo)) {
            throw new IllegalArgumentException(
                "substituicao.codigoMotivo invalido: " + codigo + " (use 01, 02, 03, 04, 05 ou 99).");
        }
        String descricao = substituicao.descricaoMotivo();
        if (hasText(descricao)) {
            descricao = descricao.trim();
            if (descricao.length() < 15 || descricao.length() > 255) {
                throw new IllegalArgumentException(
                    "substituicao.descricaoMotivo deve ter de 15 a 255 caracteres (recebido: " + descricao.length() + ").");
            }
        } else {
            descricao = null;
        }
        return new Dps.Substituicao(chave, codigo, descricao);
    }

    private Dps.IbsCbs ibsCbsDps() {
        if (ibsCbs == null) {
            return null;
        }
        Integer indicadorConsumoFinal = ibsCbs.indicadorConsumoFinal();
        if (indicadorConsumoFinal != null && indicadorConsumoFinal != 0 && indicadorConsumoFinal != 1) {
            throw new IllegalArgumentException(
                "ibsCbs.indicadorConsumoFinal deve ser 0 ou 1 (recebido: " + indicadorConsumoFinal + ").");
        }
        return new Dps.IbsCbs(
            indicadorConsumoFinal,
            digitos(ibsCbs.codigoIndicadorOperacao(), 6, "ibsCbs.codigoIndicadorOperacao", false),
            digitos(ibsCbs.cst(), 3, "ibsCbs.cst", true),
            digitos(ibsCbs.codigoClassificacaoTributaria(), 6, "ibsCbs.codigoClassificacaoTributaria", true)
        );
    }

    private static String digitos(String value, int tamanho, String field, boolean obrigatorio) {
        if (!hasText(value)) {
            if (obrigatorio) {
                throw new IllegalArgumentException(field + " e obrigatorio.");
            }
            return null;
        }
        String limpo = value.trim();
        if (!limpo.matches("[0-9]{" + tamanho + "}")) {
            throw new IllegalArgumentException(field + " deve ter " + tamanho + " digitos (recebido: " + limpo + ").");
        }
        return limpo;
    }

    // O NBS costuma ser escrito com pontos (1.1101.90.00); a DPS leva so os nove digitos.
    private static String soDigitos(String value) {
        if (!hasText(value)) {
            return null;
        }
        return value.replaceAll("\\D", "");
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " e obrigatorio.");
        }
        return value;
    }

    private static <T> T required(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " e obrigatorio.");
        }
        return value;
    }

    private static <T> T valueOr(T value, T defaultValue) {
        return value == null ? defaultValue : value;
    }

    private static String valueOr(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public record PrestadorRequest(
        String cnpj,
        String cpf,
        String inscricaoMunicipal,
        String telefone,
        String email,
        Integer opcaoSimplesNacional,
        Integer regimeApuracaoSimplesNacional,
        Integer regimeEspecialTributacao
    ) {
    }

    public record TomadorRequest(
        String cnpj,
        String cpf,
        String nome,
        String codigoMunicipio,
        String cep,
        String logradouro,
        String numero,
        String complemento,
        String bairro,
        String telefone,
        String email
    ) {
        /** Tomador identificado so por documento e nome, sem endereco nem contato. */
        public TomadorRequest(String cnpj, String cpf, String nome) {
            this(cnpj, cpf, nome, null, null, null, null, null, null, null, null);
        }

        boolean vazio() {
            return !hasText(cnpj) && !hasText(cpf) && !hasText(nome) && !hasText(codigoMunicipio)
                && !hasText(cep) && !hasText(logradouro) && !hasText(numero) && !hasText(complemento)
                && !hasText(bairro) && !hasText(telefone) && !hasText(email);
        }
    }

    public record ServicoRequest(
        String codigoLocalPrestacao,
        String codigoTributacaoNacional,
        String codigoTributacaoMunicipal,
        String descricao,
        String codigoNbs
    ) {
    }

    public record TributacaoRequest(
        Integer tributacaoIssqn,
        Integer tipoRetencaoIssqn,
        Integer indicadorTotalTributos,
        BigDecimal percentualTotalTributosSimplesNacional,
        TributacaoFederalRequest federal
    ) {
        public TributacaoRequest(Integer tributacaoIssqn, Integer tipoRetencaoIssqn, Integer indicadorTotalTributos,
                                 BigDecimal percentualTotalTributosSimplesNacional) {
            this(tributacaoIssqn, tipoRetencaoIssqn, indicadorTotalTributos,
                percentualTotalTributosSimplesNacional, null);
        }
    }

    /** PIS/COFINS e retencoes federais (grupo {@code tribFed}). Todos os campos sao opcionais. */
    public record TributacaoFederalRequest(
        PisCofinsRequest pisCofins,
        BigDecimal valorRetidoCp,
        BigDecimal valorRetidoIrrf,
        BigDecimal valorRetidoCsll
    ) {
    }

    /**
     * @param cst dois digitos (obrigatorio quando o grupo e informado)
     * @param tipoRetencao {@code tpRetPisCofins}, de 0 a 9; a NT 007 descontinua os valores 1 e 2
     */
    public record PisCofinsRequest(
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
     * Esta nota substitui outra ja emitida.
     *
     * @param chaveSubstituida chave de acesso (50 posicoes) da NFS-e substituida
     * @param codigoMotivo 01, 02, 03, 04, 05 ou 99 (ver {@link Dps.Substituicao})
     * @param descricaoMotivo opcional; de 15 a 255 caracteres
     */
    public record SubstituicaoRequest(String chaveSubstituida, String codigoMotivo, String descricaoMotivo) {
    }

    /**
     * Classificacao de IBS/CBS (so no leiaute 1.02).
     *
     * @param indicadorConsumoFinal 1 para uso ou consumo pessoal (pessoa fisica), 0 para os demais
     * @param codigoIndicadorOperacao {@code cIndOp}, seis digitos; opcional
     * @param cst tres digitos
     * @param codigoClassificacaoTributaria {@code cClassTrib}, seis digitos
     */
    public record IbsCbsRequest(
        Integer indicadorConsumoFinal,
        String codigoIndicadorOperacao,
        String cst,
        String codigoClassificacaoTributaria
    ) {
    }

    /** Monta o payload campo a campo, sem depender da ordem dos argumentos do record. */
    public static final class Builder {
        private String versaoDps;
        private String codigoMunicipio;
        private String serie;
        private Long numero;
        private LocalDate dataCompetencia;
        private BigDecimal valorServico;
        private PrestadorRequest prestador;
        private TomadorRequest tomador;
        private ServicoRequest servico;
        private TributacaoRequest tributacao;
        private SubstituicaoRequest substituicao;
        private IbsCbsRequest ibsCbs;

        private Builder() {
        }

        public Builder versaoDps(String versaoDps) {
            this.versaoDps = versaoDps;
            return this;
        }

        /** Atalho para {@code versaoDps} a partir do leiaute: "1.00" no 1.01 e "1.02" no 1.02. */
        public Builder leiaute(Leiaute leiaute) {
            this.versaoDps = leiaute == Leiaute.V1_02 ? "1.02" : "1.00";
            return this;
        }

        public Builder codigoMunicipio(String codigoMunicipio) {
            this.codigoMunicipio = codigoMunicipio;
            return this;
        }

        public Builder serie(String serie) {
            this.serie = serie;
            return this;
        }

        public Builder numero(long numero) {
            this.numero = numero;
            return this;
        }

        public Builder dataCompetencia(LocalDate dataCompetencia) {
            this.dataCompetencia = dataCompetencia;
            return this;
        }

        public Builder valorServico(BigDecimal valorServico) {
            this.valorServico = valorServico;
            return this;
        }

        public Builder prestador(PrestadorRequest prestador) {
            this.prestador = prestador;
            return this;
        }

        /** {@code null} emite a nota sem tomador. */
        public Builder tomador(TomadorRequest tomador) {
            this.tomador = tomador;
            return this;
        }

        public Builder semTomador() {
            this.tomador = null;
            return this;
        }

        public Builder servico(ServicoRequest servico) {
            this.servico = servico;
            return this;
        }

        public Builder tributacao(TributacaoRequest tributacao) {
            this.tributacao = tributacao;
            return this;
        }

        public Builder substituicao(SubstituicaoRequest substituicao) {
            this.substituicao = substituicao;
            return this;
        }

        public Builder ibsCbs(IbsCbsRequest ibsCbs) {
            this.ibsCbs = ibsCbs;
            return this;
        }

        public EmitirNfseRequest build() {
            return new EmitirNfseRequest(versaoDps, codigoMunicipio, serie, numero, dataCompetencia, valorServico,
                prestador, tomador, servico, tributacao, substituicao, ibsCbs);
        }
    }
}
