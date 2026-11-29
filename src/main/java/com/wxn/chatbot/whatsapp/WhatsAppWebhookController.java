package com.wxn.chatbot.whatsapp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.wxn.chatbot.dominio.EtapaDeFoto;
import com.wxn.chatbot.dto.ConversaDoCliente;
import com.wxn.chatbot.dto.MensagemDoHistorico;
import com.wxn.chatbot.servico.CanalDoClienteService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * O webhook da WhatsApp Cloud API: a porta por onde a Meta entrega as
 * mensagens dos clientes.
 *
 * Cada mensagem vai para o CanalDoClienteService, o mesmo servico que o
 * simulador usa, e a resposta do Tino volta pelo WhatsAppCloudApi. O resto do
 * sistema (fluxos, fila, transferencia) nao sabe de onde a mensagem veio.
 *
 * A Meta tambem manda aqui os avisos de entrega (enviada, entregue, lida,
 * falhou). Eles sao registrados no console: e o jeito de saber por que uma
 * mensagem nao chegou ao celular.
 */
@RestController
@RequestMapping("/webhook/whatsapp")
@ConditionalOnProperty(prefix = "tino.whatsapp", name = "ativo", havingValue = "true")
public class WhatsAppWebhookController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookController.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Quantos ids de mensagem lembrar: a Meta reenvia o aviso se nao recebe 200 a tempo. */
    private static final int IDS_LEMBRADOS = 1000;

    private final CanalDoClienteService canal;
    private final WhatsAppCloudApi whatsApp;
    private final WhatsAppPropriedades propriedades;
    private final Set<String> jaRecebidas = Collections.synchronizedSet(Collections.newSetFromMap(
            new LinkedHashMap<>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> maisAntiga) {
                    return size() > IDS_LEMBRADOS;
                }
            }));

    public WhatsAppWebhookController(CanalDoClienteService canal, WhatsAppCloudApi whatsApp,
            WhatsAppPropriedades propriedades) {
        this.canal = canal;
        this.whatsApp = whatsApp;
        this.propriedades = propriedades;
        if (propriedades.appSecret().isBlank()) {
            log.warn("WhatsApp ligado sem WHATSAPP_APP_SECRET: a assinatura da Meta não está sendo conferida.");
        }
    }

    /**
     * Confirmacao do webhook: ao salvar o endereco no painel da Meta, ela chama
     * este GET com o token de verificacao e espera o desafio de volta.
     */
    @GetMapping
    public ResponseEntity<String> confirmar(
            @RequestParam(name = "hub.mode", required = false) String modo,
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @RequestParam(name = "hub.challenge", required = false) String desafio) {
        boolean confere = "subscribe".equals(modo)
                && !propriedades.verifyToken().isBlank()
                && propriedades.verifyToken().equals(token);
        if (!confere) {
            log.warn("WhatsApp: confirmação do webhook recusada. Confira se o token de verificação no "
                    + "painel da Meta é igual a WHATSAPP_VERIFY_TOKEN.");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        log.info("WhatsApp: webhook confirmado pela Meta.");
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(desafio);
    }

    /** Mensagens e avisos de entrega. Responde 200 logo: a Meta reenvia o que nao for confirmado. */
    @PostMapping
    public ResponseEntity<Void> receber(
            @RequestBody byte[] corpo,
            @RequestHeader(name = "X-Hub-Signature-256", required = false) String assinatura) {
        log.info("WhatsApp: aviso recebido da Meta ({} bytes).", corpo.length);
        if (!AssinaturaDaMeta.confere(corpo, assinatura, propriedades.appSecret())) {
            log.warn("WhatsApp: aviso com assinatura inválida, ignorado.");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Map<?, ?> aviso;
        try {
            aviso = JSON.readValue(corpo, Map.class);
        } catch (JacksonException e) {
            log.warn("WhatsApp: aviso que não é JSON, ignorado: {}", e.getOriginalMessage());
            return ResponseEntity.badRequest().build();
        }
        for (Object entrada : lista(aviso.get("entry"))) {
            for (Object mudanca : lista(mapa(entrada).get("changes"))) {
                tratar(mapa(mapa(mudanca).get("value")));
            }
        }
        return ResponseEntity.ok().build();
    }

    private void tratar(Map<?, ?> valor) {
        for (Object situacao : lista(valor.get("statuses"))) {
            registrarEntrega(mapa(situacao));
        }
        String nome = texto(mapa(mapa(primeiro(valor.get("contacts"))).get("profile")).get("name"));
        for (Object mensagem : lista(valor.get("messages"))) {
            atender(mapa(mensagem), nome);
        }
    }

    private void atender(Map<?, ?> mensagem, String nome) {
        String id = texto(mensagem.get("id"));
        if (id != null && !jaRecebidas.add(id)) {
            return; // a Meta reenviou um aviso que ja foi atendido
        }
        String telefone = texto(mensagem.get("from"));
        String fala = lerFala(mensagem);
        if (telefone == null || fala == null || fala.isBlank()) {
            return;
        }
        try {
            ConversaDoCliente conversa = canal.receberMensagem(telefone, nome, fala);
            List<MensagemDoHistorico> respostas = respostasDoTino(conversa);
            for (int i = 0; i < respostas.size(); i++) {
                boolean ultima = i == respostas.size() - 1;
                whatsApp.enviar(telefone, respostas.get(i).conteudo(), ultima ? conversa.opcoes() : List.of());
            }
        } catch (RuntimeException e) {
            log.error("WhatsApp: erro ao atender a mensagem de {}: {}", WhatsAppCloudApi.mascarar(telefone),
                    e.getMessage(), e);
        }
    }

    /**
     * O que o cliente disse, do jeito que o Tino entende. Botao e item de lista
     * chegam com o id, que e o rotulo inteiro da opcao; a foto vira a marcacao
     * [Foto], como no simulador.
     */
    static String lerFala(Map<?, ?> mensagem) {
        String tipo = String.valueOf(mensagem.get("type"));
        return switch (tipo) {
            case "text" -> texto(mapa(mensagem.get("text")).get("body"));
            case "interactive" -> {
                Map<?, ?> interativa = mapa(mensagem.get("interactive"));
                Map<?, ?> resposta = mapa(interativa.containsKey("button_reply")
                        ? interativa.get("button_reply")
                        : interativa.get("list_reply"));
                String rotulo = texto(resposta.get("id"));
                yield rotulo != null ? rotulo : texto(resposta.get("title"));
            }
            case "button" -> texto(mapa(mensagem.get("button")).get("text"));
            case "image" -> EtapaDeFoto.MARCA_DE_FOTO + " imagem " + texto(mapa(mensagem.get("image")).get("id"));
            default -> "[" + tipo + "]";
        };
    }

    /** As mensagens que o Tino escreveu depois da ultima fala do cliente. Com um atendente, nenhuma. */
    private static List<MensagemDoHistorico> respostasDoTino(ConversaDoCliente conversa) {
        List<MensagemDoHistorico> mensagens = conversa.mensagens();
        List<MensagemDoHistorico> respostas = new ArrayList<>();
        for (int i = mensagens.size() - 1; i >= 0; i--) {
            MensagemDoHistorico mensagem = mensagens.get(i);
            if ("CLIENTE".equals(mensagem.autor())) {
                break;
            }
            if ("CHATBOT".equals(mensagem.autor())) {
                respostas.add(0, mensagem);
            }
        }
        return respostas;
    }

    private void registrarEntrega(Map<?, ?> situacao) {
        String estado = texto(situacao.get("status"));
        String para = WhatsAppCloudApi.mascarar(texto(situacao.get("recipient_id")));
        List<?> erros = lista(situacao.get("errors"));
        if (erros.isEmpty()) {
            log.info("WhatsApp: mensagem {} para {}", estado, para);
            return;
        }
        for (Object erro : erros) {
            Map<?, ?> detalhe = mapa(erro);
            log.warn("WhatsApp: mensagem {} para {}. Erro {}: {} {}", estado, para, detalhe.get("code"),
                    detalhe.get("title"), mapa(detalhe.get("error_data")).get("details"));
        }
    }

    // ---------- leitura do JSON da Meta, sem quebrar com campo ausente ----------

    private static Map<?, ?> mapa(Object valor) {
        return valor instanceof Map<?, ?> m ? m : Map.of();
    }

    private static List<?> lista(Object valor) {
        return valor instanceof List<?> l ? l : List.of();
    }

    private static Object primeiro(Object valor) {
        List<?> itens = lista(valor);
        return itens.isEmpty() ? null : itens.get(0);
    }

    private static String texto(Object valor) {
        return valor == null ? null : String.valueOf(valor);
    }
}
