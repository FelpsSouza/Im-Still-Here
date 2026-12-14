# Textos de partida da Fase 6 (um evento por chat)

Cada evento da Fase 6 é feito **num chat separado**, um de cada vez, na ordem abaixo (do mais complexo ao mais simples). Para começar um evento, abra um chat novo no Claude Code, na pasta do projeto, e cole o bloco dele (o texto entre as linhas `---`).

Por que assim: cada chat começa com o contexto limpo e lê as decisões dos arquivos do repositório, não da memória de uma conversa antiga. Isso evita que o contexto seja resumido no meio do trabalho e que detalhes sejam inventados.

**Ao fechar um evento**, o chat dele marca o evento como ✅ na tabela do `PROXIMOS_PASSOS.md` (seção da Fase 6) e grava ali as decisões novas. Assim o próximo chat já parte do estado certo.

**Ordem:**
1. ✅ Pedido de Socorro (cria a base comum dos eventos: área `events`, raridade, cooldowns)
2. ✅ Diário de Expedição
3. ✅ Mapa do tesouro
4. ✅ Acampamento
5. ✅ Contratempos
6. ✅ Achado de exploração
7. ✅ Escavação
8. ✅ Ajuda do golem
9. ✅ Retorno triunfal
10. ✅ Saudação

**Próximo: o fechamento da Fase 6** (texto de partida no fim deste arquivo).

**Depois do fechamento:** as pendências de cada evento (pedidos do usuário e análises) são feitas num chat próprio por evento, com os textos de partida da seção "Pendências por evento", no fim deste arquivo (decisão do usuário no fechamento, 2026-12-12).

---

## Evento 1: Pedido de Socorro

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge 26.1.2, modpack All The Mods), na pasta
E:\Downloads\FS Digital\Minecraft I'm Still Here\I'm Still Here, branch neoforge-fase6. Estamos na Fase 6
(Eventos), feita um evento por chat. Este chat é do EVENTO 1: PEDIDO DE SOCORRO. Ele é o primeiro,
então também cria a base comum dos eventos (área de config `events`, regra de raridade de 2 a 3
eventos por sessão, cooldowns gravados).

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Fase 6 em NeoForge", inteira (tabela dos 10 eventos, regras comuns e
  "Evento 1: Pedido de Socorro", com as decisões e a lista "A confirmar")
- DESIGN.md: "Eventos aleatórios", "Pedido de Socorro" e "Recompensas e loot tables"
- GUIA_DO_CODIGO.md, para achar no código: a volta do JNPC ao mundo e a saída para longe
  (JnpcManager, FarSimulation, FarClock), o perigo da área (DangerScanner, DangerProfile), as lutas
  longe (FarCombat), a morte (JnpcDeath, CombatEvents), a busca de chão seguro e as falas
  (JnpcMessages, datapack jnpc_messages)

Pontos que exigem cuidado:
- É a única exceção à regra "nunca puxar o JNPC para perto de um jogador" (situação B).
- O evento nasce como DADOS; o JNPC e os monstros só são criados quando o jogador pode vê-los.
- Alcances conferidos nos fontes: chifre 256 blocos; foguete só chega aos clientes a até 64 blocos;
  o JNPC sai do mundo fora da distância de simulação. Confira de novo antes de usar.
- As recompensas dos ajudantes são as únicas coisas criadas pelo mod para um jogador real; nunca
  duplicar nem perder itens do JNPC.

O que fazer neste chat:
1. Responda primeiro às perguntas da lista "A confirmar" do evento, uma por uma, com a sua
   recomendação, e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Antes de fechar o evento, uma sessão de testes (runServer + clientes; os testes com ajudante
   são comigo jogando: espere eu agir).
5. No fechamento: marque o evento como ✅ no PROXIMOS_PASSOS.md, grave as decisões novas, e
   atualize DESIGN.md, GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); não faça push (o push é meu); nunca faça commit do PRIORIDADES.md.

---

