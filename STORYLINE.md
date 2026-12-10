# I Still Here (ISH) — Story Line do desenvolvimento

A história do mod contada fase por fase: o que foi construído, em que ordem, o que funciona hoje e o que ainda falta testar. Serve de mapa para **organizar os próximos testes** e as **documentações** (manual, divulgação, release).

Atualizado em 2026-12-10 (Fase 6 em andamento: eventos 1 a 4 fechados; próximo, o evento 5). Fontes: commits de cada branch, `FUNCIONALIDADES.md` (cenas da demonstração), `PROXIMOS_PASSOS.md` (decisões e etapas), `HISTORICO.md` (problemas e soluções) e a seção "Acompanhamento das fases" do `DESIGN.md`.

Legenda: ✅ feito e testado · 🟡 feito, com teste pendente · ⬜ planejado · ❌ não funciona (limitação conhecida)

---

## Linha do tempo

| Quando          | Fase            | Branch                            | Marco |
|---              |---              |---                                |---|
| 2026-12-04      | Prelúdio        | `master` (tag `v0.3.0-mc1.21.11`) | Fases 1 a 3 feitas em Fabric 1.21.11. Descoberto o erro de versão e de loader. |
| 2026-12-05      | 1. MVP          | `neoforge`                        | O JNPC nasce no logout e some no login, agora em NeoForge 26.1.2. |
| 2026-12-05      | 2. Livro        | `neoforge-fase2`                  | To Do List, patrulhar, seguir, combate, poções, fuga de pillagers. |
| 2026-12-05 → 06 | 3. Coleta       | `neoforge-fase3`                  | Fome, bolsa, quebra de blocos, minerar/coletar, Baú de Expedição, colheita, árvores, caça. |
| 2026-12-06      | 4. Longe        | `neoforge-fase4`                  | Simulação preguiçosa, perigo da área, lutas esperadas, morte, trabalho por valor esperado, viagens, arco e besta. |
| 2026-12-06 → 08 | 5. Equilíbrio   | `neoforge-fase5`                  | Anti-farm, fila, presença, config completa, radar, pontes, compatibilidade ATM11, combate refinado, expedição. |
| 2026-12-09      | Pré-divulgação  | `neoforge-fase5`                  | Licença Apache 2.0 + `NOTICE`. |
| 2026-12-09      | Debug           | `neoforge-fase6`                  | `DEBUG_TOOLS.md`, Debug Status Viewer, `debug allList` e `debug resurrect`. |
| 2026-12-09 →    | 6. Eventos      | `neoforge-fase6`                  | Pedido de Socorro e Diário de Expedição fechados (2026-12-10); Mapa do tesouro em teste. |
| —               | 7. Cliente      | —                                 | Telas e visuais próprios. Não iniciada. |

---

## Prelúdio — O começo em Fabric (2026-12-04)

**O que aconteceu:** o projeto começou num template Fabric para a Minecraft 1.21.11, e as Fases 1, 2 e 3 foram concluídas no mesmo dia (JNPC no logout, livro To Do List, patrulhar, seguir, fome, bolsa, minerar, coletar e Baú de Expedição). Só depois ficou claro que o alvo era o modpack **All The Mods**, que roda em **NeoForge na 26.1.2**.

**O que ficou:** o código Fabric está preservado na tag `v0.3.0-mc1.21.11` como **referência de lógica** (não de API). A pasta `run-fabric-1.21.11/` guarda o mundo de teste daquela época.

**Lição registrada:** confirmar versão e loader do público-alvo antes da primeira linha de código (`HISTORICO.md`, seção 0).

---

## Fase 1 — MVP: o JNPC nasce e some (2026-12-05, `neoforge`)

**Objetivo:** quando o jogador sai, o personagem fica no mundo; quando volta, o personagem some e o jogador assume o lugar dele.

