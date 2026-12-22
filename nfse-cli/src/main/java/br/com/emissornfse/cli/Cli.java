package br.com.emissornfse.cli;

import br.com.emissornfse.Ambiente;
import br.com.emissornfse.Leiaute;
import br.com.emissornfse.api.EmitirNfseRequest;
import br.com.emissornfse.api.NfseRunner;
import br.com.emissornfse.certificate.CertificadoA1;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsReemissao;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * CLI de NFS-e Nacional. Subcomandos: cert, emitir, emitir-de-exemplo, retomar, consultar,
 * consultar-dps, cancelar, danfse e pdf (legado).
 * Padrao homologacao; producao exige --confirmar-producao. Use --json para saida estavel.
 */
public final class Cli {

    private static final ObjectMapper JSON = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private static final ObjectMapper OUT = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .enable(SerializationFeature.INDENT_OUTPUT)
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public static void main(String[] args) {
        if (args.length == 0) {
            usage();
            System.exit(1);
        }
        String command = args[0];
        Args a = Args.parse(args);
        String sefinUrl = a.get("sefin-url");
        if (sefinUrl != null && !sefinUrl.isBlank()) {
            System.setProperty("nfse.sefin.url", sefinUrl);
        }
        try {
            switch (command) {
                case "cert" -> cert(a);
                case "emitir" -> emitir(a);
                case "emitir-de-exemplo" -> emitirDeExemplo(a);
                case "retomar" -> retomar(a);
                case "consultar" -> consultar(a);
                case "consultar-dps" -> consultarDps(a);
                case "cancelar" -> cancelar(a);
                case "pdf" -> pdf(a);
                case "danfse" -> danfse(a);
                case "help", "-h", "--help" -> usage();
                default -> {
                    System.err.println("Comando desconhecido: " + command);
                    usage();
                    System.exit(1);
                }
            }
        } catch (Exception exception) {
            erro(a, exception);
            System.exit(1);
        }
    }

    private static void cert(Args a) {
        emit(a, NfseRunner.cert(certificado(a)));
    }

    private static void emitir(Args a) throws Exception {
        EmitirNfseRequest request = JSON.readValue(
            Files.readString(Path.of(a.required("arquivo"))), EmitirNfseRequest.class);
        var result = NfseRunner.emitir(
            request, a.ambiente(), a.leiaute(), certificado(a), a.flag("confirmar-producao"));
        emit(a, result);
    }

    // Retoma uma emissao que terminou pendente: consulta a Sefin antes de reenviar a mesma DPS.
    private static void retomar(Args a) throws Exception {
        String xml = Files.readString(Path.of(a.required("xml")));
        emit(a, NfseRunner.retomar(xml, a.ambiente(), certificado(a), a.flag("confirmar-producao")));
    }

    private static void emitirDeExemplo(Args a) throws Exception {
        String xml = Files.readString(Path.of(a.required("exemplo")));
        DpsReemissao.Overrides overrides = new DpsReemissao.Overrides(
            a.getLong("numero"),
            a.get("serie"),
            tomadorOverride(a),
            a.get("descricao"),
            a.getDecimal("valor"),
            a.getDate("competencia"),
            a.get("versao")
        );
        var result = NfseRunner.emitirDeExemplo(xml, overrides, a.ambiente(), certificado(a), a.flag("confirmar-producao"));
        emit(a, result);
    }

    private static void consultar(Args a) {
        emit(a, NfseRunner.consultar(a.required("chave"), a.ambiente(), a.leiaute(), certificado(a)));
    }

    private static void consultarDps(Args a) {
        emit(a, NfseRunner.consultarDps(a.required("id"), a.ambiente(), a.leiaute(), certificado(a)));
    }

    private static void cancelar(Args a) {
        var result = NfseRunner.cancelar(
            a.required("chave"),
            a.get("autor"),
            a.getInt("numero-pedido", 1),
            a.required("motivo-codigo"),
            a.required("motivo-descricao"),
            a.ambiente(),
            a.leiaute(),
            certificado(a),
            a.flag("confirmar-producao"));
        emit(a, result);
    }