## Evento 2: Diário de Expedição

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge 26.1.2, modpack All The Mods), na pasta
E:\Downloads\FS Digital\Minecraft I'm Still Here\I'm Still Here, branch neoforge-fase6. Estamos na Fase 6
(Eventos), feita um evento por chat. Este chat é do EVENTO 2: DIÁRIO DE EXPEDIÇÃO. Confira na tabela
do PROXIMOS_PASSOS.md se o evento 1 já está ✅; se não estiver, me avise antes de começar.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Fase 6 em NeoForge", inteira (regras comuns, o que o evento 1 deixou
  pronto e "Evento 2: Diário de Expedição", com a lista "A confirmar"); também os pedidos sobre o
  diário e o log da expedição na seção da Fase 5 ("Expedição longa, com diário e log")
- DESIGN.md: "Eventos aleatórios" e a linha "Expedição longa" de "Atualizações futuras"
- GUIA_DO_CODIGO.md, para achar no código: os dois TODO(fase6) (ExpeditionBehavior e FarCatchUp),
  a árvore pela metade (data/TreeCut), o registro do radar que fica só na memória (ActivityLog), os
  avisos do login (OwnerNotices, BagDelivery), o fim da sessão longe (FarClock) e o registro que o
  Pedido de Socorro já deixa para o Diário

Pontos que exigem cuidado:
- Só o JNPC escreve no Diário; o jogador só lê.
- O registro gravado da sessão precisa ser pequeno no .dat (contadores, não linhas soltas) e
  sobreviver a reinício e a crash.
- A árvore pela metade é lida antes de o login apagar o TreeCut.
- A aventura é montada com trechos de datapack, sem IA.

O que fazer neste chat:
1. Responda primeiro às perguntas da lista "A confirmar" do evento, uma por uma, com a sua
   recomendação, e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Antes de fechar o evento, uma sessão de testes (runServer + clientes, sessões ao vivo e longe,
   uma expedição completa, uma árvore deixada pela metade).
5. No fechamento: marque o evento como ✅ no PROXIMOS_PASSOS.md, grave as decisões novas, e
   atualize DESIGN.md, GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); não faça push (o push é meu); nunca faça commit do PRIORIDADES.md.

---

## Eventos 3 a 10 (o mesmo texto, trocando o evento)

Para os eventos 3 a 10, cole o bloco abaixo trocando `<NÚMERO>` e `<NOME>` pela linha da tabela que
vem depois dele. A coluna "Onde olhar no código" vai no lugar de `<ONDE OLHAR>`.

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge 26.1.2, modpack All The Mods), na pasta
E:\Downloads\FS Digital\Minecraft I'm Still Here\I'm Still Here, branch neoforge-fase6. Estamos na Fase 6
(Eventos), feita um evento por chat. Este chat é do EVENTO <NÚMERO>: <NOME>. Confira na tabela do
PROXIMOS_PASSOS.md se os eventos anteriores já estão ✅; se algum não estiver, me avise antes de
começar.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Fase 6 em NeoForge", inteira (regras comuns, o que os eventos
  anteriores deixaram pronto e a descrição do evento <NÚMERO> em "Eventos 3 a 10")
- DESIGN.md: "Eventos aleatórios" (linha do evento na lista)
- GUIA_DO_CODIGO.md, para achar no código: <ONDE OLHAR>, a base comum dos eventos (evento 1) e o
  registro para o Diário (evento 2)

Pontos que exigem cuidado:
- Regra de raridade: no máximo 2 a 3 eventos por sessão, além do cooldown do evento.
- Longe, todo sorteio usa a semente fixa da sessão (como o FarCombat), e o que muda o tempo longe
  entra na previsão do fim.
- O evento deixa o seu registro para o Diário de Expedição contar.
- Nada de ID fixo no código: tags, loot tables reais e config. Nunca duplicar nem perder itens.

O que fazer neste chat:
1. Proponha os valores e as regras que faltam (chance, cooldown, condições, config), com a sua
   recomendação, e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Antes de fechar o evento, uma sessão de testes (runServer + clientes).