**Construído, na ordem:**
1. Projeto novo a partir do MDK oficial do NeoForge 26.1.2.
2. Ficha do JNPC (o "registro") guardada nos dados salvos do servidor.
3. Ciclo de vida do jogador falso: nasce no logout com o estado do jogador e some no login.
4. JNPC escondido do TAB, do limite de jogadores e das mensagens de entrar/sair; mod obrigatório nos clientes.
5. Comandos de debug `/istillhere list` e `clear`.

**O que funciona hoje** (`FUNCIONALIDADES.md`, Cena 1):
- ✅ Mesma skin, inventário e equipamento; nada duplicado nem perdido no login.
- ✅ Sobrevive a reinício e a crash do servidor.
- ✅ Banido ou fora da whitelist não gera JNPC; entra-e-sai rápido não deixa JNPC sobrando.
- ✅ Quem desconecta morto não vira JNPC.

**Ficou para depois:** `PlayerList.removeAll` pode pular um JNPC no desligamento (sem perda de dados; limitação a reconferir).

---

## Fase 2 — O livro e as primeiras tarefas (2026-12-05, `neoforge-fase2`)

**Objetivo:** o jogador escreve tarefas num livro e o JNPC as cumpre.

**Construído, na ordem:**
1. Arquivo de configuração comentado e o comando `/istillhere <área> <chave> [valor]`.
2. Física do JNPC e caminho pelo "mob fantasma" (o jogador falso anda como um mob invisível ensinaria), com fome congelada.
3. Livro **To Do List**: entregue no primeiro login, marcado com o jogador, leitor de tarefas, receita (livro + pena + carne).
4. "Cérebro" do JNPC: lê o livro linha a linha e executa a **patrulha**.
5. **Seguir** um jogador, com passagem por portais e volta para casa.
6. JNPC não pega itens, XP nem flechas e não ganha conquistas.
7. **Combate:** autodefesa, defesa do alvo, invasores na patrulha ativa, creeper, escudo, recuo com vida baixa.
8. **Poções de arremesso** para o jogador seguido (cura, fogo, ar e buffs), com mira simulada.
9. **Fuga de pillagers** com zonas evitadas, defesa quando encurralado e Mau Presságio longe de vilas.
10. Patrulha **ativa** vira o padrão.

**O que funciona hoje** (Cenas 2, 3, 4 e 5):
- ✅ Uma tarefa por linha, em português ou inglês; linha errada é avisada e ignorada.
- ✅ `patrulhar [raio] [pacifico|ativo]` e `seguir <jogador>` (atravessa o Nether; não vai ao End).
- ✅ Poções benéficas, nunca com monstro no respingo.
- ✅ Foge de pillagers e evita a área por 5 min; com Mau Presságio, evita vilas.

**Ficou para depois (teste visual):** editar o livro na tela, craftar o livro, ver a animação de andar e pular, âncora no Nether, entra-e-sai rápido com JNPC ativo.

---

## Fase 3 — Coleta: o JNPC trabalha de verdade (2026-12-05 → 06, `neoforge-fase3`)

**Objetivo:** o JNPC junta recursos, come e guarda o que juntou.

**Construído, na ordem:**
1. **Fome real:** ordem de consumo, patrulha de quem passa fome e relógio da fome gravado.
2. **Bolsa de expedição:** captura dos drops, entrega no login e baús de sobra.
3. **Quebra de blocos** pelo modo de jogo do jogador, com escolha de ferramenta e limite de durabilidade.
4. Tarefas **minerar** e **coletar**: apelidos de alvo, busca de blocos alcançáveis, checagem de árvore natural; "blocos de acesso" para seguir um veio.
5. **Baú de Expedição:** escolha com o livro, tag de armazenamentos recusados, depósitos com avisos e retomada da tarefa.
6. **Colheita e replantio** na patrulha (plantações, plantas altas, melão e abóbora).
7. **Corte de árvores naturais** com replantio da muda.
8. Bolsa cheia na patrulha: deposita, ou sai depois de um tempo se não puder guardar.
9. Plantas extras colhidas por último (cacau, flores, frutas).
10. **Caça:** tag de animais caçáveis, teste do cercado, população mínima; caça na patrulha ativa; tarefa `caçar`.
11. Ajustes do fechamento: falas do JNPC em datapack (`jnpc_messages`), baús temporários (máx. 3), **torre de blocos** para alcançar o alto, árvore 2x2 reservada até ter 4 mudas, intervalo da caça gravado, animal que escapa 3 vezes é ignorado.

