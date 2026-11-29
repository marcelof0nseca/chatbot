package com.wxn.chatbot.whatsapp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** O cabeçalho X-Hub-Signature-256 prova que o aviso veio da Meta. */
class AssinaturaDaMetaTest {

    private static final byte[] CORPO = "{\"entry\":[]}".getBytes(StandardCharsets.UTF_8);
    private static final String CHAVE = "chave-secreta-do-app";

    @Test
    @DisplayName("Assinatura certa é aceita")
    void certa() {
        assertTrue(AssinaturaDaMeta.confere(CORPO, AssinaturaDaMeta.assinar(CORPO, CHAVE), CHAVE));
    }

    @Test
    @DisplayName("Assinatura de outra chave, de outro corpo, ausente ou malformada é recusada")
    void errada() {
        byte[] outroCorpo = "{\"entry\":[1]}".getBytes(StandardCharsets.UTF_8);

        assertFalse(AssinaturaDaMeta.confere(CORPO, AssinaturaDaMeta.assinar(CORPO, "outra"), CHAVE));
        assertFalse(AssinaturaDaMeta.confere(outroCorpo, AssinaturaDaMeta.assinar(CORPO, CHAVE), CHAVE));
        assertFalse(AssinaturaDaMeta.confere(CORPO, null, CHAVE));
        assertFalse(AssinaturaDaMeta.confere(CORPO, "sha256=nao-e-hex", CHAVE));
    }

    @Test
    @DisplayName("Sem chave configurada (teste local), não há o que conferir")
    void semChave() {
        assertTrue(AssinaturaDaMeta.confere(CORPO, null, ""));
    }
}
