package br.com.emissornfse.xml.dps;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** DPS ficticias e deterministicas (data/hora fixa) usadas pelos testes de referencia e de esquema. */
public final class DpsFixtures {
    public static final OffsetDateTime EMISSAO = OffsetDateTime.parse("2026-03-10T14:30:00-03:00");
    public static final String CNPJ_PRESTADOR = "11222333000181";
    public static final String MUNICIPIO = "3129806";

    private DpsFixtures() {
    }

    /** MEI emitindo para pessoa juridica com endereco, do jeito que o Lavio emite hoje (versao 1.00). */
    public static Dps pjComEndereco() {
        return new Dps("1.00", new Dps.InfDps(
            DpsIdGenerator.generate(CNPJ_PRESTADOR, MUNICIPIO, "00001", 42),
            2,
            EMISSAO,
            "teste-referencia",
            "00001",
            42,
            LocalDate.parse("2026-03-09"),
            1,
            MUNICIPIO,
            new Dps.Prestador(CNPJ_PRESTADOR, null, null, "3133334444", "prestador@example.test",
                new Dps.RegimeTributario(2, null, 0)),
            new Dps.Tomador("11444777000161", null, "TOMADOR EXEMPLO LTDA",
                new Dps.Endereco("3106200", "30130000", "RUA EXEMPLO", "100", "SALA 2", "CENTRO"),
                "31988887777", "financeiro@example.test"),
            new Dps.Servico(MUNICIPIO, "141001", null, "Lavagem de roupas - 10 kg - R$ 250,00", null),
            new Dps.Valores(new BigDecimal("250.00"), new Dps.Tributacao(1, 1, 0, null))
        ));
    }

    /** ME/EPP do Simples emitindo para pessoa fisica sem endereco (versao 1.01), com cTribMun e cNBS. */
    public static Dps cpfSemEndereco() {
        return new Dps("1.01", new Dps.InfDps(
            DpsIdGenerator.generate(CNPJ_PRESTADOR, MUNICIPIO, "1", 7),
            2,
            EMISSAO,
            "teste-referencia",
            "1",
            7,
            LocalDate.parse("2026-03-10"),
            1,
            MUNICIPIO,
            new Dps.Prestador(CNPJ_PRESTADOR, null, "123456", null, null,
                new Dps.RegimeTributario(3, 1, 0)),
            new Dps.Tomador(null, "11144477735", "FULANO DE TAL", null, null, null),
            new Dps.Servico(MUNICIPIO, "150307", "001", "Recarga de veiculo eletrico", "111019000"),
            new Dps.Valores(new BigDecimal("89.9"), new Dps.Tributacao(1, 1, null, new BigDecimal("6.00")))
        ));
    }

    public static final String CHAVE_NFSE = "31298062211222333000181000000000004226039876543210";
    public static final String CNPJ_ALFANUMERICO = "12ABC34501DE35";

    /**
     * ME/EPP do Simples no leiaute 1.02, para pessoa fisica, com o grupo IBSCBS: o caso do BJM Charge.
     */
    public static Dps leiaute102ComIbsCbs() {
        return new Dps("1.02", new Dps.InfDps(
            DpsIdGenerator.generate(CNPJ_PRESTADOR, "3118601", "1", 101),
            2,
            EMISSAO,
            "teste-referencia",
            "1",
            101,
            LocalDate.parse("2026-03-10"),
            1,
            "3118601",
            null,
            new Dps.Prestador(CNPJ_PRESTADOR, null, null, null, null, new Dps.RegimeTributario(3, 1, 0)),
            new Dps.Tomador(null, "11144477735", "FULANO DE TAL", null, null, null),
            new Dps.Servico("3118601", "150307", null, "Recarga de veiculo eletrico", "111019000"),
            new Dps.Valores(new BigDecimal("89.90"), new Dps.Tributacao(1, 1, null, new BigDecimal("6.00"))),
            new Dps.IbsCbs(1, "050101", "000", "000001")
        ));
    }

    /** A mesma DPS com outro {@code infDPS}, para os testes variarem um grupo por vez. */
    public static Dps com(Dps base, java.util.function.UnaryOperator<Dps.InfDps> ajuste) {
        return base.withInfDps(ajuste.apply(base.infDps()));
    }

    public static Dps.InfDps comSubstituicao(Dps.InfDps inf, Dps.Substituicao substituicao) {
        return new Dps.InfDps(inf.id(), inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(),
            inf.serie(), inf.numero(), inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(),
            substituicao, inf.prestador(), inf.tomador(), inf.servico(), inf.valores(), inf.ibsCbs());
    }

    public static Dps.InfDps comIbsCbs(Dps.InfDps inf, Dps.IbsCbs ibsCbs) {
        return new Dps.InfDps(inf.id(), inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(),
            inf.serie(), inf.numero(), inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(),
            inf.substituicao(), inf.prestador(), inf.tomador(), inf.servico(), inf.valores(), ibsCbs);
    }

    public static Dps.InfDps comValores(Dps.InfDps inf, Dps.Valores valores) {
        return new Dps.InfDps(inf.id(), inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(),
            inf.serie(), inf.numero(), inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(),
            inf.substituicao(), inf.prestador(), inf.tomador(), inf.servico(), valores, inf.ibsCbs());
    }

    public static Dps.InfDps comPrestador(Dps.InfDps inf, String cnpj) {
        Dps.Prestador atual = inf.prestador();
        Dps.Prestador novo = new Dps.Prestador(cnpj, null, atual.inscricaoMunicipal(), atual.telefone(),
            atual.email(), atual.regimeTributario());
        return new Dps.InfDps(
            DpsIdGenerator.generate(cnpj, inf.codigoLocalEmissao(), inf.serie(), inf.numero()),
            inf.tipoAmbiente(), inf.dataHoraEmissao(), inf.versaoAplicativo(),
            inf.serie(), inf.numero(), inf.dataCompetencia(), inf.tipoEmitente(), inf.codigoLocalEmissao(),
            inf.substituicao(), novo, inf.tomador(), inf.servico(), inf.valores(), inf.ibsCbs());
    }
}
