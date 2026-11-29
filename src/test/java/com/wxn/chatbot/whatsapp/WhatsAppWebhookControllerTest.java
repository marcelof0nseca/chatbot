package com.wxn.chatbot.whatsapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.wxn.chatbot.dto.ConversaDoCliente;
import com.wxn.chatbot.dto.MensagemDoHistorico;
import com.wxn.chatbot.servico.CanalDoClienteService;

/** O webhook: o que a Meta manda vira uma fala para o Tino, e a resposta dele volta pelo WhatsApp. */
class WhatsAppWebhookControllerTest {

    private static final String SEGREDO = "chave-secreta";
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 28, 10, 0);

    private CanalDoClienteService canal;
    private WhatsAppCloudApi whatsApp;
    private WhatsAppWebhookController webhook;

    @BeforeEach
    void preparar() {
        canal = mock(CanalDoClienteService.class);
        whatsApp = mock(WhatsAppCloudApi.class);
        webhook = new WhatsAppWebhookController(canal, whatsApp,
                new WhatsAppPropriedades(true, "token", "123", "senha-do-webhook", SEGREDO, null));
    }

    private static String avisoDeMensagem(String id, String mensagem) {
        return """
                {"object":"whatsapp_business_account","entry":[{"id":"1","changes":[{"field":"messages","value":{
                  "messaging_product":"whatsapp",
                  "contacts":[{"profile":{"name":"Marcelo"},"wa_id":"558197188460"}],
                  "messages":[{"from":"558197188460","id":"%s","timestamp":"1764334800",%s}]
                }}]}]}""".formatted(id, mensagem);
    }

    private HttpStatus enviar(String json) {
        byte[] corpo = json.getBytes(StandardCharsets.UTF_8);
        return HttpStatus.valueOf(webhook.receber(corpo, AssinaturaDaMeta.assinar(corpo, SEGREDO))
                .getStatusCode().value());
    }

    private static ConversaDoCliente conversa(String situacao, List<String> opcoes, MensagemDoHistorico... mensagens) {
        return new ConversaDoCliente(1L, situacao, null, null, List.of(mensagens), opcoes);
    }

    private static MensagemDoHistorico doCliente(String texto) {
        return new MensagemDoHistorico("CLIENTE", "********8460", texto, AGORA);
    }

    private static MensagemDoHistorico doTino(String texto) {
        return new MensagemDoHistorico("CHATBOT", "Tino", texto, AGORA);
    }

    @Test
    @DisplayName("A Meta confirma o webhook com o token de verificação certo e recebe o desafio")
    void confirmacao() {
        assertEquals("12345", webhook.confirmar("subscribe", "senha-do-webhook", "12345").getBody());
        assertEquals(403, webhook.confirmar("subscribe", "outra", "12345").getStatusCode().value());
        assertEquals(403, webhook.confirmar(null, null, null).getStatusCode().value());
    }

    @Test
    @DisplayName("Texto do cliente vai para o Tino, e a resposta volta com as opções")
    void textoEResposta() {
        when(canal.receberMensagem("558197188460", "Marcelo", "oi")).thenReturn(conversa(
                "AGUARDANDO_CONSENTIMENTO", List.of("Sim", "Não"), doCliente("oi"), doTino("Olá! Eu sou o Tino.")));

        assertEquals(HttpStatus.OK, enviar(avisoDeMensagem("wamid.1", "\"type\":\"text\",\"text\":{\"body\":\"oi\"}")));

        verify(whatsApp).enviar("558197188460", "Olá! Eu sou o Tino.", List.of("Sim", "Não"));
    }

    @Test
    @DisplayName("Toque num item da lista chega como o rótulo inteiro da opção")
    void respostaDeLista() {
        when(canal.receberMensagem(anyString(), anyString(), anyString())).thenReturn(conversa("COM_BOT", List.of()));
        String lista = "\"type\":\"interactive\",\"interactive\":{\"type\":\"list_reply\","
                + "\"list_reply\":{\"id\":\"Chegou quebrado ou amassado\",\"title\":\"Chegou quebrado ou amas…\"}}";

        enviar(avisoDeMensagem("wamid.2", lista));

        verify(canal).receberMensagem("558197188460", "Marcelo", "Chegou quebrado ou amassado");
    }

    @Test
    @DisplayName("Foto vira a marcação [Foto], que a etapa da foto entende")
    void foto() {
        when(canal.receberMensagem(anyString(), anyString(), anyString())).thenReturn(conversa("COM_BOT", List.of()));

        enviar(avisoDeMensagem("wamid.3", "\"type\":\"image\",\"image\":{\"id\":\"MEDIA1\",\"mime_type\":\"image/jpeg\"}"));

        verify(canal).receberMensagem("558197188460", "Marcelo", "[Foto] imagem MEDIA1");
    }

    @Test
    @DisplayName("Aviso reenviado pela Meta, com o mesmo id, é atendido uma vez só")
    void semDuplicar() {
        when(canal.receberMensagem(anyString(), anyString(), anyString())).thenReturn(conversa("COM_BOT", List.of()));
        String aviso = avisoDeMensagem("wamid.4", "\"type\":\"text\",\"text\":{\"body\":\"oi\"}");

        enviar(aviso);
        enviar(aviso);

        verify(canal, times(1)).receberMensagem(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Com o caso no humano, o Tino não manda nada pelo WhatsApp")
    void quietoComHumano() {
        when(canal.receberMensagem(anyString(), anyString(), anyString())).thenReturn(
                conversa("COM_ATENDENTE", List.of(), doTino("Um atendente vai continuar daqui."), doCliente("alguém aí?")));

        enviar(avisoDeMensagem("wamid.5", "\"type\":\"text\",\"text\":{\"body\":\"alguém aí?\"}"));

        verify(whatsApp, never()).enviar(anyString(), anyString(), anyList());
    }

    @Test
    @DisplayName("Aviso de entrega não vira mensagem para o Tino")
    void avisoDeEntrega() {
        String entrega = """
                {"entry":[{"changes":[{"value":{"statuses":[{"id":"wamid.9","status":"failed",
                  "recipient_id":"558197188460","errors":[{"code":131030,"title":"Recipient not in allowed list"}]}]}}]}]}""";

        assertEquals(HttpStatus.OK, enviar(entrega));

        verify(canal, never()).receberMensagem(any(), any(), any());
    }

    @Test
    @DisplayName("Aviso sem a assinatura da Meta é recusado")
    void semAssinatura() {
        byte[] corpo = avisoDeMensagem("wamid.6", "\"type\":\"text\",\"text\":{\"body\":\"oi\"}")
                .getBytes(StandardCharsets.UTF_8);

        assertEquals(403, webhook.receber(corpo, null).getStatusCode().value());
        verify(canal, never()).receberMensagem(any(), any(), any());
    }

    @Test
    @DisplayName("Tipos que o Tino não trata (figurinha, áudio) chegam marcados pelo tipo")
    void tipoDesconhecido() {
        assertEquals("[sticker]", WhatsAppWebhookController.lerFala(Map.of("type", "sticker")));
        assertEquals("[audio]", WhatsAppWebhookController.lerFala(Map.of("type", "audio")));
    }
}
