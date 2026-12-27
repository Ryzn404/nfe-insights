package com.nfeinsights.nfe;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Lê uma NF-e 4.00 (raiz {@code nfeProc} ou {@code NFe}) com DOM. Cada XML tem poucos KB, então o DOM é rápido e
 * deixa a extração legível; os elementos são localizados pelo nome local, sem depender de prefixos de namespace.
 */
@Component
public class NfeParser {

    /** A NF-e nasceu em 2006, e a chave guarda o ano com dois dígitos. Fora disso, a data foi digitada errada. */
    private static final int FIRST_YEAR = 2006;

    private static final int LAST_YEAR = 2099;

    /** Tamanhos das colunas do banco, iguais ou maiores que os do layout da NF-e. */
    private static final int MAX_NAME = 255;

    private static final int MAX_FOREIGN_ID = 20;
    private static final int MAX_PRODUCT_CODE = 100;
    private static final int MAX_UNIT = 20;

    private static final Pattern CPF = Pattern.compile("\\d{11}");
    private static final Pattern UF = Pattern.compile("[A-Z]{2}");
    private static final Pattern INTEGER = Pattern.compile("\\d{1,9}");
    private static final Pattern CFOP = Pattern.compile("\\d{4}");
    private static final Pattern NCM = Pattern.compile("\\d{2}|\\d{8}");
    private static final Pattern QUANTITY = Pattern.compile("\\d{1,11}(\\.\\d{1,4})?");
    private static final Pattern UNIT_PRICE = Pattern.compile("\\d{1,11}(\\.\\d{1,10})?");

    /** Código do JDK para o limite de profundidade; o texto da mensagem muda com o idioma da máquina. */
    private static final String TOO_DEEP = "JAXP00010006";

    private static final ErrorHandler RETHROW = new ErrorHandler() {
        @Override
        public void warning(SAXParseException e) {}

        @Override
        public void error(SAXParseException e) throws SAXException {
            throw e;
        }

        @Override
        public void fatalError(SAXParseException e) throws SAXException {
            throw e;
        }
    };

    private final DocumentBuilderFactory factory = SecureXml.documentBuilderFactory();

    public ParsedInvoice parse(InputStream xml) {
        Element root = read(xml).getDocumentElement();
        XmlNode nfe = switch (root.getLocalName()) {
            case "nfeProc" -> new XmlNode(root, "nfeProc").child("NFe");
            case "NFe" -> new XmlNode(root, "NFe");
            case "procEventoNFe", "envEvento", "evento" ->
                throw new InvalidNfeException("Evento de NF-e (cancelamento, carta de correção...) não é uma nota"
                        + " e não altera as já importadas");
            default ->
                throw new InvalidNfeException(
                        "Raiz <" + root.getLocalName() + "> não reconhecida: esperado nfeProc ou NFe");
        };
        XmlNode inf = nfe.child("infNFe").relative();

        String version = inf.attribute("versao");
        if (!"4.00".equals(version)) {
            throw new InvalidNfeException("Versão do layout " + version + " não suportada: esperado 4.00");
        }
        AccessKey key = AccessKey.parse(inf.attribute("Id"));

        XmlNode ide = inf.child("ide");
        String model = ide.text("mod");
        if (!"55".equals(model)) {
            throw new InvalidNfeException("Modelo " + model + " não suportado: apenas NF-e (modelo 55)");
        }
        OffsetDateTime issuedAt = dateTime(ide, "dhEmi");

        XmlNode emit = inf.child("emit");
        String issuerDocument = document(emit);
        if (issuerDocument == null) {
            throw new InvalidNfeException("Campo obrigatório ausente: " + emit.path() + "/CNPJ");
        }
        Party issuer = new Party(issuerDocument, emit.text("xNome", MAX_NAME), uf(emit.child("enderEmit")));
        XmlNode dest = inf.optionalChild("dest");
        Party recipient = dest == null ? null : recipient(dest);

        List<ParsedItem> items = new ArrayList<>();
        for (XmlNode det : inf.children("det")) {
            items.add(item(det));
        }
        if (items.isEmpty()) {
            throw new InvalidNfeException("Campo obrigatório ausente: det (a nota não tem itens)");
        }

        XmlNode totals = inf.child("total").child("ICMSTot");
        TaxAmounts taxes = new TaxAmounts(
                totals.cents("vICMS"),
                totals.cents("vST"),
                totals.cents("vIPI"),
                totals.cents("vPIS"),
                totals.cents("vCOFINS"),
                totals.optionalCents("vTotTrib"));

        return new ParsedInvoice(
                key.value(),
                integer(ide, "nNF"),
                integer(ide, "serie"),
                issuedAt,
                issuedAt.toLocalDate(),
                issuer,
                recipient,
                totals.cents("vNF"),
                taxes,
                List.copyOf(items));
    }

