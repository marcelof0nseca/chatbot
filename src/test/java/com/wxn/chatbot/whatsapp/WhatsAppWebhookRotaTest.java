package com.wxn.chatbot.whatsapp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.wxn.chatbot.config.WhatsAppConfig;
import com.wxn.chatbot.servico.CanalDoClienteService;

/** Com o WhatsApp ligado, a rota existe e a confirmação usa os parâmetros hub.* da Meta. */
@WebMvcTest(controllers = WhatsAppWebhookController.class, properties = {
        "tino.whatsapp.ativo=true",
        "tino.whatsapp.verify-token=senha-do-webhook"
})
@Import(WhatsAppConfig.class)
class WhatsAppWebhookRotaTest {

    @Autowired
    private MockMvc http;

    @MockitoBean
    private CanalDoClienteService canal;

    @MockitoBean
    private WhatsAppCloudApi whatsApp;

    @Test
    @DisplayName("GET /webhook/whatsapp devolve o desafio quando o token confere")
    void confirmacao() throws Exception {
        http.perform(get("/webhook/whatsapp")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "senha-do-webhook")
                        .param("hub.challenge", "987"))
                .andExpect(status().isOk())
                .andExpect(content().string("987"));

        http.perform(get("/webhook/whatsapp")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "errado")
                        .param("hub.challenge", "987"))
                .andExpect(status().isForbidden());
    }
}
