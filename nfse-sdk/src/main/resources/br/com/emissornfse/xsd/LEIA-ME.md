# Esquemas XSD oficiais da NFS-e Nacional

Cópias dos esquemas publicados em
<https://www.gov.br/nfse/pt-br/biblioteca/documentacao-tecnica/documentacao-atual>, baixados em 11/12/2026:

| Pasta | Pacote oficial | Leiaute | Ambiente de produção |
|---|---|---|---|
| `v1.01/` | `esquemas-xsd-v1.01-20260209.zip` (pasta `Schemas/1.01`) | NT 004 + NT 007 | Ambiente 1 (`/SefinNacional`) |
| `v1.02/` | `esquemas-xsd-v1.02-20261208.zip` (pasta `1.02`) | NT 009 | Ambiente 2 (`/v2`) |

Só entram os arquivos de DPS, NFS-e e eventos. Os esquemas do CNC ficaram de fora.

## Ajustes em relação ao pacote oficial

Os arquivos são os oficiais, com dois ajustes na pasta `v1.01/`, necessários para o validador do JDK:

1. `xmldsig-core-schema.xsd` é o arquivo do pacote 1.02. O do pacote 1.01 tem um `DOCTYPE` que aponta
   para um DTD externo, e o validador roda sem acesso externo. O conteúdo do esquema é o mesmo.
2. Em `tiposSimples_v1.01.xsd`, o padrão de `TSSerieDPS` passou de `^0{0,4}\d{1,5}$` para
   `0{0,4}\d{1,5}`. Em XSD os caracteres `^` e `$` são literais, não âncoras; com o padrão original,
   o validador do JDK recusa qualquer série, inclusive as que a Sefin aceita. O pacote 1.02 já
   corrigiu esse padrão.

Ao atualizar os esquemas, refaça esses dois ajustes se o pacote novo ainda precisar deles, e rode
`XsdValidadorTest`.
