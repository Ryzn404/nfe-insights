package com.nfeinsights.sample;

import com.nfeinsights.nfe.AccessKey;
import com.nfeinsights.nfe.TaxAmounts;
import com.nfeinsights.sample.SampleCatalog.Product;
import com.nfeinsights.sample.SampleCatalog.Supplier;
import com.nfeinsights.sample.SampleNfe.IcmsSituation;
import com.nfeinsights.sample.SampleNfe.Item;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * Gera NF-e de compra fictícias e coerentes para a "Oficina Criativa Móveis" (SP): 12 meses até a data final,
 * fornecedores de 10 UFs, impostos calculados item a item em centavos inteiros e totais que fecham com os itens.
 * A mesma semente gera sempre as mesmas notas.
 */
@Component
public class SampleDataGenerator {

    private static final ZoneOffset BRASILIA = ZoneOffset.ofHours(-3);
    private static final int[] MONTH_WEIGHTS = {8, 9, 11, 10, 12, 9, 8, 10, 11, 12, 13, 7};
    private static final int INTERNAL_ICMS = 1800;
    private static final int INTERSTATE_ICMS = 1200;
    private static final int ST_MVA = 4000;
    private static final DateTimeFormatter KEY_YEAR_MONTH = DateTimeFormatter.ofPattern("yyMM");

    /** Os primeiros CNPJs com letras são de julho de 2026; quem tem um começa a vender no mês seguinte. */
    private static final LocalDate FIRST_SALE_WITH_LETTERS = LocalDate.of(2026, 8, 1);

    public List<SampleNfe> generate(long seed, int count, LocalDate endDate) {
        return generate(seed, count, endDate, 1);
    }

    public List<SampleNfe> generate(long seed, int count, LocalDate endDate, int series) {
        Random random = new Random(seed);
        List<Supplier> suppliers = SampleCatalog.SUPPLIERS;
        int[] nextNumber = new int[suppliers.size()];
        for (int i = 0; i < nextNumber.length; i++) {
            nextNumber[i] = 1000 + random.nextInt(50_000);
        }
        int[] supplierWeights = suppliers.stream().mapToInt(Supplier::weight).toArray();
        YearMonth lastMonth = YearMonth.from(endDate);
        YearMonth firstMonth = lastMonth.minusMonths(11);

        List<Draft> drafts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int monthIndex = weightedIndex(random, MONTH_WEIGHTS);
            YearMonth month = firstMonth.plusMonths(monthIndex);
            int lastDay = month.equals(lastMonth) ? Math.max(1, endDate.getDayOfMonth() - 1) : month.lengthOfMonth();
            LocalDate day = month.atDay(1 + random.nextInt(lastDay));
            LocalTime time = LocalTime.of(7 + random.nextInt(12), random.nextInt(60), random.nextInt(60));
            int supplierIndex = weightedIndex(random, supplierWeights);
            if (suppliers.get(supplierIndex).company().hasLettersInCnpj()) {
                day = afterLettersExist(day, endDate);
            }
            drafts.add(new Draft(OffsetDateTime.of(day, time, BRASILIA), monthIndex, supplierIndex, random.nextLong()));
        }
        drafts.sort(Comparator.comparing(Draft::issuedAt));

