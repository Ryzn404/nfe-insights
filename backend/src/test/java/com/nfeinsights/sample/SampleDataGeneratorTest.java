package com.nfeinsights.sample;

import static org.assertj.core.api.Assertions.assertThat;

import com.nfeinsights.nfe.AccessKey;
import com.nfeinsights.nfe.Cnpj;
import com.nfeinsights.nfe.NfeParser;
import com.nfeinsights.nfe.ParsedInvoice;
import com.nfeinsights.nfe.ParsedItem;
import com.nfeinsights.nfe.TaxAmounts;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SampleDataGeneratorTest {

    private static final LocalDate END = LocalDate.of(2026, 12, 19);

    private final SampleDataGenerator generator = new SampleDataGenerator();
    private final NfeXmlWriter writer = new NfeXmlWriter();
    private final NfeParser parser = new NfeParser();

    @Test
    void generationIsDeterministic() {
        List<SampleNfe> first = generator.generate(42, 50, END);
        List<SampleNfe> second = generator.generate(42, 50, END);

        assertThat(first)
                .extracting(SampleNfe::accessKey)
                .containsExactlyElementsOf(
                        second.stream().map(SampleNfe::accessKey).toList());
        assertThat(writer.write(first.get(7))).isEqualTo(writer.write(second.get(7)));
    }

    @Test
    void generatesRequestedCountWithUniqueKeysInsideThePeriod() {
        List<SampleNfe> notes = generator.generate(42, 300, END);

        assertThat(notes).hasSize(300);
        Set<String> keys = new HashSet<>();
        notes.forEach(note -> keys.add(note.accessKey()));
        assertThat(keys).hasSize(300);
        assertThat(notes).allSatisfy(note -> {
            assertThat(note.issuedAt().toLocalDate()).isBetween(LocalDate.of(2026, 1, 1), END);
            assertThat(Cnpj.isValid(note.issuer().cnpj())).isTrue();
            assertThat(Cnpj.isValid(note.recipient().cnpj())).isTrue();
        });
        assertThat(notes.stream().map(note -> note.issuer().uf()).distinct().count())
                .isGreaterThanOrEqualTo(8);
    }

    /** Uma empresa nova, com o CNPJ do exemplo da Receita, e uma filial nova de empresa antiga. */
    @Test
    void suppliersWithLettersInTheCnpjOnlyIssueAfterTheyExist() {
        List<SampleNfe> notes = generator.generate(42, 300, END);
        List<SampleNfe> withLetters = notes.stream()
                .filter(note -> note.issuer().cnpj().matches(".*[A-Z].*"))
                .toList();

        assertThat(withLetters)
                .extracting(note -> note.issuer().cnpj())
                .containsOnly("12ABC34501DE35", "309572840B7K55")
                .contains("12ABC34501DE35", "309572840B7K55");
        assertThat(withLetters)
                .allSatisfy(note -> assertThat(note.issuedAt().toLocalDate())
                        .as("os primeiros CNPJs com letras são de julho de 2026")
                        .isAfterOrEqualTo(LocalDate.of(2026, 8, 1)));
        assertThat(notes.stream().map(note -> note.issuer().cnpj()).distinct()).hasSize(16);
    }

    @Test
    void periodBeforeLettersExistedStaysInsideItsDates() {
        LocalDate end = LocalDate.of(2026, 3, 31);

        assertThat(generator.generate(42, 300, end))
                .allSatisfy(note -> assertThat(note.issuedAt().toLocalDate()).isBetween(LocalDate.of(2025, 4, 1), end));
    }

    @Test
    void everyGeneratedXmlParsesBackWithSameTotals() {
        for (SampleNfe note : generator.generate(42, 300, END)) {
            ParsedInvoice parsed = parser.parse(new ByteArrayInputStream(writer.write(note)));

            assertThat(parsed.accessKey()).isEqualTo(note.accessKey());
            assertThat(AccessKey.parse(parsed.accessKey()).model()).isEqualTo("55");
            assertThat(parsed.totalCents()).isEqualTo(note.totalCents());
            assertThat(parsed.taxes()).isEqualTo(note.taxes());
            assertThat(parsed.items()).hasSameSizeAs(note.items());
            long productsCents =
                    parsed.items().stream().mapToLong(ParsedItem::totalCents).sum();
            TaxAmounts itemTaxes =
                    parsed.items().stream().map(ParsedItem::taxes).reduce(TaxAmounts.ZERO, TaxAmounts::plus);
            assertThat(itemTaxes).isEqualTo(parsed.taxes());
            assertThat(parsed.totalCents())
                    .isEqualTo(productsCents
                            + parsed.taxes().icmsStCents()
                            + parsed.taxes().ipiCents());
            assertThat(parsed.issuer().name()).isEqualTo(note.issuer().name());
        }
    }

    @Test
    void namesWithAmpersandAreEscaped() {
        boolean found = generator.generate(42, 300, END).stream()
                .filter(note -> note.issuer().name().contains("&"))
                .peek(note -> assertThat(parser.parse(new ByteArrayInputStream(writer.write(note)))
                                .issuer()
                                .name())
                        .isEqualTo(note.issuer().name()))
                .findAny()
                .isPresent();

        assertThat(found).isTrue();
    }

    @Test
    void customSeriesIsUsedInKeyAndXml() {
        SampleNfe note = generator.generate(7, 1, END, 2).getFirst();

        assertThat(note.series()).isEqualTo(2);
        assertThat(note.accessKey().substring(22, 25)).isEqualTo("002");
    }

    @Test
    void interstateSubstitutionUsesTheAdjustedMargin() {
        List<SampleNfe.Item> interstate = generator.generate(42, 300, END).stream()
                .filter(note -> !note.issuer().uf().equals(note.recipient().uf()))
                .flatMap(note -> note.items().stream())
                .filter(item -> item.icmsStCents() > 0)
                .toList();

        // [(1 + 40%) x (1 - 12%) / (1 - 18%)] - 1 = 50,24%
        assertThat(interstate).isNotEmpty().allSatisfy(item -> {
            assertThat(item.mvaBasisPoints()).isEqualTo(5024);
            long base = SampleDataGenerator.percentOf(item.totalCents() + item.ipiCents(), 15_024);
            assertThat(item.icmsStCents()).isEqualTo(SampleDataGenerator.percentOf(base, 1800) - item.icmsCents());
        });
    }

    @Test
    void onlyProductsUnderSubstitutionCarryTheCest() {
        Map<String, String> cestByNcm = Map.of("32089010", "2400100", "85395200", "0900500");
        Set<String> seen = new HashSet<>();
        for (SampleNfe note : generator.generate(42, 300, END)) {
            String xml = new String(writer.write(note), StandardCharsets.UTF_8);
            Matcher product = Pattern.compile("<NCM>(\\d+)</NCM>(?:<CEST>(\\d+)</CEST>)?<CFOP>\\d(\\d{3})")
                    .matcher(xml);
            while (product.find()) {
                String cest = cestByNcm.get(product.group(1));
                assertThat(product.group(2))
                        .as("CEST do NCM %s", product.group(1))
                        .isEqualTo(cest);
                assertThat(product.group(3).startsWith("40")).as("CFOP de ST").isEqualTo(cest != null);
                seen.add(product.group(1));
            }
        }
        assertThat(seen).containsAll(cestByNcm.keySet()).contains("83024200");
    }
}