**O que funciona hoje** (Cenas 3, 6, 7, 8 e 9):
- ✅ Minerar/coletar por apelido ou tag, inclusive blocos de mods, só o que está à mostra.
- ✅ Melhor ferramenta, Fortuna e Toque Suave; nunca a ferramenta quase quebrada.
- ✅ Não quebra bloco encostado em lava nem o bloco embaixo dos pés.
- ✅ Respeita proteção de spawn, claims e logs (quebra como jogador).
- ✅ Come da comida que menos enche para a que mais enche; sem comida, patrulha 10 min, para 2 min e sai.
- ✅ Bolsa → Baú de Expedição → baú temporário; no login, a bolsa volta ao inventário.

**Ficou para depois:** blocos de fungo e verruga do Nether naturais; replantio das plantas extras (cacau, frutas, flor-tocha, jarro).

---

## Fase 4 — Longe dos jogadores (2026-12-06, `neoforge-fase4`)

**Objetivo:** sem ninguém por perto, o JNPC vira só dados e o resultado é calculado pelo tempo que passou. Primeira fase de design totalmente novo (não existia no Fabric).

**Construído, na ordem (uma etapa por commit):**
1. **Fronteira perto/longe:** sem jogador real na distância de simulação, o JNPC sai do mundo e volta quando alguém chega.
2. **Relógio da simulação:** fome, comida e os fins por fome e por bolsa cheia calculados para o tempo longe.
3. **Perigo da área:** monstros possíveis pelas regras de spawn do jogo (bioma, estrutura, luz, dia e noite).
4. **Lutas esperadas** e as **terras desconhecidas** (área não olhada: perigo sorteado, recompensa em dobro).
5. **Morte do JNPC:** o golpe letal vira a punição na bolsa, na durabilidade e no XP.
6. **Minerar, coletar e caçar longe por valor esperado:** sorteio das loot tables reais, nada é quebrado nem morto.
7. **Patrulha longe:** colheita e árvores feitas de verdade, aceleradas, na volta.
8. **Viagem para casa** com fome e risco; um jogador no caminho encontra o JNPC, que termina a pé.
9. **Baú de Expedição longe:** idas e voltas durante o trabalho longe, no login e como viagem de depósito ao vivo.
10. **Arco e besta** a mais de 5 blocos, e a melhor arma nas lutas longe.

**O que funciona hoje** (Cenas 10 e 11):
- ✅ Sair do mundo e voltar onde estaria.
- ✅ Fome, lutas e rendimento calculados longe.
- ✅ Morte do JNPC: sem keepInventory perde 60–80% da bolsa; com keepInventory só desgaste e metade do XP. Jogador volta na base, sem tela de morte.
- 🟡 O jogador entrando com a bolsa cheia de drops das lutas longe.

**Ficou para depois (não testado):** Nether na busca do chão seguro; nenhum chão seguro em volta; besta com Infinidade; alvo em zigue-zague; baú cheio, trancado ou em outra dimensão longe; reinício ou login no meio da viagem; fim por bolsa cheia longe; ferramenta no limite longe; crash entre a gravação do `.dat` e a da ficha; comportamento próprio perto do Warden.

---

## Fase 5 — Equilíbrio, compatibilidade e combate (2026-12-06 → 08, `neoforge-fase5`)

**Objetivo:** frear o farm, abrir tudo para a config, conviver com os mods do All The Mods 11 e refinar o combate. Foi a fase mais longa.

**Construído, na ordem:**