        List<SampleNfe> notes = new ArrayList<>(count);
        for (Draft draft : drafts) {
            notes.add(build(draft, nextNumber[draft.supplierIndex()]++, series));
        }
        return List.copyOf(notes);
    }

    /**
     * Uma nota sorteada para antes de existir CNPJ com letras vai para depois, com os mesmos itens e valores. Se o
     * período pedido termina antes disso, ela fica onde está.
     */
    private static LocalDate afterLettersExist(LocalDate day, LocalDate endDate) {
        long days = ChronoUnit.DAYS.between(FIRST_SALE_WITH_LETTERS, endDate);
        if (days <= 0 || !day.isBefore(FIRST_SALE_WITH_LETTERS)) {
            return day;
        }
        return FIRST_SALE_WITH_LETTERS.plusDays(Math.floorMod(day.toEpochDay(), days));
    }

    private SampleNfe build(Draft draft, int number, int series) {
        Random random = new Random(draft.seed());
        Supplier supplier = SampleCatalog.SUPPLIERS.get(draft.supplierIndex());
        boolean interstate = !supplier.company().uf().equals(SampleCatalog.RECIPIENT.uf());

        List<Product> products = new ArrayList<>(supplier.products());
        Collections.shuffle(products, random);
        int itemCount = 1 + random.nextInt(products.size());

        List<Item> items = new ArrayList<>();
        TaxAmounts taxes = TaxAmounts.ZERO;
        long totalCents = 0;
        for (int i = 0; i < itemCount; i++) {
            Item item = item(i + 1, products.get(i), supplier, interstate, draft.monthIndex(), random);
            items.add(item);
            taxes = taxes.plus(item.taxes());
            totalCents += item.totalCents() + item.icmsStCents() + item.ipiCents();
        }

        String randomCode = "%08d".formatted(random.nextInt(100_000_000));
        String body = "%02d%s%s55%03d%09d1%s"
                .formatted(
                        supplier.company().ufCode(),
                        draft.issuedAt().format(KEY_YEAR_MONTH),
                        supplier.company().cnpj(),
                        series,
                        number,
                        randomCode);
        String accessKey = body + AccessKey.checkDigit(body);

        return new SampleNfe(
                accessKey,
                randomCode,
                number,
                series,
                draft.issuedAt(),
                supplier.company(),
                supplier.regime().crt,
                SampleCatalog.RECIPIENT,
                List.copyOf(items),
                taxes,
                totalCents,
                supplier.reportsApproximateTaxes());
    }

    /** Preço sobe 0,4% ao mês com variação de ±3%; impostos seguem o regime do fornecedor e a origem. */
    private static Item item(
            int number, Product product, Supplier supplier, boolean interstate, int monthIndex, Random random) {
        int quantity = 1 + random.nextInt(product.maxQuantity());
        long unitPrice = percentOf(product.basePriceCents(), 10_000 + 40 * monthIndex + random.nextInt(601) - 300);
        long total = quantity * unitPrice;
        SampleCatalog.TaxRegime regime = supplier.regime();
        boolean simples = regime == SampleCatalog.TaxRegime.SIMPLES;

        int ipiRate = supplier.industry() && !simples ? product.ipiBasisPoints() : 0;
        long ipi = percentOf(total, ipiRate);

        IcmsSituation situation;
        int icmsRate = 0;
        long icms = 0;
        int mva = 0;
        int stRate = 0;
        long stBase = 0;
        long icmsSt = 0;
        if (simples) {
            situation = IcmsSituation.CSOSN_102;
        } else if (product.substitution() && !interstate && !supplier.industry()) {
            situation = IcmsSituation.CST_60;
        } else {
            icmsRate = interstate ? INTERSTATE_ICMS : INTERNAL_ICMS;
            icms = percentOf(total, icmsRate);
            if (product.substitution()) {
                situation = IcmsSituation.CST_10;
                mva = interstate ? adjustedMargin(ST_MVA, INTERSTATE_ICMS, INTERNAL_ICMS) : ST_MVA;
                stRate = INTERNAL_ICMS;
                stBase = percentOf(total + ipi, 10_000 + mva);
                icmsSt = Math.max(0, percentOf(stBase, stRate) - icms);
            } else {
                situation = IcmsSituation.CST_00;
            }
        }

        return new Item(
                number,
                product,
                cfop(product, supplier, interstate, simples),
                quantity,
                unitPrice,
                total,
                situation,
                icmsRate,
                icms,
                mva,
                stBase,
                stRate,
                icmsSt,
                ipiRate,
                ipi,
                regime.pisBasisPoints,
                percentOf(total, regime.pisBasisPoints),
                regime.cofinsBasisPoints,
                percentOf(total, regime.cofinsBasisPoints),
                supplier.reportsApproximateTaxes() ? percentOf(total, regime.approximateTaxBasisPoints) : 0);
    }

    private static String cfop(Product product, Supplier supplier, boolean interstate, boolean simples) {
        String prefix = interstate ? "6" : "5";
        if (product.substitution() && !simples) {
            return prefix + (supplier.industry() ? "401" : interstate ? "403" : "405");
        }
        return prefix + (supplier.industry() ? "101" : "102");
    }

    /**
     * MVA ajustada das compras interestaduais: [(1 + MVA) x (1 - alíquota interestadual) / (1 - alíquota interna)] - 1.
     * Compensa o ICMS menor na origem, para a mercadoria chegar ao destino com a mesma carga da compra interna.
     *
     * <p>Fórmula do Protocolo ICMS 17/85, cláusula terceira, § 1º, e do Convênio ICMS 52/17.
     */
    private static int adjustedMargin(int margin, int interstateRate, int internalRate) {
        long numerator = (10_000L + margin) * (10_000 - interstateRate);
        long denominator = 10_000 - internalRate;
        return Math.toIntExact((numerator + denominator / 2) / denominator - 10_000);
    }

    /** Percentual em pontos-base com arredondamento meio-para-cima, só com inteiros. */
    static long percentOf(long cents, int basisPoints) {
        return (cents * basisPoints + 5_000) / 10_000;
    }

    private static int weightedIndex(Random random, int[] weights) {
        int total = 0;
        for (int weight : weights) {
            total += weight;
        }
        int pick = random.nextInt(total);
        for (int i = 0; i < weights.length; i++) {
            pick -= weights[i];
            if (pick < 0) {
                return i;
            }
        }
        throw new IllegalStateException("pesos vazios");
    }

    private record Draft(OffsetDateTime issuedAt, int monthIndex, int supplierIndex, long seed) {}
}
