# I'm Still Here

> *Your character stays in the world after you log out.* Mod NeoForge para Minecraft 1.21.1, pensado para servidores multiplayer e para o modpack All The Mods 10.

> Antes chamado **I Still Here**. Mundos da versão 0.6.0-alpha continuam funcionando: o mod lê os dados gravados com o nome antigo.

Quando um jogador sai do servidor, o personagem dele **continua no mundo** como um NPC, o **JNPC**. Ele faz as tarefas que o jogador escreveu num livro, por um tempo limitado pela comida que leva: patrulhar a base, seguir um amigo, minerar, coletar ou caçar. Quando o jogador volta, o JNPC some e o jogador continua exatamente de onde o personagem parou, com o que ele juntou.

> **Status: primeiro release Alpha.** Esta é a primeira versão jogável do mod, em NeoForge para a 1.21.1 (a versão do ATM 10): as **Fases 1 a 6 estão prontas**, incluindo os 10 eventos (veja [Eventos](#eventos)). Ainda não há telas nem visual próprio (Fase 7), e alguns casos ainda não foram testados em servidores de verdade. Experimente num mundo de teste ou com backup e conte o que achou nas [issues](https://github.com/FelpsSouza/Im-Still-Here/issues). As Fases 1 a 3 foram feitas antes em Fabric 1.21.11 (tag `v0.3.0-mc1.21.11`) e depois refeitas em NeoForge. As Fases 1 a 6 foram feitas na Minecraft 26.1.2 (tag `v0.6.0-mc26.1.2`) e levadas para a 1.21.1 em dezembro de 2026, porque a 26.1.2 estava instável e o ATM 10 é estável e tem mais mods.

---

## Como funciona

1. **Você sai do servidor** e o seu personagem fica no lugar, com a mesma skin, armadura, itens na mão, vida e XP. Os outros jogadores continuam vendo você.
2. **Ele trabalha enquanto você está fora**, seguindo as tarefas do livro **To Do List**.
3. **Longe de todos os jogadores**, ele sai do mundo e vira só dados: o tempo que passa é calculado (fome, lutas, rendimento), sem pesar no servidor.
4. **Você volta**, o JNPC some e você assume o personagem onde ele estiver, com tudo o que ele tinha e a bolsa do que coletou.

Quem sai no modo **criativo** ou **espectador** não vira JNPC.

Nada é duplicado nem perdido, nem itens, nem XP, nem durabilidade, mesmo com reinício ou crash do servidor. O estado do personagem passa sempre pelo arquivo do próprio jogador (`playerdata/<uuid>.dat`), e nunca existem duas cópias dele ao mesmo tempo.

O JNPC é um **jogador falso**, como no mod [Carpet](https://github.com/gnembon/fabric-carpet) (a ideia; o código é próprio). Para o jogo e para outros mods, ele é um jogador comum: funciona com mods de lápide, de proteção de terreno (claims), de log e com as gamerules. Ele quebra blocos pelo caminho normal de um jogador, então proteção de spawn e claims valem para ele também.

---

## O livro To Do List

No primeiro login, cada jogador recebe um **To Do List**, um Livro e Pena com nome próprio. Escreva **uma tarefa por linha**, em português ou em inglês. A ordem das linhas é a prioridade.

```
seguir Bob
minerar ferro 16
caçar vaca
patrulhar 16 ativo
```

| Tarefa | Inglês | O que faz |
|---|---|---|
| `patrulhar [raio] [pacifico, ativo ou agressivo]` | `patrol [radius] [peaceful, active or aggressive]` | Anda em volta da base, dentro do raio (padrão 16 blocos), colhendo, replantando e cortando árvores. **Pacífico** evita a luta: foge de monstros e só enfrenta quem o atacou primeiro; **ativo** também caça e ataca monstros dentro do raio; **agressivo** ataca quase tudo dentro do raio (ver "Modo agressivo"). Sem o modo, vale o padrão do servidor (ativo). |
| `seguir <jogador> [defensivo ou agressivo]` | `follow <player> [defensive or aggressive]` | Anda atrás de um jogador, inclusive através de portais do Nether, e o defende. Sem o modo, defende o jogador e ajuda nas lutas dele. **Defensivo** (o antigo `pacifico`, que continua valendo): só ataca quem machucar o jogador ou o próprio JNPC. **Agressivo**: ataca quase tudo a até 12 blocos do jogador. |
| `minerar <alvo> [raio]` | `mine <target> [radius]` | Quebra os blocos do alvo em volta da base: `carvão`, `ferro`, `minérios`, `pedra`... ou uma tag com `#` (`#c:ores/iron`). Funciona com blocos de outros mods. |
| `coletar <alvo> [raio]` | `collect <target> [radius]` | O mesmo que minerar, com nomes de "coleta": `madeira`, `carvalho`, `areia`... Só árvores naturais (casas de madeira ficam). |
| `caçar [alvo] [raio]` | `hunt [target] [radius]` | Caça animais em volta da base: sem alvo, qualquer animal caçável; ou `vaca`, `porco`, `galinha`, `ovelha`, `coelho`, `coguvaca`, ou uma tag com `#`. |
| `expedição <lugar>` | `expedition <place>` | Viaja até um bioma ou estrutura que você **já pisou** (`desert`, `dark_forest`, `desert_pyramid`, `ancient_city`, de mods também), trabalha lá e volta para a base: troncos, minérios, caça e os baús fechados da estrutura, pelo que o lugar real tem. Lugar ainda não desbloqueado: o livro avisa no chat e troca a linha por `expedição desconhecida`. |
| `expedição desconhecida` | `expedition unknown` | Vai a um lugar que algum jogador do servidor já desbloqueou, de preferência um que você ainda não conhece: mais lutas e mais recompensa. |

Um bioma ou estrutura fica **desbloqueado** para expedições quando você pisa nele (um aviso aparece no chat; dá para desligar em Esc > Mods > I'm Still Here > Config). Cada lugar tem uma dificuldade (perigo dos monstros de lá e um multiplicador por lugar), e mais perigo rende mais.

Se uma tarefa não pode começar (o amigo do "seguir" está offline, não há mais nada para minerar), o JNPC passa para a linha de baixo.

- **Validação:** ao fechar o livro, o servidor confere o texto e avisa os erros no chat. Linha com erro é ignorada.
- **De quem é o livro:** do primeiro jogador que escreve nele. Livro de outro jogador não vale.
- **Base:** é o seu ponto de respawn (cama ou âncora de renascimento). Sem nenhum dos dois, é o spawn do mundo.
- **Sem livro (ou sem tarefas válidas):** o JNPC fica parado onde você saiu.
- **Perdeu o livro?** Faça outro com **livro + pena + carne** (crua ou assada), em qualquer grade 2x2.

### Patrulha: colheita, árvores e caça

- **Colheita:** colhe só o que está maduro e replanta com a semente da própria colheita (trigo, cenoura, batata, beterraba, verruga do Nether, cana, bambu, cacto, melão, abóbora e outras). Cana, bambu e cacto ficam com a base; melão e abóbora ficam com o caule.
- **Árvores:** corta só árvores naturais, quebra as folhas até ter a muda e replanta a espécie certa.
  - Árvore 2x2: quebra folhas só até ter as 4 mudas.
  - O pinheiro gigante nunca é replantado em 2x2, porque espalha podzol; as mudas ficam na bolsa.
  - Árvore 2x2 alta: ele sobe por uma **escada caracol** aberta dentro do tronco e corta tudo na descida.
  - Tronco fino alto: ele sobe numa **torre de blocos** da bolsa e depois a desmonta.
  - Se ele sair do mundo no meio de uma árvore, termina a mesma árvore quando voltar.
- **Caça (só na patrulha ativa):** um animal a cada 2 min (configurável). Nunca caça animais com nome, na guia, domesticados, selados, filhotes ou em cercados, e sempre deixa pelo menos 2 adultos de cada espécie.

### Minerar e coletar

- Só blocos à mostra, sem cavar túneis. A exceção: até 2 "blocos de acesso" para alcançar um bloco escondido de um veio já começado, ou um tronco atrás de folhas.
- Escolhe a ferramenta mais rápida e nunca usa uma ferramenta quase quebrada. Fortuna e Toque Suave valem.
- Não quebra bloco encostado em lava nem o bloco em que está pisando, e nunca cava um buraco para baixo de si.

### Modo agressivo

- O JNPC ataca o que estiver à vista, se tiver 55% ou mais de chance de vencer: monstros, pillagers, neutros, animais soltos e jogadores desconhecidos. Nunca ataca aldeões, golens, pets, animais de cercado, gente do time ou com laço de amizade.
- Com um jogador desconhecido, às vezes ataca sem aviso; nas outras, avisa no chat e espera de 3 a 10 segundos para a pessoa ir embora. Só com o PvP ligado, e o host pode desligar (`combat.aggressive_attack_players`).
- Creepers, só com arco ou besta e munição.

### Regras do "seguir"

- Se o alvo atravessa um **portal do Nether**, o JNPC anda até o mesmo portal e atravessa também.
- Se o alvo vai para o **End** ou para uma dimensão não liberada pelo servidor, o JNPC avisa que não pode ir e volta para casa.
- Se o alvo some sem portal (`/tp`, pérola, morte, logout) ou se afasta demais, o JNPC avisa e volta para casa.
- **Voltar para casa:** se a base estiver perto, ele vai a pé. Se estiver longe, ele some quando não houver ninguém por perto e "viaja" até a base pelo tempo que levaria andando. Um jogador perto do caminho encontra o JNPC, que termina a viagem a pé.
- **Defesa:** ataca monstros que machucam o alvo ou que o alvo ataca (nunca jogadores, pets, aldeões ou golems). Contra creepers, mantém distância.
- **Poções:** se tiver poções de **arremesso** benéficas, joga no alvo quando ele está com pouca vida, pegando fogo, sem ar ou no começo de uma luta. Nunca joga se houver um monstro no raio do respingo.
- Com vida baixa, ele para de atacar e se afasta.

### Fome, bolsa de expedição e Baú de Expedição

- **A comida é o relógio.** O JNPC come a comida do inventário, da que enche menos para a que enche mais. Trabalho pesado gasta mais fome que andar. Sem comida, ele patrulha a base por 10 min, fica 2 min parado, diz uma frase no chat e sai do servidor.
- **Bolsa de expedição:** tudo o que o JNPC coleta (blocos, colheita, carne, drops e XP) vai para uma bolsa separada do seu inventário. Quando você volta, a bolsa é entregue, e o que não couber vai para um baú ao seu lado.
- **Baú de Expedição:** segurando o livro, **Shift + botão direito** num baú (ou barril) que você já pode abrir. Com a bolsa cheia, o JNPC leva tudo até ele e volta ao trabalho. Clique de novo no mesmo baú para desmarcar.
- **Baú cheio, quebrado ou recusado:** ele cria até 3 baús temporários ao lado do Baú de Expedição, que somem quando ficam vazios.
- Sem Baú de Expedição e com a bolsa cheia na patrulha, ele só patrulha por 15 min e depois sai do servidor.

### Longe dos jogadores (simulação preguiçosa)

- Sem nenhum jogador por perto (a distância de simulação do servidor), o JNPC sai do mundo e vira só dados. Quando alguém chega perto, ele volta onde estaria.
- Longe, o tempo é **calculado**: fome e comida, lutas esperadas e rendimento. O tempo com o servidor desligado não conta.
- **Minerar, coletar e caçar longe são por valor esperado:** nada é quebrado nem morto no mundo, e os itens são sorteados pelas loot tables reais do jogo.
- **A patrulha longe** é feita de verdade e acelerada quando ele volta ao mundo: colheita, árvores e replantio.
- Com a bolsa cheia longe, ele faz a ida e volta ao Baú de Expedição.
- **Encantamentos e efeitos de outros mods longe:** a conta longe dispara os mesmos eventos do NeoForge que o jogo dispararia ao quebrar um bloco ou derrotar um monstro (velocidade de quebra, drops do bloco, drops do mob). Assim valem longe efeitos como os do Apothic Enchanting (Fervor do Minerador, Dádiva da Terra, Saqueador) e as gemas do Apotheosis. ⚠️ Aviso: longe, quem "quebra" e "derrota" na conta é o próprio jogador, no login. Um mod que mande os drops direto para o inventário (coleta automática) vai pôr esses itens no inventário, e não na bolsa. Um mod que crie coisas no mundo nesses eventos vai criá-las onde o jogador está.

### Perigo, combate e morte

- **Perigo da área:** os monstros que podem aparecer ali pelas regras de spawn do jogo (bioma, estruturas, luz, dia e noite), contra a armadura e a melhor arma do JNPC. Chefes e o Warden ficam de fora (tag `jnpc_risk_ignored`).
- **Terras desconhecidas:** uma área que nenhum jogador viu tem perigo sorteado pela dificuldade do mundo e recompensas em dobro.
- **Dragões (Ice and Fire):** perto de um ninho ou caverna de dragão, longe dos jogadores, há lutas contra dragão com a mesma conta de dano dos outros monstros (a idade e a cor vêm do ninho). Vencer dá os despojos do corpo do dragão (escamas, carne e ossos) e o coração; perder é a morte do JNPC. Um dragão que o equipamento não consegue ferir é evitado.
- **Combate do dia a dia:** espera 0,75 s depois da barra de ataque cheia e 2 s entre flechas. Contra creeper sem arco, dá um golpe e recua correndo. Revida também neutros bravos e o golem de ferro. Rebate metade das bolas de fogo de ghast. Com pouca chance contra um homem do Fim (abaixo de 55%), olha para os pés dele.
- **Combate:** com arco ou besta e munição, ele atira com o alvo a mais de 5 blocos e ninguém na linha de tiro; perto, usa a espada.
- **Morte do JNPC:** o golpe que o mataria vira a "morte do JNPC".
  - **Sem keepInventory e sem lápide:** perde de 60% a 80% da bolsa (itens e XP), e os itens equipados perdem de 75% a 90% da durabilidade que resta.
  - **Com keepInventory ou mod de lápide:** nada se perde, mas todo o inventário perde de 75% a 90% da durabilidade que resta, e o XP da bolsa chega pela metade.
  - Nunca quebra um item. Você não vê tela de morte: entra na base, com vida e fome cheias, e recebe um aviso.

### Pillagers e Mau Presságio

- Ele **foge de pillagers** e companhia (tag `jnpc_flee_from`) e evita a área por alguns minutos. Só luta com eles se ficar encurralado, ou no modo agressivo, se puder vencer o grupo.
- Se você saiu com **Mau Presságio**, o efeito continua correndo no JNPC, mas ele não entra em vilas: nada de raid enquanto você está fora.

### Equilíbrio (anti-farm)

- Os itens do JNPC gastam **15% a mais** de durabilidade, ao vivo e longe.
- Ele trabalha a **70% da velocidade** de um jogador, e o rendimento cai **15% a cada 3 h** de sessão, mas nunca fica abaixo de 40% da velocidade de um jogador.
- Depois de **24 h** de servidor ligado sem o jogador, ele diz uma frase e vai embora de vez. A bolsa fica guardada para o jogador.
- **Limite de JNPCs** (padrão 5): acima dele, quem sai do servidor espera numa fila, sem fazer nada. Quando abre uma vaga, o primeiro da fila vira JNPC ao lado da cama.
- Ele não pega itens, XP nem flechas do chão e não ganha conquistas no seu lugar.
- Ele não conta para dormir (a noite passa sem ele), não aparece no `/list` nem no número de jogadores do menu de servidores, e nenhum Phantom nasce por causa dele. O tempo dele acordado não soma na sua "insônia".

---

## Eventos

De vez em quando, algo acontece com o JNPC enquanto você está fora. Os eventos são **raros**: cada um tem a sua chance e um tempo de espera (cooldown), e no máximo **3 por sessão** contam (`events.max_per_session`). O Retorno triunfal e a Saudação ficam fora desse limite. Tudo pode ser ajustado ou desligado na área `events` da config.

| Evento | Onde | O que acontece |
|---|---|---|
| **Pedido de Socorro** | Longe | O JNPC é emboscado por monstros. Ele chama ajuda com o chifre, foguetes e um sussurro no chat com a direção. É uma luta de verdade: se ele sobreviver, quem acertou os monstros ganha uma recompensa (loot table `events/sos_reward`) e ele leva um bônus de rendimento. |
| **Diário de Expedição** | Sempre | No login, você recebe um livro que só o JNPC escreve: o que ele fez, coletou, enfrentou e os eventos da sessão. Os textos ficam em datapack (`jnpc_journal`). |
| **Mapa do tesouro** | Expedição | Em naufrágios e ruínas do oceano, os mapas dos baús apontam para perto do lugar, sem repetir tesouro. |
| **Acampamento** | Longe | Numa noite da expedição, ele acampa até o amanhecer: luta menos e se cura mais rápido, gastando metade da comida. |
| **Contratempos** | Expedição e viagem | Numa trovoada de verdade, ele se abriga e pausa o trabalho. Na viagem, ele pode se perder e demorar mais, sobretudo nas terras desconhecidas. |
| **Achado de exploração** | Longe | Perto de uma estrutura conhecida, ele acha um baú esquecido e traz uma pilha de itens (loot table real do baú, com a sorte dele). |
| **Escavação** | Longe | Perto de uma estrutura com blocos suspeitos, ele escava de 1 a 3 com o pincel (loot tables de arqueologia reais). O pincel se gasta. |
| **Ajuda do golem** | Longe | Perto de uma vila, um golem de ferro entra numa luta e o JNPC toma metade do dano nela. |
| **Retorno triunfal** | Ao vivo | Na volta de uma boa expedição, com alguém por perto, ele comemora na base: saltos, chifre, foguetes e uma fala. Os aldeões comemoram junto. |
| **Saudação** | Ao vivo | Quando um jogador passa perto, ele para, olha, agacha, acena e diz uma fala. Você também pode cumprimentar primeiro, agachando 3 vezes em 2 s: ele sempre responde. |

---

## Roadmap

| Fase | Objetivo | Status |
|---|---|---|
| 1. MVP | JNPC aparece no logout e some no login | ✅ Concluída |
| 2. Livro | Tarefas por texto: patrulhar e seguir, combate, poções, pillagers | ✅ Concluída |
| 3. Coleta | Minerar, coletar e caçar, Baú de Expedição, fome, colheita e árvores | ✅ Concluída |
| 4. Longe | Simulação preguiçosa, perigo da área, combate esperado, morte, arco e besta | ✅ Concluída |
| 5. Equilíbrio | Anti-farm, limite de JNPCs, configuração completa e compatibilidade com o All The Mods 11 | ✅ Concluída |
| 6. Eventos | 10 eventos raros: Pedido de Socorro (com avisos por fogos e chifre), Diário de Expedição, Mapa do tesouro, Acampamento, Contratempos, Achado de exploração, Escavação, Ajuda do golem, Retorno triunfal e Saudação | ✅ Concluída (primeiro release Alpha) |
| 7. Cliente | Telas e visuais próprios | 🚧 Próxima |

A lista completa do que já funciona e do que está planejado fica em [FUNCIONALIDADES.md](docs/FUNCIONALIDADES.md). As regras de cada fase estão no [DESIGN.md](docs/DESIGN.md).

---

## Instalação

**Requisitos**
- Minecraft **1.21.1**
- [NeoForge](https://neoforged.net/) **21.1.268** ou mais novo (o All The Mods 10 já traz um NeoForge compatível)
- Java 21 (o mesmo que a Mojang distribui com a 1.21.1)

**Testado com mods do ATM 10:** Corail Tombstone, FTB Chunks, Curios, Sophisticated Backpacks e Apotheosis.

O mod é **obrigatório no servidor e no cliente**: jogadores sem o mod não entram no servidor. Coloque o `.jar` na pasta `mods/` dos dois lados.

> O `.jar` do release Alpha fica na página de [Releases](https://github.com/FelpsSouza/Im-Still-Here/releases) do GitHub, quando publicado. Você também pode compilar a partir do código (abaixo).

---

## Comandos (só operadores)

Todos os comandos começam com **`/ish`**, a sigla de I'm Still Here (ex.: `/ish list`).

| Comando | O que faz |
|---|---|
| `/ish list` | Lista os JNPCs (no mundo, longe ou viajando), o que estão fazendo, a fome, a bolsa, o ritmo, quanto falta para irem embora e a fila de espera. |
| `/ish clear <jogador>` | Remove o JNPC de um jogador com segurança; o estado volta ao jogador no próximo login. |
| `/ish <área> [chave] [valor]` | Mostra ou muda a configuração, sem reiniciar (ver abaixo). |
| `/ish debug ...` | Comandos de teste: `tools`, `walk`, `restart`, `hunger`, `speed`, `starve`, `bag`, `bagitem`, `fillbag`, `pillarblocks`, `depositfail`, `overflow`, `break`, `setchest`, `sleep`, `tp`, `huntcheck`, `risk`, `combat`, `farclock`, `worktime`, `places`, `sos`, `event`, `cooldowns`, `journal`, `status`, `resurrect` e `allList`. `/ish debug status on` mostra acima de cada JNPC, só para você, a vida, a fome, a ação e a chance de vencer a luta. `/ish debug resurrect` traz de volta um JNPC que morreu. `/ish debug tp <jogador> <x y z>` (ou `here`) traz o JNPC de volta à área de testes. `/ish debug packitem <jogador> <espaço> "<item>" <quantidade>` põe itens dentro de uma mochila (ou caixa de shulker) do inventário. `/ish debug tools <jogador>` dá as ferramentas de teste (Debug Pickaxe, Axe, Shovel, Hoe e Shears: itens do jogo, de ferro, Eficiência V e inquebráveis); `finite` e `infinite` tiram e devolvem o "inquebrável" para testar o desgaste. Todos estão descritos em [DEBUG_TOOLS.md](docs/DEBUG_TOOLS.md), junto com o radar, o log de ações e os clientes de teste. |

### Radar dos JNPCs (ferramenta de debug, fora do jogo)

Ferramenta de debug (não faz parte do release): mostra num mapa em forma de radar o que os JNPCs longe dos jogadores estão fazendo. Vem desligada.

1. No servidor: `/ish radar enabled true` (e `/ish radar history true` para gravar um replay).
2. Abra `tools/radar/radar.html` no navegador. Não precisa de internet nem de servidor web.
3. Clique em **Abrir radar.json** e escolha `<mundo>/im_still_here/radar/radar.json`. No Chrome e no Edge a página se atualiza sozinha; no Firefox, use **Recarregar**. **Abrir histórico** lê o `history.jsonl` da mesma pasta. **Demonstração** mostra dados inventados. Com um servidor web local, `radar.html?src=<caminho do radar.json>` abre já ao vivo (ver `tools/radar/MANUAL.md`). O cartão de cada JNPC mostra as últimas ações dele (coletou, lutou, comeu, viajou, voltou de longe).

O passo a passo completo, com onde fica a pasta do mundo em cada caso, está em [tools/radar/MANUAL.md](tools/radar/MANUAL.md).

Privacidade: por padrão as coordenadas saem deslocadas por um valor sorteado a cada início do servidor (o mapa mantém a forma, mas não revela onde ficam as bases). `show_names false` troca os nomes por "JNPC 1", "Jogador 1"; `include_players false` tira os jogadores reais.

---

## Configuração do servidor

O arquivo é `config/im_still_here-server.toml` (comentado; criado no primeiro início). Uma cópia em `world/serverconfig/` vale só para aquele mundo.
Os operadores também podem mudar os valores no jogo, sem reiniciar:

```
/ish balance              mostra as chaves da área "balance" e os valores atuais
/ish balance max_jnpcs 10
```

| Área | Chaves |
|---|---|
| `follow` | `defend_range`, `chase_limit`, `retreat_health`, `assist_attack`, `start_distance`, `lose_distance`, `portal_timeout`, `dimensions`, `keep_distance`, `sprint_distance` |
| `potions` | `heal_below`, `cooldown`, `throw_max_distance`, `low_air_fraction` |
| `patrol` | `pacific_flee_distance`, `default_mode`, `max_radius`, `default_radius`, `home_walk_distance`, `nearby_player_distance`, `vanish_timeout`, `travel_speed`, `full_bag_patrol_time`, `min_adults`, `pen_radius`, `hunt_interval`, `min_radius`, `pause_min_seconds`, `pause_max_seconds`, `harvest_scan_seconds`, `harvest_retry_minutes` |
| `raids` | `flee_distance`, `chased_flee_distance`, `avoid_time`, `flee_step`, `cornered_distance`, `cornered_after_seconds`, `cornered_seconds`, `after_flee_wait_seconds`, `after_flee_max_wait_seconds`, `edge_drop_blocks` |
| `combat` | `self_defense_range`, `give_up_seconds`, `creeper_safe_distance`, `ranged_min_distance`, `ranged_max_distance`, `shield_raise_distance`, `melee_extra_delay_seconds`, `ranged_shot_cooldown_seconds`, `fireball_deflect_chance`, `enderman_min_win_chance`, `enderman_leg_aim_chance`, `long_shot_max_distance`, `long_sight_distance`, `player_min_win_chance`, `player_flee_seconds`, `rush_distance`, `invader_vertical_range` |
| `hunt` | `max_escapes`, `escape_retry_seconds`, `rejected_seconds`, `empty_scans_to_finish`, `vertical_range`, `far_min_interval_seconds` |
| `hunger` | `work_cost`, `walk_cost`, `hunt_wait_cost`, `danger_eat_health`, `starving_level`, `starving_patrol_time`, `starving_idle_time` |
| `gather` | `bag_slots`, `overflow_chest_radius`, `min_tool_durability`, `default_radius`, `max_radius`, `access_blocks`, `chest_max_distance`, `max_temporary_chests`, `max_pillar_height`, `max_tree_pillar_height`, `max_bridge_length`, `min_radius`, `max_pillars`, `max_spiral_attempts`, `spiral_min_height`, `spiral_branch_radius`, `leaf_max_height`, `leaf_spread`, `leaves_max_seconds`, `max_pending_replants`, `deposit_timeout_seconds`, `max_notices` |
| `far` | `vanish_delay`, `work_time_multiplier`, `walk_seconds_per_block`, `hunt_interval_multiplier`, `blocks_per_tick`, `trees_per_tick`, `big_tree_blocks`, `big_tree_blocks_per_tick`, `travel_safe_minutes` |
| `risk` | `encounters_per_hour`, `pacific_encounter_multiplier`, `dragon_encounters_per_hour`, `damage_variation`, `unknown_danger_min`, `unknown_danger_max`, `unknown_reward_multiplier`, `death_bag_loss_min`, `death_bag_loss_max`, `death_wear_min`, `death_wear_max`, `death_keep_xp_factor`, `grave_mods`, `danger_radius`, `unknown_day_factor`, `unknown_easy_factor`, `unknown_hard_factor` |
| `balance` | `extra_wear`, `efficiency`, `fatigue_step_hours`, `fatigue_per_step`, `min_performance`, `inactivity_hours`, `max_jnpcs` |
| `expedition` | `work_minutes`, `scan_radius`, `unknown_distance`, `places_per_region`, `min_place_distance`, `max_places`, `place_difficulty`, `danger_reward_bonus`, `loot_cooldown_hours`, `check_seconds`, `catalog_max_places`, `unknown_difficulty_multiplier`, `unknown_reward_multiplier` |
| `radar` | `enabled`, `interval_seconds`, `hide_coordinates`, `show_names`, `include_players`, `history` |
| `events` | `max_per_session` e as chaves de cada evento, com o prefixo dele: `sos_`, `journal_`, `treasure_map_`, `camp_`, `mishap_storm_`, `mishap_lost_`, `exploration_find_`, `excavation_`, `golem_help_`, `triumphant_return_`, `greeting_` (cada um tem `_enabled`, `_chance` e o cooldown) |

### Datapacks

Nenhum bloco, item ou mob está fixo no código: tudo vem de tags e arquivos em `data/im_still_here/`, que um datapack do servidor pode trocar ou completar.

| Arquivo | Para que serve |
|---|---|
| `jnpc_targets/*.json`, `jnpc_hunt_targets/*.json` | Apelidos do livro (`carvão`, `madeira`, `vaca`...). |
| `jnpc_messages/*.json` | Frases que o JNPC diz no chat (sem comida, bolsa cheia, desistência do seguir, saída depois de 24 h). `{nick}` vira o nome do JNPC. |
| `tags/block/jnpc_crops`, `jnpc_tall_plants`, `jnpc_stem_fruits`, `jnpc_extra_plants`, `jnpc_pickable_plants`, `jnpc_food_plants` | O que a patrulha colhe, e o que vem primeiro quando ele está sem comida. |
| `tags/block/jnpc_tree_soil`, `jnpc_hand_breakable`, `jnpc_diggable` | Solo de árvore, blocos que ele quebra com a mão e blocos que podem ser "blocos de acesso". |
| `tags/block/jnpc_chest_refused` | Blocos que não servem de Baú de Expedição. |
| `tags/block/jnpc_expedition_blocks`, `tags/worldgen/biome/jnpc_expedition_ignored`, `tags/worldgen/structure/jnpc_expedition_ignored` | Blocos que a expedição recolhe (padrão: troncos e minérios) e biomas ou estruturas que nunca viram lugar de expedição. |
| `tags/item/jnpc_inedible`, `jnpc_pillar_blocks`, `jnpc_no_square_replant` | Comidas que ele nunca come, blocos da torre e das pontes, e mudas que nunca são plantadas em 2x2. |

| `tags/entity_type/jnpc_aggressive_ignored`, `jnpc_ranged_immune` | Mobs que o modo agressivo nunca ataca (abelha, allay) e mobs em que flecha não funciona (enderman). |
| `tags/entity_type/jnpc_flee_from`, `jnpc_huntable` | Mobs dos quais ele foge (pillagers e, do Ice and Fire, a górgona e o ciclope) e animais que ele pode caçar. |
| `tags/entity_type/jnpc_ranged_priority` | Mobs contra os quais ele prefere arco ou besta e recua para atirar (padrão: blaze, esqueleto wither, ghast). |
| `tags/entity_type/jnpc_long_sight_targets` | Mobs que ele nota de longe (até `combat.long_sight_distance`) e ataca primeiro, sem esperar ser provocado (padrão: ghast e blaze). |
| `tags/entity_type/jnpc_avoid_gaze` | Mobs para cujo rosto ele não olha (padrão: a górgona do Ice and Fire, se instalado). |
| `tags/entity_type/jnpc_rush_targets` | Mobs que ele ataca correndo até eles, só de espada, quando o miram (padrão: a cocatriz do Ice and Fire, se instalado; o olhar dela fere de longe). |
| `tags/entity_type/jnpc_sprint_jump_from` | Mobs dos quais ele foge correndo e pulando ao mesmo tempo, mais rápido (padrão: o ciclope do Ice and Fire, se instalado). |
| `tags/entity_type/jnpc_risk_ignored`, `jnpc_risk_own_rules`, `jnpc_unknown_lands_mobs` | Ajustes do cálculo de perigo. |
| `tags/entity_type/jnpc_hunt_unavailable` | Mobs que o livro recusa com "não é possível caçar ... no momento" (padrão: Phantom). |
| `jnpc_dragons/*.json` | Dragões de cada estrutura (ninho e caverna do Ice and Fire): o mob, a idade e a cor (NBT), a loot table do corpo e quantas vezes ela é sorteada, e itens extras (o coração). Entradas de mods ausentes são ignoradas. |
| `tags/potion/jnpc_blocked` | Poções que ele nunca joga. |
| `tags/enchantment/jnpc_avoided_weapon_enchantments` | Encantamentos que fazem o JNPC evitar a arma fora do "seguir" (padrão: Conhecimento das Eras do Apothic Enchanting, que troca os drops por XP). |
| `jnpc_journal/*.json` | Os trechos de texto do Diário de Expedição (vários por situação, sorteados). |
| `loot_table/events/sos_reward`, `treasure_map` | A recompensa de quem ajuda no Pedido de Socorro e o tesouro do Mapa do tesouro. |
| `tags/entity_type/jnpc_ambush_mobs`, `jnpc_celebrating_villagers`, `tags/item/jnpc_ambush_helmets`, `jnpc_brushes` | Os eventos: monstros que podem emboscar, aldeões que comemoram o Retorno triunfal, capacetes dos monstros da emboscada de dia e pincéis da Escavação. |
| `tags/worldgen/structure/jnpc_treasure_map_places`, `jnpc_golem_villages`, `jnpc_storm_sheltered` | Os lugares do Mapa do tesouro, as vilas da Ajuda do golem e os lugares abrigados da tempestade. |

**Exemplo: mais blocos para a torre.** A torre usa a tag `im_still_here:jnpc_pillar_blocks` (padrão: terra, pedregulho, pedras, deepslate, netherrack, pedra negra, pedra do End e todas as tábuas). Para somar blocos sem mexer no mod, crie num datapack o arquivo `data/im_still_here/tags/item/jnpc_pillar_blocks.json`:

```json
{ "replace": false, "values": ["minecraft:sandstone", "#minecraft:wool"] }
```

`"replace": false` soma à lista do mod; `true` a substitui. Use só blocos que não caem (areia e cascalho cairiam) e que o JNPC consegue quebrar de volta. Depois, `/reload`.

---

## Compilar a partir do código

```powershell
git clone https://github.com/FelpsSouza/Im-Still-Here.git
cd Im-Still-Here
./gradlew build
```

O `.jar` fica em `build/libs/`.

- **O mod é compilado com Java 21** (toolchain no `build.gradle`). O próprio Gradle roda num JDK 25 (`gradle/gradle-daemon-jvm.properties`); se ele não achar um instalado, baixa sozinho.
- **Para testar localmente:**
  - `./gradlew runServer` abre um servidor de desenvolvimento (na primeira vez, aceite a EULA em `run-1.21.1/eula.txt`).
  - `./gradlew runClientAlice`, `runClientBob` e `runClientWatcher` abrem clientes que entram sozinhos em `localhost` com esses nomes (use `online-mode=false` em `run-1.21.1/server.properties`). O Watcher serve para observar os testes como espectador. Atenção: um espectador não mantém o JNPC no mundo.

---

## Documentação do projeto

| Arquivo | Conteúdo |
|---|---|
| [DESIGN.md](docs/DESIGN.md) | Documento de design: regras do jogo, decisões e roadmap. É a fonte da verdade do projeto. |
| [FUNCIONALIDADES.md](docs/FUNCIONALIDADES.md) | O que o JNPC já faz (roteiro de demonstração) e o que está planejado. |
| [GUIA_DO_CODIGO.md](docs/GUIA_DO_CODIGO.md) | Mapa do código: o que cada arquivo faz, o fluxo principal, onde mudar cada regra e um glossário. |
| [PROXIMOS_PASSOS.md](docs/PROXIMOS_PASSOS.md) | Estado atual, decisões da fase em andamento, testes feitos e próximos passos. |
| [HISTORICO.md](docs/HISTORICO.md) | Problemas encontrados no desenvolvimento, as causas, as soluções e as lições. |
| [PROMPTS_FASE_6.md](docs/PROMPTS_FASE_6.md) | Os textos de partida de cada evento da Fase 6 e das pendências de cada um. |
| [STORYLINE.md](docs/STORYLINE.md) | A história do desenvolvimento fase por fase e o mapa dos testes pendentes. |
| [CLAUDE.md](CLAUDE.md) | Instruções usadas no desenvolvimento assistido por IA (Claude Code). |

Todo o código é **comentado em português**, pensado para quem quer estudar e alterar o mod.

---

## Licença

O I'm Still Here é distribuído sob a licença [Apache 2.0](LICENSE). O aviso de autoria do mod original está no arquivo [NOTICE](NOTICE).

As versões publicadas antes de 2026-12-09 foram lançadas sob a CC0 1.0.

## Derivados e créditos

Você pode estudar o código, fazer um fork, portar o mod para outra versão ou outro loader e criar a sua própria vertente. Só pedimos que siga estas regras:

- **Mantenha o crédito.** Leve o arquivo `NOTICE` junto e diga, na página do seu projeto, que ele é baseado no **I'm Still Here, de FelpsSouza**, com um link para este repositório.
- **Marque o que mudou.** Os arquivos que você alterar precisam dizer que foram modificados (regra da Apache 2.0).
- **Não use o nome como se fosse o oficial.** "I'm Still Here" identifica o mod original. Um derivado precisa de um nome próprio; "baseado no I'm Still Here" pode, "I'm Still Here 2" ou "I'm Still Here Reforged" não.
- **Quer contribuir com o original?** Pull Requests e issues são bem-vindos aqui.

## Derivatives and credits (English)

You may study, fork, port or build your own take on this mod under the [Apache 2.0](LICENSE) license. Please keep the [NOTICE](NOTICE) file, credit **I'm Still Here by FelpsSouza** with a link to this repository, mark the files you changed, and give your project its own name: "I'm Still Here" identifies the original mod.
