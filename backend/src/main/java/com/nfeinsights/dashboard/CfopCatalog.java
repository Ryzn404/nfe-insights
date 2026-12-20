package com.nfeinsights.dashboard;

import java.util.Map;

/** Descrições dos CFOPs mais comuns em notas de compra. Os demais ficam sem descrição. */
final class CfopCatalog {

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("5101", "Venda de produção do estabelecimento"),
            Map.entry("5102", "Venda de mercadoria adquirida ou recebida de terceiros"),
            Map.entry("5401", "Venda de produção do estabelecimento com ST"),
            Map.entry("5403", "Venda de mercadoria de terceiros com ST (contribuinte substituto)"),
            Map.entry("5405", "Venda de mercadoria de terceiros com ST (substituído)"),
            Map.entry("5910", "Remessa em bonificação, doação ou brinde"),
            Map.entry("5949", "Outra saída de mercadoria ou prestação de serviço não especificada"),
            Map.entry("6101", "Venda de produção do estabelecimento (interestadual)"),
            Map.entry("6102", "Venda de mercadoria adquirida ou recebida de terceiros (interestadual)"),
            Map.entry("6401", "Venda de produção do estabelecimento com ST (interestadual)"),
            Map.entry("6403", "Venda de mercadoria de terceiros com ST, contribuinte substituto (interestadual)"),
            Map.entry("6949", "Outra saída de mercadoria ou prestação de serviço não especificada (interestadual)"));

    private CfopCatalog() {}

    /** Descrição do CFOP ou {@code null} quando não consta do catálogo. */
    static String describe(String cfop) {
        return DESCRIPTIONS.get(cfop);
    }
}