    private static void pdf(Args a) {
        String chave = a.required("chave");
        Path saida = Path.of(a.getOr("saida", "danfse-" + chave + ".pdf"));
        emit(a, NfseRunner.baixarPdf(chave, saida, a.ambiente(), certificado(a)));
    }

    // Gera o DANFSe localmente a partir do XML autorizado da NFS-e (nao baixa da API oficial).
    private static void danfse(Args a) throws Exception {
        String xml = Files.readString(Path.of(a.required("xml")));
        Path saida = Path.of(a.getOr("saida", "danfse.pdf"));
        boolean producao = a.ambiente() == Ambiente.PRODUCAO;
        var config = br.com.xmldanfse.DanfseConfig.vazio();
        String logo = a.get("logo-emitente");
        if (logo != null) {
            config = br.com.xmldanfse.DanfseConfig.comLogoEmitente(
                br.com.xmldanfse.DanfseGenerator.dataUriImagem(Path.of(logo)));
        }
        byte[] pdf = br.com.xmldanfse.DanfseGenerator.gerarPdf(xml, producao, config, saida);
        emit(a, java.util.Map.of(
            "sucesso", true,
            "caminho", saida.toAbsolutePath().normalize().toString(),
            "bytes", pdf.length));
    }

    private static Dps.Tomador tomadorOverride(Args a) {
        boolean temTomador = a.get("tomador-cpf") != null || a.get("tomador-cnpj") != null;
        if (!temTomador) {
            return null;
        }
        Dps.Endereco endereco = null;
        if (a.get("tomador-municipio") != null || a.get("tomador-cep") != null) {
            endereco = new Dps.Endereco(
                a.get("tomador-municipio"), a.get("tomador-cep"), a.get("tomador-logradouro"),
                a.get("tomador-numero"), a.get("tomador-complemento"), a.get("tomador-bairro"));
        }
        return new Dps.Tomador(
            a.get("tomador-cnpj"), a.get("tomador-cpf"), a.required("tomador-nome"),
            endereco, a.get("tomador-fone"), a.get("tomador-email"));
    }

    private static CertificadoA1 certificado(Args a) {
        String caminho = a.getOr("cert", System.getenv("NFSE_CERT_PATH"));
        String senha = a.getOr("senha", System.getenv("NFSE_CERT_PASSWORD"));
        if (caminho == null || caminho.isBlank()) {
            throw new IllegalStateException("Informe o certificado via --cert ou NFSE_CERT_PATH.");
        }
        if (senha == null) {
            throw new IllegalStateException("Informe a senha via --senha ou NFSE_CERT_PASSWORD.");
        }
        return NfseRunner.carregarCertificado(caminho, senha);
    }

    private static void emit(Args a, Object result) {
        try {
            System.out.println(OUT.writeValueAsString(result));
        } catch (Exception exception) {
            throw new RuntimeException(exception);
        }
    }

