# NF-e Insights — plano de implementação

> **Para agentes:** use superpowers:executing-plans (ou subagent-driven-development) para executar tarefa por tarefa. Os passos usam checkbox (`- [ ]`).

**Objetivo:** importar centenas de XMLs de NF-e de compra (ZIP ou `.xml`), mostrar um painel de gastos e impostos com filtros, listar notas e exportar para Excel.

**Arquitetura:** monorepo com `backend/` (Spring Boot, API REST JSON) e `frontend/` (Next.js, só cliente da API). A importação cria um *job*, devolve `202 Accepted` e roda numa virtual thread; o frontend acompanha por polling. Escrita com JPA/Hibernate; leituras analíticas e listagens filtradas com SQL explícito (`JdbcClient`) sobre um único filtro compartilhado.

**Stack:** Java 21, Spring Boot 4.2.1 (Maven Wrapper), Spring Data JPA, Flyway, H2 (dev/testes), PostgreSQL (profile `prod`), Apache POI 6, JUnit 5 + AssertJ + MockMvc. Next.js 16 (App Router) + TypeScript + Tailwind 4, TanStack Query, Recharts, Vitest + Testing Library.

**Spec:** `C:\Claude\projetos\portfolio\_planejamento\2026-12-19-portfolio-design.md` (seções "Padrões comuns" e "Projeto 1").

## Restrições globais

