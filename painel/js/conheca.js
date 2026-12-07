// Cena da landing: o celular do cliente conversa com o Tino e o caso chega ao
// painel da equipe. Uma timeline do GSAP com quatro passos; os botoes dos
// passos pulam para cada um. Com "reduzir movimento", nada toca sozinho: a
// cena abre parada no passo 3 e os botoes mostram cada passo ja pronto.
// Sem GSAP, a pagina continua legivel: a cena fica no estado final.

(() => {
  "use strict";

  const gsap = window.gsap;
  const $ = (id) => document.getElementById(id);
  const cena = $("cena");
  if (!gsap || !cena) return;

  const tela = $("tela");
  const lista = $("mensagens");
  const itens = [...lista.children];
  const digitando = $("digitando");
  const dica = $("dica");
  const situacao = $("situacao");
  const botoesPassos = [...document.querySelectorAll("#passos button")];
  const tocar = $("tocar");

  const el = {
    rolagem: $("p-rolagem"),
    pagina: document.querySelector("#p-rolagem .p-pagina"),
    novo: $("p-novo"),
    previa: $("p-novo-previa"),
    assumir: $("p-assumir"),
    aviso: $("p-aviso"),
    abrir: $("p-abrir"),
    meusVazio: $("p-meus-vazio"),
    meus: $("p-meus"),
    contaMeus: $("p-meus-conta"),
    contaAguardando: $("p-aguardando-conta"),
    fila: $("vista-fila"),
    conversa: $("vista-conversa"),
    cursor: $("cursor"),
    voo: $("resumo-voo"),
    origem: $("resumo-origem"),
  };

  const reduzido = window.matchMedia("(prefers-reduced-motion: reduce)");
  const largo = window.matchMedia("(min-width: 961px)");
  const AZUL = "#2563eb";

  const SITUACOES = {
    inicio: ["Mande uma mensagem para começar", ""],
    aceite: ["Aguardando o seu aceite do aviso de privacidade", ""],
    bot: ["Você está falando com o Tino, o assistente virtual", ""],
    fila: ["Aguardando um atendente. Seu caso está na fila", "na-fila"],
    equipe: ["Em atendimento com Ana Lima", "com-equipe"],
  };

  let tl = null;
  let ctx = null;
  let roteiro = null; // tempos que o onUpdate usa para os textos derivados
  let pausadoPeloUsuario = false;
  let visivel = false;

  /** Posicao de um elemento relativa a outro, medida no layout final. */
  function posicao(alvo, base) {
    const a = alvo.getBoundingClientRect();
    const b = base.getBoundingClientRect();
    return { x: a.left - b.left, y: a.top - b.top, w: a.width, h: a.height };
  }

  function construir() {
    ctx = gsap.context(() => {
      // Medidas primeiro, com tudo no lugar final; so depois as animacoes
      // "from" recolhem os elementos.
      const rolagem = el.rolagem.getBoundingClientRect();
      const linhaNova = el.novo.getBoundingClientRect();
      const desce = Math.max(0, Math.ceil(linhaNova.bottom - rolagem.bottom + 16));
      const alvoAssumir = posicao(el.assumir, tela);
      const alvoAbrir = posicao(el.abrir, tela);
      const origem = posicao(el.origem, cena);
      const destino = posicao(el.previa, cena);
      const comVoo = largo.matches;

      tl = gsap.timeline({ paused: true, defaults: { ease: "power2.out" }, onUpdate: atualizar, onComplete: atualizarBotao });
      const passos = [];
      const escrita = [];
      const marcos = {};
      let t = 0;

      const entra = (item, em) =>
        tl.from(item, { height: 0, paddingTop: 0, opacity: 0, y: 8, duration: 0.4 }, em);
      const sai = (item, em) =>
        tl.to(item, { height: 0, paddingTop: 0, opacity: 0, duration: 0.3, ease: "power2.in" }, em);
      const leitura = (item) => Math.min(4, Math.max(1.1, 0.8 + item.textContent.length * 0.02));

      for (let i = 0; i < itens.length; i++) {
        const item = itens[i];
        const passo = Number(item.dataset.passo);
        if (passo) {
          if (passos.length) passos[passos.length - 1].fim = t;
          passos.push({ inicio: t, fim: null });
        }

        const balao = item.querySelector(".balao");
        const doTino = balao && balao.classList.contains("do-tino");
        const doCliente = balao && balao.classList.contains("do-cliente");
        const anterior = itens[i - 1];
        const opcoesAntes = anterior && anterior.classList.contains("opcoes") ? anterior : null;

        if (doTino) {
          t += 0.55;
          entra(item, t);
          if (passo === 3) marcos.fila = t;
          t += 0.35;
          const proximo = itens[i + 1];
          if (proximo && proximo.classList.contains("opcoes")) {
            entra(proximo, t);
            i++;
          }
          // No passo 3 a atencao vai logo para o painel: a leitura e curta.
          t += passo === 3 ? 1.4 : leitura(item);
        } else if (doCliente && balao.hasAttribute("data-digitado")) {
          const texto = balao.textContent.replace(/^Cliente: /, "").trim();
          const duracao = Math.min(1.5, Math.max(0.5, texto.length * 0.055));
          escrita.push({ inicio: t, fim: t + duracao, envio: t + duracao + 0.25, texto });
          t += duracao + 0.25;
          if (opcoesAntes) sai(opcoesAntes, t);
          entra(item, t);
          if (!marcos.aceite) marcos.aceite = t;
          t += 0.7;
        } else if (doCliente) {
          // Resposta por botao: o botao escolhido acende e vira a fala do cliente.
          const chip = opcoesAntes && opcoesAntes.querySelector("[data-escolhida]");
          if (chip) {
            tl.to(chip, { backgroundColor: AZUL, borderColor: AZUL, color: "#fff", duration: 0.2 }, t);
            t += 0.4;
            sai(opcoesAntes, t);
          }
          entra(item, t);
          if (!marcos.bot) marcos.bot = t;
          t += 0.7;
        }
      }

      // Passo 3: o caso entra na fila do painel e o resumo viaja ate ele.
      t += 0.2;
      marcos.novo = t;
      tl.from(el.novo, { height: 0, paddingTop: 0, paddingBottom: 0, opacity: 0, duration: 0.5 }, t);
      if (desce) tl.to(el.pagina, { y: -desce, duration: 0.7, ease: "power2.inOut" }, t);
      t += 0.6;
      if (comVoo) {
        const escala = Math.min(1, destino.w / origem.w);
        tl.set(el.voo, { x: origem.x, y: origem.y, width: origem.w }, 0);
        tl.fromTo(el.voo, { autoAlpha: 0 }, { autoAlpha: 1, duration: 0.25 }, t);
        t += 0.3;
        tl.to(el.voo, {
          x: destino.x,
          y: destino.y - desce - 8,
          width: Math.max(destino.w * 0.92, 200),
          scale: escala < 0.6 ? 0.9 : 1,
          duration: 1.1,
          ease: "power3.inOut",
        }, t);
        t += 1.1;
        tl.to(el.voo, { autoAlpha: 0, duration: 0.35 }, t);
      }
      tl.fromTo(el.novo, { backgroundColor: "#ffffff" }, { backgroundColor: "#fff6dc", duration: 0.35 }, t);
      t += 1.8;

      // Passo 4: a atendente assume e abre a conversa.
      passos[passos.length - 1].fim = t;
      passos.push({ inicio: t, fim: null });
      t += 0.2;
      tl.fromTo(el.cursor,
        { autoAlpha: 0, x: alvoAssumir.x - 140, y: alvoAssumir.y - desce + 90 },
        { autoAlpha: 1, duration: 0.3 }, t);
      t += 0.2;
      tl.to(el.cursor, { x: alvoAssumir.x + alvoAssumir.w / 2, y: alvoAssumir.y - desce + alvoAssumir.h / 2, duration: 0.9, ease: "power2.inOut" }, t);
      t += 0.95;
      tl.to(el.cursor, { scale: 0.82, duration: 0.1, yoyo: true, repeat: 1, ease: "power1.inOut" }, t);
      tl.to(el.assumir, { backgroundColor: "#1d4ed8", duration: 0.1 }, t);
      t += 0.3;
      marcos.equipe = t;
      tl.to(el.pagina, { y: 0, duration: 0.6, ease: "power2.inOut" }, t);
      tl.to(el.cursor, { y: `+=${desce}`, duration: 0.6, ease: "power2.inOut" }, t);
      tl.fromTo(el.aviso, { autoAlpha: 0, y: -6 }, { autoAlpha: 1, y: 0, duration: 0.35 }, t + 0.3);
      tl.to(el.meusVazio, { autoAlpha: 0, duration: 0.25 }, t + 0.3);
      tl.fromTo(el.meus, { autoAlpha: 0 }, { autoAlpha: 1, duration: 0.35 }, t + 0.4);
      sai(el.novo, t + 0.4);
      t += 1.3;
      tl.to(el.cursor, { x: alvoAbrir.x + alvoAbrir.w / 2, y: alvoAbrir.y + alvoAbrir.h / 2, duration: 0.8, ease: "power2.inOut" }, t);
      t += 0.85;
      tl.to(el.cursor, { scale: 0.82, duration: 0.1, yoyo: true, repeat: 1, ease: "power1.inOut" }, t);
      t += 0.3;
      tl.to(el.fila, { autoAlpha: 0, duration: 0.35 }, t);
      tl.fromTo(el.conversa, { autoAlpha: 0 }, { autoAlpha: 1, duration: 0.35 }, t);
      tl.to(el.cursor, { autoAlpha: 0, duration: 0.2 }, t);
      t += 3;
      tl.set({}, {}, t);
      passos[passos.length - 1].fim = t;

      roteiro = { passos, escrita, marcos };
    }, cena);
  }

  /** O que muda em degraus (texto digitado, situacao, contadores, passos) sai do tempo atual. */
  function atualizar() {
    const t = tl.time();
    const { passos, escrita, marcos } = roteiro;

    const atual = escrita.find((e) => t >= e.inicio && t < e.envio);
    const texto = atual
      ? atual.texto.slice(0, Math.round(atual.texto.length * Math.min(1, (t - atual.inicio) / (atual.fim - atual.inicio))))
      : "";
    if (digitando.textContent !== texto) digitando.textContent = texto;
    dica.hidden = texto !== "";

    let fase = "inicio";
    if (t >= marcos.aceite) fase = "aceite";
    if (t >= marcos.bot) fase = "bot";
    if (t >= marcos.fila) fase = "fila";
    if (t >= marcos.equipe) fase = "equipe";
    const [frase, classe] = SITUACOES[fase];
    if (situacao.textContent !== frase) {
      situacao.textContent = frase;
      situacao.className = `celular-situacao ${classe}`.trim();
    }

    el.contaAguardando.textContent = t >= marcos.novo && t < marcos.equipe ? "4" : "3";
    el.contaMeus.textContent = t >= marcos.equipe ? "1" : "0";

    let ativo = 0;
    passos.forEach((p, i) => {
      if (t > p.inicio) ativo = i;
      const progresso = Math.min(1, Math.max(0, (t - p.inicio) / (p.fim - p.inicio)));
      botoesPassos[i].style.setProperty("--p", progresso.toFixed(3));
    });
    botoesPassos.forEach((b, i) => {
      if (i === ativo) b.setAttribute("aria-current", "step");
      else b.removeAttribute("aria-current");
    });
    atualizarBotao();
  }

  function atualizarBotao() {
    if (!tl) return;
    if (tl.progress() >= 1) tocar.textContent = "Ver de novo";
    else if (tl.paused() || !tl.isActive()) tocar.textContent = reduzido.matches ? "Reproduzir a animação" : "Continuar";
    else tocar.textContent = "Pausar";
  }

  function irPara(indice) {
    const p = roteiro.passos[indice];
    pausadoPeloUsuario = false;
    if (reduzido.matches) {
      tl.pause().seek(p.fim - 0.001);
    } else {
      tl.seek(p.inicio).play();
    }
    atualizar();
  }

  function decidirSeToca() {
    if (reduzido.matches || pausadoPeloUsuario || tl.progress() >= 1) return;
    if (visivel) tl.play();
    else tl.pause();
    atualizarBotao();
  }

  function reconstruir() {
    const tempo = tl.time();
    const tocando = !tl.paused();
    ctx.revert();
    construir();
    tl.time(tempo);
    atualizar();
    if (tocando) tl.play();
  }

  // ---------- inicio ----------

  construir();
  if (reduzido.matches) tl.seek(roteiro.passos[2].fim - 0.001);
  else tl.seek(0);
  atualizar();

  tocar.hidden = false;
  tocar.addEventListener("click", () => {
    if (tl.progress() >= 1) {
      pausadoPeloUsuario = false;
      tl.restart();
    } else if (tl.paused()) {
      pausadoPeloUsuario = false;
      tl.play();
    } else {
      pausadoPeloUsuario = true;
      tl.pause();
    }
    atualizarBotao();
  });

  botoesPassos.forEach((b, i) => b.addEventListener("click", () => irPara(i)));

  new IntersectionObserver((entradas) => {
    visivel = entradas[0].isIntersecting;
    decidirSeToca();
  }, { threshold: 0.35 }).observe(cena);

  let largura = cena.offsetWidth;
  let espera;
  new ResizeObserver(() => {
    if (cena.offsetWidth === largura) return;
    largura = cena.offsetWidth;
    clearTimeout(espera);
    espera = setTimeout(reconstruir, 200);
  }).observe(cena);
})();
