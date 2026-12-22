# emissor-nfse-br

[![Maven Central](https://img.shields.io/maven-central/v/io.github.rzmt/emissor-nfse-br?label=Maven%20Central)](https://central.sonatype.com/artifact/io.github.rzmt/emissor-nfse-br)
[![CI](https://github.com/rzmt/emissor-nfse-br/actions/workflows/ci.yml/badge.svg)](https://github.com/rzmt/emissor-nfse-br/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Java 21+](https://img.shields.io/badge/Java-21%2B-orange)

**Emita NFS-e Nacional direto do seu sistema Java, sem duplicar nota quando a resposta se perde.**

`emissor-nfse-br` é um SDK Java, sem dependências de runtime, para a API da Sefin Nacional: emite,
consulta, cancela e substitui NFS-e com certificado A1. Vem com uma CLI para o terminal e para agentes
que rodam shell.

> ⚠️ **Documento fiscal real.** O padrão é **homologação** (produção restrita). Emitir em **produção**
> cria um documento fiscal com efeito tributário e exige confirmação explícita.

Este projeto se chamava `nfse-java-mcp`. Veja [Migração do nfse-java-mcp](#migração-do-nfse-java-mcp).

## O que ele resolve

- **Reenvio sem duplicar nota.** Quando o envio fica sem resposta, o SDK consulta a Sefin pelo Id da
  DPS antes de reenviar. O resultado é sempre um de três: autorizada, rejeitada ou pendente.
- **Dois leiautes em produção.** O 1.01 (NT 004 + NT 007) e o 1.02 (NT 009, com IBS/CBS e CNPJ
  alfanumérico) convivem desde dezembro de 2026, cada um com o seu endereço. O SDK gera o XML e
  escolhe o endereço conforme o leiaute.
- **XML conferido contra o XSD oficial.** Os esquemas vão dentro do jar. Você pode validar antes de
  enviar e receber a mensagem do esquema, no lugar da rejeição genérica da Sefin.
- **Vários emitentes.** Cada certificado tem o seu contexto, e o certificado pode vir de arquivo ou
  de bytes guardados em banco.
- **Respostas tipadas.** Chave de acesso, XML autorizado e rejeições (código e descrição) chegam
  prontos, sem parse de JSON na aplicação.

| Módulo | O que é | Distribuição |
|---|---|---|
| `emissor-nfse-br` | o SDK (pasta `nfse-sdk`) | Maven Central |
| `nfse-cli` | CLI sobre o SDK (pasta `nfse-cli`) | jar no [GitHub Releases](https://github.com/rzmt/emissor-nfse-br/releases/latest) |

O PDF do DANFSe é assunto de outra biblioteca: [`xml-danfse-br`](https://github.com/rzmt/xml-danfse-br).

## Requisitos

- Java 21+
- Certificado digital **A1** (`.pfx`/`.p12`) do prestador

## Uso como SDK

```xml
<dependency>
  <groupId>io.github.rzmt</groupId>
  <artifactId>emissor-nfse-br</artifactId>
  <version>0.5.0</version>
</dependency>
```

### Emitir sem duplicar

```java
CertificadoA1 certificado = CertificadoA1.fromBytes(pfxDoBanco, senha);   // ou fromFile(caminho, senha)
Nfse nfse = new Nfse(NfseContext.builder()
    .ambiente(Ambiente.HOMOLOGACAO)
    .leiaute(Leiaute.V1_02)
    .certificado(certificado)
    .validarEsquema(true)
    .build());

EmitirNfseRequest pedido = EmitirNfseRequest.builder()
    .leiaute(Leiaute.V1_02)
    .codigoMunicipio("3118601")
    .serie("1")
    .numero(proximoNumero)
    .valorServico(new BigDecimal("89.90"))
    .prestador(new EmitirNfseRequest.PrestadorRequest(cnpj, null, null, null, null, 3, 1, 0))
    .tomador(new EmitirNfseRequest.TomadorRequest(null, "11144477735", "FULANO DE TAL"))
    .servico(new EmitirNfseRequest.ServicoRequest(null, "150307", null, "Recarga de veículo elétrico", "1.1101.90.00"))
    .tributacao(new EmitirNfseRequest.TributacaoRequest(1, 1, null, new BigDecimal("6.00")))
    .ibsCbs(new EmitirNfseRequest.IbsCbsRequest(1, "050101", "000", "000001"))
    .build();

// 1. Assine e GRAVE o XML assinado antes de enviar.
String dpsAssinada = nfse.contribuinte().assinar(pedido.toDps(cnpj));
gravarDpsPendente(dpsAssinada);

// 2. Transmita. Há só três desfechos.
switch (nfse.transmissor().enviar(dpsAssinada)) {
    case ResultadoEmissao.Autorizada nota -> salvarNota(nota.chaveAcesso(), nota.nfseXml());
    case ResultadoEmissao.Rejeitada recusa -> registrarRecusa(recusa.rejeicoes());   // nenhuma nota foi criada
    case ResultadoEmissao.Pendente duvida -> manterDpsPendente(duvida.idDps());      // não gere outra DPS
}
```

Quando o resultado é `Pendente`, mantenha o XML gravado e chame `nfse.transmissor().retomar(dpsAssinada)`
mais tarde. O `retomar` consulta a Sefin primeiro e só reenvia se a nota ainda não existir. O SDK não
guarda estado: quem persiste a DPS pendente é a sua aplicação.

O `Pendente` traz o motivo e o que a Sefin respondeu, quando respondeu: `respostaEnvio()` e
`respostaConsulta()`, com status e corpo. Só a rejeição no formato conhecido (HTTP 400 com a lista
`erros`) vira `Rejeitada`; qualquer outra resposta sem chave de acesso é tratada como pendente.

`Autorizada.nfseXml()` pode vir `null` quando a Sefin confirma a nota mas o XML não pôde ser obtido
naquele momento; ele continua disponível por `consultarNfse(chave)`.

Crie um `Nfse` por emitente e reutilize. Ele mantém o cliente HTTP (conexões e sessão TLS) e pode ser
usado por várias threads; criar um a cada nota refaz o TLS em toda emissão.

### Leiautes

| Leiaute | `versao` da DPS | Nota técnica | Produção | O que muda |
|---|---|---|---|---|
| `Leiaute.V1_01` (padrão) | `1.00` ou `1.01` | NT 004 + NT 007 | `sefin.nfse.gov.br/SefinNacional` | CNPJ e chave só numéricos |
| `Leiaute.V1_02` | `1.02` | NT 009 | `sefin.nfse.gov.br/v2` | grupo IBSCBS, CNPJ alfanumérico, `finNFSe` e `indDest` obrigatórios |

A produção restrita tem um endereço só para os dois leiautes. O contexto e a DPS precisam estar no
mesmo leiaute; o SDK recusa a combinação errada antes de assinar. Para outro endereço (proxy, teste),
use `EndpointResolver.defaultResolver().comSefin(ambiente, leiaute, uri)`; na CLI, `--sefin-url` ou a
variável `NFSE_SEFIN_URL`.

Na produção restrita a página oficial lista `/API/SefinNacional`, e o SDK usa `/SefinNacional`, o
endereço de sempre, que continua respondendo. Se ele parar de funcionar, troque pelo outro.

### O que o payload aceita

- **Tomador opcional.** Sem `tomador`, a nota sai sem o grupo `toma`. Com tomador, o documento e o
  nome são obrigatórios.
- **Substituição.** `substituicao(new SubstituicaoRequest(chaveDaNotaAntiga, "99", "motivo com 15+ caracteres"))`.
- **IBS/CBS** (só no leiaute 1.02): `indicadorConsumoFinal`, `codigoIndicadorOperacao`, `cst` e
  `codigoClassificacaoTributaria`. A DPS só declara a classificação; os valores quem calcula é a Sefin.
- **Locação de bens móveis** (código `990401`, só no leiaute 1.02): os bens alugados vão em
  `ibsCbs.bensMoveis` (NCM, descrição e quantidade; até 1.000). O grupo é exigido nesse código e
  recusado nos demais (rejeições E0963 e E0967). Os códigos 99 não têm ISSQN: o `tributacaoIssqn`
  passa a ser 4 (não incidência) por padrão, e outro valor é recusado (rejeição E0532). Exemplo em
  [`emitir-locacao-bens-moveis.request.json`](docs/exemplos/emitir-locacao-bens-moveis.request.json).
- **Simples Nacional na Release 4 da NT 009** (só no leiaute 1.02, opcionais):
  `prestador.regimeApuracaoIbsCbsSimplesNacional` (`regApIBSCBSSN`) e
  `servico.codigoAtividadeSimplesNacional` (`cAtvSN`). Veja as limitações abaixo antes de usar.
- **PIS/COFINS e retenções federais**: `TributacaoRequest.federal`, com `tipoRetencao` (`tpRetPisCofins`).
- **CNPJ alfanumérico** (IN RFB 2.229/2024), só no leiaute 1.02. No 1.01 o SDK recusa com mensagem clara.

Há exemplos em JSON em [`docs/exemplos`](docs/exemplos) e o esquema do payload em
[`docs/schemas/emitir-nfse.request.schema.json`](docs/schemas/emitir-nfse.request.schema.json).

### Validação contra o XSD

```java
List<String> erros = XsdValidador.validar(xml, XsdValidador.Documento.DPS, Leiaute.V1_02);
```

Com `validarEsquema(true)` no contexto, DPS e pedidos de cancelamento são validados antes do envio e
uma falha lança `XsdInvalidoException`. Vem desligado por padrão. Os esquemas e os dois ajustes feitos
neles estão descritos em
[`xsd/LEIA-ME.md`](nfse-sdk/src/main/resources/br/com/emissornfse/xsd/LEIA-ME.md).

### Cancelar e consultar

```java
nfse.contribuinte().cancelar(new CancelamentoNfse(
    chave, cnpj, OffsetDateTime.now(), 1, "1", "Erro na emissão da nota", "meu-sistema"));
RespostaSefin consulta = RespostaSefin.de(nfse.contribuinte().consultarNfse(chave));
```

### Erros de certificado

`CertificadoA1Exception.motivo()` separa senha incorreta, arquivo ausente, arquivo inválido e
certificado fora da validade, para a aplicação dar a mensagem certa.

## DANFSe (PDF)

Gere o PDF a partir do XML autorizado com a [`xml-danfse-br`](https://github.com/rzmt/xml-danfse-br):

```java
byte[] pdf = br.com.xmldanfse.DanfseGenerator.gerarPdf(nota.nfseXml(), /* producao */ true);
```

## Uso via CLI

Baixe o `nfse-cli-<versao>.jar` da [última release](https://github.com/rzmt/emissor-nfse-br/releases/latest),
ou compile com `mvn clean package` (gera `nfse-cli/target/nfse-cli.jar`).

```bash
JAR=nfse-cli/target/nfse-cli.jar
export NFSE_CERT_PATH=/caminho/cert.pfx NFSE_CERT_PASSWORD=senha

java -jar $JAR cert --json
java -jar $JAR emitir --arquivo docs/exemplos/emitir.request.json --json
java -jar $JAR emitir --arquivo docs/exemplos/emitir-ibscbs.request.json --leiaute 1.02 --json
java -jar $JAR retomar --xml nfse-success-xml/arquivo-PENDENTE.xml --json
java -jar $JAR consultar --chave CHAVE_DA_NFSE --json
java -jar $JAR consultar-dps --id ID_DA_DPS --json
java -jar $JAR cancelar --chave CHAVE --motivo-codigo 1 --motivo-descricao "Erro na emissão da nota"
java -jar $JAR danfse --xml nota.xml --saida danfse.pdf --logo-emitente logo.png
# Produção (documento fiscal REAL) exige a flag:
java -jar $JAR emitir --arquivo nota.json --ambiente producao --confirmar-producao
```

O `emitir` grava a DPS assinada em `NFSE_XML_SUCCESS_LOG_DIR` (padrão `./nfse-success-xml/`) e
devolve o caminho em `xmlLogPath`, além da chave em `chaveAcesso` e do XML autorizado em `nfseXml`. Se
a saída vier com `"pendente": true`, **não emita de novo**: rode `retomar` com esse arquivo. Nesse caso
`statusHttp` e `corpo` mostram o que a Sefin respondeu ao envio, e `consulta` mostra a resposta da
consulta pelo Id da DPS.

Também dá para emitir a partir de uma nota anterior, trocando só o que muda:

```bash
java -jar $JAR emitir-de-exemplo --exemplo nota-antiga.xml --numero 123 \
  --tomador-cpf 11144477735 --tomador-nome "Fulano" --descricao "Consultoria" --valor 250.00
```

A DPS sai na versão do exemplo; para gerá-la no leiaute 1.02, acrescente `--versao 1.02`.

## Ambientes e segurança

- **Homologação é o padrão.** Use para testar à vontade.
- **Produção cria documento fiscal real** e exige confirmação explícita.
- **Nunca** comite certificados (`.pfx`/`.p12`), `.env` com senha, nem os XMLs de notas emitidas
  (contêm dados reais de tomador e prestador). O `.gitignore` já bloqueia esses arquivos.

## Limitações

- O leiaute 1.02 está validado contra o XSD oficial de 08/12/2026. Em 17/12/2026, na produção
  restrita, a Sefin autorizou DPS 1.02 com o grupo IBSCBS (código 150307, ME/EPP, com e sem tomador)
  e recusou pelo esquema a DPS no leiaute 1.01 (E1235: `versao` 1.00 inválida). Lá os dois leiautes
  usam o mesmo endereço; para testar em homologação, use o leiaute 1.02. A emissão em produção no
  Ambiente 2 (`/v2`) e o código 990401 ainda não foram exercitados por este projeto.
- **ME/EPP do Simples no leiaute 1.02**: as regras publicadas pela Sefin ([Anexo VI v1.04.02](https://www.gov.br/nfse/pt-br/biblioteca/documentacao-tecnica/rtc/anexovi-leiautesrn_rtc_ibscbs-v1-04-02-nt009.xlsx),
  regras 319 e 455) tornam obrigatórios `regApIBSCBSSN` e `cAtvSN`. Os dois chegam com a Release 4 da
  NT 009, prevista para 24/12/2026, e ainda não existem no esquema oficial (o pacote publicado é o de
  08/12/2026). O SDK já gera os dois quando informados, na posição que o leiaute do Anexo VI indica:
  `regApIBSCBSSN` entre `regApTribSN` e `regEspTrib`, e `cAtvSN` entre `cNBS` e `xDescServ`. Essa
  posição é provisória até sair o esquema da Release 4. Consequências:
  - antes da Release 4 a Sefin deve recusar a DPS que leva esses campos: omita os dois até lá;
  - com `validarEsquema(true)`, o SDK recusa a DPS que leva esses campos, porque valida contra o
    esquema de 08/12/2026;
  - o SDK não exige os campos nem confere as regras novas, como `cAtvSN` = 11 no código 990401: quem
    recusa é a Sefin;
  - o valor `4` (optante pendente) de `opSimpNac` e o grupo `gTribSN` da NFS-e também são da
    Release 4 e não foram tratados.
- O grupo IBSCBS só é gerado no leiaute 1.02, com a classificação básica (`indFinal`, `cIndOp`, `CST`
  e `cClassTrib`) e os bens móveis da locação (código 990401). Destinatário diferente do tomador,
  imóveis e condomínios ficam de fora. O DANFSe da `xml-danfse-br` ainda não mostra os bens móveis.
- Da DPS, ficam de fora intermediário, obra, evento, comércio exterior, deduções e informações
  complementares. O `emitir-de-exemplo` não preserva esses grupos se o exemplo os tiver.
- Eventos: só o cancelamento (101101). A distribuição de documentos por NSU (ADN) não está no SDK.

## Migração do nfse-java-mcp

| Antes (0.4.x) | Agora (0.5.0) |
|---|---|
| `io.github.rafael-matos-dev:nfse-sdk` | `io.github.rzmt:emissor-nfse-br` |
| `io.github.rafael-matos-dev:nfse-danfse` | `io.github.rzmt:xml-danfse-br` (pacote `br.com.xmldanfse`, mesma API) |
| pacote `br.com.nfse.sdk` | pacote `br.com.emissornfse` |
| servidor MCP (`nfse-mcp`) | removido; agentes usam a CLI |
| `verAplic` = `nfse-java-mcp` | `verAplic` = `emissor-nfse-br` |
| parse do corpo JSON na aplicação | `RespostaSefin.de(resposta)` e `ResultadoEmissao` |
| `Nfse.danfse()` (download oficial) | descontinuado; a NT 008/2026 mandou desligar essa API |

O XML da DPS no leiaute 1.01 continua idêntico, salvo o `verAplic`. As versões 0.4.x seguem no Maven
Central. Veja o [CHANGELOG](CHANGELOG.md) para a lista completa.

## Licença

[MIT](LICENSE) © Rafael Matos

O SDK não tem dependências de runtime. A CLI embute a `xml-danfse-br`, que depende de
**OpenHTMLtoPDF** (LGPL-2.1), **Apache PDFBox** (Apache-2.0) e **ZXing** (Apache-2.0).