- Dinheiro sempre em centavos inteiros: `long` no Java, `number` inteiro no TS; campos terminam em `Cents`. Exceções com casas decimais próprias do layout: quantidade (`BigDecimal`, 4 casas) e valor unitário (`BigDecimal`, até 10 casas), trafegados como string no JSON.
- Percentuais em pontos-base inteiros (`taxBurdenBasisPoints`: 1735 = 17,35%).
- Layout NF-e 4.00; raiz `nfeProc` ou `NFe`; chave de 44 dígitos com DV módulo 11; modelo 55.
- Limites por importação: 2000 arquivos e 50 MB; cada XML até 5 MB (proteção contra zip bomb).
- Identificadores em inglês; interface em pt-BR; README PT-BR + `README.en.md`.
- Nada exige Docker para rodar nem para testar. Sem Testcontainers.
- Dados de exemplo fictícios; CNPJs com DV válido gerados a partir de semente fixa.
- Commits Conventional Commits, um por funcionalidade com testes verdes, terminando em `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Só commitar se `git config user.email` estiver preenchido.
- Portas locais de captura de tela: backend 18080, frontend 13000 (outras sessões usam 8080/3000).

## Foco de revisão

1. Mesma chave duas vezes no mesmo upload, ou em dois uploads simultâneos → a segunda vira `DUPLICATE`, nunca erro 500 de constraint. (Tarefa 4: `importsSameKeyTwiceInOneJobAsDuplicate`; corrida tratada capturando `DataIntegrityViolationException`.)
2. ZIP com lixo (pastas, `__MACOSX/`, PDF da DANFE, ZIP aninhado, entrada > 5 MB) → pastas e ocultos ignorados; o resto vira `INVALID` com motivo; o job termina `COMPLETED`. (Tarefa 4: `zipSkipsFoldersAndMacJunk`, `oversizedEntryIsInvalid`, `nonXmlEntryIsInvalid`.)
3. XML com `DOCTYPE`/entidade externa (XXE) → `INVALID`, nenhum arquivo local lido. (Tarefa 2: `rejectsDoctypeToPreventXxe`.)
4. Nota de fornecedor do Simples (CSOSN), sem IPI, sem ST, sem `vTotTrib`, sem destinatário → importada com zeros, não rejeitada. (Tarefa 2: `parsesSimplesNacionalWithoutOptionalTaxes`.)
5. Filtro sem resultado (banco vazio, fornecedor sem notas no período) → painel com zeros e listas vazias, sem divisão por zero na carga tributária. (Tarefa 7: `emptyFilterReturnsZerosWithoutDividingByZero`.)

---

### Tarefa 0: esqueleto do monorepo

**Arquivos:** `.gitignore`, `.gitattributes`, `LICENSE` (MIT), `backend/` (start.spring.io: web, data-jpa, flyway, h2, postgresql, validation, actuator; Java 21; group `com.nfeinsights`, artifact `nfe-insights`), `frontend/` (`create-next-app`: TS, Tailwind, ESLint, App Router, `src/`, alias `@/*`).

- [ ] Gerar backend, conferir `./mvnw -q test` verde com o teste de contexto.
- [ ] Gerar frontend, conferir `npm run build` verde.
- [ ] Commit `chore: scaffold backend (Spring Boot 4.2) e frontend (Next.js 16)`.

### Tarefa 1: chave de acesso e dinheiro

**Arquivos:** `backend/src/main/java/com/nfeinsights/nfe/{AccessKey,Money,InvalidNfeException}.java`; testes `AccessKeyTest`, `MoneyTest`.

**Produz:**
- `AccessKey.parse(String raw): AccessKey` — aceita prefixo `NFe`; lança `InvalidNfeException` com mensagem pt-BR. `AccessKey.checkDigit(String first43): int`. `String value()`, `String model()` (posições 21–22).
- `Money.toCents(String decimal): long` — `setScale(2, UNNECESSARY)`; lança `NumberFormatException`/`ArithmeticException` (o parser converte em `InvalidNfeException`).
- `InvalidNfeException extends RuntimeException`.

- [ ] Testes: `checkDigitFollowsModulo11` (corpo `3526031234567800019055001000000123100000001` → DV calculado; casos de resto 0 e 1 → 0); `acceptsNFePrefix`; `rejectsWrongLength` (mensagem contém "44 dígitos"); `rejectsWrongCheckDigit` (mensagem contém "dígito verificador"); `toCentsHandlesScales` (`"10"`→1000, `"10.5"`→1050, `"1234.56"`→123456, `"0.10"`→10); `toCentsRejectsThreeDecimals` (`"1.234"` lança).
- [ ] Ver falhar, implementar, ver passar.

### Tarefa 2: parser NF-e 4.00

**Arquivos:** `nfe/{NfeParser,SecureXml,ParsedInvoice,ParsedItem,Party,TaxAmounts}.java`; teste `NfeParserTest`; fixtures `src/test/resources/nfe/{nfeproc-lucro-real.xml,nfe-sem-proc-simples.xml}`.

**Produz:**
- `record TaxAmounts(long icmsCents, long icmsStCents, long ipiCents, long pisCents, long cofinsCents, long approximateTaxesCents)` — `@Embeddable`; `long sumWithoutApproximate()`; `static TaxAmounts ZERO`.
- `record Party(String document, String name, String uf)` (CNPJ ou CPF).
- `record ParsedItem(int number, String productCode, String description, String ncm, String cfop, String unit, BigDecimal quantity, BigDecimal unitPrice, long totalCents, TaxAmounts taxes)`.
- `record ParsedInvoice(String accessKey, int number, int series, OffsetDateTime issuedAt, LocalDate issueDate, Party issuer, Party recipient /*nullable*/, long totalCents, TaxAmounts taxes, List<ParsedItem> items)`.
- `NfeParser.parse(InputStream xml): ParsedInvoice` — DOM namespace-aware com `disallow-doctype-decl`, navegação por nome local. Totais de `total/ICMSTot` (`vNF`, `vICMS`, `vST`, `vIPI`, `vPIS`, `vCOFINS`, `vTotTrib`); por item: `vICMS`/`vICMSST` de qualquer filho de `ICMS`, `IPI/IPITrib/vIPI`, `vPIS`/`vCOFINS` de qualquer filho de `PIS`/`COFINS`, `imposto/vTotTrib`. Ausente = 0. `issueDate` = data local do `dhEmi` no fuso do próprio XML.

- [ ] Testes: `parsesNfeProcWithItemsAndTaxes` (valores exatos da fixture lucro real, 3 itens, um com ST e IPI); `parsesBareNFeRoot`; `parsesSimplesNacionalWithoutOptionalTaxes`; `issueDateUsesOffsetFromXml` (`2026-03-31T23:30:00-03:00` → `2026-03-31`); `rejectsUnknownRoot` ("cteProc"); `rejectsLayoutOtherThan400`; `rejectsModel65`; `rejectsInvalidAccessKey`; `rejectsMalformedXml`; `rejectsMissingRequiredField` (mensagem cita o campo); `rejectsDoctypeToPreventXxe`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(nfe): parser NF-e 4.00 com validação da chave de acesso`.

