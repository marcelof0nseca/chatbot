package com.wxn.chatbot.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import com.wxn.chatbot.whatsapp.WhatsAppPropriedades;

/**
 * Carrega as credenciais do WhatsApp. O webhook e o envio so existem com
 * tino.whatsapp.ativo=true; sem isso, o projeto roda como antes, pelo simulador.
 */
@Configuration
@EnableConfigurationProperties(WhatsAppPropriedades.class)
public class WhatsAppConfig {
}
