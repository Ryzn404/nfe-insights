# NF-e Insights

[![CI](https://github.com/Ryzn404/nfe-insights/actions/workflows/ci.yml/badge.svg)](https://github.com/Ryzn404/nfe-insights/actions/workflows/ci.yml)
[![Licença: MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-blue.svg)](LICENSE)

**Português** · [English](README.en.md)

Painel de compras a partir dos XMLs de NF-e. Você arrasta um ZIP com centenas de notas e vê com o que a empresa gasta, com quem e quanto paga de imposto.

Java 21 · Spring Boot 4 · virtual threads · Next.js 16 · React 19 · Tailwind CSS 4 · PostgreSQL · Apache POI

## O problema

Contador e dono de pequena empresa recebem centenas de XMLs de NF-e de compra por mês. O XML tem tudo (fornecedor, itens, NCM, CFOP, ICMS, IPI, PIS, COFINS), mas ninguém abre arquivo por arquivo. O NF-e Insights importa o lote, descarta duplicatas pela chave de acesso, explica por que cada arquivo inválido foi recusado e monta o painel.

## Prints

| Painel | Importação com relatório por arquivo |
|---|---|
| ![Painel com KPIs, gasto mensal e rankings](docs/screenshots/painel.png) | ![Importação concluída com notas importadas, duplicadas e inválidas](docs/screenshots/importacao.png) |

| Lista de notas | Detalhe da nota |
|---|---|
| ![Lista de notas com busca e paginação](docs/screenshots/notas.png) | ![Detalhe da nota com os itens](docs/screenshots/nota-detalhe.png) |

## O que faz

- **Importação de ZIP ou de vários `.xml`**: até 2000 arquivos ou 50 MB por vez. Roda em segundo plano, com barra de progresso e, no fim, um relatório arquivo a arquivo: importada, duplicada ou inválida, com o motivo ("Chave de acesso inválida: dígito verificador não confere", "Modelo 65 não suportado: apenas NF-e (modelo 55)"...).
- **Painel**: total comprado, número de notas e de fornecedores, impostos e carga tributária, gasto por mês, maiores fornecedores, produtos e NCMs, composição dos impostos e distribuição por CFOP. Filtros por período, fornecedor e UF ficam na URL, então dá para compartilhar o link.
- **Notas**: busca por emitente, CNPJ, chave, número ou descrição de item, sem depender de acento, e detalhe com todos os itens.
- **Exportação para Excel**: abas Resumo, Notas e Itens, respeitando os filtros do painel.
- **Dados de exemplo**: um botão gera 300 NF-e fictícias e coerentes (16 fornecedores em 10 UFs, dois deles com letras no CNPJ, Simples Nacional, Lucro Presumido e Lucro Real, ICMS-ST com MVA, IPI só na indústria). Há também um ZIP de demonstração com notas repetidas e inválidas para ver o relatório funcionando.

## Como rodar

Precisa de JDK 21 e Node.js 24.15 ou mais novo (na linha 22, a partir do 22.22.2). Não precisa de Docker nem de banco instalado: no desenvolvimento o backend usa H2 em arquivo.

```bash
git clone https://github.com/Ryzn404/nfe-insights.git
cd nfe-insights/backend && ./mvnw spring-boot:run           # API em http://localhost:8080
cd nfe-insights/frontend && npm install && npm run dev      # em outro terminal; painel em http://localhost:3000
```

No Windows, use `mvnw.cmd` no lugar de `./mvnw`. Abra http://localhost:3000 e clique em **Carregar dados de exemplo**, ou baixe o ZIP de demonstração na tela de importação.

Com Docker, `docker compose up --build` sobe PostgreSQL, backend (profile `prod`) e frontend.

Testes: `./mvnw verify` em `backend/` (inclui a checagem de formatação) e `npm test` em `frontend/`.

## Arquitetura

```mermaid
flowchart LR
    browser["Navegador<br/>Next.js 16 + TanStack Query"]

    subgraph api["Backend · Spring Boot 4 · Java 21"]
        rest["Controllers REST<br/>Problem Details (RFC 9457)"]
        job["Job de importação<br/>virtual threads"]
        parser["Parser NF-e 4.00<br/>DOM sem DOCTYPE (XXE)"]
        queries["Consultas do painel<br/>SQL explícito (JdbcClient)"]
        excel["Exportação Excel<br/>Apache POI (SXSSF)"]
    end

    db[("H2 no dev e nos testes<br/>PostgreSQL em produção<br/>migrações Flyway")]

    browser -- "POST /api/imports (multipart)" --> rest
    browser -- "GET /api/imports/{id} a cada 500 ms" --> rest
    browser -- "GET /api/dashboard, /api/invoices" --> rest
    rest --> job --> parser
    job -- "JPA, uma transação por arquivo" --> db
    rest --> queries --> db
    rest --> excel --> queries
```

Um upload vira um *job*: os arquivos vão para uma pasta temporária, a API responde `202 Accepted` com a URL do job e o processamento segue numa virtual thread. O frontend consulta o progresso até o job terminar e então mostra o relatório.

## Decisões e trade-offs

- **Dinheiro em centavos (`long`), percentuais em pontos-base.** Nada de `double` em valor monetário. Quantidade e valor unitário ficam em `BigDecimal` com as casas do layout (4 e 10) e chegam ao frontend como texto, para não perder precisão no caminho.
- **A chave de acesso identifica a nota.** São 44 posições com DV módulo 11 validado. A coluna é única no banco, então duplicata é recusada até entre duas importações rodando ao mesmo tempo: a violação de unicidade vira "duplicada" no relatório, não erro.
- **CNPJ com letras.** Desde julho de 2026 os CNPJs novos podem ter letras ([IN RFB 2.229/2024, explicada pela Receita](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/perguntas-e-respostas/cnpj/cnpj-alfanumerico.pdf)), e a chave de acesso leva o CNPJ dentro. O dígito verificador das duas é calculado no mesmo lugar: cada caractere vale o código ASCII menos 48, com o módulo 11 de sempre, então nada muda para quem só tem números. As regras são as da [Nota Técnica Conjunta 2025.001](https://www.nfe.fazenda.gov.br/portal/exibirArquivo.aspx?conteudo=5ZkvIZt10mQ=) e do [manual de cálculo da Receita](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/documentos-tecnicos/cnpj/manual-dv-cnpj.pdf), e o exemplo do manual está nos testes. O dígito do CNPJ é conferido em toda nota, como a SEFAZ faz. A busca aceita o CNPJ com ou sem pontuação, mas não compara palavras comuns com as letras dele, para "luz" não trazer as notas de um fornecedor qualquer.
- **Apagar tudo e importar, um de cada vez.** Com uma importação em andamento, apagar é recusado; uma importação pedida enquanto os dados são apagados espera, para as notas dela não sumirem depois de o relatório as contar. É uma trava em memória, suficiente para uma instância do servidor.
- **Uma transação por arquivo.** Um XML quebrado não derruba os outros 1999: qualquer falha ao ler ou gravar um arquivo vira uma linha "inválida" no relatório, e o lote continua. Os contadores do job sobem com `UPDATE ... SET x = x + 1`, sem ler e regravar a entidade.
- **Parser DOM endurecido em vez de JAXB.** Uma NF-e de compra tem poucos KB, e o DOM deixa o mapeamento campo a campo explícito, com mensagens como "Campo obrigatório ausente: emit/xNome". DOCTYPE é recusado (proteção contra XXE), a profundidade é limitada a 100 níveis e cada arquivo tem limite de 5 MB. Os números são conferidos contra o layout antes de virar `BigDecimal`, porque um `1E+100000000` cabe em 12 bytes e prenderia a CPU.
- **ZIP lido em streaming e com desconfiança.** Limite de bytes por entrada contra zip bomb, CRC conferido em cada arquivo (o `ZipFile` do Java não confere, e um valor corrompido entraria no painel), pastas e arquivos ocultos ignorados (`__MACOSX/`, `.DS_Store`), e a listagem para assim que passa do limite de arquivos. Nomes com acento são lidos na página de código 850 quando o ZIP não marca UTF-8 (caso do compactador do Windows em português).
- **Polling em vez de SSE.** Consultar o job a cada 500 ms é simples, funciona atrás de qualquer proxy e se recupera sozinho se a aba recarregar. Se o servidor reiniciar no meio, o job fica marcado como falho, em vez de "rodando" para sempre.
- **JPA para gravar, SQL para analisar.** As agregações do painel são SQL explícito com `JdbcClient` sobre um único filtro compartilhado pelo painel, pela lista e pela exportação. O SQL é portável: o CI roda a mesma suíte em H2 e em PostgreSQL 17. As consultas do painel, e as três abas da planilha, veem o mesmo momento do banco (`REPEATABLE READ`): durante uma importação, o total continua batendo com a soma dos meses.
- **H2 no modo PostgreSQL no dev e nos testes.** O projeto roda e testa sem Docker. O preço é não pegar diferença de dialeto localmente, e por isso o CI tem o job com PostgreSQL de verdade.
- **Planilha em streaming.** O SXSSF mantém só 100 linhas em memória e escreve direto na resposta. As colunas têm largura fixa porque o ajuste automático exigiria fontes instaladas no container.
- **Dados de exemplo determinísticos.** A mesma semente com a mesma data final gera as mesmas notas, com CNPJs fictícios de DV válido e impostos coerentes com o regime (ICMS de 18% interno e 12% interestadual, ST com MVA de 40%, ajustada para 50,24% nas compras interestaduais pela fórmula do [Protocolo ICMS 17/85](https://www.confaz.fazenda.gov.br/legislacao/protocolos/1985/pt017_85), IPI só para indústria fora do Simples).

**Fora do escopo:** consulta à SEFAZ, validação da assinatura digital, NFC-e e CT-e, login e várias empresas. O painel conta como compra toda nota importada: não separa devoluções, notas denegadas nem notas de saída da própria empresa. O XML de evento de cancelamento é recusado com aviso, e a nota cancelada continua nos totais.

## Deploy

O repositório não está publicado em nenhum serviço. A API não tem login, então quem tiver o link pode importar, exportar e apagar tudo: publique só com dados fictícios. Este é o caminho sugerido, com planos gratuitos:

1. **Banco (Neon ou outro PostgreSQL gerenciado).** Crie um projeto e anote host, banco, usuário e senha. A URL JDBC fica assim: `jdbc:postgresql://<host>/<banco>?sslmode=require`. As tabelas são criadas pelo Flyway na primeira subida.
2. **Backend (Render ou Railway).** Crie um serviço a partir deste repositório usando `backend/Dockerfile` (diretório raiz `backend`). A imagem já liga o profile `prod`, e a porta vem da variável `PORT` que a plataforma define. Configure:
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`, com os dados do passo 1;
   - `APP_CORS_ALLOWED_ORIGINS`, com a URL do frontend (`https://<seu-app>.vercel.app`), que você ajusta depois do passo 3;
   - health check em `/actuator/health`.
3. **Frontend (Vercel).** Importe o repositório, escolha `frontend` como diretório raiz e defina `NEXT_PUBLIC_API_URL` com a URL pública do backend. A variável entra no bundle no build, então trocar a URL exige um novo deploy.
4. Volte ao backend, ajuste `APP_CORS_ALLOWED_ORIGINS` com a URL final da Vercel e abra o painel. Em plano gratuito a primeira requisição pode demorar enquanto o serviço acorda.

## Próximos passos

- **IBS e CBS da reforma tributária.** A LC 214/2025 trouxe grupos novos ao layout da NF-e a partir de 2026. Hoje eles são ignorados; o próximo passo é extraí-los e mostrar a transição no painel.
- **Progresso por SSE**, no lugar do polling, quando houver mais de uma pessoa acompanhando o mesmo job.
- Login e separação por empresa, para atender um escritório de contabilidade com vários clientes.

## Licença

[MIT](LICENSE)
