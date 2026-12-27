package com.nfeinsights.sample;

import com.nfeinsights.nfe.Cnpj;
import java.util.List;
import java.util.Map;

/**
 * Empresas e produtos fictícios dos dados de exemplo. Nomes inventados; CNPJs com dígitos verificadores válidos
 * calculados a partir de raízes escolhidas ao acaso, sem relação com empresas reais.
 *
 * <p>Dois fornecedores têm letras no CNPJ, um de cada caso que a Receita prevê: a InfoTech é uma empresa nova, com o
 * número do exemplo oficial, e a Ferramentas Pro é antiga, mas vende por uma filial aberta depois da mudança.
 */
final class SampleCatalog {

    private SampleCatalog() {}

    /** Regime tributário do fornecedor: CRT da NF-e, alíquotas de PIS/COFINS e tributo aproximado (pontos-base). */
    enum TaxRegime {
        SIMPLES(1, 0, 0, 900),
        PRESUMIDO(3, 65, 300, 2700),
        REAL(3, 165, 760, 3150);

        final int crt;
        final int pisBasisPoints;
        final int cofinsBasisPoints;
        final int approximateTaxBasisPoints;

        TaxRegime(int crt, int pisBasisPoints, int cofinsBasisPoints, int approximateTaxBasisPoints) {
            this.crt = crt;
            this.pisBasisPoints = pisBasisPoints;
            this.cofinsBasisPoints = cofinsBasisPoints;
            this.approximateTaxBasisPoints = approximateTaxBasisPoints;
        }
    }

    record Company(String cnpj, String name, String uf, String city, int cityCode) {

        int ufCode() {
            return UF_CODES.get(uf);
        }

        boolean hasLettersInCnpj() {
            return cnpj.chars().anyMatch(Character::isLetter);
        }
    }

    record Product(
            String code,
            String description,
            String ncm,
            String unit,
            long basePriceCents,
            int maxQuantity,
            int ipiBasisPoints,
            String cest) {

        /** Só o que tem CEST (anexos do Convênio ICMS 142/2018) pode estar em substituição tributária. */
        boolean substitution() {
            return cest != null;
        }
    }

    record Supplier(
            Company company,
            TaxRegime regime,
            boolean industry,
            boolean reportsApproximateTaxes,
            int weight,
            List<Product> products) {}

    static final Map<String, Integer> UF_CODES =
            Map.of("SP", 35, "PR", 41, "SC", 42, "RS", 43, "MG", 31, "ES", 32, "RJ", 33, "GO", 52, "PE", 26, "BA", 29);

    static final Company RECIPIENT = company("58290133", "Oficina Criativa Móveis Ltda", "SP", "Campinas", 3509502);

