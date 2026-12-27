package com.nfeinsights.nfe;

/**
 * Dígito verificador do CNPJ e da chave de acesso, que podem ter letras desde julho de 2026. Cada caractere vale o
 * código ASCII menos 48: os números continuam valendo eles mesmos, e as letras vão de A = 17 a Z = 42.
 *
 * <p>Fontes: manual <a
 * href="https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/documentos-tecnicos/cnpj/manual-dv-cnpj.pdf">Cálculo
 * dos dígitos verificadores de CNPJ alfanumérico</a>, da Receita Federal, e <a
 * href="https://www.nfe.fazenda.gov.br/portal/exibirArquivo.aspx?conteudo=5ZkvIZt10mQ=">Nota Técnica Conjunta
 * 2025.001</a>, itens 2 (CNPJ) e 5 (chave de acesso).
 */
final class CheckDigit {

    private CheckDigit() {}

    /** Módulo 11 com pesos de 2 a 9, da direita para a esquerda; resto 0 ou 1 resulta em dígito 0. */
    static int of(String body) {
        int sum = 0;
        int weight = 2;
        for (int i = body.length() - 1; i >= 0; i--) {
            sum += (body.charAt(i) - '0') * weight;
            weight = weight == 9 ? 2 : weight + 1;
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }
}
