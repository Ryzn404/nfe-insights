package com.nfeinsights.sample;

import com.nfeinsights.sample.SampleCatalog.Company;
import com.nfeinsights.sample.SampleNfe.Item;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.springframework.stereotype.Component;

/**
 * Escreve uma {@link SampleNfe} como XML {@code nfeProc} no layout 4.00, em ambiente de homologação ({@code tpAmb=2})
 * e sem assinatura digital: serve só para demonstração. O StAX cuida do escape de caracteres como "&amp;".
 */
@Component
public class NfeXmlWriter {

    private static final String NAMESPACE = "http://www.portalfiscal.inf.br/nfe";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final XMLOutputFactory FACTORY = XMLOutputFactory.newFactory();

    public byte[] write(SampleNfe nfe) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8 * 1024);
        try {
            XMLStreamWriter xml = FACTORY.createXMLStreamWriter(out, "UTF-8");
            xml.writeStartDocument("UTF-8", "1.0");
            xml.setDefaultNamespace(NAMESPACE);
            xml.writeStartElement(NAMESPACE, "nfeProc");
            xml.writeDefaultNamespace(NAMESPACE);
            xml.writeAttribute("versao", "4.00");
            xml.writeStartElement(NAMESPACE, "NFe");
            xml.writeStartElement(NAMESPACE, "infNFe");
            xml.writeAttribute("versao", "4.00");
            xml.writeAttribute("Id", "NFe" + nfe.accessKey());
            writeIde(xml, nfe);
            writeCompany(xml, "emit", "enderEmit", nfe.issuer());
            text(xml, "IE", nfe.issuer().cnpj().substring(0, 12));
            text(xml, "CRT", String.valueOf(nfe.crt()));
            xml.writeEndElement();
            writeCompany(xml, "dest", "enderDest", nfe.recipient());
            text(xml, "indIEDest", "1");
            text(xml, "IE", nfe.recipient().cnpj().substring(0, 12));
            xml.writeEndElement();
            for (Item item : nfe.items()) {
                writeItem(xml, item, nfe.reportsApproximateTaxes());
            }
            writeTotals(xml, nfe);
            xml.writeStartElement(NAMESPACE, "transp");
            text(xml, "modFrete", "0");
            xml.writeEndElement();
            xml.writeStartElement(NAMESPACE, "pag");
            xml.writeStartElement(NAMESPACE, "detPag");
            text(xml, "tPag", "15");
            text(xml, "vPag", money(nfe.totalCents()));
            xml.writeEndElement();
            xml.writeEndElement();
            xml.writeEndElement(); // infNFe
            xml.writeEndElement(); // NFe
            writeProtocol(xml, nfe);
            xml.writeEndElement(); // nfeProc
            xml.writeEndDocument();
            xml.close();
        } catch (XMLStreamException e) {
            throw new IllegalStateException("Falha ao escrever XML de exemplo", e);
        }
        return out.toByteArray();
    }

    private static void writeIde(XMLStreamWriter xml, SampleNfe nfe) throws XMLStreamException {
        boolean interstate = !nfe.issuer().uf().equals(nfe.recipient().uf());
        xml.writeStartElement(NAMESPACE, "ide");
        text(xml, "cUF", String.valueOf(nfe.issuer().ufCode()));
        text(xml, "cNF", nfe.randomCode());
        text(xml, "natOp", "Venda de mercadoria");
        text(xml, "mod", "55");
        text(xml, "serie", String.valueOf(nfe.series()));
        text(xml, "nNF", String.valueOf(nfe.number()));
        text(xml, "dhEmi", nfe.issuedAt().format(DATE_TIME));
        text(xml, "tpNF", "1");
        text(xml, "idDest", interstate ? "2" : "1");
        text(xml, "cMunFG", String.valueOf(nfe.issuer().cityCode()));
        text(xml, "tpImp", "1");
        text(xml, "tpEmis", "1");
        text(xml, "cDV", nfe.accessKey().substring(43));
        text(xml, "tpAmb", "2");
        text(xml, "finNFe", "1");
        text(xml, "indFinal", "0");
        text(xml, "indPres", "9");
        text(xml, "procEmi", "0");
        text(xml, "verProc", "NF-e Insights 1.0");
        xml.writeEndElement();
    }

    /** Abre o grupo (emit/dest) e escreve CNPJ, nome e endereço; quem chama completa e fecha o grupo. */
    private static void writeCompany(XMLStreamWriter xml, String group, String addressGroup, Company company)
            throws XMLStreamException {
        xml.writeStartElement(NAMESPACE, group);
        text(xml, "CNPJ", company.cnpj());
        text(xml, "xNome", company.name());
        xml.writeStartElement(NAMESPACE, addressGroup);
        text(xml, "xLgr", "Rua Fictícia");
        text(xml, "nro", "S/N");
        text(xml, "xBairro", "Distrito Industrial");
        text(xml, "cMun", String.valueOf(company.cityCode()));
        text(xml, "xMun", company.city());
        text(xml, "UF", company.uf());
        text(xml, "CEP", "00000000");
        xml.writeEndElement();
    }

    private static void writeItem(XMLStreamWriter xml, Item item, boolean approximate) throws XMLStreamException {
        xml.writeStartElement(NAMESPACE, "det");
        xml.writeAttribute("nItem", String.valueOf(item.number()));
        xml.writeStartElement(NAMESPACE, "prod");
        text(xml, "cProd", item.product().code());
        text(xml, "cEAN", "SEM GTIN");
        text(xml, "xProd", item.product().description());
        text(xml, "NCM", item.product().ncm());
        if (item.product().cest() != null) {
            text(xml, "CEST", item.product().cest());
        }
        text(xml, "CFOP", item.cfop());
        text(xml, "uCom", item.product().unit());
        text(xml, "qCom", quantity(item.quantity()));
        text(xml, "vUnCom", unitPrice(item.unitPriceCents()));
        text(xml, "vProd", money(item.totalCents()));
        text(xml, "cEANTrib", "SEM GTIN");
        text(xml, "uTrib", item.product().unit());
        text(xml, "qTrib", quantity(item.quantity()));
        text(xml, "vUnTrib", unitPrice(item.unitPriceCents()));
        text(xml, "indTot", "1");
        xml.writeEndElement();

        xml.writeStartElement(NAMESPACE, "imposto");
        if (approximate) {
            text(xml, "vTotTrib", money(item.approximateTaxesCents()));
        }
        writeIcms(xml, item);
        if (item.ipiCents() > 0) {
            xml.writeStartElement(NAMESPACE, "IPI");
            text(xml, "cEnq", "999");
            xml.writeStartElement(NAMESPACE, "IPITrib");
            text(xml, "CST", "50");
            text(xml, "vBC", money(item.totalCents()));
            text(xml, "pIPI", rate(item.ipiBasisPoints()));
            text(xml, "vIPI", money(item.ipiCents()));
            xml.writeEndElement();
            xml.writeEndElement();
        }
        writeContribution(xml, "PIS", item.pisBasisPoints(), item.pisCents(), item.totalCents());
        writeContribution(xml, "COFINS", item.cofinsBasisPoints(), item.cofinsCents(), item.totalCents());
        xml.writeEndElement(); // imposto
        xml.writeEndElement(); // det
    }

    private static void writeIcms(XMLStreamWriter xml, Item item) throws XMLStreamException {
        xml.writeStartElement(NAMESPACE, "ICMS");
        switch (item.icmsSituation()) {
            case CST_00 -> {
                xml.writeStartElement(NAMESPACE, "ICMS00");
                text(xml, "orig", "0");
                text(xml, "CST", "00");
                writeOwnIcms(xml, item);
                xml.writeEndElement();
            }
            case CST_10 -> {
                xml.writeStartElement(NAMESPACE, "ICMS10");
                text(xml, "orig", "0");
                text(xml, "CST", "10");
                writeOwnIcms(xml, item);
                text(xml, "modBCST", "4");
                text(xml, "pMVAST", rate(item.mvaBasisPoints()));
                text(xml, "vBCST", money(item.stBaseCents()));
                text(xml, "pICMSST", rate(item.stBasisPoints()));
                text(xml, "vICMSST", money(item.icmsStCents()));
                xml.writeEndElement();
            }
            case CST_60 -> {
                xml.writeStartElement(NAMESPACE, "ICMS60");
                text(xml, "orig", "0");
                text(xml, "CST", "60");
                xml.writeEndElement();
            }
            case CSOSN_102 -> {
                xml.writeStartElement(NAMESPACE, "ICMSSN102");
                text(xml, "orig", "0");
                text(xml, "CSOSN", "102");
                xml.writeEndElement();
            }
        }
        xml.writeEndElement();
    }

    private static void writeOwnIcms(XMLStreamWriter xml, Item item) throws XMLStreamException {
        text(xml, "modBC", "3");
        text(xml, "vBC", money(item.totalCents()));
        text(xml, "pICMS", rate(item.icmsBasisPoints()));
        text(xml, "vICMS", money(item.icmsCents()));
    }

    /** PIS e COFINS: alíquota básica no lucro real/presumido; no Simples, "outras operações" sem valor. */
    private static void writeContribution(XMLStreamWriter xml, String tax, int basisPoints, long cents, long base)
            throws XMLStreamException {
        boolean taxed = basisPoints > 0;
        xml.writeStartElement(NAMESPACE, tax);
        xml.writeStartElement(NAMESPACE, tax + (taxed ? "Aliq" : "Outr"));
        text(xml, "CST", taxed ? "01" : "99");
        text(xml, "vBC", money(taxed ? base : 0));
        text(xml, "p" + tax, rate(basisPoints));
        text(xml, "v" + tax, money(cents));
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private static void writeTotals(XMLStreamWriter xml, SampleNfe nfe) throws XMLStreamException {
        long icmsBase = nfe.items().stream().mapToLong(Item::icmsBaseCents).sum();
        long stBase = nfe.items().stream().mapToLong(Item::stBaseCents).sum();
        xml.writeStartElement(NAMESPACE, "total");
        xml.writeStartElement(NAMESPACE, "ICMSTot");
        text(xml, "vBC", money(icmsBase));
        text(xml, "vICMS", money(nfe.taxes().icmsCents()));
        text(xml, "vICMSDeson", "0.00");
        text(xml, "vFCP", "0.00");
        text(xml, "vBCST", money(stBase));
        text(xml, "vST", money(nfe.taxes().icmsStCents()));
        text(xml, "vFCPST", "0.00");
        text(xml, "vFCPSTRet", "0.00");
        text(xml, "vProd", money(nfe.productsCents()));
        text(xml, "vFrete", "0.00");
        text(xml, "vSeg", "0.00");
        text(xml, "vDesc", "0.00");
        text(xml, "vII", "0.00");
        text(xml, "vIPI", money(nfe.taxes().ipiCents()));
        text(xml, "vIPIDevol", "0.00");
        text(xml, "vPIS", money(nfe.taxes().pisCents()));
        text(xml, "vCOFINS", money(nfe.taxes().cofinsCents()));
        text(xml, "vOutro", "0.00");
        text(xml, "vNF", money(nfe.totalCents()));
        if (nfe.reportsApproximateTaxes()) {
            text(xml, "vTotTrib", money(nfe.taxes().approximateTaxesCents()));
        }
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private static void writeProtocol(XMLStreamWriter xml, SampleNfe nfe) throws XMLStreamException {
        xml.writeStartElement(NAMESPACE, "protNFe");
        xml.writeAttribute("versao", "4.00");
        xml.writeStartElement(NAMESPACE, "infProt");
        text(xml, "tpAmb", "2");
        text(xml, "verAplic", "NFE-INSIGHTS-DEMO");
        text(xml, "chNFe", nfe.accessKey());
        text(xml, "dhRecbto", nfe.issuedAt().plusMinutes(1).format(DATE_TIME));
        text(
                xml,
                "nProt",
                "1" + nfe.accessKey().substring(0, 2) + nfe.accessKey().substring(34, 43) + "000");
        text(xml, "cStat", "100");
        text(xml, "xMotivo", "Autorizado o uso da NF-e");
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private static void text(XMLStreamWriter xml, String name, String value) throws XMLStreamException {
        xml.writeStartElement(NAMESPACE, name);
        xml.writeCharacters(value);
        xml.writeEndElement();
    }

    private static String money(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }

    private static String rate(int basisPoints) {
        return BigDecimal.valueOf(basisPoints, 2).toPlainString();
    }

    private static String quantity(int quantity) {
        return BigDecimal.valueOf(quantity).setScale(4).toPlainString();
    }

    private static String unitPrice(long cents) {
        return BigDecimal.valueOf(cents, 2).setScale(10).toPlainString();
    }
}