### Tarefa 3: esquema e persistência

**Arquivos:** `resources/db/migration/V1__create_schema.sql`; `invoice/{Invoice,InvoiceItem,InvoiceRepository}.java`; `application.yml`, `application-prod.yml`, `src/test/resources/application-test.yml`; testes `InvoiceRepositoryTest`, `support/DatabaseCleaner.java`.

Tabelas: `invoice` (chave `access_key` única, `issue_date` indexada, `issuer_document` indexado), `invoice_item` (FK com `ON DELETE CASCADE`, índices em `ncm` e `cfop`), `import_job` (id UUID, contadores), `import_file_result`. IDs por sequência `INCREMENT BY 50` (batch insert). H2 com `MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE`; testes em memória, dev em arquivo `./data/`.

**Produz:** `Invoice.from(ParsedInvoice, Instant importedAt): Invoice`; `InvoiceRepository.existsByAccessKey(String): boolean`; `findWithItemsById(Long): Optional<Invoice>` (`@EntityGraph`). `DatabaseCleaner.clean()` apaga todas as tabelas (funciona em H2 e PostgreSQL).

- [ ] Testes: `savesInvoiceWithItemsAndFindsByKey`; `duplicateAccessKeyViolatesUniqueConstraint`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(invoice): esquema Flyway e entidades JPA`.

### Tarefa 4: pipeline de importação

**Arquivos:** `importing/{ImportJob,ImportStatus,ImportOrigin,ImportFileResult,FileOutcome,ImportJobRepository,ImportFileResultRepository,ImportFile,ImportSource,ZipImportSource,FileImportSource,InMemoryImportSource,CompositeImportSource,InvalidFileException,FileImporter,ImportProcessor,ImportProperties}.java`; testes `ZipImportSourceTest`, `ImportProcessorTest`.

**Produz:**
- `interface ImportSource extends Closeable { int size(); Iterator<ImportFile> iterator(); }`; `record ImportFile(String name, ContentReader content)`; `ContentReader.read(): byte[]` lança `InvalidFileException` (não é `.xml`, maior que o limite).
- `ZipImportSource.open(Path zip, String displayName, long maxEntryBytes)` — ignora pastas, `__MACOSX/` e arquivos ocultos; leitura limitada a `maxEntryBytes + 1`.
- `ImportProcessor.process(UUID jobId, ImportSource source): void` — síncrono, um arquivo por vez, cada um na própria transação (`FileImporter`), contadores atualizados por `UPDATE ... SET x = x + 1`; job `RUNNING` → `COMPLETED` (ou `FAILED` com mensagem se algo inesperado escapar).
- `ImportProperties` (`app.import.max-files=2000`, `max-file-bytes=5MB`).

- [ ] Testes: `zipSkipsFoldersAndMacJunk`; `oversizedEntryIsInvalid`; `nonXmlEntryIsInvalid`; `importsValidAndReportsInvalidWithReason`; `importsSameKeyTwiceInOneJobAsDuplicate`; `keyImportedInPreviousJobIsDuplicate`; `progressCountersMatchResults`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(import): pipeline de importação com relatório por arquivo`.

### Tarefa 5: API de importação assíncrona

**Arquivos:** `importing/{ImportService,ImportController,ImportLimitExceededException}.java`, `common/{ApiExceptionHandler}.java`, `config/AppConfig.java` (Clock, CORS `app.cors.allowed-origins`); teste `ImportControllerTest`.

