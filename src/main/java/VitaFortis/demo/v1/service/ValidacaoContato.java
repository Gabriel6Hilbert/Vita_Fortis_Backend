package VitaFortis.demo.v1.service;

import java.util.Set;

/** Regras de formato compartilhadas pelo cadastro e pela revisão do pedido. */
public final class ValidacaoContato {
    public static final String CEP = "(?!([0-9])\\1{7})[0-9]{8}";
    public static final String UF = "(?i:AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)";
    public static final String NUMERO = "(?i:(?:[0-9]+[a-z]?)|s\\s*/\\s*n)";
    public static final String TELEFONE = "^$|^(?:\\+?55[ .-]?)?\\(?[1-9][0-9]\\)?[ .-]?(?:9[0-9]{4}|[2-5][0-9]{3})[ .-]?[0-9]{4}$";
    private static final Set<String> DDDS = Set.of("11", "12", "13", "14", "15", "16", "17", "18", "19",
            "21", "22", "24", "27", "28", "31", "32", "33", "34", "35", "37", "38",
            "41", "42", "43", "44", "45", "46", "47", "48", "49", "51", "53", "54", "55",
            "61", "62", "63", "64", "65", "66", "67", "68", "69", "71", "73", "74", "75", "77", "79",
            "81", "82", "83", "84", "85", "86", "87", "88", "89", "91", "92", "93", "94", "95", "96", "97", "98", "99");

    private ValidacaoContato() {}

    public static void endereco(String cep, String uf, String numero) {
        if (cep == null || !cep.matches(CEP)) throw new IllegalArgumentException("Informe um CEP válido com oito dígitos.");
        if (uf == null || !uf.matches(UF)) throw new IllegalArgumentException("Selecione uma UF brasileira válida.");
        if (numero == null || !numero.trim().matches(NUMERO)) throw new IllegalArgumentException("Informe um número não negativo ou s/n.");
    }

    public static String telefone(String valor) {
        if (valor == null || valor.isBlank()) return null;
        String telefone = valor.trim();
        String digitos = telefone.replaceAll("\\D", "");
        if (digitos.length() > 11 && digitos.startsWith("55")) digitos = digitos.substring(2);
        if (!telefone.matches(TELEFONE) || digitos.length() < 10 || !DDDS.contains(digitos.substring(0, 2))) {
            throw new IllegalArgumentException("Informe um telefone válido com DDD, por exemplo (31) 98888-7777, ou deixe em branco.");
        }
        return telefone;
    }
}
