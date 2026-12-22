package br.com.emissornfse.xml.dps;

import br.com.emissornfse.Documentos;
import br.com.emissornfse.Leiaute;
import br.com.emissornfse.internal.ChaveAcesso;
import br.com.emissornfse.internal.FormatoDocumento;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Gera o XML da DPS na ordem que o esquema oficial exige. O leiaute sai do atributo {@code versao}
 * da {@link Dps}: no 1.02 a DPS leva {@code finNFSe}, {@code indDest} e, se informado, o grupo IBSCBS
 * (com os bens moveis da locacao, no codigo 990401).
 */
public final class DpsXmlBuilder {
    private static final String NAMESPACE = "http://www.sped.fazenda.gov.br/nfse";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
    // dhEmi sempre no fuso oficial (America/Sao_Paulo), independente do fuso do servidor.
    private static final ZoneId ZONA_BR = ZoneId.of("America/Sao_Paulo");
    /** {@code finNFSe}: 0 = NFS-e regular, unico valor que o leiaute 1.02 aceita. */
    private static final String FINALIDADE_REGULAR = "0";
    /** {@code indDest}: 0 = o destinatario do servico e o proprio tomador. */
    private static final String DESTINATARIO_E_O_TOMADOR = "0";
    /** {@code cTribNac} da locacao de bens moveis (subitem 99.04.01). */
    static final String CODIGO_LOCACAO_BENS_MOVEIS = "990401";
    /**
     * Como pedir o leiaute 1.02, no fim das mensagens do que so existe nele. Quando o payload traz
     * versaoDps, e ele que decide a versao da DPS, acima do leiaute pedido no SDK ou no --leiaute; o
     * emitir-de-exemplo usa a versao do exemplo, que so o --versao troca.
     */
    static final String USE_O_102 = "gere a DPS com versao=\"1.02\": versaoDps \"1.02\" no payload (quando vem,"
        + " ele prevalece) ou, sem ele, Leiaute.V1_02 no SDK e --leiaute 1.02 no emitir da CLI;"
        + " no emitir-de-exemplo, --versao 1.02.";

    /** Formata um instante no fuso oficial (America/Sao_Paulo), p/ dhEmi e dhEvento. */
    public static String formatarDataHora(OffsetDateTime dataHora) {
        return DATE_TIME_FORMATTER.format(dataHora.atZoneSameInstant(ZONA_BR));
    }

