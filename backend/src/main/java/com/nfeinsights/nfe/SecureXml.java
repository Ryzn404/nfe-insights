package com.nfeinsights.nfe;

import java.util.Locale;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/** Fábrica de parsers DOM endurecida contra XXE e expansão de entidades. */
final class SecureXml {

    /** Uma NF-e tem menos de 10 níveis. Milhares de elementos aninhados estourariam a pilha na leitura. */
    static final int MAX_DEPTH = 100;

    private SecureXml() {}

    static DocumentBuilderFactory documentBuilderFactory() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute("jdk.xml.maxElementDepth", String.valueOf(MAX_DEPTH));
            // As mensagens vão para o relatório da importação: em português até num servidor em inglês.
            factory.setAttribute("http://apache.org/xml/properties/locale", Locale.of("pt", "BR"));
            return factory;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("Parser XML sem suporte às proteções necessárias", e);
        }
    }
}
