package com.wxn.chatbot.whatsapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Como a resposta do Tino vira mensagem da Cloud API, dentro dos limites da Meta. */
class RespostaDoWhatsAppTest {

    private static final String PARA = "558197188460";

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return (Map<String, Object>) valor;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> lista(Object valor) {
        return (List<Map<String, Object>>) valor;
    }

    @Test
    @DisplayName("Sem opções, vai como texto simples")
    void texto() {
        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, "Obrigado pelo contato!", List.of());

        assertEquals("text", mensagem.get("type"));
        assertEquals(PARA, mensagem.get("to"));
        assertEquals("whatsapp", mensagem.get("messaging_product"));
        assertEquals("Obrigado pelo contato!", mapa(mensagem.get("text")).get("body"));
    }

    @Test
    @DisplayName("Até 3 opções curtas viram botões, e a lista numerada sai do corpo")
    void botoes() {
        String texto = "Posso ajudar em mais alguma coisa?\n\n1. Sim, outro assunto\n2. Não, era só isso";

        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, texto,
                List.of("Sim, outro assunto", "Não, era só isso"));

        Map<String, Object> interativa = mapa(mensagem.get("interactive"));
        assertEquals("button", interativa.get("type"));
        assertEquals("Posso ajudar em mais alguma coisa?", mapa(interativa.get("body")).get("text"));
        List<Map<String, Object>> botoes = lista(mapa(interativa.get("action")).get("buttons"));
        assertEquals(2, botoes.size());
        assertEquals("Sim, outro assunto", mapa(botoes.get(0).get("reply")).get("id"));
    }

    @Test
    @DisplayName("Com uma opção acima de 20 caracteres, os botões viram lista")
    void botaoLongoViraLista() {
        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, "Isso resolveu a sua dúvida?",
                List.of("Sim, resolveu", "Não, preciso de mais ajuda"));

        assertEquals("list", mapa(mensagem.get("interactive")).get("type"));
    }

    @Test
    @DisplayName("O menu de 6 assuntos vira lista; o id de cada item é o rótulo inteiro")
    void lista() {
        List<String> menu = List.of("Acompanhar um pedido", "Produto com defeito", "Trocar um produto",
                "Cancelar uma compra", "Pagamento", "Falar com um atendente");

        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, "Sobre o que você quer falar?", menu);

        Map<String, Object> interativa = mapa(mensagem.get("interactive"));
        assertEquals("list", interativa.get("type"));
        Map<String, Object> acao = mapa(interativa.get("action"));
        assertEquals(RespostaDoWhatsApp.BOTAO_DA_LISTA, acao.get("button"));
        List<Map<String, Object>> itens = lista(lista(acao.get("sections")).get(0).get("rows"));
        assertEquals(6, itens.size());
        assertEquals("Falar com um atendente", itens.get(5).get("id"));
    }

    @Test
    @DisplayName("Rótulo longo é encurtado no título, mas o id guarda o rótulo inteiro")
    void rotuloLongo() {
        List<String> opcoes = List.of("Chegou quebrado ou amassado", "Não funciona direito",
                "Veio diferente do que comprei");

        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, "O que aconteceu?", opcoes);

        List<Map<String, Object>> itens = lista(lista(mapa(mapa(mensagem.get("interactive")).get("action"))
                .get("sections")).get(0).get("rows"));
        String titulo = (String) itens.get(0).get("title");
        assertTrue(titulo.length() <= RespostaDoWhatsApp.MAX_TITULO_DO_ITEM, titulo);
        assertEquals("Chegou quebrado ou amassado", itens.get(0).get("id"));
        assertEquals("Chegou quebrado ou amassado", itens.get(0).get("description"));
    }

    @Test
    @DisplayName("Na etapa da foto, o botão \"Enviar foto\" some: a foto vai pelo clipe do WhatsApp")
    void semBotaoDeFoto() {
        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, "Pode me mandar uma foto?",
                List.of("Enviar foto", "Não consigo enviar agora"));

        List<Map<String, Object>> itens = lista(lista(mapa(mapa(mensagem.get("interactive")).get("action"))
                .get("sections")).get(0).get("rows"));
        assertEquals(1, itens.size());
        assertEquals("Não consigo enviar agora", itens.get(0).get("id"));
    }

    @Test
    @DisplayName("Corpo acima do limite da mensagem interativa vai como texto, com as opções numeradas")
    void corpoLongo() {
        String longo = "x".repeat(1100) + "\n\n1. Sim\n2. Não";

        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(PARA, longo, List.of("Sim", "Não"));

        assertEquals("text", mensagem.get("type"));
        assertTrue(((String) mapa(mensagem.get("text")).get("body")).endsWith("2. Não"));
    }

    @Test
    @DisplayName("Só tira a lista numerada quando ela é exatamente a das opções")
    void tiraSoALista() {
        assertEquals("Pergunta", RespostaDoWhatsApp.semOpcoesNumeradas("Pergunta\n\n1. A\n2. B", List.of("A", "B")));
        assertEquals("Texto 1. A", RespostaDoWhatsApp.semOpcoesNumeradas("Texto 1. A", List.of("A", "B")));
        assertFalse(RespostaDoWhatsApp.semOpcoesNumeradas("Pergunta\n\n1. A\n2. B", List.of("A")).isBlank());
    }
}