*Plano principal (etapas 1 a 8)*
1. Ajustes da Fase 4: árvore inteira removida na volta, intervalo da caça mantido, sobras da caça preservadas.
2. Drops das lutas longe vão ao Baú de Expedição quando a bolsa enche.
3. **Desgaste 15% maior** e a área de config `balance`.
4. **Eficiência de 70%** e rendimento decrescente (-15% a cada 3 h, piso 40%).
5. **24 h** de servidor ligado encerram a sessão; **limite de JNPCs** com fila.
6. **Presença:** fora do sono, do `/list` e do menu de servidores; sem Phantoms nem insônia.
7. **Configuração completa:** 41 valores saíram do código; áreas novas `combat` e `hunt`.
8. **Compatibilidade com o ATM11** (lápide, mochilas, claims, armazenamentos, Apotheosis, ToolBelt, Ice and Fire...).

*Pedidos no caminho*
- Cliente espectador **Watcher** para assistir aos testes.
- Árvores altas 2x2 com **escada caracol**, corte retomado depois de interrupção, folhas só até as mudas.
- Nunca quebrar o bloco embaixo dos pés.
- Criativo e espectador não viram JNPC.
- **Radar dos JNPCs** (ferramenta de debug) e o **log de ações** de cada JNPC.
- Torre de blocos com o inventário, tábuas e pedras; subir mais do topo.
- **Patrulha pacífica** que evita a luta; forma curta `/ish`; `debug tp`.
- **Pontes agachado** (temporárias para troncos, permanentes para o resto), gravadas para sobreviver a crash.
- Ferramentas de debug, comer só em segurança, "Jogador" em vez de "dono" em todos os textos.
- **Tarefa `expedição`**: lugares desbloqueados ao pisar, foto do lugar, terras desconhecidas, aviso sem Baú de Expedição.

*Combate refinado (2026-12-08)*
- Ritmo do golpe (espera depois da barra cheia).
- Creeper sem arco, neutros bravos e golem, homem do Fim (olhar e pernas), blaze/ghast/esqueleto wither com arco primeiro, bola de fogo rebatida.
- Proteção do olhar (górgona), fuga correndo e pulando (ciclope), tiro em parábola até 59 blocos, visão longa de ghast e blaze, corrida até a cocatriz.
- Jogador que ataca: luta com 55% ou mais de chance, senão foge.
    >Anotações para depois (levada às "Atualizações futuras" do `DESIGN.md` como "Modo Desespero"): Desenvolver regra de desespero pela sobrevivencia, em poucos casos (1 a cada 3 lutas entre JNPCs e Jogadores reais), fazer o JNPC tomar uma poção suspeita (gerada para efeito estético) e entrar em "Modo Berserker ou Desespero pela sobrevivencia (nome a definir)", onde o JNPC reduz o tempo de espera entre os ataques após a barra de ataque estar cheia. Manter anotado e levar para atualizações futuras.
- Espera depois da fuga; beira alta = encurralado.
    >Anotações para depois (levada às "Atualizações futuras" do `DESIGN.md` como "Aceitar dano para sobreviver"): Analisar risco de sobrevivencia, jogadores reais não ligam de levar certas porcentagens de dano, se isso fazer eles sobreviverem a um combate perigoso. Manter anotado e levar para atualizações futuras.
- Piglins e ouro.
    >Agendar novo teste visual. (Agendado: Mapa para os testes, Sessão D.)
- Árvores de mods inteiras, copas altas, folhas de mod reconhecidas.
    >Agendar novo teste visual com o que ja foi comprovado que funciona. (Agendado: Mapa para os testes, Sessão E.)

**O que funciona hoje** (Cenas 3, 4, 12, 12b, 13 e "Compatibilidade com o ATM11"):
- ✅ Anti-farm completo (desgaste, 70%, rendimento decrescente, 24 h, limite e fila).
- ✅ JNPC fora do sono, do `/list` e das estatísticas do jogo.
- ✅ Expedição a biomas e estruturas desbloqueados, com baús reais das loot tables (inclusive Lootr).
- ✅ Combate contra mais de 20 tipos de monstro, testado em jogo.
- ✅ Lápide (Epitaphs), claims (FTB Chunks), Sophisticated Storage/Backpacks, Functional Storage, Refined Storage, AE2, Lootr, ToolBelt, Curios, Spice of Life, Simple Magnets, Clumps, Apotheosis, Apothic Enchanting, Ice and Fire, ferramentas do Just Dire Things e do Silent Gear, FTB Quests.
- 🟡 Jogador atacando o JNPC (comportamento pareceu confuso no primeiro teste).
    > Analisar em atualizações futuras.
