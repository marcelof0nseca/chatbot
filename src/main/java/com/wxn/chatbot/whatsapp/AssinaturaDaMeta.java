package com.wxn.chatbot.whatsapp;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Confere o cabecalho X-Hub-Signature-256 que a Meta manda em cada aviso: um
 * HMAC-SHA256 do corpo, com a chave secreta do App. Sem isso, qualquer pessoa
 * que descobrisse o endereco do webhook poderia falar com o Tino fingindo ser
 * um cliente.
 */
final class AssinaturaDaMeta {

    private static final String PREFIXO = "sha256=";

    private AssinaturaDaMeta() {
    }

    /**
     * @return true se a assinatura bate com o corpo. Sem chave secreta
     *         configurada (testes locais), nao ha o que conferir.
     */
    static boolean confere(byte[] corpo, String cabecalho, String chaveSecreta) {
        if (chaveSecreta == null || chaveSecreta.isBlank()) {
            return true;
        }
        if (cabecalho == null || !cabecalho.startsWith(PREFIXO)) {
            return false;
        }
        byte[] esperada = calcular(corpo, chaveSecreta);
        byte[] recebida;
        try {
            recebida = HexFormat.of().parseHex(cabecalho.substring(PREFIXO.length()));
        } catch (IllegalArgumentException e) {
            return false;
        }
        // Comparacao em tempo constante: nao revela quantos bytes acertou.
        return MessageDigest.isEqual(esperada, recebida);
    }

    static String assinar(byte[] corpo, String chaveSecreta) {
        return PREFIXO + HexFormat.of().formatHex(calcular(corpo, chaveSecreta));
    }

    private static byte[] calcular(byte[] corpo, String chaveSecreta) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(chaveSecreta.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(corpo);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Não foi possível calcular a assinatura.", e);
        }
    }
}