    static final List<Supplier> SUPPLIERS = List.of(
            supplier(
                    "27384910",
                    "Madeireira Vale do Cedro Ltda",
                    "PR",
                    "Curitiba",
                    4106902,
                    TaxRegime.REAL,
                    true,
                    true,
                    14,
                    product("MDF-15-BR", "Chapa MDF branco 15mm 2750x1850", "44111400", "CH", 28990, 20, 0),
                    product("MDF-18-BR", "Chapa MDF branco 18mm 2750x1850", "44111400", "CH", 33450, 20, 0),
                    product("MDF-06-CR", "Chapa MDF cru 6mm 2750x1850", "44111300", "CH", 12890, 15, 0),
                    product("COMP-18", "Compensado naval 18mm 2200x1600", "44123100", "CH", 21500, 10, 0)),
            supplier(
                    "39017562",
                    "Painéis Araucária Indústria de Madeiras Ltda",
                    "SC",
                    "Joinville",
                    4209102,
                    TaxRegime.REAL,
                    true,
                    false,
                    10,
                    product("PA-MDF15-CV", "Chapa MDF carvalho 15mm", "44111400", "CH", 36900, 15, 500),
                    product("PA-MDF18-PT", "Chapa MDF preto 18mm", "44111400", "CH", 38900, 12, 500),
                    product("PA-MDP15-BR", "Chapa MDP branco 15mm", "44101100", "CH", 19900, 20, 500)),
            supplier(
                    "15829374",
                    "Ferragens Ponto Forte Comercial Ltda",
                    "SP",
                    "São Paulo",
                    3550308,
                    TaxRegime.PRESUMIDO,
                    false,
                    true,
                    12,
                    product("PF-PAR440", "Parafuso chipboard 4,0x40mm (cx 500)", "73181500", "CX", 3290, 30, 0),
                    product("PF-DOB35A", "Dobradiça curva 35mm com amortecedor", "83021000", "UN", 1190, 200, 0),
                    product("PF-COR450", "Corrediça telescópica 450mm (par)", "83024200", "PAR", 3850, 100, 0),
                    product("PF-PUX160", "Puxador alumínio 160mm", "83024200", "UN", 1450, 150, 0)),
            supplier(
                    "40291837",
                    "MetalSul Componentes para Móveis Ltda",
                    "RS",
                    "Caxias do Sul",
                    4305108,
                    TaxRegime.REAL,
                    true,
                    false,
                    6,
                    product(
                            "MS-CO500",
                            "Corrediça oculta 500mm com amortecedor (par)",
                            "83024200",
                            "PAR",
                            8900,
                            60,
                            500),
                    product("MS-DR35", "Dobradiça reta 35mm", "83021000", "UN", 890, 300, 500),
                    product("MS-PG100", "Pistão a gás 100N", "83024900", "UN", 1690, 80, 500)),
            supplier(
                    "22761948",
                    "Tintas Horizonte Indústria Química Ltda",
                    "MG",
                    "Contagem",
                    3118601,
                    TaxRegime.REAL,
                    true,
                    true,
                    6,
                    product("TH-VPU36", "Verniz PU fosco 3,6L", "32089010", "GL", 18900, 12, 500, "2400100"),
                    product("TH-SEL36", "Seladora nitrocelulose 3,6L", "32089010", "GL", 9900, 12, 500, "2400100"),
                    product("TH-LAC36", "Tinta laca branca 3,6L", "32089010", "GL", 15900, 10, 500, "2400100")),
            supplier(
                    "31574026",
                    "Colas & Adesivos Bandeirante Ltda",
                    "SP",
                    "Guarulhos",
                    3518800,
                    TaxRegime.SIMPLES,
                    false,
                    true,
                    5,
                    product("CB-PVA5", "Cola PVA para madeira 5kg", "35069190", "BD", 7490, 10, 0),
                    product("CB-CON28", "Cola de contato 2,8kg", "35069190", "LT", 8990, 8, 0),
                    product("CB-FB22", "Fita de borda PVC branca 22mm (rolo 50m)", "39209990", "RL", 3290, 30, 0)),
            supplier(
                    "18493027",
                    "Papelaria Central Paulista Ltda",
                    "SP",
                    "São Paulo",
                    3550308,
                    TaxRegime.SIMPLES,
                    false,
                    true,
                    4,
                    product("PC-A475", "Papel sulfite A4 75g (cx 10 resmas)", "48025610", "CX", 18990, 3, 0),
                    product("PC-CAN50", "Caneta esferográfica azul (cx 50)", "96081000", "CX", 4290, 2, 0),
                    product("PC-PAS50", "Pasta suspensa (cx 50)", "48203000", "CX", 6990, 2, 0)),
            supplier(
                    "12ABC34501DE",
                    "InfoTech Distribuidora de Informática Ltda",
                    "ES",
                    "Vitória",
                    3205309,
                    TaxRegime.PRESUMIDO,
                    false,
                    false,
                    2,
                    product("IT-NB156", "Notebook 15,6\" 16GB SSD 512GB", "84713012", "UN", 389900, 2, 0),
                    product("IT-MON24", "Monitor LED 24\"", "85285200", "UN", 79900, 3, 0),
                    product("IT-TON85", "Toner compatível preto", "84439933", "UN", 14990, 6, 0)),
            supplier(
                    "25038169",
                    "Embalagens Rio Claro Ltda",
                    "SP",
                    "Rio Claro",
                    3543907,
                    TaxRegime.PRESUMIDO,
                    true,
                    false,
                    8,
                    product("ER-CX806040", "Caixa de papelão ondulado 80x60x40", "48191000", "UN", 1290, 200, 0),
                    product("ER-BOLHA130", "Plástico bolha 1,30x100m", "39232190", "RL", 15900, 10, 1000),
                    product("ER-CANT50", "Cantoneira de papelão 50mm (cx 200)", "48239099", "CX", 8900, 10, 0)),
            supplier(
                    "41827305",
                    "Limpeza Total Produtos de Higiene Ltda",
                    "GO",
                    "Goiânia",
                    5208707,
                    TaxRegime.SIMPLES,
                    false,
                    true,
                    3,
                    product("LT-DET5", "Detergente neutro 5L", "34022000", "GL", 2290, 10, 0),
                    product("LT-DES5", "Desinfetante 5L", "38089419", "GL", 1990, 10, 0),
                    product("LT-PTI", "Papel toalha interfolhado (fardo 1000 fl)", "48183000", "FD", 2490, 12, 0)),
            supplier(
                    "19384756",
                    "Torrefação Serra Azul Ltda",
                    "MG",
                    "Belo Horizonte",
                    3106200,
                    TaxRegime.SIMPLES,
                    true,
                    false,
                    3,
                    product("SA-CAFE500", "Café torrado e moído 500g", "09012100", "PCT", 1850, 24, 0),
                    product("SA-GRAO1K", "Café em grãos 1kg", "09012100", "PCT", 4290, 10, 0)),
            supplier(
                    "33658192",
                    "Vidraçaria Cristal Fino Ltda",
                    "RJ",
                    "Rio de Janeiro",
                    3304557,
                    TaxRegime.PRESUMIDO,
                    true,
                    true,
                    4,
                    product("CF-VF4", "Vidro float incolor 4mm (m²)", "70052900", "M2", 8900, 30, 0),
                    product("CF-ESP4", "Espelho prata 4mm (m²)", "70099100", "M2", 14500, 20, 1000)),
            supplier(
                    "28175643",
                    "Espumas Nordeste Indústria Ltda",
                    "PE",
                    "Recife",
                    2611606,
                    TaxRegime.REAL,
                    true,
                    false,
                    4,
                    product("EN-D28", "Espuma D28 1,90x1,30x0,05", "39211390", "UN", 8900, 20, 500),
                    product("EN-D33", "Espuma D33 1,90x1,30x0,10", "39211390", "UN", 21900, 10, 500)),
            supplier(
                    "37402918",
                    "Tecelagem Bahia Têxtil Ltda",
                    "BA",
                    "Salvador",
                    2927408,
                    TaxRegime.REAL,
                    true,
                    true,
                    3,
                    product("BT-SUEDE-CZ", "Tecido suede cinza (m)", "54076100", "M", 3290, 60, 0),
                    product("BT-LINHO-BG", "Tecido linho bege (m)", "53091100", "M", 5890, 40, 0)),
            supplier(
                    "24619835",
                    "Elétrica Luz & Cia Materiais Elétricos Ltda",
                    "SP",
                    "Sorocaba",
                    3552205,
                    TaxRegime.PRESUMIDO,
                    false,
                    true,
                    3,
                    product("LC-LED12", "Lâmpada LED 12W bivolt", "85395200", "UN", 990, 50, 0, "0900500"),
                    product("LC-CAB25", "Cabo flexível 2,5mm (rolo 100m)", "85444900", "RL", 28900, 4, 0),
                    product("LC-PERF2", "Perfil de alumínio para fita LED 2m", "76042910", "UN", 3490, 30, 0)),
            supplier(
                    "309572840B7K",
                    "Ferramentas Pro Abrasivos Ltda",
                    "SC",
                    "Blumenau",
                    4202404,
                    TaxRegime.PRESUMIDO,
                    false,
                    false,
                    5,
                    product("FP-LIX120", "Lixa grão 120 (cx 50)", "68052000", "CX", 7990, 6, 0),
                    product("FP-BRO8", "Broca para madeira 8mm", "82075011", "UN", 1890, 20, 0),
                    product("FP-DS250", "Disco de serra 250mm 60 dentes", "82023100", "UN", 18900, 4, 0)));