    private static void erro(Args a, Exception exception) {
        String mensagem = exception.getMessage() == null ? exception.toString() : exception.getMessage();
        if (a.flag("json")) {
            System.out.println("{\"success\":false,\"erro\":" + quote(mensagem) + "}");
        } else {
            System.err.println("Erro: " + mensagem);
        }
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void usage() {
        System.out.println("""
            nfse-cli <comando> [opcoes]

            Comandos:
              cert                          Valida o certificado A1 e mostra dados (CNPJ/CPF, validade).
              emitir --arquivo nota.json    Emite uma DPS a partir de um payload JSON. O tomador e opcional.
                                            Se a resposta vier com "pendente": true, NAO emita de novo:
                                            use o comando retomar com o arquivo indicado em xmlLogPath.
              emitir-de-exemplo --exemplo nota.xml [--numero N] [--descricao D] [--valor V]
                                            [--tomador-cpf X --tomador-nome Y] [--tomador-cnpj X]
                                            [--versao 1.00|1.01|1.02]
                                            Reaproveita uma nota existente trocando so o que mudar.
                                            O leiaute e o do exemplo, salvo se --versao pedir outro.
              retomar --xml dps-assinada.xml
                                            Retoma uma emissao pendente: consulta a Sefin e so reenvia a
                                            mesma DPS se a nota ainda nao existir.
              consultar --chave CHAVE       Consulta uma NFS-e pela chave de acesso.
              consultar-dps --id ID_DA_DPS  Consulta a NFS-e gerada a partir de uma DPS, pelo Id da DPS.
              cancelar --chave CHAVE --motivo-codigo C --motivo-descricao D
                                            Cancela uma NFS-e (evento 101101). Motivo: 1 erro na emissao,
                                            2 servico nao prestado, 9 outros; descricao de 15 a 255 caracteres.
              danfse --xml nota.xml [--saida arq.pdf] [--logo-emitente logo.png]
                                            Gera o DANFSe/PDF localmente a partir do XML da NFS-e.
                                            --logo-emitente: logo do prestador no cabecalho (~300x120 px).
              pdf --chave CHAVE [--saida arq.pdf]   Legado: baixa o DANFSe da API oficial, que a NT 008/2026
                                            mandou desligar. Prefira o comando danfse.

            Opcoes comuns:
              --ambiente homologacao|producao   Padrao: homologacao.
              --leiaute 1.01|1.02               Leiaute e endereco da Sefin. Padrao: 1.01. O 1.02 (NT 009)
                                                aceita IBSCBS e CNPJ alfanumerico. Em emitir, o campo
                                                versaoDps do payload tem prioridade. O emitir-de-exemplo e
                                                o retomar usam a versao da DPS (no emitir-de-exemplo, o
                                                --versao troca).
              --sefin-url URL                   Troca a URL base da Sefin do ambiente e leiaute em uso
                                                (ou env NFSE_SEFIN_URL). Ex.: testar na producao restrita
                                                https://sefin.producaorestrita.nfse.gov.br/API/SefinNacional
              --confirmar-producao              Obrigatorio para emitir/cancelar em PRODUCAO (doc fiscal REAL).
              --cert CAMINHO --senha SENHA      Ou via env NFSE_CERT_PATH / NFSE_CERT_PASSWORD.
              --json                            Saida JSON estavel (para agentes).
            """);
    }

    /** Parser simples de --chave valor e flags booleanas (--json, --confirmar-producao). */
    private record Args(Map<String, String> values, java.util.Set<String> flags) {
        private static final java.util.Set<String> BOOLEANS = java.util.Set.of("json", "confirmar-producao");

        static Args parse(String[] argv) {
            Map<String, String> values = new HashMap<>();
            java.util.Set<String> flags = new java.util.HashSet<>();
            for (int i = 1; i < argv.length; i++) {
                String token = argv[i];
                if (!token.startsWith("--")) {
                    continue;
                }
                String key = token.substring(2);
                if (key.contains("=")) {
                    int eq = key.indexOf('=');
                    values.put(key.substring(0, eq), key.substring(eq + 1));
                } else if (BOOLEANS.contains(key)) {
                    flags.add(key);
                } else if (i + 1 < argv.length && !argv[i + 1].startsWith("--")) {
                    values.put(key, argv[++i]);
                } else {
                    flags.add(key);
                }
            }
            return new Args(values, flags);
        }

        String get(String key) {
            return values.get(key);
        }

        String getOr(String key, String fallback) {
            String value = values.get(key);
            return value == null || value.isBlank() ? fallback : value;
        }

        String required(String key) {
            String value = values.get(key);
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("Opcao obrigatoria ausente: --" + key);
            }
            return value;
        }

        boolean flag(String key) {
            return flags.contains(key);
        }

        Long getLong(String key) {
            String value = values.get(key);
            return value == null ? null : Long.valueOf(value);
        }

        int getInt(String key, int fallback) {
            String value = values.get(key);
            return value == null ? fallback : Integer.parseInt(value);
        }

        BigDecimal getDecimal(String key) {
            String value = values.get(key);
            return value == null ? null : new BigDecimal(value);
        }

        LocalDate getDate(String key) {
            String value = values.get(key);
            return value == null ? null : LocalDate.parse(value);
        }

        Ambiente ambiente() {
            return NfseRunner.ambiente(values.get("ambiente"));
        }

        Leiaute leiaute() {
            return NfseRunner.leiaute(values.get("leiaute"));
        }
    }
}
