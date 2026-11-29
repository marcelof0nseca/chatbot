package com.wxn.chatbot.whatsapp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.wxn.chatbot.dominio.EtapaDeFoto;

/**
 * Monta a mensagem que a Cloud API envia, a partir do texto do Tino e das
 * opcoes da pergunta.
 *
 * Os limites sao da Meta: ate 3 botoes de ate 20 caracteres, ou uma lista de
 * ate 10 itens de ate 24 caracteres, com corpo de ate 1024 caracteres. O que
 * nao cabe vai como texto, com as opcoes numeradas, que o Tino tambem entende.
 *
 * O id de cada opcao e o rotulo inteiro: quando o cliente toca, o webhook
 * recebe o id de volta e o Tino le exatamente o rotulo, mesmo que o titulo
 * tenha sido encurtado para caber.
 */
final class RespostaDoWhatsApp {

    static final int MAX_BOTOES = 3;
    static final int MAX_TITULO_DO_BOTAO = 20;
    static final int MAX_ITENS_DA_LISTA = 10;
    static final int MAX_TITULO_DO_ITEM = 24;
    static final int MAX_DESCRICAO_DO_ITEM = 72;
    static final int MAX_CORPO_INTERATIVO = 1024;
    static final int MAX_TEXTO = 4096;
    static final String BOTAO_DA_LISTA = "Ver opções";

    private RespostaDoWhatsApp() {
    }

    static Map<String, Object> montar(String para, String texto, List<String> opcoes) {
        List<String> todas = opcoes == null ? List.of() : opcoes;
        // No WhatsApp, a foto e mandada pelo clipe do proprio aplicativo: nao precisa de botao.
        List<String> respostas = todas.stream().filter(o -> !EtapaDeFoto.ENVIAR.equals(o)).toList();
        String corpo = semOpcoesNumeradas(texto, todas);

        if (respostas.isEmpty() || corpo.length() > MAX_CORPO_INTERATIVO || respostas.size() > MAX_ITENS_DA_LISTA) {
            return texto(para, texto);
        }
        boolean cabemEmBotoes = respostas.size() <= MAX_BOTOES
                && respostas.stream().allMatch(o -> o.length() <= MAX_TITULO_DO_BOTAO);
        return cabemEmBotoes ? botoes(para, corpo, respostas) : lista(para, corpo, respostas);
    }

    private static Map<String, Object> texto(String para, String texto) {
        Map<String, Object> mensagem = base(para, "text");
        mensagem.put("text", Map.of("body", cortar(texto, MAX_TEXTO), "preview_url", false));
        return mensagem;
    }

    private static Map<String, Object> botoes(String para, String corpo, List<String> respostas) {
        List<Map<String, Object>> botoes = new ArrayList<>();
        for (String resposta : respostas) {
            botoes.add(Map.of("type", "reply", "reply", Map.of("id", resposta, "title", resposta)));
        }
        Map<String, Object> interativa = new LinkedHashMap<>();
        interativa.put("type", "button");
        interativa.put("body", Map.of("text", corpo));
        interativa.put("action", Map.of("buttons", botoes));
        return comInterativa(para, interativa);
    }

    private static Map<String, Object> lista(String para, String corpo, List<String> respostas) {
        List<Map<String, Object>> itens = new ArrayList<>();
        for (String resposta : respostas) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", resposta);
            item.put("title", cortar(resposta, MAX_TITULO_DO_ITEM));
            if (resposta.length() > MAX_TITULO_DO_ITEM) {
                item.put("description", cortar(resposta, MAX_DESCRICAO_DO_ITEM));
            }
            itens.add(item);
        }
        Map<String, Object> interativa = new LinkedHashMap<>();
        interativa.put("type", "list");
        interativa.put("body", Map.of("text", corpo));
        interativa.put("action", Map.of(
                "button", BOTAO_DA_LISTA,
                "sections", List.of(Map.of("title", "Opções", "rows", itens))));
        return comInterativa(para, interativa);
    }

    private static Map<String, Object> comInterativa(String para, Map<String, Object> interativa) {
        Map<String, Object> mensagem = base(para, "interactive");
        mensagem.put("interactive", interativa);
        return mensagem;
    }

    private static Map<String, Object> base(String para, String tipo) {
        Map<String, Object> mensagem = new LinkedHashMap<>();
        mensagem.put("messaging_product", "whatsapp");
        mensagem.put("recipient_type", "individual");
        mensagem.put("to", para);
        mensagem.put("type", tipo);
        return mensagem;
    }

    /**
     * O Tino escreve as opcoes numeradas no fim do texto, para canais so de
     * texto. Com botoes, a lista numerada seria repetida: sai do corpo.
     */
    static String semOpcoesNumeradas(String texto, List<String> opcoes) {
        if (texto == null) {
            return "";
        }
        if (opcoes == null || opcoes.isEmpty()) {
            return texto;
        }
        StringBuilder numeradas = new StringBuilder("\n");
        for (int i = 0; i < opcoes.size(); i++) {
            numeradas.append("\n").append(i + 1).append(". ").append(opcoes.get(i));
        }
        String sufixo = numeradas.toString();
        return texto.endsWith(sufixo) ? texto.substring(0, texto.length() - sufixo.length()) : texto;
    }

    private static String cortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1).strip() + "…";
    }
}
