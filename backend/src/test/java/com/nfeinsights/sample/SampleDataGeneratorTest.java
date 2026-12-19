package com.nfeinsights.sample;

import static org.assertj.core.api.Assertions.assertThat;

import com.nfeinsights.nfe.AccessKey;
import com.nfeinsights.nfe.NfeParser;
import com.nfeinsights.nfe.ParsedInvoice;
import com.nfeinsights.nfe.ParsedItem;
import com.nfeinsights.nfe.TaxAmounts;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
}