**Produz:** `POST /api/imports` (multipart `files`, 1..n `.zip`/`.xml`) → `202` + `Location` + `ImportJobResponse(id, status, origin, totalFiles, processedFiles, importedCount, duplicateCount, invalidCount, createdAt, finishedAt, failureMessage)`; `GET /api/imports/{id}`; `GET /api/imports/{id}/files` → `List<ImportFileResponse(fileName, outcome, message, accessKey, invoiceId)>`. Uploads copiados para pasta temporária antes de responder; processamento no `applicationTaskExecutor` com `spring.threads.virtual.enabled=true`. Erros em Problem Details (RFC 9457), pt-BR: sem arquivo → 400; > 2000 arquivos → 400; > 50 MB → 413; job inexistente → 404.

- [ ] Testes (MockMvc + Awaitility): `uploadReturns202AndJobCompletes`; `zipUploadReportsEachEntry`; `rejectsEmptyUpload`; `rejectsMoreThanMaxFiles` (limite reduzido via propriedade no teste); `unknownJobIs404`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(import): API assíncrona com virtual threads e polling`.

### Tarefa 6: dados de exemplo

**Arquivos:** `sample/{Cnpj,SampleCatalog,SampleNfe,SampleDataGenerator,NfeXmlWriter,DemoZipBuilder,SampleController}.java`; testes `CnpjTest`, `SampleDataGeneratorTest`, `SampleControllerTest`.

**Produz:**
- `Cnpj.withCheckDigits(String base12): String`, `Cnpj.isValid(String): boolean`.
- `SampleDataGenerator.generate(long seed, int count, LocalDate endDate): List<SampleNfe>` — ~15 fornecedores fictícios em 10 UFs, destinatário fictício em SP, 12 meses até `endDate`, 1–8 itens, CFOP 5102/6102/5101/6101/5405, ICMS 18% interno e 12% interestadual, IPI só para indústria, PIS/COFINS por regime (real 1,65/7,6; presumido 0,65/3; Simples sem destaque), `vNF = vProd + vST + vIPI`.
- `NfeXmlWriter.write(SampleNfe): byte[]` — `nfeProc` 4.00, `tpAmb=2`, sem assinatura.
- `POST /api/imports/sample` → job com 300 notas (semente 42, data de hoje via `Clock`); `GET /api/samples/demo.zip` → ZIP com 40 notas novas (semente 7, série 2), 2 repetidas em outra pasta e 3 inválidas (DV errado, XML malformado, modelo 65).

- [ ] Testes: `generatedCnpjsAreValid`; `knownCnpjValidates` (`11.222.333/0001-81`); `generationIsDeterministic`; `everyGeneratedXmlParsesBackWithSameTotals` (soma dos itens = totais; chave válida); `sampleImportCreatesJob`; `demoZipHasNewDuplicateAndInvalidFiles`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(sample): gerador de NF-e fictícias e ZIP de demonstração`.

### Tarefa 7: filtros e painel

**Arquivos:** `invoice/{InvoiceFilter,SqlWhere}.java`, `dashboard/{DashboardQueries,DashboardController,DashboardResponse,FilterOptions,CfopCatalog}.java`; testes `InvoiceFilterTest`, `DashboardQueriesTest`, `DashboardControllerTest`, `support/TestInvoices.java`.

**Produz:**
- `record InvoiceFilter(LocalDate from, LocalDate to, String issuerDocument, String uf, String query)`; `SqlWhere where(String alias)` → texto `WHERE ...` + `Map<String,Object>`; busca com `LIKE ... ESCAPE '\'` (curingas do usuário escapados) em razão social, CNPJ, chave, número e descrição de item (`EXISTS`).
- `GET /api/dashboard?from&to&issuer&uf` → `DashboardResponse(summary(invoiceCount, supplierCount, totalCents, taxes: TaxAmounts, taxCents, taxBurdenBasisPoints), monthly[(month "YYYY-MM", totalCents, invoiceCount)] com meses vazios preenchidos, topSuppliers[10](document, name, uf, totalCents, invoiceCount), topProducts[10](description, ncm, totalCents, quantityItems), topNcm[10](ncm, sampleDescription, totalCents, itemCount), cfops[(cfop, description, totalCents, itemCount)])`.
- Carga tributária = (ICMS + ST + IPI + PIS + COFINS) / vNF, em pontos-base, arredondada HALF_UP; `vTotTrib` mostrado à parte.
- `GET /api/filters` → `FilterOptions(suppliers[(document, name)], ufs[], minDate, maxDate)`.