- 🟡 Bloqueio dos Phantoms; desgaste longe da arma, do arco e da armadura.
    > Analisar em atualizações futuras.
- ❌ Waypoint de morte (mods de mapa marcam só no cliente).

**Ficou para depois:**
- Entregas adiadas: lista de bloqueio configurável; baú duplo construído pelo JNPC.
- Testes adiados: todas as árvores do jogo base (ao vivo e longe) e as vinhas da selva; perigo longe com morte e punição; mais testes contra jogadores reais.
- Não testados no jogo: ME Chest do AE2 com célula; bolsa cheia no meio da árvore longe; correção do livro e login no meio da expedição; expedição em outra dimensão; minerar inteiro com o cinto do ToolBelt.
- Revisões: drops que se perdem longe sem baú; monstros do Apotheosis um pouco mais fracos longe.

---

## Antes da divulgação (2026-12-09)

- ✅ Licença **Apache 2.0** com o `NOTICE` do mod original, dentro do `.jar`.
- 🟡 Chamar o jogador de "Jogador": textos trocados; falta o comando para escolher o nome.
- ⬜ Nome novo do mod ("I'm Still Here", ID `im_still_here`): troca no código pendente.
- ⬜ Telemetria: resolver antes do release final (regras das plataformas, LGPD e GDPR).

---

## Fase 6 — Eventos (em andamento, `neoforge-fase6`)

**Objetivo:** dar vida ao mundo com eventos raros (no máximo 2 a 3 por sessão), um por vez, do mais complexo ao mais simples, cada um num chat separado (`PROMPTS_FASE_6.md`).

**Base comum (evento 1):** área de config `events` (`/ish events <chave> [valor]`), estado dos eventos por sessão do JNPC, teto de 3 eventos por sessão, sorteios longe com a semente fixa da sessão, tag dos monstros de emboscada e textos em datapack.

| # | Evento | Status |
|---|---|---|
| 1 | Pedido de Socorro (aviso por chifre e fogos, base comum dos eventos) | ✅ 2026-12-10 |
| 2 | Diário de Expedição | ✅ 2026-12-10 |
| 3 | Mapa do tesouro | ✅ 2026-12-10 |
| 4 | Acampamento | ✅ 2026-12-10 |
| 5 | Contratempos (tempestade e se perder) | ⬜ |
| 6 | Achado de exploração | ⬜ |
| 7 | Escavação | ⬜ |
| 8 | Ajuda do golem | ⬜ |
| 9 | Retorno triunfal | ⬜ |
| 10 | Saudação | ⬜ |

### Evento 1 — Pedido de Socorro (2026-12-09 → 10)

**Construído, na ordem:** base comum dos eventos → pedido guardado como dados, com prazo e limpeza no reinício → emboscada em volta do JNPC e situação A (encontro: 1 em cada 5) → avisos (chifre, fogos, som distante e sussurro com a direção) → situação B (perto de um jogador sorteado, a 128–224 blocos) com a volta ao lugar de antes → fim do evento (recompensa por loot table para quem ajudou, cooldown do ajudante, bônus de até 20%, abandono por valor esperado, morte) → luta até o fim da emboscada → `/ish debug sos` e `/ish debug event`.

**O que funciona hoje:**
- ✅ Situação B do começo ao fim: nascimento perto do jogador, sussurro na direção certa, aparição a 48 blocos com 6 a 8 monstros, ajudante registrado, agradecimento, recompensa, cooldown de 360 min, bônus, volta aos dados.
- ✅ Morte do JNPC na luta ao vivo (sem recompensa, com lápide).
- ✅ O JNPC luta até o fim (sem fugir nem recuar) e não viaja no meio da emboscada.
- ✅ De dia, monstros da noite do lugar, com capacete nos que queimam no sol.

