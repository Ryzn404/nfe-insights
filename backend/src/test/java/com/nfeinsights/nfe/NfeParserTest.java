package com.nfeinsights.nfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NfeParserTest {

    private static final String LUCRO_REAL_KEY = "35260334765120000100550010000001231123456788";

    private final NfeParser parser = new NfeParser();

    @Test
    void parsesNfeProcWithItemsAndTaxes() {
        ParsedInvoice invoice = parser.parse(fixture("nfeproc-lucro-real.xml"));

        assertThat(invoice.accessKey()).isEqualTo(LUCRO_REAL_KEY);
        assertThat(invoice.number()).isEqualTo(123);
        assertThat(invoice.series()).isEqualTo(1);
        assertThat(invoice.issuedAt()).isEqualTo(OffsetDateTime.parse("2026-03-15T10:30:00-03:00"));
        assertThat(invoice.issueDate()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(invoice.issuer())
                .isEqualTo(new Party("34765120000100", "Distribuidora Exemplo de Papéis Ltda", "SP"));
        assertThat(invoice.recipient()).isEqualTo(new Party("58290133000120", "Oficina Criativa Móveis Ltda", "SP"));
        assertThat(invoice.totalCents()).isEqualTo(286681);
        assertThat(invoice.taxes()).isEqualTo(new TaxAmounts(49212, 6291, 6990, 4510, 20778, 78847));
        assertThat(invoice.items()).hasSize(3);

        ParsedItem toner = invoice.items().get(1);
        assertThat(toner.number()).isEqualTo(2);
        assertThat(toner.productCode()).isEqualTo("TON-85A");
        assertThat(toner.description()).isEqualTo("Toner compatível preto");
        assertThat(toner.ncm()).isEqualTo("84439933");
        assertThat(toner.cfop()).isEqualTo("5403");
        assertThat(toner.unit()).isEqualTo("UN");
        assertThat(toner.quantity()).isEqualByComparingTo("2");
        assertThat(toner.unitPrice()).isEqualByComparingTo("349.50");
        assertThat(toner.totalCents()).isEqualTo(69900);
        assertThat(toner.taxes()).isEqualTo(new TaxAmounts(12582, 6291, 6990, 1153, 5312, 23000));

        ParsedItem stapler = invoice.items().get(2);
        assertThat(stapler.unitPrice()).isEqualTo(new BigDecimal("45.3333333333"));
        assertThat(stapler.taxes()).isEqualTo(new TaxAmounts(2448, 0, 0, 224, 1034, 4100));
    }

    @Test
    void parsesBareNFeRoot() {
        ParsedInvoice invoice = parser.parse(fixture("nfe-sem-proc-simples.xml"));

        assertThat(invoice.accessKey()).isEqualTo("31260419384756000100550020000045671876543217");
        assertThat(invoice.number()).isEqualTo(4567);
        assertThat(invoice.series()).isEqualTo(2);
        assertThat(invoice.issuer()).isEqualTo(new Party("19384756000100", "Torrefação Serra Azul Ltda", "MG"));
        assertThat(invoice.totalCents()).isEqualTo(22200);
    }

    @Test
    void parsesSimplesNacionalWithoutOptionalTaxes() {
        ParsedInvoice invoice = parser.parse(fixture("nfe-sem-proc-simples.xml"));

        assertThat(invoice.recipient()).isNull();
        assertThat(invoice.taxes()).isEqualTo(TaxAmounts.ZERO);
        assertThat(invoice.items()).singleElement().satisfies(item -> {
            assertThat(item.taxes()).isEqualTo(TaxAmounts.ZERO);
            assertThat(item.totalCents()).isEqualTo(22200);
            assertThat(item.unitPrice()).isEqualByComparingTo("18.5");
        });
    }

    @Test
    void issueDateUsesOffsetFromXml() {
        String xml =
                fixtureText("nfeproc-lucro-real.xml").replace("2026-03-15T10:30:00-03:00", "2026-03-31T23:30:00-03:00");

        ParsedInvoice invoice = parser.parse(stream(xml));

        assertThat(invoice.issueDate()).isEqualTo(LocalDate.of(2026, 3, 31));
    }

    @Test
    void rejectsUnknownRoot() {
        assertInvalid("<cteProc versao=\"4.00\"><CTe/></cteProc>", "cteProc");
    }

    @Test
    void rejectsLayoutOtherThan400() {
        String xml =
                fixtureText("nfeproc-lucro-real.xml").replace("<infNFe versao=\"4.00\"", "<infNFe versao=\"3.10\"");

        assertInvalid(xml, "3.10");
    }

    @Test
    void rejectsModel65() {
        String xml = fixtureText("nfeproc-lucro-real.xml").replace("<mod>55</mod>", "<mod>65</mod>");

        assertInvalid(xml, "65");
    }

    @Test
    void rejectsInvalidAccessKey() {
        String xml = fixtureText("nfeproc-lucro-real.xml")
                .replace("Id=\"NFe" + LUCRO_REAL_KEY, "Id=\"NFe" + LUCRO_REAL_KEY.substring(0, 43) + "0");

        assertInvalid(xml, "dígito verificador");
    }

    @Test
    void rejectsMalformedXml() {
        String xml = fixtureText("nfeproc-lucro-real.xml");

        assertInvalid(xml.substring(0, xml.length() / 2), "XML malformado");
    }

    @Test
    void rejectsMissingRequiredField() {
        String xml = fixtureText("nfeproc-lucro-real.xml")
                .replace("<xNome>Distribuidora Exemplo de Papéis Ltda</xNome>", "");

        assertInvalid(xml, "emit/xNome");
    }

    @Test
    void rejectsInvalidMoneyValue() {
        String xml = fixtureText("nfeproc-lucro-real.xml").replace("<vNF>2866.81</vNF>", "<vNF>2.866,81</vNF>");

        assertInvalid(xml, "vNF");
    }

    @Test
    void rejectsDoctypeToPreventXxe(@TempDir Path dir) throws IOException {
        Path secret = Files.writeString(dir.resolve("segredo.txt"), "conteudo-secreto");
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE NFe [<!ENTITY xxe SYSTEM \"" + secret.toUri() + "\">]>"
                + "<NFe><infNFe versao=\"4.00\" Id=\"&xxe;\"/></NFe>";

        assertThatThrownBy(() -> parser.parse(stream(xml)))
                .isInstanceOf(InvalidNfeException.class)
                .hasMessageContaining("DOCTYPE")
                .hasMessageNotContaining("conteudo-secreto");
    }

    private void assertInvalid(String xml, String expectedMessagePart) {
        assertThatThrownBy(() -> parser.parse(stream(xml)))
                .isInstanceOf(InvalidNfeException.class)
                .hasMessageContaining(expectedMessagePart);
    }

    private static InputStream fixture(String name) {
        return stream(fixtureText(name));
    }

    private static String fixtureText(String name) {
        try (InputStream in = NfeParserTest.class.getResourceAsStream("/nfe/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static InputStream stream(String xml) {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsItemWithoutNumber() {
        String xml = fixtureText("nfeproc-lucro-real.xml");
        assertInvalid(xml.replaceFirst("<det nItem=\"1\">", "<det>"), "Atributo obrigatório ausente: det[1]/@nItem");
        assertInvalid(xml.replaceFirst("nItem=\"1\"", "nItem=\"um\""), "Número inválido em det[1]/@nItem: um");
    }

    @Test
    void rejectsExponentWithoutComputingIt() {
        String money = fixtureText("nfeproc-lucro-real.xml").replace("<vNF>2866.81</vNF>", "<vNF>1E+20000000</vNF>");
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertInvalid(money, "vNF"));

        String quantity =
                fixtureText("nfeproc-lucro-real.xml").replaceFirst("<qCom>[^<]*</qCom>", "<qCom>1E+20000000</qCom>");
        assertInvalid(quantity, "qCom");
    }

    @Test
    void rejectsDeeplyNestedXml() {
        String nested = "<a>".repeat(20_000) + "</a>".repeat(20_000);
        assertInvalid(fixtureText("nfeproc-lucro-real.xml").replaceFirst("<xProd>", "<xProd>" + nested), "aninhados");
    }

    @Test
    void rejectsIssueDateOutsideTheNfeEra() {
        for (String date : List.of(
                "0001-01-01T00:00:00-03:00",
                "2005-12-31T23:59:59-03:00",
                "2100-01-01T00:00:00-03:00",
                "+999999999-12-31T23:59:59-03:00")) {
            assertInvalid(withField("dhEmi", date), "Data de emissão fora do intervalo aceito (2006 a 2099): " + date);
        }
    }

    @Test
    void rejectsIdentifiersOutsideTheLayout() {
        assertInvalid(withField("CNPJ", "abc"), "CNPJ inválido em emit: abc");
        assertInvalid(withField("CNPJ", "34.765.120/0001-00"), "CNPJ inválido em emit: 34.765.120/0001-00");
        assertInvalid(withField("UF", "São Paulo"), "UF inválida em emit/enderEmit: São Paulo");
        assertInvalid(withField("nNF", "-5"), "Número inválido em ide/nNF: -5");
        assertInvalid(withField("serie", "-1"), "Número inválido em ide/serie: -1");
        assertInvalid(
                fixtureText("nfeproc-lucro-real.xml").replaceFirst("nItem=\"1\"", "nItem=\"-1\""),
                "Número inválido em det[1]/@nItem: -1");
    }

    @Test
    void rejectsInvalidRecipientDocument() {
        String xml = fixtureText("nfeproc-lucro-real.xml").replace("58290133000120", "58290133");

        assertInvalid(xml, "CNPJ inválido em dest: 58290133");
    }

    @Test
    void acceptsCnpjWithLettersInTheIssuerTheRecipientOrBoth() {
        String original = fixtureText("nfeproc-lucro-real.xml");
        String issuer = original.replace(LUCRO_REAL_KEY, "35260312ABC34501DE35550010000001231123456782")
                .replace("<CNPJ>34765120000100", "<CNPJ>12ABC34501DE35");
        String recipient = original.replace("<CNPJ>58290133000120", "<CNPJ>309572840B7K55");
        String both = issuer.replace("<CNPJ>58290133000120", "<CNPJ>309572840B7K55");

        assertThat(parser.parse(stream(issuer)).accessKey()).isEqualTo("35260312ABC34501DE35550010000001231123456782");
        assertThat(parser.parse(stream(issuer)).issuer().document()).isEqualTo("12ABC34501DE35");
        assertThat(parser.parse(stream(recipient)).recipient().document()).isEqualTo("309572840B7K55");
        assertThat(parser.parse(stream(both)).issuer().document()).isEqualTo("12ABC34501DE35");
        assertThat(parser.parse(stream(both)).recipient().document()).isEqualTo("309572840B7K55");
    }

    /** A SEFAZ também recusa: a regra de validação confere o dígito de todo CNPJ, com letras ou não. */
    @Test
    void explainsWhatIsWrongWithTheCnpj() {
        String layout = " (são 12 números ou letras maiúsculas e mais 2 dígitos)";
        assertInvalid(withField("CNPJ", "12abc34501de35"), "CNPJ inválido em emit: 12abc34501de35" + layout);
        assertInvalid(withField("CNPJ", "12ABC34501DE3A"), "CNPJ inválido em emit: 12ABC34501DE3A" + layout);
        assertInvalid(
                withField("CNPJ", "12ABC34501DE36"),
                "CNPJ inválido em emit: 12ABC34501DE36 (dígito verificador não confere: esperado 35)");
        assertInvalid(
                fixtureText("nfeproc-lucro-real.xml").replace("58290133000120", "58290133000121"),
                "CNPJ inválido em dest: 58290133000121 (dígito verificador não confere: esperado 20)");
        assertInvalid(withField("CNPJ", "00000000000000"), "CNPJ inválido em emit: 00000000000000 (só tem zeros)");
    }

    @Test
    void namesTheFieldThatIsTooLong() {
        assertInvalid(
                withField("xNome", "N".repeat(300)), "Texto longo demais em emit/xNome: 300 caracteres (máximo 255)");
        assertInvalid(
                withField("xProd", "P".repeat(300)),
                "Texto longo demais em det[1]/prod/xProd: 300 caracteres (máximo 255)");
    }

    @Test
    void explainsThatAnEventIsNotAnInvoice() {
        assertInvalid(
                "<procEventoNFe versao=\"1.00\"/>",
                "Evento de NF-e (cancelamento, carta de correção...) não é uma nota e não altera as já importadas");
    }

    @Test
    void malformedXmlMessageIsInPortugueseEvenOnAnEnglishServer() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            assertThatThrownBy(() -> new NfeParser().parse(stream("oi")))
                    .hasMessage("XML malformado (linha 1): O conteúdo não é permitido no prólogo.");
        } finally {
            Locale.setDefault(original);
        }
    }

    /** É o erro de um arquivo cortado no meio. */
    @Test
    void messageForAnUnclosedTagShowsItsNameInQuotes() {
        assertInvalid(
                "<NFe><infNFe></NFe>",
                "O tipo de elemento \"infNFe\" deve ser encerrado pela tag final correspondente \"</infNFe>\".");
    }

    /** O arquivo de exemplo com o primeiro campo de mesmo nome trocado. */
    private static String withField(String name, String value) {
        return fixtureText("nfeproc-lucro-real.xml")
                .replaceFirst("<" + name + ">[^<]*<", Matcher.quoteReplacement("<" + name + ">" + value + "<"));
    }
}