- [ ] Testes: `whereCombinesAllFilters`; `escapesLikeWildcards`; `summarySumsTotalsAndTaxBurden` (3 notas conhecidas → valores exatos); `monthlyFillsGaps`; `topSuppliersOrderedByTotal`; `cfopDistributionUsesItemTotals`; `filtersBySupplierUfAndPeriod`; `emptyFilterReturnsZerosWithoutDividingByZero`; `dashboardEndpointReturnsJson`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(dashboard): agregações com filtros por período, fornecedor e UF`.

### Tarefa 8: lista e detalhe de notas

**Arquivos:** `invoice/{InvoiceQueries,InvoiceController,InvoiceSummary,InvoiceDetail}.java`, `common/PageResponse.java`; teste `InvoiceControllerTest`.

**Produz:** `GET /api/invoices?q&from&to&issuer&uf&page&size` → `PageResponse<InvoiceSummary(id, accessKey, number, series, issueDate, issuerDocument, issuerName, issuerUf, itemCount, totalCents)>` ordenado por emissão desc, `size` máx. 100; `GET /api/invoices/{id}` → `InvoiceDetail` com itens (quantidade e valor unitário como string); `DELETE /api/invoices` → apaga tudo (botão de demonstração com confirmação).

- [ ] Testes: `listsPagedNewestFirst`; `searchMatchesItemDescription`; `searchMatchesAccessKeyFragment`; `detailIncludesItemsWithDecimalStrings`; `unknownInvoiceIs404`; `deleteAllEmptiesDatabase`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(invoice): lista com busca e detalhe com itens`.

### Tarefa 9: exportação Excel

**Arquivos:** `export/{ExcelExporter,ExportController}.java`; teste `ExcelExporterTest`.

**Produz:** `GET /api/export.xlsx?q&from&to&issuer&uf` (mesmo filtro da lista) → `SXSSFWorkbook` com abas `Notas`, `Itens`, `Resumo`; células monetárias numéricas com formato `R$ #,##0.00` (centavos só viram `double` na célula); `Content-Disposition: attachment; filename="nfe-insights-AAAA-MM-DD.xlsx"`.

