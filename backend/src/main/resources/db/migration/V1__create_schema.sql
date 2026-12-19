-- SQL portável entre H2 (modo PostgreSQL) e PostgreSQL.
-- Dinheiro em centavos (BIGINT). Sequências com passo 50 permitem insert em lote no Hibernate.

CREATE SEQUENCE invoice_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE invoice_item_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE import_file_result_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE invoice (
    id                      BIGINT PRIMARY KEY,
    access_key              VARCHAR(44)  NOT NULL,
    invoice_number          INTEGER      NOT NULL,
    series                  INTEGER      NOT NULL,
    issued_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    issue_date              DATE         NOT NULL,
    issuer_document         VARCHAR(14)  NOT NULL,
    issuer_name             VARCHAR(255) NOT NULL,
    issuer_uf               VARCHAR(2)   NOT NULL,
    recipient_document      VARCHAR(20),
    recipient_name          VARCHAR(255),
    recipient_uf            VARCHAR(2),
    total_cents             BIGINT       NOT NULL,
    icms_cents              BIGINT       NOT NULL,
    icms_st_cents           BIGINT       NOT NULL,
    ipi_cents               BIGINT       NOT NULL,
    pis_cents               BIGINT       NOT NULL,
    cofins_cents            BIGINT       NOT NULL,
    approximate_taxes_cents BIGINT       NOT NULL,
    imported_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_invoice_access_key UNIQUE (access_key)
);

CREATE INDEX idx_invoice_issue_date ON invoice (issue_date);
CREATE INDEX idx_invoice_issuer_document ON invoice (issuer_document);

CREATE TABLE invoice_item (
    id                      BIGINT PRIMARY KEY,
    invoice_id              BIGINT         NOT NULL,
    item_number             INTEGER        NOT NULL,
    product_code            VARCHAR(100)   NOT NULL,
    description             VARCHAR(255)   NOT NULL,
    ncm                     VARCHAR(8)     NOT NULL,
    cfop                    VARCHAR(4)     NOT NULL,
    unit                    VARCHAR(20)    NOT NULL,
    quantity                NUMERIC(19, 4) NOT NULL,
    unit_price              NUMERIC(23, 10) NOT NULL,
    total_cents             BIGINT         NOT NULL,
    icms_cents              BIGINT         NOT NULL,
    icms_st_cents           BIGINT         NOT NULL,
    ipi_cents               BIGINT         NOT NULL,
    pis_cents               BIGINT         NOT NULL,
    cofins_cents            BIGINT         NOT NULL,
    approximate_taxes_cents BIGINT         NOT NULL,
    CONSTRAINT fk_invoice_item_invoice FOREIGN KEY (invoice_id) REFERENCES invoice (id) ON DELETE CASCADE
);

CREATE INDEX idx_invoice_item_invoice ON invoice_item (invoice_id);
CREATE INDEX idx_invoice_item_ncm ON invoice_item (ncm);
CREATE INDEX idx_invoice_item_cfop ON invoice_item (cfop);

CREATE TABLE import_job (
    id              UUID PRIMARY KEY,
    origin          VARCHAR(20)   NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    total_files     INTEGER       NOT NULL,
    processed_files INTEGER       NOT NULL,
    imported_count  INTEGER       NOT NULL,
    duplicate_count INTEGER       NOT NULL,
    invalid_count   INTEGER       NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    started_at      TIMESTAMP WITH TIME ZONE,
    finished_at     TIMESTAMP WITH TIME ZONE,
    failure_message VARCHAR(1000)
);

CREATE TABLE import_file_result (
    id         BIGINT PRIMARY KEY,
    job_id     UUID          NOT NULL,
    file_index INTEGER       NOT NULL,
    file_name  VARCHAR(500)  NOT NULL,
    outcome    VARCHAR(20)   NOT NULL,
    message    VARCHAR(1000),
    access_key VARCHAR(44),
    invoice_id BIGINT,
    CONSTRAINT fk_import_file_result_job FOREIGN KEY (job_id) REFERENCES import_job (id) ON DELETE CASCADE
);

CREATE INDEX idx_import_file_result_job ON import_file_result (job_id, file_index);
