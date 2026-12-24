package com.nfeinsights.dashboard;

import com.nfeinsights.dashboard.DashboardResponse.CfopTotal;
import com.nfeinsights.dashboard.DashboardResponse.MonthlyTotal;
import com.nfeinsights.dashboard.DashboardResponse.NcmTotal;
import com.nfeinsights.dashboard.DashboardResponse.ProductTotal;
import com.nfeinsights.dashboard.DashboardResponse.Summary;
import com.nfeinsights.dashboard.DashboardResponse.SupplierTotal;
import com.nfeinsights.importing.ImportJobRepository;
import com.nfeinsights.invoice.InvoiceFilter;
import com.nfeinsights.invoice.SqlWhere;
import com.nfeinsights.nfe.TaxAmounts;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Leituras analíticas do painel: SQL explícito sobre o filtro compartilhado. */
@Repository
public class DashboardQueries {

    private static final int TOP = 10;
    private static final String ITEMS_FROM = " FROM invoice_item it JOIN invoice i ON i.id = it.invoice_id ";

    private final JdbcClient jdbc;
    private final ImportJobRepository imports;

    DashboardQueries(JdbcClient jdbc, ImportJobRepository imports) {
        this.jdbc = jdbc;
        this.imports = imports;
    }

    /** Todas as consultas veem o mesmo momento do banco: durante uma importação, o total bate com a soma dos meses. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResponse dashboard(InvoiceFilter filter) {
        return new DashboardResponse(
                // Antes dos números: se já não há importação rodando, eles estão completos.
                imports.running().orElse(null),
                summary(filter),
                monthly(filter),
                topSuppliers(filter),
                topProducts(filter),
                topNcm(filter),
                cfops(filter));
    }

    public Summary summary(InvoiceFilter filter) {
        SqlWhere where = filter.where("i");
        return jdbc.sql("SELECT COUNT(*) AS invoice_count, COUNT(DISTINCT i.issuer_document) AS supplier_count,"
                        + " COALESCE(SUM(i.total_cents), 0) AS total, COALESCE(SUM(i.icms_cents), 0) AS icms,"
                        + " COALESCE(SUM(i.icms_st_cents), 0) AS icms_st, COALESCE(SUM(i.ipi_cents), 0) AS ipi,"
                        + " COALESCE(SUM(i.pis_cents), 0) AS pis, COALESCE(SUM(i.cofins_cents), 0) AS cofins,"
                        + " COALESCE(SUM(i.approximate_taxes_cents), 0) AS approx"
                        + " FROM invoice i " + where.clause())
                .params(where.params())
                .query((rs, n) -> {
                    TaxAmounts taxes = new TaxAmounts(
                            rs.getLong("icms"),
                            rs.getLong("icms_st"),
                            rs.getLong("ipi"),
                            rs.getLong("pis"),
                            rs.getLong("cofins"),
                            rs.getLong("approx"));
                    long total = rs.getLong("total");
                    long taxCents = taxes.sumWithoutApproximate();
                    return new Summary(
                            rs.getLong("invoice_count"),
                            rs.getLong("supplier_count"),
                            total,
                            taxes,
                            taxCents,
                            basisPoints(taxCents, total));
                })
                .single();
    }

    /** Percentual em pontos-base, HALF_UP; 0 quando o total é 0. */
    static long basisPoints(long part, long total) {
        if (total == 0) {
            return 0;
        }
        return BigDecimal.valueOf(part)
                .multiply(BigDecimal.valueOf(10_000))
                .divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    List<MonthlyTotal> monthly(InvoiceFilter filter) {
        SqlWhere where = filter.where("i");
        List<MonthlyTotal> found = jdbc.sql(
                        "SELECT EXTRACT(YEAR FROM i.issue_date) AS ref_year, EXTRACT(MONTH FROM i.issue_date) AS ref_month,"
                                + " SUM(i.total_cents) AS total, COUNT(*) AS invoice_count FROM invoice i "
                                + where.clause()
                                + " GROUP BY EXTRACT(YEAR FROM i.issue_date), EXTRACT(MONTH FROM i.issue_date)"
                                + " ORDER BY ref_year, ref_month")
                .params(where.params())
                .query((rs, n) -> new MonthlyTotal(
                        YearMonth.of(rs.getInt("ref_year"), rs.getInt("ref_month"))
                                .toString(),
                        rs.getLong("total"),
                        rs.getLong("invoice_count")))
                .list();
        return fillGaps(found);
    }

    private static List<MonthlyTotal> fillGaps(List<MonthlyTotal> found) {
        if (found.isEmpty()) {
            return found;
        }
        YearMonth last = YearMonth.parse(found.get(found.size() - 1).month());
        List<MonthlyTotal> filled = new ArrayList<>();
        int index = 0;
        for (YearMonth month = YearMonth.parse(found.get(0).month());
                !month.isAfter(last);
                month = month.plusMonths(1)) {
            MonthlyTotal current = found.get(index);
            if (current.month().equals(month.toString())) {
                filled.add(current);
                index++;
            } else {
                filled.add(new MonthlyTotal(month.toString(), 0, 0));
            }
        }
        return filled;
    }

    List<SupplierTotal> topSuppliers(InvoiceFilter filter) {
        SqlWhere where = filter.where("i");
        return jdbc.sql("SELECT i.issuer_document AS document, MIN(i.issuer_name) AS name, MIN(i.issuer_uf) AS uf,"
                        + " SUM(i.total_cents) AS total, COUNT(*) AS invoice_count FROM invoice i "
                        + where.clause()
                        + " GROUP BY i.issuer_document ORDER BY total DESC, document LIMIT " + TOP)
                .params(where.params())
                .query((rs, n) -> new SupplierTotal(
                        rs.getString("document"),
                        rs.getString("name"),
                        rs.getString("uf"),
                        rs.getLong("total"),
                        rs.getLong("invoice_count")))
                .list();
    }

    List<ProductTotal> topProducts(InvoiceFilter filter) {
        SqlWhere where = filter.where("i");
        return jdbc.sql("SELECT it.description AS description, it.ncm AS ncm, SUM(it.total_cents) AS total,"
                        + " COUNT(*) AS item_count" + ITEMS_FROM
                        + where.clause()
                        + " GROUP BY it.description, it.ncm ORDER BY total DESC, description, ncm LIMIT " + TOP)
                .params(where.params())
                .query((rs, n) -> new ProductTotal(
                        rs.getString("description"),
                        rs.getString("ncm"),
                        rs.getLong("total"),
                        rs.getLong("item_count")))
                .list();
    }

    List<NcmTotal> topNcm(InvoiceFilter filter) {
        SqlWhere where = filter.where("i");
        return jdbc.sql("SELECT it.ncm AS ncm, MIN(it.description) AS sample_description,"
                        + " SUM(it.total_cents) AS total, COUNT(*) AS item_count" + ITEMS_FROM
                        + where.clause()
                        + " GROUP BY it.ncm ORDER BY total DESC, ncm LIMIT " + TOP)
                .params(where.params())
                .query((rs, n) -> new NcmTotal(
                        rs.getString("ncm"),
                        rs.getString("sample_description"),
                        rs.getLong("total"),
                        rs.getLong("item_count")))
                .list();
    }

    List<CfopTotal> cfops(InvoiceFilter filter) {
        SqlWhere where = filter.where("i");
        return jdbc.sql("SELECT it.cfop AS cfop, SUM(it.total_cents) AS total, COUNT(*) AS item_count" + ITEMS_FROM
                        + where.clause()
                        + " GROUP BY it.cfop ORDER BY total DESC, cfop")
                .params(where.params())
                .query((rs, n) -> new CfopTotal(
                        rs.getString("cfop"),
                        CfopCatalog.describe(rs.getString("cfop")),
                        rs.getLong("total"),
                        rs.getLong("item_count")))
                .list();
    }

    FilterOptions filterOptions() {
        List<FilterOptions.Supplier> suppliers = jdbc.sql("SELECT issuer_document AS document, MIN(issuer_name) AS name"
                        + " FROM invoice GROUP BY issuer_document ORDER BY name, document")
                .query((rs, n) -> new FilterOptions.Supplier(rs.getString("document"), rs.getString("name")))
                .list();
        List<String> ufs = jdbc.sql("SELECT DISTINCT issuer_uf FROM invoice ORDER BY issuer_uf")
                .query(String.class)
                .list();
        return jdbc.sql("SELECT MIN(issue_date) AS min_date, MAX(issue_date) AS max_date FROM invoice")
                .query((rs, n) -> new FilterOptions(
                        suppliers,
                        ufs,
                        rs.getObject("min_date", LocalDate.class),
                        rs.getObject("max_date", LocalDate.class)))
                .single();
    }
}