- [ ] Testes: `workbookHasThreeSheetsWithHeaders`; `rowsRespectFilter`; `summaryMatchesDashboardTotals`; `endpointSendsXlsxAttachment`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(export): exportação para Excel com abas Notas, Itens e Resumo`.

### Tarefa 10: base do frontend

**Arquivos:** `frontend/src/lib/{types,format,filters,api}.ts` + testes; `src/app/{layout,providers}.tsx`; `src/components/{AppHeader,ui/*}.tsx`; `vitest.config.ts`.

**Produz:** `formatCents(cents: number): string` (via `Intl.NumberFormat('pt-BR', BRL)` recebendo string decimal, sem ponto flutuante); `formatBasisPoints(bp: number): string`; `formatIsoDate("2026-03-15") → "15/03/2026"` sem `new Date` (evita voltar um dia em UTC−3); `formatDocument` (CNPJ/CPF com máscara); `formatAccessKey` (grupos de 4). `filtersFromSearchParams(URLSearchParams): Filters`, `filtersToQuery(Filters): string`. `api.get<T>(path, params)`, erros Problem Details viram `ApiError(message)`. `NEXT_PUBLIC_API_URL` (padrão `http://localhost:8080`).

- [ ] Testes: `formatCents` (0, 5, 123456789, negativo), `formatBasisPoints(1735) === "17,35%"`, `formatIsoDate`, máscaras, ida e volta dos filtros na URL, `ApiError` com `detail`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(frontend): base com formatação em centavos, filtros na URL e cliente da API`.

### Tarefa 11: tela de importação

**Arquivos:** `src/lib/upload.ts` (+ teste), `src/components/import/{DropZone,ImportProgress,ImportReport}.tsx` (+ testes), `src/app/importar/page.tsx`.

**Produz:** `validateSelection(files): {ok:true} | {ok:false, message}` (só `.xml`/`.zip`, ≤ 2000 arquivos, ≤ 50 MB); `uploadFiles(files, onProgress): Promise<ImportJob>` via XHR (progresso de envio); polling do job a cada 500 ms até `COMPLETED`/`FAILED`; job na URL (`/importar?job=<id>`), relatório com abas Todas/Importadas/Duplicadas/Inválidas; botões "Carregar dados de exemplo", "Baixar ZIP de demonstração", "Apagar todos os dados" (com confirmação).

- [ ] Testes: `validateSelection` (extensão, quantidade, tamanho); `ImportReport` filtra por situação e mostra motivo; `ImportProgress` anuncia progresso em `aria-live`.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(frontend): importação com arrastar e soltar, progresso e relatório`.

### Tarefa 12: painel

**Arquivos:** `src/components/dashboard/{FilterBar,KpiCards,MonthlyChart,RankingList,TaxBreakdown,CfopChart,EmptyState}.tsx` (+ testes de `FilterBar`, `KpiCards`, `RankingList`), `src/app/page.tsx`.

**Produz:** filtros (De/Até, fornecedor, UF, limpar) sincronizados com a URL; KPIs; gráfico de barras mensal; rankings fornecedores/produtos (abas Produto/NCM); impostos; CFOP em barras horizontais; botão "Exportar Excel" com os filtros atuais; estado vazio com atalhos para importar ou carregar exemplo.

- [ ] Testes: `FilterBar` altera a URL; `KpiCards` formata centavos e pontos-base; `RankingList` ordena e mostra barra proporcional.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(frontend): painel com KPIs, gráficos e filtros`.

### Tarefa 13: telas de notas

**Arquivos:** `src/app/notas/page.tsx`, `src/app/notas/[id]/page.tsx`, `src/components/invoices/{InvoiceTable,Pagination,InvoiceItemsTable}.tsx` (+ teste de `InvoiceTable`/`Pagination`).

- [ ] Testes: tabela mostra valores formatados e link para o detalhe; paginação desabilita "Anterior" na primeira página.
- [ ] Ver falhar, implementar, ver passar. Commit `feat(frontend): lista de notas com busca e detalhe com itens`.

### Tarefa 14: CI e Docker opcional

**Arquivos:** `.github/workflows/ci.yml` (jobs: backend H2 `./mvnw -B verify`; backend PostgreSQL 17 como service, mesma suíte via `SPRING_DATASOURCE_*`; frontend `npm ci`, lint, typecheck, test, build; build das imagens Docker), `backend/Dockerfile`, `frontend/Dockerfile`, `docker-compose.yml` (postgres + backend `prod` + frontend).

- [ ] Rodar localmente tudo que o CI roda (exceto PostgreSQL e Docker). Commit `ci: GitHub Actions com H2, PostgreSQL e frontend` e `chore: Dockerfiles e docker-compose opcionais`.

### Tarefa 15: README e prints

**Arquivos:** `README.md` (PT-BR), `README.en.md`, `docs/screenshots/*.png`.

Conteúdo: problema, prints (painel, importação com relatório, lista, detalhe), como rodar em 3 comandos, diagrama Mermaid, decisões e trade-offs, deploy passo a passo (Render/Railway + Neon/Postgres para o backend, Vercel para o frontend), próximos passos (IBS/CBS da reforma, CNPJ alfanumérico, SSE).

- [ ] Subir backend (18080) e frontend (13000), conferir no navegador embutido, gerar PNGs, escrever READMEs. Commit `docs: README em PT-BR e EN com prints`.

### Tarefa 16: publicação

- [ ] Se `gh auth status` estiver logado: `gh repo create nfe-insights --public --source . --remote origin --description "..."`, topics, push, acompanhar o CI até verde.