**Ficou para depois** ("Atualizações futuras", decisão de 2026-12-10): situação A, abandono, login do jogador do JNPC no meio, expiração, reinício, dois ajudantes, ajudante offline, só fogos ou sem kit, distância de simulação baixa, capacetes de dia; conferir se curar o JNPC "engana" o bônus; comemoração depois do sucesso; monstros alterados por mods (Apotheosis); emboscada mais rara de dia.

### Evento 2 — Diário de Expedição (2026-12-10)

**Construído, na ordem:** registro gravado da sessão (contadores no `.dat`) → log da última expedição → árvore pela metade e cópia dos avisos do chat → trechos em datapack (`jnpc_journal`) → montagem e entrega do livro no login, com edições → `/ish debug journal`. Correção achada no teste: a conta longe não cai mais quando um mod quebra dentro do evento `BreakSpeed` (Thaumaturge).

**O que funciona hoje:**
- ✅ Livro escrito pelo JNPC, em primeira pessoa e bem-humorado, com as últimas 5 sessões (a mais nova completa, as outras resumidas), refeito a cada login.
- ✅ Tarefas, itens, blocos, monstros, comida, depósitos, tempo longe, expedição como aventura, eventos, árvore pela metade com coordenadas, morte e avisos.
- ✅ Edições (só a mais nova é trocada), inventário cheio (espera um espaço), sessão curta (sem Diário), teto de páginas, visual conferido no cliente.
- 🟡 Pedido de Socorro vencido com os nomes dos ajudantes; árvore grande pela metade na volta de longe.

### Evento 3 — Mapa do tesouro (2026-12-10)

**Construído, na ordem:** loot table e comando que mede a busca de estrutura → baús da expedição sorteados a partir do lugar, com o mapa de tesouro repetido descartado → o evento (15% por expedição a naufrágio ou ruína do oceano quando os baús não deram mapa novo; 1 por sessão; 6 h de cooldown) → aviso no chat, registro e trechos no Diário, linha no log do radar → `/ish debug event 3 <jogador>` → correção: naufrágios e ruínas do oceano se movem depois de gerados, então o desbloqueio e os baús usam as caixas atuais das peças.

**O que funciona hoje:**
- ✅ Mapa do baú do naufrágio apontando para o tesouro perto do lugar (não da base), com aviso no chat e trecho no Diário.
- ✅ Mapa repetido descartado; o complemento não busca de novo um lugar já conhecido.
- ✅ Complemento num naufrágio só com o baú de suprimentos; cooldown de 6 h bloqueando a sessão seguinte; o comando de teste, longe e no mundo.
- 🟡 Ruína do oceano (a do mundo de teste não tinha peças); o mapa visto no cliente.

### Evento 4 — Acampamento (2026-12-10)

**Pedido do usuário:** o acampamento é um evento bom (descanso), não um contratempo da expedição.

**Construído, na ordem:** config `events.camp_*` e a permissão gravada por sessão longe (para a previsão do fim e o cálculo de verdade darem o mesmo resultado) → o acampamento dentro do relógio longe (sorteio por noite, até o amanhecer, 1 em cada 4 lutas, trabalho parado, cura mais rápida e pela metade da comida) → aplicação na volta (teto, cooldown, registro do Diário, log do radar) e trechos no `jnpc_journal` → `/ish debug event 4 <jogador>` → campo "evento" no cartão do radar → correção: o comando vale no console.

**O que funciona hoje:**
- ✅ Acampamento sorteado à noite na expedição, já na previsão do fim; radar com "acampando (previsto)"; Diário contando a noite.
- ✅ Cooldown de 6 h bloqueando a sessão seguinte.
- ✅ Cura com bônus: 20 de vida com 2 frangos (pela regra do jogo seriam uns 5).
- 🟡 Luta durante o acampamento, Nether e Fim, ciclo do dia desligado, previsão comparada numa expedição inteira.

