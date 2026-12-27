# NF-e Insights

[![CI](https://github.com/Ryzn404/nfe-insights/actions/workflows/ci.yml/badge.svg)](https://github.com/Ryzn404/nfe-insights/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

[Português](README.md) · **English**

A purchasing dashboard built from Brazilian electronic invoice (NF-e) XML files. Drop a ZIP with hundreds of invoices and see what the company buys, from whom, and how much it pays in taxes.

Java 21 · Spring Boot 4 · virtual threads · Next.js 16 · React 19 · Tailwind CSS 4 · PostgreSQL · Apache POI

> The app's interface is in Portuguese, since its users are Brazilian accountants and small business owners.

## The problem

In Brazil every sale between companies comes with an NF-e, a signed XML document. Accountants and small business owners receive hundreds of purchase invoices a month. The XML has everything (supplier, items, NCM product codes, CFOP operation codes, ICMS, IPI, PIS and COFINS taxes), but nobody opens files one by one. NF-e Insights imports the batch, drops duplicates by access key, explains why each invalid file was rejected, and builds the dashboard.

## Screenshots

| Dashboard | Import with a per-file report |
|---|---|
| ![Dashboard with KPIs, monthly spend and rankings](docs/screenshots/painel.png) | ![Finished import with imported, duplicate and invalid files](docs/screenshots/importacao.png) |

| Invoice list | Invoice detail |
|---|---|
| ![Invoice list with search and pagination](docs/screenshots/notas.png) | ![Invoice detail with its items](docs/screenshots/nota-detalhe.png) |

## Features

- **Import a ZIP or many `.xml` files**: up to 2,000 files or 50 MB at a time. It runs in the background with a progress bar and ends with a file-by-file report: imported, duplicate or invalid, with the reason (for example, an access key whose check digit does not match, or an NFC-e, model 65, sent as if it were an NF-e).
- **Dashboard**: total spend, invoice and supplier counts, taxes and tax burden, monthly spend, top suppliers, products and NCM codes, tax breakdown and CFOP distribution. Period, supplier and state filters live in the URL, so a link can be shared.
- **Invoices**: search by issuer, CNPJ (company tax ID), access key, number or item description, accents optional, plus a detail page with every item.
- **Excel export**: Summary, Invoices and Items sheets that follow the dashboard filters.
- **Sample data**: one button generates 300 fictitious but consistent invoices (16 suppliers in 10 states, two of them with letters in their CNPJ, three tax regimes, ICMS-ST with markup, IPI only for manufacturers). There is also a demo ZIP with repeated and invalid invoices to show the report in action.

## Running it

You need JDK 21 and Node.js 24.15 or newer (on the 22 line, 22.22.2 or newer). No Docker or database install: in development the backend uses a file-based H2 database.

```bash
git clone https://github.com/Ryzn404/nfe-insights.git
cd nfe-insights/backend && ./mvnw spring-boot:run           # API at http://localhost:8080
cd nfe-insights/frontend && npm install && npm run dev      # in another terminal; dashboard at http://localhost:3000
```

On Windows, use `mvnw.cmd` instead of `./mvnw`. Open http://localhost:3000 and click **Carregar dados de exemplo** (load sample data), or download the demo ZIP from the import page.

With Docker, `docker compose up --build` starts PostgreSQL, the backend (`prod` profile) and the frontend.

Tests: `./mvnw verify` in `backend/` (includes the formatting check) and `npm test` in `frontend/`.

## Architecture

```mermaid
flowchart LR
    browser["Browser<br/>Next.js 16 + TanStack Query"]

    subgraph api["Backend · Spring Boot 4 · Java 21"]
        rest["REST controllers<br/>Problem Details (RFC 9457)"]
        job["Import job<br/>virtual threads"]
        parser["NF-e 4.00 parser<br/>DOM without DOCTYPE (XXE)"]
        queries["Dashboard queries<br/>explicit SQL (JdbcClient)"]
        excel["Excel export<br/>Apache POI (SXSSF)"]
    end

    db[("H2 in dev and tests<br/>PostgreSQL in production<br/>Flyway migrations")]

    browser -- "POST /api/imports (multipart)" --> rest
    browser -- "GET /api/imports/{id} every 500 ms" --> rest
    browser -- "GET /api/dashboard, /api/invoices" --> rest
    rest --> job --> parser
    job -- "JPA, one transaction per file" --> db
    rest --> queries --> db
    rest --> excel --> queries
```

An upload becomes a *job*: files are copied to a temporary folder, the API answers `202 Accepted` with the job URL, and processing continues on a virtual thread. The frontend polls the job until it finishes and then shows the report.

## Decisions and trade-offs

- **Money in cents (`long`), percentages in basis points.** No `double` for money. Quantity and unit price stay `BigDecimal` with the scale the layout defines (4 and 10 places) and reach the frontend as strings, so no precision is lost on the way.
- **The access key identifies an invoice.** It has 44 characters with a validated mod-11 check digit. The column is unique in the database, so a duplicate is rejected even across two imports running at the same time: the unique-constraint violation becomes "duplicate" in the report, not an error.
- **CNPJ with letters.** Since July 2026 new CNPJs may contain letters ([IN RFB 2,229/2024, explained by the Receita Federal](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/perguntas-e-respostas/cnpj/cnpj-alfanumerico.pdf), in Portuguese), and the access key carries the CNPJ inside it. Both check digits are computed in one place: each character is worth its ASCII code minus 48, with the usual mod 11, so nothing changes for numeric CNPJs. The rules come from [Nota Técnica Conjunta 2025.001](https://www.nfe.fazenda.gov.br/portal/exibirArquivo.aspx?conteudo=5ZkvIZt10mQ=) and the [official check digit manual](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/documentos-tecnicos/cnpj/manual-dv-cnpj.pdf), whose example is in the tests. The CNPJ check digit is verified on every invoice, as SEFAZ does. Search accepts the CNPJ with or without punctuation, but it does not compare common words with its letters, so "luz" (light) does not return the invoices of some unrelated supplier.
- **One transaction per file.** A broken XML does not take down the other 1,999: any failure while reading or saving a file becomes an "invalid" row in the report, and the batch goes on. Job counters go up with `UPDATE ... SET x = x + 1`, without reading and rewriting the entity.
- **A hardened DOM parser instead of JAXB.** A purchase invoice is a few KB, and DOM keeps the field-by-field mapping explicit, with messages such as "Required field missing: emit/xNome". DOCTYPE is refused (XXE protection), depth is limited to 100 levels and each file is capped at 5 MB. Numbers are checked against the layout before they become a `BigDecimal`, because `1E+100000000` fits in 12 bytes and would tie up the CPU.
- **ZIP files are streamed and distrusted.** A byte limit per entry guards against zip bombs, every file's CRC is checked (Java's `ZipFile` does not do it, and a corrupted amount would reach the dashboard), folders and hidden files are skipped (`__MACOSX/`, `.DS_Store`), and listing stops as soon as it passes the file limit. Accented names are read as code page 850 when the ZIP does not flag UTF-8 (which is what Windows' built-in compressor does in Portuguese).
- **Polling instead of SSE.** Asking for the job every 500 ms is simple, works behind any proxy and recovers on its own if the tab reloads. If the server restarts mid-import, the job is marked as failed instead of "running" forever.
- **JPA to write, SQL to analyze.** Dashboard aggregations are explicit SQL with `JdbcClient` over a single filter shared by the dashboard, the list and the export. The SQL is portable: CI runs the same suite against H2 and PostgreSQL 17.
- **H2 in PostgreSQL mode for dev and tests.** The project runs and tests without Docker. The cost is missing dialect differences locally, which is why CI has a job with a real PostgreSQL.
- **A streamed spreadsheet.** SXSSF keeps only 100 rows in memory and writes straight to the response. Columns have fixed widths because auto-sizing would need fonts installed in the container.
- **Deterministic sample data.** The same seed with the same end date produces the same invoices, with fictitious CNPJs that have valid check digits and taxes consistent with each regime (18% intrastate and 12% interstate ICMS, ST with a 40% markup, adjusted to 50.24% on interstate purchases with the formula from [Protocolo ICMS 17/85](https://www.confaz.fazenda.gov.br/legislacao/protocolos/1985/pt017_85), IPI only for manufacturers outside the Simples Nacional regime).

**Out of scope:** querying SEFAZ (the tax authority), digital signature validation, NFC-e and CT-e documents, login and multiple companies. The dashboard counts every imported invoice as a purchase: it does not separate returns, denied invoices or the company's own sales. Cancellation event XMLs are refused with a notice, and the cancelled invoice stays in the totals.

## Deployment

The project is not deployed anywhere. The API has no login, so anyone with the link can import, export and delete everything: publish it with fictitious data only. This is the suggested path, using free tiers:

1. **Database (Neon or any managed PostgreSQL).** Create a project and note host, database, user and password. The JDBC URL looks like `jdbc:postgresql://<host>/<database>?sslmode=require`. Flyway creates the tables on first start.
2. **Backend (Render or Railway).** Create a service from this repository using `backend/Dockerfile` (root directory `backend`). The image already enables the `prod` profile, and the port comes from the `PORT` variable the platform sets. Configure:
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`, from step 1;
   - `APP_CORS_ALLOWED_ORIGINS`, with the frontend URL (`https://<your-app>.vercel.app`), which you adjust after step 3;
   - a health check on `/actuator/health`.
3. **Frontend (Vercel).** Import the repository, choose `frontend` as the root directory and set `NEXT_PUBLIC_API_URL` to the backend's public URL. The variable is baked into the bundle at build time, so changing the URL needs a new deploy.
4. Go back to the backend, set `APP_CORS_ALLOWED_ORIGINS` to the final Vercel URL and open the dashboard. On a free tier the first request may be slow while the service wakes up.

## Next steps

- **IBS and CBS from the tax reform.** Complementary Law 214/2025 added new groups to the NF-e layout from 2026 on. They are ignored today; the next step is to extract them and show the transition on the dashboard.
- **Progress over SSE** instead of polling, once more than one person watches the same job.
- Login and per-company data, to serve an accounting firm with many clients.

## License

[MIT](LICENSE)