5. No fechamento: marque o evento como ✅ no PROXIMOS_PASSOS.md, grave as decisões novas, e
   atualize DESIGN.md, GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); não faça push (o push é meu); nunca faça commit do PRIORIDADES.md.

---

| Nº | Nome | Onde olhar no código |
|---|---|---|
| 3 | MAPA DO TESOURO | o trabalho longe (FarWork, FarClock), as estruturas conhecidas (ExpeditionCatalog, ExpeditionPlaces) e a bolsa (ExpeditionBag); a busca de estrutura do jogo pode ser lenta: medir antes |
| 4 | ACAMPAMENTO | o relógio longe e a previsão do fim (FarClock, FarSimulation), as lutas longe (FarCombat) e a fome (JnpcFoodData, JnpcHunger) |
| 5 | CONTRATEMPOS (tempestade e se perder) | a viagem longe (TravelInfo, FarClock), as terras desconhecidas (DangerProfile, FarCombat) e o tempo de trabalho longe (FarWork) |
| 6 | ACHADO DE EXPLORAÇÃO | o trabalho longe (FarWork), as estruturas conhecidas (ExpeditionCatalog, ExpeditionPlaces), o sorteio de loot com sorte (FarCombat.rollLoot) e a bolsa (ExpeditionBag) |
| 7 | ESCAVAÇÃO | o mesmo do Achado de exploração (evento 6), mais o desgaste de ferramentas longe (ExtraWear) |
| 8 | AJUDA DO GOLEM | as lutas longe (FarCombat) e as estruturas e vilas perto do lugar (ExpeditionCatalog, DangerScanner) |
| 9 | RETORNO TRIUNFAL | o aviso com chifre e fogos do Pedido de Socorro (evento 1), a volta para a base (ReturnHomeBehavior, HomePoint) e as falas (JnpcMessages) |
| 10 | SAUDAÇÃO | o cérebro do JNPC ao vivo (JnpcBrain, JnpcPlayer), as falas (JnpcMessages) e os cooldowns da base comum dos eventos (evento 1) |

---

## Fechamento da Fase 6 (depois dos 10 eventos)

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge 26.1.2, modpack All The Mods), na pasta
E:\Downloads\FS Digital\Minecraft I'm Still Here\I'm Still Here, branch neoforge-fase6. Os 10 eventos da
Fase 6 (Eventos) foram feitos, um por chat. Este chat é do FECHAMENTO DA FASE 6. Confira na tabela do
PROXIMOS_PASSOS.md se os 10 eventos estão ✅; se algum não estiver, me avise antes de começar.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho; em especial "Revisão antes de fechar cada fase" e
  "Acompanhamento das fases")
- PROXIMOS_PASSOS.md: seção "Fase 6 em NeoForge", inteira (regras comuns, as decisões e o fechamento de
  cada evento, com os "não testados" de cada um)
- DESIGN.md: "Eventos aleatórios" e "Acompanhamento das fases: o que ficou para depois"
- GUIA_DO_CODIGO.md, para conferir se todos os arquivos da fase estão na lista e no fluxo
- Como as fases anteriores foram fechadas: "Fechamento (etapa 9)" da Fase 4 e o fechamento da Fase 5
  no PROXIMOS_PASSOS.md

O que fazer neste chat:
1. Junte e me mostre, numa lista curta:
   - as decisões do Claude ainda marcadas "a confirmar" nos eventos da Fase 6 (ex.: no evento 10, a
     resposta ao cumprimento também começar o cooldown da iniciativa), para eu responder;
   - os casos "não testados" de todos os eventos, agrupados, com a sua sugestão do que vale testar
     agora (e quais precisam de dois jogadores reais) e do que fica para a fase de testes visuais;
   - os pedidos do usuário feitos durante os eventos que ainda não viraram nada (ex.: no evento 1,
     conferir se curar o JNPC na emboscada "engana" o bônus, e a comemoração depois do sucesso).
   Espere as minhas respostas.
