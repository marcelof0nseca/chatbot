package com.wxn.chatbot.whatsapp;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * As credenciais da WhatsApp Cloud API (Meta). Vem de variaveis de ambiente,
 * nunca do repositorio: ver o bloco "WhatsApp" em application.properties.
 *
 * @param ativo         liga o webhook e o envio; desligado, o Tino so fala pelo simulador
 * @param token         token de acesso (o temporario do painel ou o permanente, de um usuario do sistema)
 * @param phoneNumberId identificacao do numero que envia, mostrada na Configuracao da API
 * @param verifyToken   senha inventada pelo grupo, que a Meta repete ao confirmar o webhook
 * @param appSecret     chave secreta do App: confere que o aviso veio mesmo da Meta
 * @param versaoDaApi   versao da Graph API, como v27.0 (a que o painel da Meta mostra)
 */
@ConfigurationProperties(prefix = "tino.whatsapp")
public record WhatsAppPropriedades(
        boolean ativo,
        String token,
        String phoneNumberId,
        String verifyToken,
        String appSecret,
        String versaoDaApi) {

    public WhatsAppPropriedades {
        token = semEspacos(token);
        phoneNumberId = semEspacos(phoneNumberId);
        verifyToken = semEspacos(verifyToken);
        appSecret = semEspacos(appSecret);
        versaoDaApi = versaoDaApi == null || versaoDaApi.isBlank() ? "v27.0" : versaoDaApi.strip();
    }

    private static String semEspacos(String valor) {
        return valor == null ? "" : valor.strip();
    }
}