    private Document read(InputStream xml) {
        try {
            DocumentBuilder builder;
            synchronized (factory) {
                builder = factory.newDocumentBuilder();
            }
            builder.setErrorHandler(RETHROW);
            return builder.parse(xml);
        } catch (SAXParseException e) {
            if (e.getMessage() != null && e.getMessage().contains("DOCTYPE")) {
                throw new InvalidNfeException("XML com DOCTYPE não é aceito (proteção contra XXE)", e);
            }
            if (e.getMessage() != null && e.getMessage().contains(TOO_DEEP)) {
                throw new InvalidNfeException(
                        "XML recusado: elementos aninhados demais (mais de " + SecureXml.MAX_DEPTH + " níveis)", e);
            }
            // Para uma tag sem fim, o texto em português do Java vem sem a primeira aspa: elemento CNPJ" deve ser...
            String reason = String.valueOf(e.getMessage()).replaceFirst("elemento ([^\"\\s]+)\"", "elemento \"$1\"");
            throw new InvalidNfeException("XML malformado (linha " + e.getLineNumber() + "): " + reason, e);
        } catch (SAXException | IOException e) {
            throw new InvalidNfeException("XML malformado: " + e.getMessage(), e);
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ParsedItem item(XmlNode det) {
        XmlNode prod = det.child("prod");
        String cfop = prod.text("CFOP");
        if (!CFOP.matcher(cfop).matches()) {
            throw new InvalidNfeException("CFOP inválido em " + prod.path() + ": " + cfop);
        }
        String ncm = prod.text("NCM");
        if (!NCM.matcher(ncm).matches()) {
            throw new InvalidNfeException("NCM inválido em " + prod.path() + ": " + ncm);
        }
        return new ParsedItem(
                itemNumber(det),
                prod.text("cProd", MAX_PRODUCT_CODE),
                prod.text("xProd", MAX_NAME),
                ncm,
                cfop,
                prod.text("uCom", MAX_UNIT),
                decimal(prod, "qCom", QUANTITY),
                decimal(prod, "vUnCom", UNIT_PRICE),
                prod.cents("vProd"),
                itemTaxes(det.optionalChild("imposto")));
    }

    /** ICMS e ICMS-ST vêm do grupo que existir (ICMS00, ICMS10, ICMSSN102...); IPI só quando tributado. */
    private static TaxAmounts itemTaxes(XmlNode imposto) {
        if (imposto == null) {
            return TaxAmounts.ZERO;
        }
        long icms = 0;
        long icmsSt = 0;
        XmlNode icmsGroup = imposto.optionalChild("ICMS");
        if (icmsGroup != null) {
            for (XmlNode situation : icmsGroup.children()) {
                icms += situation.optionalCents("vICMS");
                icmsSt += situation.optionalCents("vICMSST");
            }
        }
        long ipi = 0;
        XmlNode ipiGroup = imposto.optionalChild("IPI");
        if (ipiGroup != null && ipiGroup.optionalChild("IPITrib") != null) {
            ipi = ipiGroup.child("IPITrib").optionalCents("vIPI");
        }
        return new TaxAmounts(
                icms,
                icmsSt,
                ipi,
                sumOfChildren(imposto.optionalChild("PIS"), "vPIS"),
                sumOfChildren(imposto.optionalChild("COFINS"), "vCOFINS"),
                imposto.optionalCents("vTotTrib"));
    }

    private static long sumOfChildren(XmlNode group, String field) {
        if (group == null) {
            return 0;
        }
        long sum = 0;
        for (XmlNode child : group.children()) {
            sum += child.optionalCents(field);
        }
        return sum;
    }

    private static Party recipient(XmlNode dest) {
        XmlNode address = dest.optionalChild("enderDest");
        String document = document(dest);
        if (document == null) {
            document = dest.optionalText("idEstrangeiro", MAX_FOREIGN_ID);
        }
        return new Party(
                document,
                dest.optionalText("xNome", MAX_NAME),
                address == null || address.optionalText("UF") == null ? null : uf(address));
    }

    /** CNPJ ou CPF, sem pontuação como manda o layout, ou nulo se a nota não traz nenhum dos dois. */
    private static String document(XmlNode party) {
        String cnpj = party.optionalText("CNPJ");
        if (cnpj != null) {
            String problem = Cnpj.problem(cnpj);
            if (problem != null) {
                throw new InvalidNfeException("CNPJ inválido em " + party.path() + ": " + cnpj + " (" + problem + ")");
            }
            return cnpj;
        }
        String cpf = party.optionalText("CPF");
        return cpf == null ? null : matching(CPF, cpf, "CPF inválido em " + party.path());
    }

    private static String uf(XmlNode address) {
        return matching(UF, address.text("UF"), "UF inválida em " + address.path());
    }

    private static String matching(Pattern layout, String value, String error) {
        if (!layout.matcher(value).matches()) {
            throw new InvalidNfeException(error + ": " + value);
        }
        return value;
    }

    private static OffsetDateTime dateTime(XmlNode node, String name) {
        String value = node.text(name);
        OffsetDateTime dateTime;
        try {
            dateTime = OffsetDateTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new InvalidNfeException("Data inválida em " + node.path() + "/" + name + ": " + value, e);
        }
        // O painel mostra todos os meses entre a primeira e a última nota: um ano absurdo o travaria.
        if (dateTime.getYear() < FIRST_YEAR || dateTime.getYear() > LAST_YEAR) {
            throw new InvalidNfeException(
                    "Data de emissão fora do intervalo aceito (" + FIRST_YEAR + " a " + LAST_YEAR + "): " + value);
        }
        return dateTime;
    }

    private static int itemNumber(XmlNode det) {
        String location = det.path() + "/@nItem";
        String value = det.attribute("nItem");
        if (value.isBlank()) {
            throw new InvalidNfeException("Atributo obrigatório ausente: " + location);
        }
        return integer(value, location);
    }

    private static int integer(XmlNode node, String name) {
        return integer(node.text(name), node.path() + "/" + name);
    }

    private static int integer(String value, String location) {
        return Integer.parseInt(matching(INTEGER, value, "Número inválido em " + location));
    }

    private static BigDecimal decimal(XmlNode node, String name, Pattern layout) {
        String value = node.text(name);
        if (!layout.matcher(value).matches()) {
            throw new InvalidNfeException("Valor inválido em " + node.path() + "/" + name + ": " + value);
        }
        return new BigDecimal(value);
    }

    /** Elemento com o caminho relativo a infNFe, para mensagens de erro como "emit/enderEmit/UF". */
    private record XmlNode(Element element, String path) {

        XmlNode relative() {
            return new XmlNode(element, "");
        }

        String attribute(String name) {
            return element.getAttribute(name);
        }

        XmlNode child(String name) {
            XmlNode child = optionalChild(name);
            if (child == null) {
                throw new InvalidNfeException("Campo obrigatório ausente: " + join(name));
            }
            return child;
        }

        XmlNode optionalChild(String name) {
            for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element e && name.equals(e.getLocalName())) {
                    return new XmlNode(e, join(name));
                }
            }
            return null;
        }

        List<XmlNode> children(String name) {
            List<XmlNode> result = new ArrayList<>();
            for (XmlNode child : children()) {
                if (name.equals(child.element.getLocalName())) {
                    result.add(new XmlNode(child.element, join(name) + "[" + (result.size() + 1) + "]"));
                }
            }
            return result;
        }

        List<XmlNode> children() {
            List<XmlNode> result = new ArrayList<>();
            for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element e) {
                    result.add(new XmlNode(e, join(e.getLocalName())));
                }
            }
            return result;
        }

        String text(String name) {
            String value = optionalText(name);
            if (value == null) {
                throw new InvalidNfeException("Campo obrigatório ausente: " + join(name));
            }
            return value;
        }

        String text(String name, int max) {
            return limited(name, text(name), max);
        }

        String optionalText(String name, int max) {
            return limited(name, optionalText(name), max);
        }

        private String limited(String name, String value, int max) {
            if (value != null && value.length() > max) {
                throw new InvalidNfeException("Texto longo demais em " + join(name) + ": " + value.length()
                        + " caracteres (máximo " + max + ")");
            }
            return value;
        }

        String optionalText(String name) {
            XmlNode child = optionalChild(name);
            if (child == null) {
                return null;
            }
            String value = child.element.getTextContent().strip();
            return value.isEmpty() ? null : value;
        }

        long cents(String name) {
            return toCents(name, text(name));
        }

        long optionalCents(String name) {
            String value = optionalText(name);
            return value == null ? 0 : toCents(name, value);
        }

        private long toCents(String name, String value) {
            try {
                return Money.toCents(value);
            } catch (NumberFormatException | ArithmeticException e) {
                throw new InvalidNfeException("Valor inválido em " + join(name) + ": " + value, e);
            }
        }

        private String join(String name) {
            return path.isEmpty() ? name : path + "/" + name;
        }
    }
}