2. Depois, um plano curto do fechamento (etapas, um commit por etapa), esperando a minha confirmação.
   Ele deve ter, pelo menos:
   - a revisão dos comentários de todos os arquivos novos ou mudados na Fase 6 (cabeçalho, Javadoc em
     toda classe e método, conceitos novos explicados), pela regra do CLAUDE.md;
   - uma conferência de interação entre os eventos (teto de eventos por sessão, eventos fora do teto,
     cooldowns, a previsão do fim longe com vários eventos na mesma sessão, os registros do Diário);
   - a sessão de testes que eu escolher no passo 1 (runServer + clientes);
   - o GUIA_DO_CODIGO.md (lista de arquivos, fluxos, onde mudar, glossário), o DESIGN.md
     ("Acompanhamento das fases"), o FUNCIONALIDADES.md e o HISTORICO.md atualizados;
   - a Fase 6 marcada como concluída no CLAUDE.md, no PROXIMOS_PASSOS.md e no DESIGN.md.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. No fim, me diga em linguagem simples o que ficou pronto, o que ficou para depois e o que falta
   decidir para começar a Fase 7 (Cliente: GUIs e materiais personalizados), incluindo se a Fase 7
   ganha um branch novo (neoforge-fase7) e como seguir o trabalho dela (fase inteira num chat ou por
   partes, como na Fase 6).

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); antes de cada runServer, pergunte qual mundo usar (plano ou natural); não faça push (o
push é meu); nunca faça commit do PRIORIDADES.md.

---

## Pendências por evento (depois do fechamento da Fase 6)

Um chat por evento (decisão do usuário, 2026-12-12). Abra um chat novo, na pasta do projeto, e cole o bloco do evento (o texto entre as linhas `---`). Os textos foram atualizados para a 1.21.1 em 2026-12-13, depois do port. Os chats dos eventos usam a mesma pasta de testes e o mesmo branch: faça um de cada vez.

### Evento 1: Pedido de Socorro

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge na Minecraft 1.21.1, modpack All The Mods 10), na pasta
E:\Downloads\FS Digital\Minecraft I Still Here\I Still Here. A Fase 6 (Eventos) foi fechada; este chat
trata das PENDÊNCIAS DO EVENTO 1: PEDIDO DE SOCORRO. Trabalhe no branch neoforge-1.21.1 (o port para a 1.21.1
terminou em 2026-12-13); confirme comigo antes de criar outro branch.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Port para a 1.21.1" (as seções das fases foram escritas na 26.1.2: confira os
  achados técnicos nos fontes da 1.21.1) e seção "Fase 6 em NeoForge", em especial as decisões e o fechamento do evento 1 e
  o "Fechamento da Fase 6"
- DESIGN.md: a seção do evento e as linhas dele em "Acompanhamento das fases: o que ficou para depois"
- GUIA_DO_CODIGO.md, para achar no código: os eventos (SosEvents, SosEvent, SosAlerts), a comemoração do evento 9 (CelebrateBehavior) e o dano na emboscada (SosEvents.onLivingDamagePost)

Pendências deste evento:
- Pedido do usuário: conferir se curar o JNPC na emboscada (poção de cura do ajudante) "engana" o
  bônus, como se ele não tivesse tomado o dano que tomou; e os corações de absorção (maçã dourada,
  poção de absorção), que hoje não contam.
- Pedido do usuário: uma comemoração e uma pequena espera depois do sucesso, antes de o JNPC ir embora
  e voltar às tarefas (fala, aceno, chifre ou fogo). Dá para reaproveitar a comemoração do Retorno
  triunfal (CelebrateBehavior).
- Testes que ficaram (o usuário quer fazê-los neste chat): o jogador do JNPC entrando com 50% ou mais
  e com menos de 50% dos monstros mortos (no fechamento, o JNPC de diamante venceu a emboscada antes de
  um cliente entrar: use um JNPC mais fraco ou mais monstros); a cura e a absorção acima.
- Sugestão anotada: emboscada mais rara de dia (hoje a frequência é a mesma da noite; uma chave de
  config).
- Revisão: o nascimento dos monstros da emboscada com mods que os alteram (elites do Apotheosis).