**Para depois:** acampamento em outras tarefas longe; encontro ao vivo com o JNPC acampado.

### Ferramentas de debug novas (2026-12-09)
- ✅ `DEBUG_TOOLS.md`: manual de todas as ferramentas de teste.
- ✅ **Debug Status Viewer** (`/ish debug status [on|off]`): vida, fome, ação e chance de vencer acima de cada JNPC, só para quem ligou.
- ✅ `/ish debug allList`: JNPCs no mundo, longe, viajando, na fila e mortos.
- ✅ `/ish debug resurrect <jogador>`: traz de volta um JNPC morto, onde ele morreu.
- ✅ `/ish debug event <número> [jogador]`: força um evento da Fase 6 (antes `/ish event`).

**Decidido para depois da Fase 6:** versões no mundo (visíveis) da tempestade, da escavação, da ajuda do golem e do acampamento; nesta fase eles ficam só longe.

---

## Fase 7 — Cliente (não iniciada)

Tela com botões para o To Do List, aviso ao desconectar sem Baú de Expedição, pacotes de rede e visuais próprios (`TODO(fase7)`). Depois dela: **ISH Core** (biblioteca) e **API pública**.

---

## Mapa para os testes

Tudo que já existe mas ainda não foi testado em jogo, agrupado pelo tipo de sessão que cada item pede. Quando um item for testado, marque-o aqui, no `FUNCIONALIDADES.md` e no "Acompanhamento das fases" do `DESIGN.md`.

### Sessão A — Testes visuais com o usuário (cliente real)
- [X] Editar o livro na tela (avisos e marca do jogador) e craftar o livro na grade. *(Fase 2)*
- [X] Animação de andar e pular do JNPC; skin e TAB com dois clientes. *(Fases 1–2)*
- [ ] Âncora de renascimento no Nether como base. *(Fase 2)*
- [ ] Entra-e-sai rápido com JNPC ativo. *(Fase 2)*
- [ ] Correção do livro ao editar uma linha `expedição`; login no meio da expedição. *(Fase 5)*

### Sessão B — Jogadores reais
- [ ] Jogador atacando o JNPC: chance de vencer, revide, fuga de 30 s, encurralado. *(Fase 5; analisar em atualizações futuras)*
- [ ] Pedido de Socorro: dois ajudantes; vencido com os nomes dos ajudantes no Diário; ajudante offline na entrega. *(Fase 6)*
- [ ] Pedido de Socorro: curar o JNPC na emboscada (poção de cura, absorção) e o efeito no bônus. *(Fase 6)*

### Sessão C — Longe (com o radar aberto)
- [ ] Busca do chão seguro no Nether; nenhum chão seguro em volta. *(Fase 4)*
- [ ] Baú cheio, trancado ou em outra dimensão longe. *(Fase 4)*
- [ ] Reinício ou login no meio da viagem para casa. *(Fase 4)*
- [ ] Fim por bolsa cheia longe; bolsa cheia no meio da árvore longe. *(Fases 4–5)*
- [ ] Ferramenta no limite de durabilidade longe. *(Fase 4)*
- [ ] Jogador entrando com a bolsa cheia de drops das lutas longe. *(Fase 4)*
- [ ] Perigo longe contra o equipamento, com morte e punição na bolsa. *(Fase 5)*
- [ ] Desgaste longe da arma, do arco e da armadura. *(Fase 5; analisar em atualizações futuras)*
- [ ] Expedição em outra dimensão. *(Fase 5)*

### Sessão D — Combate ao vivo
- [ ] Besta com Infinidade; alvo correndo em zigue-zague. *(Fase 4)*
- [ ] Piglins e ouro: novo teste visual dos quatro casos. *(Fase 5, pedido em 2026-12-10)*

