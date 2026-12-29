# Ferramentas de debug do I'm Still Here

Este arquivo reúne **todas as ferramentas de debug e teste** que existem hoje no mod e no repositório. Nenhuma delas faz parte da experiência normal do jogador: servem para testar o JNPC sem esperar horas, ver o que ele faz quando está longe e reproduzir situações difíceis.

Situação em 2026-12-10 (branch `neoforge-fase6`). Ao criar uma ferramenta nova, acrescente-a aqui.

| Ferramenta | Onde fica | Para quê |
|---|---|---|
| [Comandos `/ish debug`](#1-comandos-ish-debug) | `command/ImStillHereCommand.java` | Mexer no JNPC, na bolsa, no relógio e nos eventos pelo chat ou console |
| [Radar](#2-radar-dos-jnpcs) | `jnpc/RadarExport.java` + `tools/radar/radar.html` | Ver no navegador onde estão os JNPCs e o que fazem, inclusive longe |
| [Log de ações](#3-log-de-ações-activitylog) | `jnpc/ActivityLog.java` | As últimas 12 ações de cada JNPC, mostradas no radar |
| [Clientes e servidor de teste](#4-clientes-e-servidor-de-teste) | `build.gradle` | Alice, Bob e Watcher entram sozinhos; console do servidor por arquivo |
| [Log do servidor](#5-log-do-servidor) | `LOGGER` em várias classes | Linhas `JNPC of ...` no console, em inglês |

---

## 1. Comandos `/ish debug`

- **Quem pode usar:** só operadores (OP, nível 2, o mesmo de `/tp` e `/give`). Funcionam no chat e no console do servidor.
- **Nome do comando:** `/ish debug ...` (desde 2026-12-12, `/ish` é o único nome; `/istillhere` deixou de existir).
- **`<jogador>`:** na maioria dos comandos é o **nome do jogador dono do JNPC** (o TAB sugere os nomes que têm JNPC). Quando o comando pede um jogador real online, isso está dito na tabela.
- **JNPC "no mundo" × "longe":** vários comandos só funcionam com o JNPC no mundo (perto de um jogador, com IA). Longe, ele é só dados (ver `DESIGN.md`).
- `debug` é palavra reservada do comando, como `list` e `clear`.

### 1.1 Ferramentas e itens de teste

| Comando | O que faz |
|---|---|
| `/ish debug tools <jogador>` | Dá as ferramentas de teste: **Debug Pickaxe, Debug Axe, Debug Shovel, Debug Hoe e Debug Shears**. São itens normais do jogo, de ferro, com Eficiência V e **inquebráveis**. Serve para jogador real ou JNPC. |
| `/ish debug tools <jogador> finite` | Tira o "inquebrável" das ferramentas Debug do inventário (para testar desgaste). |
| `/ish debug tools <jogador> infinite` | Devolve o "inquebrável". |
| `/ish debug bagitem <jogador> "<item>" <quantidade>` | Põe itens na **bolsa de expedição** do JNPC (1 a 64). Ex.: `"minecraft:jungle_sapling" 8`. |
| `/ish debug fillbag <jogador>` | Enche a bolsa do JNPC com pedregulho e soma 50 de XP. |
| `/ish debug pillarblocks <jogador>` | Põe 32 de terra na bolsa (blocos da torre para alcançar blocos altos). |
| `/ish debug packitem <jogador> <espaço> "<item>" <quantidade>` | Põe itens **dentro** do item com inventário (mochila, caixa de shulker) que está no espaço 0 a 35 do inventário, pela API do NeoForge. Teste das mochilas (Fase 5). |

> **Regra dos testes:** use sempre as ferramentas Debug, para um machado gasto não mudar o comportamento do JNPC sem ninguém perceber. Dê o livro To Do List com `give` (antes, `clear <jogador> minecraft:writable_book`) e **nunca** com `item replace ... hotbar.N`: o JNPC move a ferramenta ou a arma para o espaço selecionado, e o `item replace` já apagou um arco e um Debug Axe assim.

### 1.2 Movimento e posição

| Comando | O que faz |
|---|---|
| `/ish debug walk <jogador> <x y z>` | Calcula um caminho e faz o JNPC andar até o bloco, sem depender do livro. Testa física e caminho. |
| `/ish debug tp <jogador> <x y z>` | Traz o JNPC (no mundo) para o bloco, na mesma dimensão. |
| `/ish debug tp <jogador> here` | Traz o JNPC para onde está quem digitou. Útil quando ele cai ou foge da área de testes. |
| `/ish debug break <jogador> <x y z>` | O JNPC quebra **um** bloco ao alcance do braço, pelo caminho normal do jogador falso (respeita claims). Resultado no log: `JNPC of ... debug break at ...`. |

### 1.3 Tarefas, bolsa e baús

| Comando | O que faz |
|---|---|
| `/ish debug restart <jogador>` | Relê o livro do JNPC e recomeça as tarefas da primeira linha, sem o jogador relogar. |
| `/ish debug setchest <jogador> <x y z>` | Grava o Baú de Expedição no livro, sem o Shift + clique. |
| `/ish debug bag <jogador>` | Mostra a bolsa de expedição, o Baú de Expedição e os avisos pendentes do JNPC. |
| `/ish debug depositfail <jogador>` | O **próximo** depósito no Baú de Expedição falha de propósito (uma vez). Testa o aviso ao jogador e os baús temporários sem trancar o baú. |
| `/ish debug overflow <jogador>` | Cria um baú de sobra perto de um **jogador real**, com 27 pilhas de pedregulho. Testa as regras do baú (só o dono abre primeiro, ninguém quebra, some quando esvazia). |
| `/ish debug huntcheck <jogador>` | Lista os animais perto do JNPC e diz, para cada um, se pode ser caçado ou por que não (regras do `HuntRules`). Não caça nada. |

### 1.4 Fome e tempo

| Comando | O que faz |
|---|---|
| `/ish debug hunger <jogador> <0-20>` | Muda a fome do JNPC (testar comer e o "sem comida"). |
| `/ish debug speed <jogador> <fator>` | Multiplica o gasto de fome e o relógio do "sem comida" (0,01 a 10.000). Ex.: `120` faz 10 min virarem 5 s. **Não é salvo:** volta ao normal se o JNPC sair do mundo. |
| `/ish debug starve <jogador>` | O JNPC entra no "sem comida" agora. |
| `/ish debug worktime <jogador> <horas>` | Finge que a sessão de trabalho dura N horas (0 a 168), mesmo num mundo mais novo que isso (corrigido em 2026-12-12). Testa o rendimento decrescente do anti-farm (-15% a cada 3 h). |

### 1.5 Longe, perigo e combate (Fase 4)

| Comando | O que faz |
|---|---|
| `/ish debug farclock <jogador> <minutos>` | Com o JNPC **longe**, adianta o relógio dele (até 30 dias). Muda só a ficha; o cálculo de verdade acontece quando ele volta, quando o jogador entra ou quando a hora do fim chega. |
| `/ish debug risk <jogador>` | Mostra o perigo da área da tarefa: monstros possíveis e chances. No mundo, calcula agora (sem gravar); longe ou viajando, mostra o perfil gravado na ficha. |
| `/ish debug combat <jogador> <minutos>` | Com o JNPC **no mundo**, simula N minutos longe (fome, comida e lutas esperadas) **sem mudar nada**. No fim mostra os números de uma luta contra cada monstro (golpes, dano tomado, desgaste): troque o equipamento e rode de novo para comparar. Os drops não são sorteados. |
| `/ish debug combat <jogador> <minutos> unknown` | O mesmo, como se fossem "terras desconhecidas". |

### 1.6 Expedição (Fase 5)

| Comando | O que faz |
|---|---|
| `/ish debug places <jogador>` | Lugares desbloqueados para expedição (bioma ou estrutura, onde, perigo, dificuldade, recompensa, blocos, animais, baús), a expedição em curso e o tamanho do catálogo do mundo. O jogador (ou o JNPC dele) precisa estar no servidor. |
| `/ish debug places <jogador> clear` | Apaga os lugares e a expedição do jogador **e o catálogo do mundo inteiro**. |

### 1.7 Presença (Fase 5)

| Comando | O que faz |
|---|---|
| `/ish debug sleep <jogador> <x y z>` | Um **jogador real** deita na cama da posição, como num clique, com todas as conferências do jogo (noite, monstros perto, distância). Testa pelo console que o JNPC não impede a noite de passar. |

### 1.7b Visão geral dos JNPCs (2026-12-09)

| Comando | O que faz |
|---|---|
| `/ish debug status [on\|off]` | **Debug Status Viewer:** mostra acima de cada JNPC no mundo o nick, a vida, a fome, a ação atual e, lutando ou caçando, a chance de vencer. Só quem digitou vê; nada é criado no mundo (o texto existe só no cliente). Sem `on`/`off`, alterna. |
| `/ish debug allList` | Tudo o que o servidor tem registrado: JNPCs no mundo, longe, viajando, na fila e mortos, uma linha por jogador. |
| `/ish debug resurrect <jogador>` | Traz de volta um JNPC morto, onde ele morreu (o TAB sugere só os nomes com ficha de morto). |

### 1.8 Eventos (Fase 6)

| Comando | O que faz |
|---|---|
| `/ish debug sos <jogador> meet` | Força um **Pedido de Socorro, situação A**, no JNPC que está no mundo, sem a chance e sem as regras comuns. A emboscada aparece quando um jogador real chega à distância de revelação. |
| `/ish debug sos <jogador> far [alvo]` | Força um **Pedido de Socorro, situação B**, no JNPC que está longe (em dados), perto do jogador `alvo` (ou de quem digitou). |
| `/ish debug journal` | Monta de novo o **Diário de Expedição** de quem digitou, pelo histórico gravado, e o entrega como no login (troca a edição mais alta ou dá um novo; inventário cheio = pendente). Precisa de pelo menos uma sessão de JNPC registrada. Do console: `execute as <jogador> run ish debug journal`. |
| `/ish debug cooldowns clear` | Zera **todos os cooldowns em andamento** dos eventos da Fase 6 (de cada evento de cada JNPC, no `events.dat`) e o cooldown de ajudante do Pedido de Socorro. Ficam: a contagem da sessão (o teto e o "1 por sessão"), os registros do Diário e as permissões já decididas de uma sessão longe em curso (acampamento, tempestade, golem). Pedido do usuário nos testes do evento 9 (2026-12-11). |
| `/ish debug event <número> [jogador]` | Força o evento de número N (ordem de criação da Fase 6) **perto de quem digitou**; use no jogo. O 2 (Diário de Expedição) é o mesmo que `/ish debug journal`. O 1, o Pedido de Socorro: nasce na situação B com o JNPC dado, ou, sem nome, com o primeiro JNPC longe que não seja o seu. Para gravar vídeos: no sucesso fica calado e zera o seu cooldown de ajudante (a recompensa sempre aparece). O 3 (Mapa do tesouro), sem nome: faz um mapa do tesouro a partir de onde você está, põe no seu inventário e mostra no chat para onde ele aponta e quanto tempo a busca levou (para medir; não grava nada). Com nome (o JNPC numa expedição a naufrágio ou ruína do oceano): o complemento do evento, sem chance, cooldown nem teto (e sem contar para eles); o mapa entra na bolsa com o aviso e o registro do Diário, mesmo se o tesouro for repetido. JNPC no mundo: na hora, com o lugar, o tesouro, o tempo da busca e "novo/REPETIDO" no chat. JNPC longe: fica marcado (só na memória) e o mapa sai na próxima conta longe **com trabalho numa expedição a naufrágio ou ruína** (volta ao mundo ou login; com o JNPC em casa, a marca espera a próxima expedição); o resultado vai para o log (`Treasure map event ... (forced)`). O 4 (Acampamento), só com nome (vale também no console do servidor): força o acampamento na próxima noite de trabalho da expedição na conta longe, sem chance, cooldown nem teto (e sem contar para eles); valem as outras condições (expedição no lugar, dimensão com dia e noite, comida). JNPC longe: vale para a sessão longe atual (a previsão do fim não sabia; a volta pode sair diferente da prevista). JNPC no mundo: vale para a próxima saída para longe (a previsão já o inclui e o radar mostra "acampando" na janela prevista). Resultado no log (`Camp of the JNPC of ... (forced)`), no log do radar e no Diário. O 5 (Contratempos), com nome e tipo, `/ish debug event 5 <jogador> <tempestade|perder>` (vale também no console), sem chance, cooldown nem teto (e sem contar para eles), com o registro do Diário: `perder` faz a próxima viagem do JNPC (ida ou volta da expedição, ou volta para casa) sair com o tempo a mais (marca só na memória; log `got lost on the way ... (forced)`); `tempestade` precisa do JNPC longe numa expedição cujo lugar pode ter tempestade (dimensão com clima, bioma com chuva ou neve, fora da tag `jnpc_storm_sheltered`) e começa a tempestade agora (ou na chegada, se ele está na viagem de ida), com a duração da trovoada real se houver uma, senão 5 min (log `Thunderstorm caught ... (forced)`; o radar mostra "tempestade" ou "nevasca"). O 6 (Achado de exploração), só com nome (vale também no console e com o jogador online, ainda sem JNPC): força o achado na próxima conta longe (volta ao mundo ou login), sem tempo de trabalho, chance, cooldown nem teto (e sem contar para eles), com o registro do Diário; valem as condições do lugar (uma estrutura conhecida com baú na foto a até `events.exploration_find_radius` blocos do trabalho longe, fora a da própria expedição). Resultado no log (`Exploration find of ... (forced)`, com o motivo quando não há achado) e no log do radar; usar o comando de novo mostra o último achado forçado daquele JNPC (e marca de novo). O 7 (Escavação), só com nome (vale também no console e com o jogador online, ainda sem JNPC): força a escavação na próxima conta longe, sem tempo de trabalho, chance, cooldown nem teto (e sem contar para eles), com o registro do Diário e **o desgaste de verdade do pincel**; valem as condições (pincel da tag `jnpc_brushes` no inventário ou na mão secundária, com durabilidade para 1 bloco, e uma estrutura conhecida com blocos suspeitos na foto a até `events.excavation_radius` blocos do trabalho longe, inclusive a da própria expedição). Resultado no log (`Excavation of ... (forced)`, com o motivo quando não há escavação) e no log do radar; usar o comando de novo mostra a última escavação forçada daquele JNPC (e marca de novo). Os blocos suspeitos de cada lugar aparecem no `/ish debug places` ("não contados" = foto antiga, completada na próxima visita). O 8 (Ajuda do golem), só com nome (vale também no console e com o jogador online, ainda sem JNPC): força a ajuda do golem na primeira luta perto de vila da próxima conta longe, sem chance, cooldown nem teto (e sem contar para eles), com o registro do Diário; valem as condições (uma vila conhecida da tag `jnpc_golem_villages` a até `events.golem_help_radius` blocos do trabalho longe, inclusive a da própria expedição, ou, nas tarefas na base, uma vila de verdade no ponto onde o JNPC saiu do mundo; e uma luta no ponto de trabalho, fora da viagem e nunca contra dragão). JNPC longe: vale para a sessão longe atual (a previsão do fim não sabia). JNPC no mundo ou jogador online: vale para a próxima saída para longe. Resultado no log (`Golem help for the JNPC of ...`, com "(forced)" ou o motivo quando não houve ajuda) e no log do radar; usar o comando de novo mostra a última ajuda forçada (e marca de novo). O 9 (Retorno triunfal), só com nome (vale também no console e com o jogador online, ainda sem JNPC): força a comemoração na próxima chegada ao vivo à base depois de uma viagem para casa (o JNPC aparece na base no fim da viagem com alguém perto, ou termina a pé uma viagem encontrada no caminho), sem chance, cooldown nem as condições de boa exploração (e sem contar para o limite da sessão nem para o cooldown); ainda exige um jogador real a até `events.triumphant_return_witness_distance` blocos. Marca só na memória (um reinício apaga). Resultado no log (`Triumphant return of ...`, com o motivo quando não houve comemoração), no log do radar e no Diário; usar o comando de novo mostra o último resultado daquele JNPC (e marca de novo). O 10 (Saudação), só com nome de um **JNPC no mundo** (vale também no console): força a saudação na próxima vez que um jogador real **entrar** no raio `events.greeting_distance` (quem já está perto precisa sair e voltar), sem chance, cooldowns, o limite da sessão nem a "bandeira" de quem já foi cumprimentado nesta aparição (e sem contar para eles), com a fala, o registro do Diário e a linha do radar; ainda exige o JNPC enxergar o jogador, o jogador fora do agachado e do invisível e o JNPC livre (sem luta, comemoração, emboscada...). Marca só na memória. Resultado no log (`Greeting of JNPC ...`, com o motivo quando foi pulada); usar o comando de novo mostra o último resultado daquele JNPC (e marca de novo). A encarada (jogador agachado olhando para o JNPC) e a resposta ao cumprimento do jogador (agachar 3 vezes em até 2 s) não precisam do comando. Até 2026-12-09 era `/ish event`. |

---

## 2. Radar dos JNPCs

Página fora do jogo que mostra, num mapa em forma de radar, os JNPCs (trabalhando, longe ou viajando), a base, o raio da tarefa, os jogadores, o rastro e a fila. É a principal ferramenta para ver o que o JNPC faz **longe**, quando ele não existe no mundo. Vem **desligado** (privacidade). Manual completo: [tools/radar/MANUAL.md](../tools/radar/MANUAL.md).

**Configuração** (área `radar`, com `/ish radar <chave> [valor]`; fica gravada na config):

| Chave | Padrão | O que faz |
|---|---|---|
| `enabled` | `false` | Grava ou não o arquivo do radar. |
| `interval_seconds` | — | De quantos em quantos segundos o arquivo é regravado (1 a 60). |
| `hide_coordinates` | `true` | Desloca todas as posições por um valor sorteado, para não revelar as bases. Use `false` nos testes. |
| `show_names` | `true` | Desligado, os nomes viram "JNPC 1", "Jogador 1"... |
| `include_players` | `true` | Põe também os jogadores reais no radar. |
| `history` | `false` | Grava `history.jsonl` (uma linha por gravação) para o replay. |

**Arquivos:** `<mundo>/im_still_here/radar/radar.json` (ao vivo) e `history.jsonl` (replay). Em desenvolvimento: `run-1.21.1/world/im_still_here/radar/`.

**Abrir ao vivo no desenvolvimento** (como fazemos nos testes longe):

1. No servidor: `/ish radar enabled true` e `/ish radar hide_coordinates false`.
2. Servidor web local na raiz do repositório (configuração `radar` do `.claude/launch.json`, porta 8765), ou à mão:
   ```powershell
   python -m http.server 8765 --bind 127.0.0.1
   ```
3. Abrir `http://localhost:8765/tools/radar/radar.html?src=/run-1.21.1/world/im_still_here/radar/radar.json`. Com `?src=` a página relê o arquivo a cada segundo.

Sem servidor web: abrir `radar.html` com dois cliques e usar **Abrir radar.json** (Chrome ou Edge; no Firefox, botão **Recarregar**). O botão **Demonstração** mostra dados inventados.

---

## 3. Log de ações (`ActivityLog`)

As últimas **12 ações** de cada JNPC, em português, mostradas no cartão dele no radar (8 na tela), a mais nova em cima, com a idade ("há 5 s"). Fica **só na memória do servidor**: some ao reiniciar e quando o jogador entra.

O que entra: troca de ação (`JnpcBrain`, só se durar 1 s ou mais), itens que entraram na bolsa e mobs mortos (`ExpeditionBag`), golpes dados e levados (`CombatEvents`), comida (`JnpcHunger`), viagens e saída para longe (`JnpcManager`), resumo da sessão longe (`FarClock`) e morte (`JnpcDeath`).

Repetições com a mesma chave a menos de 10 s uma da outra viram uma linha só ("atacou Zumbi (x10)", "coletou 5 Tronco de Carvalho"). Limites nas constantes `MAX_ENTRIES` e `MERGE_SECONDS` de `ActivityLog.java`.

---

## 4. Clientes e servidor de teste

Configurações de execução do `build.gradle` (cada uma vira uma tarefa `run<Nome>`):

| Tarefa | Pasta | O que é |
|---|---|---|
| `runServer` | `run-1.21.1/` | Servidor de teste, sem janela (`--nogui`). Lê o teclado do terminal, o que permite o console por arquivo. |
| `runClient` | `run-1.21.1/client/` | Cliente comum (testes manuais do usuário). |
| `runClientAlice` | `run-1.21.1/alice/` | Entra sozinho em `localhost` como **Alice**. |
| `runClientBob` | `run-1.21.1/bob/` | Entra sozinho como **Bob**. |
| `runClientWatcher` | `run-1.21.1/watcher/` | Cliente só para **assistir** aos testes, posto em modo espectador pelo console (com `spectators_generate_chunks false` não carrega chunks). Ao sair com o servidor ligado vira JNPC: remova com `/ish clear Watcher`. |

O servidor usa `online-mode=false` (qualquer nome entra) e `spawn-protection=0`. O nível de log é INFO em todas.

**Teste automático pelo console** (Git Bash, com `JAVA_HOME` apontando para o Java 25):

```
tail -f run-1.21.1/console-in.txt | ./gradlew runServer
echo "ish debug tools Bob" >> run-1.21.1/console-in.txt
```

**Derrubar o processo de um cliente simula o logout** (o JNPC aparece). Ao fim de cada sessão de testes: fechar os clientes, parar o servidor (`stop`) e o servidor web do radar.

Testes com **jogador real** (por exemplo, um jogador atacando o JNPC) ficam com o usuário: não simule com `/damage`.

---

## 5. Log do servidor

O mod escreve no log do servidor (em inglês) as linhas que começam com `JNPC of <jogador> ...`: tarefas, depósitos, mortes, sessões longe, quebra de teste etc. Com o nível INFO aparecem as linhas `LOGGER.info`. Algumas linhas mais detalhadas são `LOGGER.debug` e só aparecem com o nível DEBUG (troque `logLevel` em `build.gradle`; gera muito texto):

- `JnpcCombat`: começou ou parou de lutar contra um mob, e o motivo.
- `PotionSupport`: poção arremessada e em quem.
- `ToolContainers`: ferramenta tirada de um cinto de ferramentas.
- `WorkScanner`: quantos alvos de trabalho passaram nas regras.
- `FarCombat`: nível Apotheosis, versões elite e invasoras nas lutas longe.
- `SosEvents`: sorteio de Pedido de Socorro longe que ganhou mas não criou evento, e por quê.
- `ExpeditionPlaces`: falha ao ler a loot table do Lootr.

---

## Ideias registradas

- ⬜ Debug no nome do JNPC: tarefa atual, espaços da bolsa, fome e vida (`FUNCIONALIDADES.md`).