O que fazer neste chat:
1. Para cada item acima, mostre o que o código faz hoje e a sua recomendação (fazer agora, mudar a
   regra ou deixar como está), e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Uma sessão de testes (runServer + clientes) antes de fechar.
5. No fechamento: grave as decisões no PROXIMOS_PASSOS.md e atualize DESIGN.md (inclusive o
   "Acompanhamento das fases"), GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); testes na pasta run-1.21.1 (mundo world_1211; nunca a pasta run/, que é da 26.1.2), perguntando antes
de cada runServer se esse mundo serve; não faça push (o
push é meu); nunca faça commit do PRIORIDADES.md.

---

### Evento 5: Contratempos

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge na Minecraft 1.21.1, modpack All The Mods 10), na pasta
E:\Downloads\FS Digital\Minecraft I Still Here\I Still Here. A Fase 6 (Eventos) foi fechada; este chat
trata das PENDÊNCIAS DO EVENTO 5: CONTRATEMPOS (tempestade e se perder). Trabalhe no branch neoforge-1.21.1 (o port para a 1.21.1
terminou em 2026-12-13); confirme comigo antes de criar outro branch.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Port para a 1.21.1" (as seções das fases foram escritas na 26.1.2: confira os
  achados técnicos nos fontes da 1.21.1) e seção "Fase 6 em NeoForge", em especial as decisões e o fechamento do evento 5 e
  o "Fechamento da Fase 6"
- DESIGN.md: a seção do evento e as linhas dele em "Acompanhamento das fases: o que ficou para depois"
- GUIA_DO_CODIGO.md, para achar no código: os contratempos (MishapEvents, StormGate), a conta longe (FarClock) e o acampamento (CampEvent)

Pendências deste evento:
- Análise: tempestade nas outras tarefas longe (hoje só na expedição, trabalhando no lugar).
- Reavaliar: um limite compartilhado entre os dois tipos (opção A: 1 contratempo por sessão e um
  cooldown só); hoje cada tipo tem o seu.
- Achado no fechamento: uma trovoada que começa durante o acampamento nunca vira tempestade, nem a
  parte que dura depois do fim do acampamento (está de acordo com "os dois nunca juntos"; decidir se
  a parte que sobra deve valer).

O que fazer neste chat:
1. Para cada item acima, mostre o que o código faz hoje e a sua recomendação (fazer agora, mudar a
   regra ou deixar como está), e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Uma sessão de testes (runServer + clientes) antes de fechar.
5. No fechamento: grave as decisões no PROXIMOS_PASSOS.md e atualize DESIGN.md (inclusive o
   "Acompanhamento das fases"), GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); testes na pasta run-1.21.1 (mundo world_1211; nunca a pasta run/, que é da 26.1.2), perguntando antes
de cada runServer se esse mundo serve; não faça push (o
push é meu); nunca faça commit do PRIORIDADES.md.

---

### Evento 9: Retorno triunfal

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge na Minecraft 1.21.1, modpack All The Mods 10), na pasta
E:\Downloads\FS Digital\Minecraft I Still Here\I Still Here. A Fase 6 (Eventos) foi fechada; este chat
trata das PENDÊNCIAS DO EVENTO 9: RETORNO TRIUNFAL. Trabalhe no branch neoforge-1.21.1 (o port para a 1.21.1
terminou em 2026-12-13); confirme comigo antes de criar outro branch.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Port para a 1.21.1" (as seções das fases foram escritas na 26.1.2: confira os
  achados técnicos nos fontes da 1.21.1) e seção "Fase 6 em NeoForge", em especial as decisões e o fechamento do evento 9 e
  o "Fechamento da Fase 6"
- DESIGN.md: a seção do evento e as linhas dele em "Acompanhamento das fases: o que ficou para depois"
- GUIA_DO_CODIGO.md, para achar no código: a comemoração (TriumphantReturn, CelebrateBehavior), a volta para a base (ReturnHomeBehavior, FarSimulation.checkArrivals e meetOnTheWay) e o teto de eventos (EventRules)