    public String build(Dps dps) {
        Leiaute leiaute = dps.leiaute();
        validar(dps.infDps(), leiaute);
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().newDocument();

            Element root = document.createElementNS(NAMESPACE, "DPS");
            root.setAttribute("versao", dps.versao());
            document.appendChild(root);

            Element infDps = element(root, "infDPS");
            infDps.setAttribute("Id", dps.infDps().id());
            buildInfDps(infDps, dps.infDps(), leiaute);

            return toXml(document);
        } catch (Exception exception) {
            throw new DpsXmlException("Nao foi possivel gerar XML da DPS.", exception);
        }
    }

    // Regras que o esquema so acusaria com uma mensagem generica; aqui a causa fica explicita.
    private static void validar(Dps.InfDps data, Leiaute leiaute) {
        if (data.ibsCbs() != null && leiaute != Leiaute.V1_02) {
            throw new DpsXmlException(
                "O grupo IBSCBS so e gerado no leiaute 1.02: " + USE_O_102);
        }
        if (leiaute != Leiaute.V1_02) {
            Dps.RegimeTributario regime = data.prestador() == null ? null : data.prestador().regimeTributario();
            if (regime != null && regime.regimeApuracaoIbsCbsSimplesNacional() != null) {
                throw new DpsXmlException(
                    "regApIBSCBSSN so existe no leiaute 1.02: " + USE_O_102);
            }
            if (data.servico() != null && hasText(data.servico().codigoAtividadeSimplesNacional())) {
                throw new DpsXmlException("cAtvSN so existe no leiaute 1.02: " + USE_O_102);
            }
        }
        validarBensMoveis(data, leiaute);
        if (data.prestador() != null) {
            validarDocumentos(data.prestador().cnpj(), data.prestador().cpf(), "prestador");
        }
        if (data.tomador() != null) {
            validarDocumentos(data.tomador().cnpj(), data.tomador().cpf(), "tomador");
        }
        if (!leiaute.aceitaCnpjAlfanumerico()) {
            recusarCnpjAlfanumerico(data.prestador() == null ? null : data.prestador().cnpj(), "prestador");
            recusarCnpjAlfanumerico(data.tomador() == null ? null : data.tomador().cnpj(), "tomador");
        }
        validarChaveSubstituida(data.substituicao(), leiaute);
    }

    // chSubstda e uma TSChaveNFSe: o XML grava a chave em maiusculas, e a que o esquema do leiaute recusaria
    // para aqui com a causa (letras so no 1.02).
    private static void validarChaveSubstituida(Dps.Substituicao substituicao, Leiaute leiaute) {
        if (substituicao == null) {
            return;
        }
        if (!hasText(substituicao.chaveSubstituida())) {
            throw new DpsXmlException("Informe a chave da NFS-e substituida (chSubstda).");
        }
        String problema = ChaveAcesso.problema(ChaveAcesso.normalizar(substituicao.chaveSubstituida()), leiaute,
            "A chave da NFS-e substituida (chSubstda)", USE_O_102);
        if (problema != null) {
            throw new DpsXmlException(problema);
        }
    }

    // Regras E0963 e E0967 do Anexo I (leiaute 1.02): o grupo bensMoveis e exigido no codigo
    // 99.04.01 (locacao de bens moveis) e recusado nos demais.
    private static void validarBensMoveis(Dps.InfDps data, Leiaute leiaute) {
        if (leiaute != Leiaute.V1_02 || data.servico() == null) {
            return;
        }
        boolean locacaoBensMoveis = CODIGO_LOCACAO_BENS_MOVEIS.equals(data.servico().codigoTributacaoNacional());
        boolean temBens = data.ibsCbs() != null && !data.ibsCbs().bensMoveis().isEmpty();
        if (locacaoBensMoveis && !temBens) {
            throw new DpsXmlException("O codigo 990401 (locacao de bens moveis) exige o grupo IBSCBS/bensMoveis"
                + " com ao menos um bem (rejeicao E0963 da Sefin).");
        }
        if (!locacaoBensMoveis && temBens) {
            throw new DpsXmlException("O grupo IBSCBS/bensMoveis so e aceito no codigo 990401 (locacao de bens"
                + " moveis); recebido cTribNac " + data.servico().codigoTributacaoNacional() + " (rejeicao E0967).");
        }
    }

    // O esquema so aceita o documento sem mascara e, no CNPJ alfanumerico, com letras maiusculas: o XML
    // grava a forma normalizada (ver documento()). O que nao tem formato de CPF ou CNPJ para aqui, e o
    // esquema aceita um documento so (CNPJ ou CPF). O DV nao e conferido.
    private static void validarDocumentos(String cnpj, String cpf, String papel) {
        if (hasText(cnpj) && hasText(cpf)) {
            throw new DpsXmlException("Informe um documento so do " + papel + ": CNPJ ou CPF, nao os dois.");
        }
        if (hasText(cnpj) && !Documentos.ehCnpj(Documentos.normalizar(cnpj))) {
            throw new DpsXmlException("CNPJ do " + papel + " invalido: " + FormatoDocumento.CNPJ
                + " (recebido: " + Documentos.normalizar(cnpj).length() + " posicoes, sem a mascara).");
        }
        if (hasText(cpf) && !Documentos.ehCpf(Documentos.normalizar(cpf))) {
            throw new DpsXmlException("CPF do " + papel + " invalido: " + FormatoDocumento.CPF
                + " (recebido: " + Documentos.normalizar(cpf).length() + " posicoes, sem a mascara).");
        }
    }

    // CPF e CNPJ vao para o XML sem mascara e em maiusculas, como o Id da DPS (DpsIdGenerator).
    private static String documento(String valor) {
        return hasText(valor) ? Documentos.normalizar(valor) : valor;
    }

    private static void recusarCnpjAlfanumerico(String cnpj, String papel) {
        if (cnpj != null && Documentos.ehCnpjAlfanumerico(Documentos.normalizar(cnpj))) {
            throw new DpsXmlException("CNPJ alfanumerico do " + papel
                + " so e aceito no leiaute 1.02: " + USE_O_102);
        }
    }

    private void buildInfDps(Element parent, Dps.InfDps data, Leiaute leiaute) {
        append(parent, "tpAmb", data.tipoAmbiente());
        append(parent, "dhEmi", formatarDataHora(data.dataHoraEmissao()));
        append(parent, "verAplic", data.versaoAplicativo());
        append(parent, "serie", data.serie());
        append(parent, "nDPS", data.numero());
        append(parent, "dCompet", data.dataCompetencia());
        append(parent, "tpEmit", data.tipoEmitente());
        if (leiaute == Leiaute.V1_02) {
            append(parent, "finNFSe", FINALIDADE_REGULAR);
        }
        append(parent, "cLocEmi", data.codigoLocalEmissao());
        buildSubstituicao(parent, data.substituicao());
        buildPrestador(parent, data.prestador());
        buildTomador(parent, data.tomador());
        if (leiaute == Leiaute.V1_02) {
            append(parent, "indDest", DESTINATARIO_E_O_TOMADOR);
        }
        buildServico(parent, data.servico(), leiaute);
        buildValores(parent, data.valores());
        buildIbsCbs(parent, data.ibsCbs());
    }

    private void buildSubstituicao(Element parent, Dps.Substituicao data) {
        if (data == null) {
            return;
        }
        Element substituicao = element(parent, "subst");
        append(substituicao, "chSubstda", ChaveAcesso.normalizar(data.chaveSubstituida()));
        append(substituicao, "cMotivo", data.codigoMotivo());
        append(substituicao, "xMotivo", data.descricaoMotivo());
    }

    private void buildPrestador(Element parent, Dps.Prestador data) {
        Element prestador = element(parent, "prest");
        append(prestador, "CNPJ", documento(data.cnpj()));
        append(prestador, "CPF", documento(data.cpf()));
        append(prestador, "IM", data.inscricaoMunicipal());
        append(prestador, "fone", data.telefone());
        append(prestador, "email", data.email());

        if (data.regimeTributario() != null) {
            Element regime = element(prestador, "regTrib");
            append(regime, "opSimpNac", data.regimeTributario().opcaoSimplesNacional());
            append(regime, "regApTribSN", data.regimeTributario().regimeApuracaoSimplesNacional());
            // Posicao provisoria, pela ordem do leiaute no Anexo VI v1.04.02 (Release 4 da NT 009):
            // o esquema oficial de 08/12/2026 ainda nao tem este campo.
            append(regime, "regApIBSCBSSN", data.regimeTributario().regimeApuracaoIbsCbsSimplesNacional());
            append(regime, "regEspTrib", data.regimeTributario().regimeEspecialTributacao());
        }
    }

    // O tomador e opcional no esquema (toma 0-1): sem tomador, o grupo nao e gerado.
    private void buildTomador(Element parent, Dps.Tomador data) {
        if (data == null) {
            return;
        }
        Element tomador = element(parent, "toma");
        append(tomador, "CNPJ", documento(data.cnpj()));
        append(tomador, "CPF", documento(data.cpf()));
        append(tomador, "xNome", data.nome());
        if (data.endereco() != null) {
            buildEndereco(tomador, data.endereco());
        }
        append(tomador, "fone", data.telefone());
        append(tomador, "email", data.email());
    }

    private void buildEndereco(Element parent, Dps.Endereco data) {
        Element endereco = element(parent, "end");
        if (hasText(data.codigoMunicipio()) || hasText(data.cep())) {
            Element nacional = element(endereco, "endNac");
            append(nacional, "cMun", data.codigoMunicipio());
            append(nacional, "CEP", data.cep());
        }
        append(endereco, "xLgr", data.logradouro());
        append(endereco, "nro", data.numero());
        append(endereco, "xCpl", data.complemento());
        append(endereco, "xBairro", data.bairro());
    }

    private void buildServico(Element parent, Dps.Servico data, Leiaute leiaute) {
        Element servico = element(parent, "serv");
        Element local = element(servico, "locPrest");
        append(local, "cLocPrestacao", data.codigoLocalPrestacao());
        Element codigoServico = element(servico, "cServ");
        append(codigoServico, "cTribNac", data.codigoTributacaoNacional());
        append(codigoServico, "cTribMun", data.codigoTributacaoMunicipal());
        // O leiaute 1.02 trocou a ordem: o cNBS passou para antes da descricao do servico.
        if (leiaute == Leiaute.V1_02) {
            append(codigoServico, "cNBS", data.codigoNbs());
            // Posicao provisoria, pela ordem do leiaute no Anexo VI v1.04.02 (Release 4 da NT 009):
            // o esquema oficial de 08/12/2026 ainda nao tem este campo.
            append(codigoServico, "cAtvSN", data.codigoAtividadeSimplesNacional());
            append(codigoServico, "xDescServ", data.descricao());
        } else {
            append(codigoServico, "xDescServ", data.descricao());
            append(codigoServico, "cNBS", data.codigoNbs());
        }
    }

    private void buildValores(Element parent, Dps.Valores data) {
        Element valores = element(parent, "valores");
        Element servicoPrestado = element(valores, "vServPrest");
        append(servicoPrestado, "vServ", money(data.valorServico()));

        Element trib = element(valores, "trib");
        Element tribMun = element(trib, "tribMun");
        append(tribMun, "tribISSQN", data.tributacao().tributacaoIssqn());
        append(tribMun, "tpRetISSQN", data.tributacao().tipoRetencaoIssqn());

        buildTributacaoFederal(trib, data.tributacao().federal());

        if (
            data.tributacao().indicadorTotalTributos() != null
                || data.tributacao().percentualTotalTributosSimplesNacional() != null
        ) {
            Element totalTributos = element(trib, "totTrib");
            append(totalTributos, "indTotTrib", data.tributacao().indicadorTotalTributos());
            append(totalTributos, "pTotTribSN", percentage(data.tributacao().percentualTotalTributosSimplesNacional()));
        }
    }

    private void buildTributacaoFederal(Element trib, Dps.TributacaoFederal data) {
        if (data == null) {
            return;
        }
        boolean vazio = data.pisCofins() == null && data.valorRetidoCp() == null
            && data.valorRetidoIrrf() == null && data.valorRetidoCsll() == null;
        if (vazio) {
            return;
        }
        Element federal = element(trib, "tribFed");
        Dps.PisCofins pisCofins = data.pisCofins();
        if (pisCofins != null) {
            Element grupo = element(federal, "piscofins");
            append(grupo, "CST", pisCofins.cst());
            append(grupo, "vBCPisCofins", money(pisCofins.baseCalculo()));
            append(grupo, "pAliqPis", percentage(pisCofins.aliquotaPis()));
            append(grupo, "pAliqCofins", percentage(pisCofins.aliquotaCofins()));
            append(grupo, "vPis", money(pisCofins.valorPis()));
            append(grupo, "vCofins", money(pisCofins.valorCofins()));
            append(grupo, "tpRetPisCofins", pisCofins.tipoRetencao());
        }
        append(federal, "vRetCP", money(data.valorRetidoCp()));
        append(federal, "vRetIRRF", money(data.valorRetidoIrrf()));
        append(federal, "vRetCSLL", money(data.valorRetidoCsll()));
    }

    private void buildIbsCbs(Element parent, Dps.IbsCbs data) {
        if (data == null) {
            return;
        }
        Element ibsCbs = element(parent, "IBSCBS");
        append(ibsCbs, "indFinal", data.indicadorConsumoFinal());
        append(ibsCbs, "cIndOp", data.codigoIndicadorOperacao());
        for (Dps.BemMovel bem : data.bensMoveis()) {
            Element grupo = element(ibsCbs, "bensMoveis");
            append(grupo, "cNCMBemMovel", bem.ncm());
            append(grupo, "xNCMBemMovel", bem.descricao());
            append(grupo, "qtdNCMBemMovel", bem.quantidade());
        }
        Element valores = element(ibsCbs, "valores");
        Element trib = element(valores, "trib");
        append(trib, "CST", data.cst());
        append(trib, "cClassTrib", data.codigoClassificacaoTributaria());
    }

    private static Element element(Element parent, String name) {
        Document document = parent.getOwnerDocument();
        Element element = document.createElement(name);
        parent.appendChild(element);
        return element;
    }

    private static void append(Element parent, String name, Object value) {
        if (value == null || (value instanceof String text && text.isBlank())) {
            return;
        }

        Element element = element(parent, name);
        element.appendChild(parent.getOwnerDocument().createTextNode(value.toString()));
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String percentage(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String toXml(Document document) throws Exception {
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        var transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "no");

        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(document), new StreamResult(writer));
        return writer.toString().replace("\n", "").replace("\r", "");
    }
}
