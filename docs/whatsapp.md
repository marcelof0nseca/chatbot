# WhatsApp de verdade — Tino

O Tino atende pelo simulador (`painel/simulador.html`) sem nenhuma configuração. Este guia liga o **WhatsApp de verdade**, pela WhatsApp Cloud API da Meta, usando o **número de teste gratuito** que a Meta dá a cada App.

O webhook entrega cada mensagem ao mesmo `CanalDoClienteService` que o simulador usa. Fluxos guiados, fila, transferência e painel funcionam igual; só muda o canal.

---

## 1. O que você precisa

| O quê | Para quê |
|---|---|
| Conta de desenvolvedor da Meta | Criar o App. Conta do Facebook muito nova pode ser bloqueada por algumas horas |
| Um App com o caso de uso **"Conectar-se com clientes pelo WhatsApp"** | Dá o número de teste |
| Seu celular com WhatsApp | Conversar com o Tino. Não precisa de chip novo |
| [ngrok](https://ngrok.com/) | Dar à Meta um endereço HTTPS que chega no seu computador |

O número de teste só conversa com **até 5 números cadastrados**. Em teste, não há cobrança.

**Atenção, Brasil:** o número de teste é americano, e a Meta bloqueia contas novas de fora do Brasil de enviar mensagens para números brasileiros (erro 130497). Com o número de teste, a mensagem do cliente chega ao Tino, mas a resposta não é entregue. Para conversar de verdade com celulares brasileiros, registre um número brasileiro na Etapa 2 do painel.

## 2. Criar o App na Meta

1. Em **https://developers.facebook.com/apps/**, clique em **Criar aplicativo**.
2. Nome: `Tino`. Caso de uso: só **Conectar-se com clientes pelo WhatsApp**.
3. Portfólio empresarial: crie um (por exemplo, `Tino`). Não precisa de CNPJ nem de verificação para o número de teste. Em "Verificar empresa", escolha **Verificar mais tarde**.
4. No painel do App: **Casos de uso → Personalizar → Etapa 1. Experimente**.
   - Anote o **Phone Number ID**.
   - Em **Destinatário**, cadastre o seu celular (+55, DDD) e confirme o código que chega no WhatsApp.
   - **Gerar token** dá um token que vale menos de 24 horas. Para não precisar gerar todo dia, crie um token permanente: em **https://business.facebook.com/settings/system-users**, adicione um usuário do sistema (Administrador), atribua o App e a conta do WhatsApp e gere o token com validade **Nunca** e as permissões `whatsapp_business_messaging` e `whatsapp_business_management`.
5. Em **Configurações do app → Básico**, copie a **Chave secreta do app** (App Secret).
6. Invente um **token de verificação**, como uma senha: `tino-grupo10-2026`.

**Token e chave secreta não entram no repositório, nem em print, nem em mensagem de grupo.** Ficam só nas variáveis de ambiente da sua máquina.

## 3. Subir o Tino com o WhatsApp ligado

No PowerShell, na pasta do projeto (as variáveis valem só para esse terminal):

```powershell
$env:WHATSAPP_ATIVO = "true"
$env:WHATSAPP_TOKEN = "cole-o-token-aqui"
$env:WHATSAPP_PHONE_NUMBER_ID = "cole-o-phone-number-id-aqui"
$env:WHATSAPP_VERIFY_TOKEN = "tino-grupo10-2026"
$env:WHATSAPP_APP_SECRET = "cole-a-chave-secreta-aqui"
.\mvnw.cmd spring-boot:run
```

Linux e macOS: troque `$env:NOME = "valor"` por `export NOME="valor"`.

## 4. Abrir o túnel

1. Crie a conta em **https://ngrok.com/**, baixe em **https://ngrok.com/download** e rode uma vez:
   ```powershell
   ngrok config add-authtoken SEU_TOKEN_DO_NGROK
   ```
2. No painel do ngrok, em **Domains**, pegue o domínio fixo gratuito (algo como `tino-grupo10.ngrok-free.app`).
3. Num **segundo terminal**, com o Tino no ar:
   ```powershell
   ngrok http 8080 --url=tino-grupo10.ngrok-free.app
   ```

## 5. Ligar o webhook na Meta

1. No painel do App: **WhatsApp → Configuração → Webhook → Editar**.
2. **URL de retorno:** `https://tino-grupo10.ngrok-free.app/webhook/whatsapp`
3. **Token de verificação:** o mesmo de `WHATSAPP_VERIFY_TOKEN`.
4. **Verificar e salvar.** No terminal do Tino aparece `WhatsApp: webhook confirmado pela Meta.`
5. Em **Campos do webhook**, assine **`messages`**.

## 6. Testar

Do seu celular, mande "oi" para o número de teste. O Tino responde com o aviso de privacidade e os botões **Sim** e **Não**. A partir daí, a conversa segue como no simulador: o menu vira uma lista, as escolhas viram botões, e a foto vai pelo clipe do próprio WhatsApp. O caso aparece na fila do painel como qualquer outro.

---

## Como funciona

| Peça | Papel |
|---|---|
| `WhatsAppWebhookController` | `GET /webhook/whatsapp` confirma o webhook; `POST` recebe mensagens e avisos de entrega |
| `AssinaturaDaMeta` | Confere o `X-Hub-Signature-256` com a chave secreta: só a Meta fala com o Tino |
| `WhatsAppCloudApi` | Envia a resposta pela Graph API (`/{versão}/{phone-number-id}/messages`) |
| `RespostaDoWhatsApp` | Transforma as opções do Tino em botões (até 3, até 20 caracteres) ou lista (até 10, até 24); o que não cabe vai como texto numerado |
| `WhatsAppPropriedades` | As credenciais, lidas das variáveis de ambiente |

- **Desligado por padrão.** Sem `WHATSAPP_ATIVO=true`, o webhook nem existe, e o projeto roda como antes.
- **Botão devolve o rótulo inteiro.** O `id` de cada botão ou item de lista é o rótulo da opção. Mesmo com o título encurtado para caber, o Tino recebe exatamente o que oferece.
- **Foto.** A imagem chega como `[Foto] imagem <id>`, a mesma marcação do simulador. O arquivo não é baixado nem guardado.
- **Aviso repetido.** A Meta reenvia o aviso se não recebe resposta a tempo; o webhook lembra os últimos 1000 ids e não atende duas vezes.
- **Com um atendente, o Tino fica quieto.** A fala é registrada para a Tela 7, e nada é enviado.

## Se algo der errado

O terminal do Tino mostra o que a Meta respondeu.

| No terminal | O que fazer |
|---|---|
| `confirmação do webhook recusada` | O token de verificação do painel da Meta é diferente de `WHATSAPP_VERIFY_TOKEN` |
| `aviso com assinatura inválida` | `WHATSAPP_APP_SECRET` não é a chave secreta deste App |
| `recusou o envio ... HTTP 401` | Token vencido (o temporário dura menos de 24 h) ou copiado errado |
| `Erro 131030: Recipient not in allowed list` | O celular não está na lista de destinatários do número de teste |
| `Erro 131047` | Passaram 24 horas desde a última mensagem do cliente: a Meta só deixa responder livremente dentro dessa janela |
| `Erro 130497: Business account is restricted from messaging users in this country` | O número de teste é americano (+1 555), e a Meta bloqueia contas novas de fora do Brasil de enviar para números brasileiros. A mensagem do cliente chega ao Tino, mas a resposta não é entregue. Para o Brasil, é preciso registrar um número brasileiro na Etapa 2 do painel (um chip que não esteja em uso no WhatsApp). Visto em 28/11/2026 |
| Nada aparece quando você manda mensagem | O ngrok está desligado, a URL de retorno está errada, ou o campo `messages` não foi assinado |

## Fora desta entrega

- **Resposta do atendente pelo WhatsApp.** O campo "Resposta ao cliente" da Tela 7 ainda não envia.
- **Número próprio da WXN**, que exige a verificação do portfólio empresarial (Etapas 2 e 3 do painel da Meta).
- **Mensagens fora da janela de 24 horas**, que exigem modelos aprovados pela Meta.
