package com.wxn.chatbot.whatsapp;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Envia as mensagens do Tino pela WhatsApp Cloud API: um POST para
 * /{versao}/{phone-number-id}/messages na Graph API.
 *
 * Uma falha no envio e registrada e nao derruba o atendimento: a conversa ja
 * esta gravada, e o atendente ve tudo no painel.
 */
@Component
@ConditionalOnProperty(prefix = "tino.whatsapp", name = "ativo", havingValue = "true")
public class WhatsAppCloudApi {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppCloudApi.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final WhatsAppPropriedades propriedades;
    private final RestClient graph;

    public WhatsAppCloudApi(WhatsAppPropriedades propriedades) {
        this.propriedades = propriedades;
        this.graph = RestClient.builder().baseUrl("https://graph.facebook.com").build();
        if (propriedades.token().isBlank() || propriedades.phoneNumberId().isBlank()) {
            log.warn("WhatsApp ligado sem token ou sem Phone number ID: o Tino recebe as mensagens, "
                    + "mas não consegue responder. Confira WHATSAPP_TOKEN e WHATSAPP_PHONE_NUMBER_ID.");
        }
    }

    /** Uma mensagem do Tino, com as opcoes como botoes ou lista quando couberem. */
    public void enviar(String para, String texto, List<String> opcoes) {
        Map<String, Object> mensagem = RespostaDoWhatsApp.montar(para, texto, opcoes);
        try {
            graph.post()
                    .uri("/{versao}/{numero}/messages", propriedades.versaoDaApi(), propriedades.phoneNumberId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + propriedades.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JSON.writeValueAsString(mensagem))
                    .retrieve()
                    .toBodilessEntity();
            log.info("WhatsApp: mensagem do tipo {} enviada para {}", mensagem.get("type"), mascarar(para));
        } catch (RestClientResponseException e) {
            // A Meta explica o motivo no corpo: token vencido, numero fora da lista de teste...
            log.error("WhatsApp recusou o envio para {}: HTTP {} {}", mascarar(para),
                    e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            log.error("WhatsApp: não foi possível falar com a Meta: {}", e.getMessage());
        }
    }

    /** Telefone nos registros so com o final, como no painel. */
    static String mascarar(String telefone) {
        if (telefone == null || telefone.length() <= 4) {
            return "****";
        }
        return "*".repeat(telefone.length() - 4) + telefone.substring(telefone.length() - 4);
    }
}