### Sessão E — Árvores
- [ ] Todas as árvores do jogo base, ao vivo e longe; decidir as vinhas da selva com tesoura. *(Fase 5)*
- [ ] Árvores de mods: novo teste visual só com as que já foram comprovadas (Terralith, Regions Unexplored, Croptopia e as outras da Cena 3). *(Fase 5, pedido em 2026-12-10)*
- [ ] Árvore grande pela metade na volta de longe, contada no Diário. *(Fase 6)*

### Sessão F — Mundo e servidor
- [ ] Bloqueio dos Phantoms (jogador com 3 dias sem dormir). *(Fase 5; analisar em atualizações futuras)*
- [ ] Crash entre a gravação do `.dat` e a da ficha; torre de crash no início do servidor. *(Fase 4)*
- [ ] Desligamento com jogador real online e vários JNPCs (`removeAll`). *(Fase 1)*

### Sessão G — Mods do ATM11
- [ ] ME Chest do AE2 com célula como Baú de Expedição. *(Fase 5)*
- [ ] Tarefa de minerar inteira com o cinto do ToolBelt. *(Fase 5)*
- [ ] Espaço de cinto próprio do ToolBelt (sem Curios); armas do cinto nas lutas. *(Fase 5, ainda não feito)*
- [ ] Emboscada do Pedido de Socorro com monstros alterados por mods (elites do Apotheosis). *(Fase 6)*

### Sessão H — Eventos (Fase 6)
- [ ] Mapa do tesouro: expedição a uma ruína do oceano; o mapa visto no cliente (desenho e X); o trecho "achado" lido no Diário; o limite de 1 por sessão sozinho. *(evento 3)*
- [ ] Acampamento: luta durante o acampamento; expedição no Nether ou no Fim; ciclo do dia desligado; previsão comparada com o fim de verdade numa expedição inteira. *(evento 4)*
- [ ] Pedido de Socorro, situação A (encontro), com e sem emboscada.
- [ ] Pedido de Socorro: abandono no meio da luta; jogador do JNPC entrando com 50% ou mais e com menos de 50% dos monstros mortos.
- [ ] Pedido de Socorro: expiração sem ninguém chegar; reinício no meio.
- [ ] Pedido de Socorro: só com fogos, sem chifre nem fogos; revelação com distância de simulação baixa; capacetes de dia.

---

## Mapa para a documentação

| Para quem                 | Documento     | O que cobre |
|---                        |---            |---|
| Jogador                   | `README.md`   | Como usar o livro, as tarefas e as regras principais. |
| Demonstração / divulgação | `FUNCIONALIDADES.md` | Cenas do que o JNPC faz, na ordem do vídeo com o Watcher. |
| Visão por fase            | `STORYLINE.md` (este) | O que cada fase trouxe e o que falta testar. |
| Regras                    | `DESIGN.md` | Fonte da verdade do design e o acompanhamento das fases. |
| Ordem das decisões do JNPC| `PRIORIDADES.md` | O que ele decide primeiro, como o código faz hoje. |
| Desenvolvimento           | `PROXIMOS_PASSOS.md` | Decisões, etapas e pendências de cada fase. |
| Estudo do código          | `GUIA_DO_CODIGO.md` | Arquivos, fluxos, onde mudar cada regra, glossário. |
| Estudo dos problemas      | `HISTORICO.md` | Problema, causa, solução e lição. |
| Compatibilidade           | `ANALISE_APOTHIC_ENCHANTING.md`, `ANALISES_PENDENTES.md` | Análises de mods específicos. |
| Host do servidor          | `README.md` (config e datapacks) | Comandos `/ish`, áreas da config, tags e datapacks. |
| Testes                    | `DEBUG_TOOLS.md` | Comandos `/ish debug`, radar, log de ações, clientes e servidor de teste. |
| Fase 6                    | `PROMPTS_FASE_6.md` | Texto de partida do chat de cada evento. |

**Lacunas para documentar antes do release:** um manual curto para o host (config por área com exemplos), uma página de compatibilidade com o ATM11 separada do `FUNCIONALIDADES.md` e uma lista de limitações conhecidas (❌ e 🟡 acima).