Pendências deste evento:
- Análise (decisão do usuário: "analisar"): o Retorno triunfal fora do teto de eventos por sessão.
- Achado não repetido: 4 foguetes que sumiram uma vez entre o logout e a chegada (3 tentativas depois
  não repetiram).
- Achado no fechamento: aparecer direto na base no fim da viagem com uma testemunha perto
  (checkArrivals) quase nunca acontece, porque a distância de encontro no caminho é maior que os 64
  blocos da testemunha: o JNPC é sempre "encontrado no caminho" antes (o resultado é o mesmo).

O que fazer neste chat:
1. Para cada item acima, mostre o que o código faz hoje e a sua recomendação (fazer agora, mudar a
   regra ou deixar como está), e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Uma sessão de testes (runServer + clientes) antes de fechar.
5. No fechamento: grave as decisões no PROXIMOS_PASSOS.md e atualize DESIGN.md (inclusive o
   "Acompanhamento das fases"), GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); testes na pasta run-1.21.1 (mundo world_1211; nunca a pasta run/, que é da 26.1.2), perguntando antes
de cada runServer se esse mundo serve; não faça push (o
push é meu); nunca faça commit do PRIORIDADES.md.

---

### Evento 10: Saudação

---

Contexto: mod de Minecraft "I'm Still Here" (NeoForge na Minecraft 1.21.1, modpack All The Mods 10), na pasta
E:\Downloads\FS Digital\Minecraft I Still Here\I Still Here. A Fase 6 (Eventos) foi fechada; este chat
trata das PENDÊNCIAS DO EVENTO 10: SAUDAÇÃO. Trabalhe no branch neoforge-1.21.1 (o port para a 1.21.1
terminou em 2026-12-13); confirme comigo antes de criar outro branch.

Antes de tudo, leia:
- CLAUDE.md (regras do projeto e de trabalho)
- PROXIMOS_PASSOS.md: seção "Port para a 1.21.1" (as seções das fases foram escritas na 26.1.2: confira os
  achados técnicos nos fontes da 1.21.1) e seção "Fase 6 em NeoForge", em especial as decisões e o fechamento do evento 10 e
  o "Fechamento da Fase 6"
- DESIGN.md: a seção do evento e as linhas dele em "Acompanhamento das fases: o que ficou para depois"
- GUIA_DO_CODIGO.md, para achar no código: o cumprimento (Greeting, GreetBehavior), o cérebro do JNPC ao vivo (JnpcBrain) e as falas (JnpcMessages)

Pendências deste evento:
- Análise: o JNPC "sempre responde" ao cumprimento do jogador (só a bandeira o segura); rever se
  precisa de mais regras.
- Em observação (decisão do usuário no fechamento): os testes com dois JNPCs perto, o jogador que
  ataca o JNPC, o limite de 10 por sessão e o seguir (precisa de dois jogadores reais) ficam para
  análise em servidores de verdade, depois do lançamento. Neste chat, só se o usuário pedir.

O que fazer neste chat:
1. Para cada item acima, mostre o que o código faz hoje e a sua recomendação (fazer agora, mudar a
   regra ou deixar como está), e espere as minhas respostas.
2. Depois, um plano curto (etapas, um commit por etapa), esperando a minha confirmação.
3. Desenvolva etapa por etapa, com ./gradlew build passando.
4. Uma sessão de testes (runServer + clientes) antes de fechar.
5. No fechamento: grave as decisões no PROXIMOS_PASSOS.md e atualize DESIGN.md (inclusive o
   "Acompanhamento das fases"), GUIA_DO_CODIGO.md, FUNCIONALIDADES.md e HISTORICO.md.

Regras: responda em português; pergunte quando algo estiver ambíguo em vez de decidir sozinho;
não comece a programar antes de eu confirmar o plano; código comentado em português (regra do
CLAUDE.md); testes na pasta run-1.21.1 (mundo world_1211; nunca a pasta run/, que é da 26.1.2), perguntando antes
de cada runServer se esse mundo serve; não faça push (o
push é meu); nunca faça commit do PRIORIDADES.md.

---
