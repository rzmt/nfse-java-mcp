# Changelog

Todos os releases relevantes deste projeto. O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/)
e o versionamento segue [SemVer](https://semver.org/lang/pt-BR/).

## [Não lançado]

Primeira versão como **emissor-nfse-br** (antes `nfse-java-mcp`). Sai como `0.5.0`.

### Alterado (quebra compatibilidade)
- **Nome e coordenadas.** O repositório passa a ser `rzmt/emissor-nfse-br` e o SDK é publicado como
  `io.github.rzmt:emissor-nfse-br` (antes `io.github.rafael-matos-dev:nfse-sdk`). O pacote Java raiz
  passa de `br.com.nfse.sdk` para `br.com.emissornfse`. As versões 0.4.x continuam no Maven Central.
- **`verAplic`** das DPS montadas pelo payload passa de `nfse-java-mcp` para `emissor-nfse-br`. Fora
  isso, o XML da DPS no leiaute 1.01 é idêntico ao da 0.4.5 (travado por testes de referência).
- `CancelamentoNfse` valida a chave (50 posições) e a justificativa (15 a 255 caracteres) antes de
  montar o evento.
- A CLI grava a DPS assinada em `./nfse-success-xml/` por padrão (antes `target/nfse-success-xml`,
  que o `mvn clean` apagava). `NFSE_XML_SUCCESS_LOG_DIR` continua valendo.
- O resultado do `emitir` da CLI ganhou os campos `pendente`, `idDps`, `erros`, `motivoPendencia`,
  `nfseXml` (o XML autorizado já descompactado) e `consulta` (a resposta da consulta pelo Id da DPS,
  numa emissão pendente). Os campos antigos continuam.
- `CertificadoA1.privateKey()` devolve a chave extraída na carga, e a instância pode ser compartilhada
  entre threads.

### Removido
- **Servidor MCP** (`nfse-mcp`). Agentes usam a CLI.
- **Módulo `nfse-danfse`.** A geração do DANFSe fica só na
  [`xml-danfse-br`](https://github.com/rzmt/xml-danfse-br) (`io.github.rzmt:xml-danfse-br`, pacote
  `br.com.xmldanfse`, mesma API). A CLI já usa essa biblioteca no comando `danfse`.

### Adicionado
- **Leiaute 1.02 (NT 009)** ao lado do 1.01: `Leiaute.V1_01` e `Leiaute.V1_02`. A DPS 1.02 leva
  `finNFSe`, `indDest`, o `cNBS` na posição nova e o grupo **IBSCBS** (`indFinal`, `cIndOp`, `CST`,
  `cClassTrib`). Em produção cada leiaute tem o seu endereço (`/SefinNacional` e `/v2`), escolhido
  pelo `NfseContext.leiaute(...)`. O cancelamento também segue o leiaute.
- **Transmissão sem duplicar nota**: `TransmissorDps` (`nfse.transmissor()`), com `enviar` e
  `retomar`, e o resultado tipado `ResultadoEmissao` (`Autorizada`, `Rejeitada`, `Pendente`). Consulta
  a DPS antes de reenviar, espera e reenvia na rejeição E0008 (relógio adiantado) e trata a E2404.
  A lógica veio do Lavio, onde já rodava em produção, com os mesmos cenários de teste.
- `ContribuinteService.assinar(dps)`: gera e assina a DPS sem enviar, para a aplicação gravar o XML
  antes da transmissão.
- **Respostas tipadas**: `RespostaSefin` (chave, XML autorizado, Id da DPS, erros e alertas) e
  `Rejeicao` (código, descrição, complemento). O SDK segue sem dependências: o leitor de JSON é interno.
- **Validação contra o XSD oficial**: `XsdValidador`, com os esquemas 1.01 e 1.02 embutidos no jar, e
  a opção `NfseContext.validarEsquema(true)` para validar antes de enviar.
- **Tomador opcional**: sem `tomador`, a nota sai sem o grupo `toma`.
- **Substituição**: grupo `subst` na DPS (`EmitirNfseRequest.SubstituicaoRequest`).
- **PIS/COFINS e retenções federais**: grupo `tribFed`, com `tpRetPisCofins` (NT 007).
- **Certificado a partir de bytes ou stream**: `CertificadoA1.fromBytes` e `fromInputStream`, para
  certificados guardados em banco ou cofre.
- **Erros de certificado com motivo**: `CertificadoA1Exception.motivo()` separa senha incorreta,
  arquivo ausente, arquivo inválido e certificado fora da validade.
- `EmitirNfseRequest.builder()`, `NfseContext.tempoLimite(...)` e
  `EndpointResolver.comSefin(ambiente, leiaute, uri)`.
- O `codigoNbs` aceita pontos (`1.1101.90.00`) e vai para a DPS só com os dígitos.
- CLI: opção `--leiaute`, comandos `retomar` (retoma uma emissão pendente sem duplicar) e
  `consultar-dps`, e opção `--sefin-url` (ou `NFSE_SEFIN_URL`) para trocar a URL base da Sefin.
- Exemplos de payload sem tomador, com IBS/CBS e de substituição em `docs/exemplos`.
- **Locação de bens móveis** (código `990401`, NT 009): grupo `IBSCBS/bensMoveis` na DPS 1.02
  (`IbsCbsRequest.bensMoveis`, com NCM, descrição e quantidade). O SDK recusa o código sem o grupo e o
  grupo em outro código (E0963 e E0967). Exemplo em `docs/exemplos/emitir-locacao-bens-moveis.request.json`.
- Nos códigos de tributação 99, que não têm ISSQN, o `tributacaoIssqn` passa a ser 4 (não incidência)
  por padrão, e outro valor é recusado antes do envio (E0532). Nos demais códigos o padrão segue 1.
- **Campos do Simples da Release 4 da NT 009**, opcionais e só no leiaute 1.02:
  `PrestadorRequest.regimeApuracaoIbsCbsSimplesNacional` (`regApIBSCBSSN`) e
  `ServicoRequest.codigoAtividadeSimplesNacional` (`cAtvSN`). Ainda não estão no esquema oficial
  (08/12/2026); a posição segue o leiaute do Anexo VI v1.04.02 e é provisória. Ver as limitações no README.
- O leitor de DPS (`DpsXmlReader`) e o `emitir-de-exemplo` preservam os bens móveis e os dois campos
  do Simples.

### Corrigido
- **CNPJ alfanumérico (IN RFB 2.229/2024)** era recusado no Id da DPS, no cancelamento e na leitura
  do certificado. Agora é aceito no leiaute 1.02, o único cujo esquema o valida; no 1.01 o SDK recusa
  com mensagem clara em vez de gerar um XML que a Sefin rejeitaria. Relato e proposta de correção de
  [omartelo](https://github.com/omartelo) (#1, #2).
- `CertificadoA1.cpfCnpj()` lê o documento do titular no nome comum (padrão ICP-Brasil) antes de
  procurar no restante do certificado, e não confunde o CNPJ da autoridade de registro com o do titular.
- CPF e CNPJ do prestador e do tomador vão para o XML da DPS sem máscara e em maiúsculas, como já iam
  para o Id. Antes, um CNPJ com máscara ou com letras minúsculas saía como veio, fora do esquema. Um
  documento fora do formato, ou CNPJ e CPF juntos na mesma pessoa, é recusado antes de assinar; as
  mensagens dizem o formato (12 letras ou dígitos e 2 dígitos verificadores) em vez de "11 ou 14
  dígitos". O dígito verificador não é conferido.
- Com certificado e-CPF e sem documento do prestador no payload, o CPF vai para o `<CPF>` do
  prestador (ia para o `<CNPJ>`, fora do esquema). Com `prestador.cpf` no payload, o CNPJ do
  certificado não entra mais junto, nem no Id da DPS, que passa a ser o do CPF. O esquema JSON do
  payload (`docs/schemas`) passa a aceitar um documento só por pessoa.
- `emitir-de-exemplo` não herda mais o grupo de substituição do exemplo, e recusa trocar o valor do
  serviço quando o exemplo tem tributos federais em reais calculados sobre o valor original.
- A chave da NFS-e substituída (`chSubstda`) vai para o XML em maiúsculas, e a chave que o esquema do
  leiaute recusaria (com letras no 1.01, ou fora do formato) para antes de assinar, com a causa. O mesmo
  vale para a chave do cancelamento: no 1.01, uma chave com letras e o autor numérico só eram recusados
  pela Sefin.
- As mensagens do que só existe no leiaute 1.02 dizem como pedi-lo: `versaoDps` no payload (quando vem,
  prevalece), `Leiaute.V1_02` no SDK, `--leiaute 1.02` no `emitir` e `--versao 1.02` no `emitir-de-exemplo`,
  opção que passa a constar no uso da CLI. Antes diziam só "informe versao=1.02 na DPS".
- Uma chave de cancelamento com 50 posições e um símbolo era recusada com "deve ter 50 posições"; a
  mensagem agora diz o caractere e a posição.
- A CLI juntava o PDFBox 2.0.36 (`pdfbox` e `fontbox`) com o `xmpbox` 2.0.37 que a `xml-danfse-br`
  0.10.1 traz. A família inteira vai na 2.0.37.

### Descontinuado
- `Nfse.danfse()`, `DanfseService` e o comando `pdf` da CLI: baixam o DANFSe da API oficial, que a
  NT 008/2026 mandou desligar.

## [0.4.5] - 2026-06-25

### Adicionado
- DANFSe: o logo do emitente (e o brasão) agora é **redimensionado automaticamente** (máx. 600 px no
  maior lado, proporção preservada) ao ser embutido — não é mais preciso redimensionar a imagem antes;
  um logo grande não infla o PDF. Aceita PNG/JPG/GIF/SVG (SVG mantém o vetor).

## [0.4.4] - 2026-06-25

### Corrigido
- **DANFSe estampava "NFS-e SEM VALIDADE JURÍDICA" em notas de PRODUÇÃO.** O indicador de ambiente
  passou a ser o `tpAmb` da DPS (1=produção, 2=homologação, conforme o XSD), e não o `ambGer`
  ("ambiente gerador") — uma nota de produção pode ter `ambGer=2` e `tpAmb=1`, e a leitura anterior
  a marcava como homologação.
- **Fuso horário**: `dhEmi` (DPS) e `dhEvento` (cancelamento) agora são sempre formatados em
  `America/Sao_Paulo`, independentemente do fuso do servidor (evita offset errado, ex.: `Z`/UTC).

## [0.4.3] - 2026-06-24

### Adicionado
- DANFSe: opção de incluir o **logo do emitente (prestador)** no cabeçalho, ao lado do logo da NFS-e.
  `DanfseConfig.comLogoEmitente(...)` / `DanfseGenerator.dataUriImagem(arquivo)`; CLI `danfse --logo-emitente`;
  MCP `gerar_danfse` argumento `logoEmitenteArquivo`. Limitado por CSS para não quebrar o layout
  (tamanho sugerido ~300×120 px).

## [0.4.2] - 2026-06-24

### Alterado
- Layout do DANFSe mais próximo do oficial: fundo branco, **sem linhas verticais** entre colunas,
  apenas linhas horizontais finas entre os itens e **faixas de seção em cinza** marcando claramente
  cada parte. Descrições de tributação (nacional/municipal) truncadas em ~2 linhas com reticências.

## [0.4.1] - 2026-06-24

### Adicionado
- DANFSe: descrição do **Código de Tributação Municipal** (`xTribMun`) e o **NBS** (`cNBS`/`xNBS`),
  que vêm no XML mas não eram exibidos; rótulos do documento com **acentuação** correta.
- **Resolução do nome do município** dos endereços: usa os pares código→nome do próprio XML
  (prestador/emissão) e, para municípios de fora (ex.: tomador em outra cidade), consulta a **API do
  IBGE** (cache em memória, timeout curto, *fallback* gracioso ao código; desative com
  `-Dnfse.danfse.ibge=false`).

## [0.4.0] - 2026-06-23

### Adicionado
- DANFSe muito mais próximo do oficial: **logo oficial da NFS-e** no cabeçalho (CC BY-ND, ver
  `nfse-danfse/NOTICE.md`), aviso **"NFS-e SEM VALIDADE JURÍDICA"** em vermelho quando a nota é de
  homologação (lê `ambGer`/`tpAmb` do XML), cabeçalho em 3 colunas e layout mais compacto.
- `DanfseConfig` — identificação opcional do município (brasão + contato da prefeitura), já que esses
  dados não vêm no XML nem há API pública que os forneça. `DanfseGenerator.gerarPdf(xml, producao, config[, saida])`.

### Corrigido
- Cancelamento (evento 101101): o `nPedRegEvento` foi **removido** do Id do pedido de evento conforme
  o padrão `TSIdPedRegEvt` (`PRE[0-9]{56}` = `PRE` + chave de 50 + tipo de evento 6). Anexar o número
  do pedido gerava rejeição no esquema XML da SEFIN. O `numeroPedido` segue no modelo, mas não compõe o Id.

## [0.3.0] - 2026-06-23

### Adicionado
- **Módulo `nfse-danfse`**: geração **local** do PDF do DANFSe a partir do XML autorizado da NFS-e,
  sem depender da API oficial (desligada em 1º/07/2026 — NT SE/CGNFS-e nº 008/2026). Render HTML/CSS
  → PDF (OpenHTMLtoPDF) + QR Code (ZXing); layout NT 008 e seção **IBS/CBS** (NT 009) condicional.
  Publicado no Maven Central como `io.github.rafael-matos-dev:nfse-danfse`.
- MCP: ferramenta **`gerar_danfse`** (aceita o XML, um arquivo ou o `nfseXmlGZipB64`).
- CLI: subcomando **`danfse --xml nota.xml --saida danfse.pdf`**.

### Alterado
- `baixar_danfse` (MCP) marcada como **legado** (válida até 2026-07-01); prefira `gerar_danfse`.

## [0.2.0] - 2026-06-23

### Adicionado
- Workflow de release (GitHub Actions): ao publicar uma tag `v*`, anexa `nfse-mcp.jar` e
  `nfse-cli.jar` a um GitHub Release.
- `CHANGELOG.md` e badges (Maven Central, CI, licença) no README.
- Testes para `EmitirNfseRequest`, `DpsReemissao` e `NfseRunner`.

### Alterado
- Bloqueia emissão/cancelamento com **certificado A1 expirado** (falha cedo, com mensagem clara).
- `NfseRunner.emitir` exige CPF/CNPJ extraível do certificado quando o prestador não informa um.
- `EmitirNfseRequest` valida `numero > 0`.
- Servidor MCP: mensagens de erro por campo ao converter argumentos numéricos/data.

## [0.1.0] - 2026-06-23

### Adicionado
- `nfse-sdk` — motor Java sem dependências de runtime: emissão de DPS v1.01 (assinatura
  enveloped RSA-SHA256), consulta, cancelamento (evento 101101) e download de DANFSe; mTLS via
  certificado A1. Publicado no Maven Central como `io.github.rafael-matos-dev:nfse-sdk`.
- `DpsXmlReader` + `DpsReemissao` — emitir a partir de uma nota de exemplo, trocando só o que muda.
- `nfse-mcp` — servidor MCP (stdio) com as ferramentas `validar_certificado`, `emitir_nfse`,
  `emitir_de_exemplo`, `consultar_nfse`, `cancelar_nfse`, `baixar_danfse`.
- `nfse-cli` — CLI para humanos e agentes que rodam shell.
- Homologação por padrão; produção exige confirmação explícita.

[Não lançado]: https://github.com/rzmt/emissor-nfse-br/compare/v0.4.5...HEAD
[0.4.5]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.4.5
[0.4.4]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.4.4
[0.4.3]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.4.3
[0.4.2]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.4.2
[0.4.1]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.4.1
[0.4.0]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.4.0
[0.3.0]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.3.0
[0.2.0]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.2.0
[0.1.0]: https://github.com/rzmt/emissor-nfse-br/releases/tag/v0.1.0
