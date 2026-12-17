package br.com.emissornfse.xml.dps;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Reaproveita uma DPS lida de um exemplo ({@link DpsXmlReader}) para uma NOVA emissao, aplicando
 * apenas os campos que mudam (tomador, descricao, valor, numero/serie, competencia). Regenera o Id
 * da DPS e usa data/hora de emissao atual. O tpAmb e ajustado depois pela SDK conforme o ambiente.
 *
 * <p>A nova DPS herda a tributacao e o grupo IBSCBS do exemplo, mas nunca o grupo de substituicao:
 * uma substituicao vale para uma nota especifica.
 */
public final class DpsReemissao {

    private static final String VER_APLIC = "emissor-nfse-br";

    private DpsReemissao() {
    }

    public record Overrides(
        Long numero,
        String serie,
        Dps.Tomador tomador,
        String descricaoServico,
        BigDecimal valorServico,
        LocalDate dataCompetencia,
        String versao
    ) {
    }

    public static Dps reemitir(Dps exemplo, Overrides overrides) {
        Objects.requireNonNull(exemplo, "exemplo is required");
        Objects.requireNonNull(overrides, "overrides is required");

        Dps.InfDps base = exemplo.infDps();
        if (base.prestador() == null) {
            throw new DpsXmlException("Exemplo nao contem prestador; nao da para reemitir.");
        }
        String documento = valueOr(base.prestador().cnpj(), base.prestador().cpf());
        if (documento == null || documento.isBlank()) {
            throw new DpsXmlException("Exemplo nao contem CNPJ/CPF do prestador.");
        }
        if (base.codigoLocalEmissao() == null) {
            throw new DpsXmlException("Exemplo nao contem cLocEmi (municipio de emissao).");
        }

        String serie = valueOr(overrides.serie(), base.serie());
        long numero = overrides.numero() != null ? overrides.numero() : base.numero();
        String id = DpsIdGenerator.generate(documento, base.codigoLocalEmissao(), serie, numero);

        Dps.Tomador tomador = overrides.tomador() != null ? overrides.tomador() : base.tomador();
        Dps.Servico servico = comDescricao(base.servico(), overrides.descricaoServico());
        recusarValorNovoComTributosEmReais(base.valores(), overrides.valorServico());
        Dps.Valores valores = comValor(base.valores(), overrides.valorServico());
        LocalDate competencia = overrides.dataCompetencia() != null
            ? overrides.dataCompetencia()
            : valueOr(base.dataCompetencia(), LocalDate.now());
        String versao = valueOr(overrides.versao(), exemplo.versao());

        Dps.InfDps inf = new Dps.InfDps(
            id,
            base.tipoAmbiente(),
            OffsetDateTime.now(),
            VER_APLIC,
            serie,
            numero,
            competencia,
            base.tipoEmitente(),
            base.codigoLocalEmissao(),
            null,
            base.prestador(),
            tomador,
            servico,
            valores,
            base.ibsCbs()
        );
        return new Dps(versao, inf);
    }

    // Base de calculo, PIS, COFINS e retencoes em reais foram calculados sobre o valor do exemplo.
    // Trocar so o valor do servico deixaria esses campos errados na nota nova.
    private static void recusarValorNovoComTributosEmReais(Dps.Valores valores, BigDecimal valorNovo) {
        if (valorNovo == null || valores == null || valores.tributacao() == null) {
            return;
        }
        Dps.TributacaoFederal federal = valores.tributacao().federal();
        if (federal == null || valorNovo.compareTo(valores.valorServico()) == 0) {
            return;
        }
        Dps.PisCofins pisCofins = federal.pisCofins();
        boolean temValorEmReais = federal.valorRetidoCp() != null
            || federal.valorRetidoIrrf() != null
            || federal.valorRetidoCsll() != null
            || (pisCofins != null && (pisCofins.baseCalculo() != null
                || pisCofins.valorPis() != null || pisCofins.valorCofins() != null));
        if (temValorEmReais) {
            throw new DpsXmlException(
                "O exemplo tem tributos federais em reais (PIS/COFINS ou retencoes) calculados sobre o valor "
                    + "original. Nao da para trocar so o valor do servico; emita a partir de um payload completo.");
        }
    }

    private static Dps.Servico comDescricao(Dps.Servico servico, String descricao) {
        if (servico == null || descricao == null || descricao.isBlank()) {
            return servico;
        }
        return new Dps.Servico(
            servico.codigoLocalPrestacao(),
            servico.codigoTributacaoNacional(),
            servico.codigoTributacaoMunicipal(),
            descricao,
            servico.codigoNbs(),
            servico.codigoAtividadeSimplesNacional()
        );
    }

    private static Dps.Valores comValor(Dps.Valores valores, BigDecimal valorServico) {
        if (valores == null || valorServico == null) {
            return valores;
        }
        return new Dps.Valores(valorServico, valores.tributacao());
    }

    private static <T> T valueOr(T value, T fallback) {
        return value != null ? value : fallback;
    }

    private static String valueOr(String value, String fallback) {
        return value != null && !value.isBlank() ? value : fallback;
    }
}