    /** {@code base} é a raiz do CNPJ, que quer dizer a matriz (ordem 0001), ou a raiz com a ordem da filial. */
    private static Company company(String base, String name, String uf, String city, int cityCode) {
        String base12 = base.length() == 8 ? base + "0001" : base;
        return new Company(Cnpj.withCheckDigits(base12), name, uf, city, cityCode);
    }

    private static Supplier supplier(
            String base,
            String name,
            String uf,
            String city,
            int cityCode,
            TaxRegime regime,
            boolean industry,
            boolean reportsApproximateTaxes,
            int weight,
            Product... products) {
        return new Supplier(
                company(base, name, uf, city, cityCode),
                regime,
                industry,
                reportsApproximateTaxes,
                weight,
                List.of(products));
    }

    private static Product product(
            String code,
            String description,
            String ncm,
            String unit,
            long basePriceCents,
            int maxQuantity,
            int ipiBasisPoints) {
        return product(code, description, ncm, unit, basePriceCents, maxQuantity, ipiBasisPoints, null);
    }

    private static Product product(
            String code,
            String description,
            String ncm,
            String unit,
            long basePriceCents,
            int maxQuantity,
            int ipiBasisPoints,
            String cest) {
        return new Product(code, description, ncm, unit, basePriceCents, maxQuantity, ipiBasisPoints, cest);
    }
}
