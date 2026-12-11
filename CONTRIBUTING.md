# Contribuindo

Contribuições são bem-vindas. Algumas diretrizes:

## Desenvolvimento

- Java 21, UTF-8, 4 espaços de indentação. Pacote raiz `br.com.emissornfse`.
- Mantenha o SDK (módulo `nfse-sdk`, artefato `emissor-nfse-br`) **sem dependências de runtime** (só JDK).
- Rode os testes antes de abrir PR: `mvn verify`.
- Testes não devem exigir certificado real: gere material de teste com `TestPkcs12Factory`.

## Build e teste

```bash
mvn clean install          # build + testes dos dois módulos
mvn -pl nfse-sdk test      # só o SDK
```

## Mudanças no XML da DPS

- Todo XML gerado é validado nos testes contra o XSD oficial embutido (`XsdValidador`). Uma DPS nova
  ou um grupo novo precisa de um teste que valide o resultado no leiaute correspondente.
- Os testes de referência (`DpsXmlGoldenTest`, `DpsLeiautesTest`) travam os bytes do XML. Se a mudança
  for proposital, regrave as referências com `mvn -pl nfse-sdk test -Dgolden.update=true` e confira o
  diff antes de enviar.
- Para atualizar os esquemas, veja `nfse-sdk/src/main/resources/br/com/emissornfse/xsd/LEIA-ME.md`.

## Segurança: leia antes de commitar

- **Nunca** inclua certificados reais (`.pfx`/`.p12`), `.env` com senha, ou XMLs de notas emitidas
  (dados de contribuinte). O `.gitignore` bloqueia esses arquivos; confirme antes de cada commit.
- Use dados **fictícios** em exemplos e testes.
- Produção emite documento fiscal real: mudanças que afetem o fluxo de emissão devem preservar a
  trava de produção (confirmação explícita).

## Pull Requests

Inclua um resumo da mudança, os comandos de teste rodados e, para mudanças no fluxo de emissão,
descreva como validou em produção restrita.
