# Guia do Código — I'm Still Here (NeoForge 1.21.1)

Atualizado no **fechamento da Fase 4 em NeoForge** (2026-12-06), com as seções da Fase 5 e da Fase 6 (eventos 1 a 4, até 2026-12-10). Fases 1 a 3: livro To Do List, patrulhar, seguir com portais,
viagem para casa, combate, poções, fuga de pillagers, Mau Presságio, configuração do host, a fome real, a bolsa de
expedição, quebrar blocos, minerar e coletar, o Baú de Expedição (com baús temporários), colheita e árvores na
patrulha (com a torre de blocos), a caça e as falas do JNPC em datapack.
Fase 4: a **simulação longe** (o JNPC sem jogador real por perto vira "só dados"): o perigo da área, as lutas
esperadas, a morte e a punição, o rendimento da tarefa longe, a viagem para casa com fome, risco e encontro no
caminho, o Baú de Expedição longe e o arco ou a besta.

O mod roda em **NeoForge na Minecraft 1.21.1** (a versão do All The Mods 10) desde o port de 2026-12-13 (`docs/PLANO_PORT_1.21.1.md`).
As Fases 1 a 6 foram feitas antes em NeoForge 26.1.2; esse código está na tag `v0.6.0-mc26.1.2`. Onde a API da 1.21.1 é diferente,
os comentários do código explicam a forma da 1.21.1 (procure "Port para a 1.21.1"). A versão Fabric (1.21.11, Fases 1 a 3)
e o guia dela continuam na tag `v0.3.0-mc1.21.11`: `git show v0.3.0-mc1.21.11:GUIA_DO_CODIGO.md`.

Este guia é o mapa do código. Para as regras de design, veja o `DESIGN.md`.

---

## 1. Arquivos e pastas

### Raiz do projeto

| Arquivo | Para que serve |
|---|---|
| `build.gradle` | Receita de build (veio do MDK oficial do NeoForge para a 1.21.1; Java 21). Define as execuções de teste (`runServer`, `runClient`, `runClientAlice`, `runClientBob`, `runClientWatcher`) e liga o teclado ao console do servidor. |
| `gradle.properties` | **Versões** (Minecraft 1.21.1, NeoForge 21.1.268, mapeamento Parchment dos nomes de parâmetros) e dados do mod: id, nome, licença, versão, pacote. |
| `settings.gradle` | Nome do projeto e onde o Gradle busca plugins. |
| `gradle/gradle-daemon-jvm.properties` | Diz ao Gradle para rodar com **Java 25** (ficou da 26.1.2; o mod em si é compilado com Java 21). Não é preciso definir `JAVA_HOME`. |
| `gradlew` / `gradlew.bat` | Rodam o Gradle sem instalar nada (`./gradlew build`). |
| `LICENSE` | Licença **Apache 2.0** (desde 2026-12-09; antes era CC0). Permite copiar e criar derivados, desde que levem o `NOTICE`, marquem o que mudaram e não usem o nome do mod como se fossem o oficial. Se trocar, mude junto o `mod_license` do `gradle.properties`. |
| `NOTICE` | Aviso de autoria do **mod original**. A Apache 2.0 obriga todo derivado a carregar esse texto. O `build.gradle` coloca o `LICENSE` e o `NOTICE` dentro do `.jar` (pasta `META-INF`). |
| `README.md` / `CLAUDE.md` | A página do projeto no GitHub e as instruções do projeto (o Claude Code lê o `CLAUDE.md` na raiz, por isso ele não vai para `docs/`). |
| `docs/` | **Os documentos do projeto** (desde 2026-12-12), listados abaixo. |
| `docs/DESIGN.md` / `docs/PROXIMOS_PASSOS.md` | Design e notas de passagem entre conversas. |
| `docs/FUNCIONALIDADES.md` | Tudo o que o JNPC faz hoje e o que está planejado, em forma de roteiro para a demonstração final com o Watcher. Atualizar a cada etapa. |
| `docs/HISTORICO.md` | Problemas encontrados desde a Fase 1, com causa, solução e lição, para estudo. Atualizar a cada etapa. |
| `docs/STORYLINE.md` | A história do mod fase por fase: o que cada fase construiu, o que funciona, o que falta testar (agrupado por sessão de teste) e o mapa da documentação. Atualizar no fechamento de cada fase ou evento. |
| `docs/DEBUG_TOOLS.md` | Todas as ferramentas de debug e teste: comandos `/ish debug`, radar, log de ações, clientes e servidor de teste, linhas do log. Atualizar a cada ferramenta nova. |

### Pastas de teste (fora do git)

| Pasta | Para que serve |
|---|---|
| `run-1.21.1/` | Servidor de teste da 1.21.1: mundo `world_1211`, `eula.txt`, `server.properties` (`online-mode=false`, `spawn-protection=0`) e `mods/` com a seleção de mods do ATM 10 (lápide, claims, Curios, mochila, Apotheosis). |
| `run/` | Pasta de testes da 26.1.2, guardada. **Não abra esses mundos na 1.21.1**: um mundo de versão mais nova se estraga numa mais antiga. |
| `run-1.21.1/client/`, `run-1.21.1/alice/`, `run-1.21.1/bob/` | Pastas dos clientes de teste (uma por cliente, para dois clientes abertos não brigarem pelos mesmos arquivos). |
| `run-fabric-1.21.11/` | A pasta de testes da versão Fabric, guardada. **Não abra esse mundo na 1.21.1**: ele seria convertido sem volta. |

### `src/main/templates` e `src/main/resources`

| Arquivo | Para que serve |
|---|---|
| `templates/META-INF/neoforge.mods.toml` | "RG" do mod para o NeoForge (substitui o `fabric.mod.json`). É um modelo: os valores vêm do `gradle.properties` no build. Declara os mixins. **Armadilha:** não escreva cifrão + chaves nos comentários dele (o build tenta substituir e falha). |
| `resources/META-INF/accesstransformer.cfg` | **Access transformer**: torna públicos campos privados do jogo: `authenticatedProfile` (do login) e, na Fase 4, `exhaustionLevel` e `tickTimer` da fome (`FoodData`), que o relógio longe lê e grava. O NeoForge o acha sozinho nesse caminho. |
| `resources/im_still_here.mixins.json` | Lista os mixins do mod. **Todo mixin novo precisa entrar aqui**, senão é ignorado. `defaultRequire: 1` = se um mixin não encaixar no jogo, o jogo para com erro (melhor que falhar em silêncio). |
| `resources/data/im_still_here/recipe/to_do_list.json` | Receita do livro To Do List: livro + pena + carne (tag `animal_meat`), sem forma, cabe na grade 2x2. |
| `resources/data/im_still_here/tags/item/animal_meat.json` | Tag "carne de animal": junta as tags `c:foods/raw_meat` e `c:foods/cooked_meat` (carnes de outros mods entram sozinhas). |
| `resources/data/im_still_here/tags/entity_type/jnpc_flee_from.json` | Tag dos mobs dos quais o JNPC foge: `#minecraft:illager` + ravager (a bruxa fica fora) e, desde 2026-12-08, a górgona e o ciclope do Ice and Fire (opcionais). O host muda por datapack. |
| `resources/data/im_still_here/tags/entity_type/jnpc_long_sight_targets.json` | Mobs que o JNPC nota de longe e ataca primeiro (`JnpcCombat.LONG_SIGHT_TARGETS`): ghast e blaze. Ele tenta chegar perto para atirar melhor; sem caminho, atira em parábola. |
| `resources/data/im_still_here/tags/entity_type/jnpc_avoid_gaze.json` | Mobs para cujo rosto o JNPC não olha (`GazeGuard.AVOID_GAZE`): a górgona do Ice and Fire (opcional). |
| `resources/data/im_still_here/tags/entity_type/jnpc_rush_targets.json` | Mobs que o JNPC ataca correndo até eles, só de espada, quando o miram (`JnpcCombat.RUSH_TARGETS`): a cocatriz do Ice and Fire (opcional). |
| `resources/data/im_still_here/tags/entity_type/jnpc_sprint_jump_from.json` | Mobs dos quais o JNPC foge correndo e pulando (`RaiderAvoidance.SPRINT_JUMP_FROM`): o ciclope do Ice and Fire (opcional). |
| `resources/data/im_still_here/tags/entity_type/jnpc_ranged_priority.json` | Mobs contra os quais o JNPC prefere arco ou besta (`JnpcCombat.RANGED_PRIORITY`): blaze, esqueleto wither, ghast. Perto demais, ele recua para atirar; sem arma de longe, luta normal. |
| `resources/data/im_still_here/tags/potion/jnpc_blocked.json` | Tag das poções que o JNPC nunca joga (vazia por padrão). O host acrescenta por datapack. |
| `resources/data/im_still_here/tags/block/jnpc_crops.json`, `jnpc_tall_plants.json`, `jnpc_stem_fruits.json` | Plantas que a patrulha colhe: plantações por idade (trigo, cenoura, batata, beterraba, verruga do Nether), plantas altas cortadas a partir do 2º bloco (cana, bambu, cacto) e frutos de caule (melão, abóbora, só quando presos a um caule). O host muda por datapack. |
| `resources/data/im_still_here/tags/block/jnpc_extra_plants.json`, `jnpc_pickable_plants.json` | Plantas extras, colhidas por último e sem replantio: quebradas (cacau maduro; flor-tocha e jarro só em terra arada) e colhidas com o botão direito (frutas doces e brilhantes, a planta fica). O host muda por datapack. |
| `resources/data/im_still_here/tags/block/jnpc_food_plants.json` | Quais dessas plantas dão comida: com o JNPC sem comida, elas vêm primeiro na colheita. |
| `resources/data/im_still_here/tags/item/jnpc_inedible.json` | Comidas que o JNPC nunca come (maçã dourada, carne podre, olho de aranha...). |
| `resources/data/im_still_here/jnpc_targets/default.json` | Apelidos de minerar/coletar ("carvão" → `#c:ores/coal`, "madeira" → `#minecraft:logs`...). |
| `resources/data/im_still_here/jnpc_messages/default.json` | **Falas do JNPC** no chat, por motivo (`starvation`, `full_bag_leave`, `follow_going_home`, `follow_cannot_go`, `inactivity`). Na Fase 6, os textos do Pedido de Socorro: `sos_whisper` (`{direction}` vira a direção), `sos_directions` (lista fixa das 8 direções, na ordem norte, nordeste, leste...), `sos_thanks` e `sos_reward` (`{jnpc}` vira o nome do JNPC); no evento 10 (Saudação), `greeting`, `greeting_again` e `greeting_reply` (`{player}` vira o nome do jogador saudado); no evento 3, `treasure_map_notice` (aviso do mapa do tesouro; `{place}`, `{x}`, `{z}`). O Acampamento (evento 4) não tem aviso no chat. O host soma frases com arquivos em `data/<namespace>/jnpc_messages/` ou troca as do mod com `"replace": true`; `{nick}` vira o nome. Lidas pelo `JnpcMessages`. |
| `resources/data/im_still_here/tags/entity_type/jnpc_ambush_mobs.json` | **Monstros da emboscada** do Pedido de Socorro (Fase 6): zumbis, esqueletos, aranhas, bruxa, esqueleto wither e blaze (sem creeper e sem illagers). Só os que o perigo do lugar permite aparecem. |
| `resources/data/im_still_here/tags/item/jnpc_ambush_helmets.json` | Capacetes sorteados para os monstros da emboscada que queimam no sol, de dia (padrão: capacete de couro; chance de cair 0%). |
| `resources/data/im_still_here/jnpc_journal/default.json` | **Trechos do Diário de Expedição** (Fase 6, evento 2), por chave (`header`, `opening.short`, `items.some`, `expedition.departure`, `event.sos.success`, `death.lost`...), cada uma com várias versões e lacunas (`{count}`, `{list}`, `{mob}`, `{place}`, `{x} {y} {z}`, `{nick}`...). A versão `<chave>.one` vale quando o número é 1. Acampamento (evento 4): `event.camp.rested`, `event.camp.attacked` (com `{place}`, `{minutes}`, `{hearts}`) e as versões `_full` (sem vida recuperada). O host soma trechos em `data/<namespace>/jnpc_journal/` ou troca os do mod com `"replace": true`. Lidos pelo `JournalTexts`. |
| `resources/data/im_still_here/loot_table/events/treasure_map.json` | **Mapa do tesouro** (Fase 6, evento 3, tipo `chest`): um mapa vazio com a função do jogo `minecraft:exploration_map` (tesouro enterrado, X vermelho, `search_radius` 50 chunks) e o nome "Mapa do tesouro". O raio da busca e o destino se mudam aqui, não na config. |
| `resources/data/im_still_here/tags/worldgen/structure/jnpc_treasure_map_places.json` | **Onde o complemento do Mapa do tesouro pode acontecer**: `#minecraft:shipwreck` e `#minecraft:ocean_ruin`. Estruturas de mods entram por datapack. |
| `resources/data/im_still_here/tags/item/jnpc_brushes.json` | **Pincéis da Escavação** (evento 7): o pincel do jogo e a tag comum `c:tools/brush` (pincéis de mods). |
| `resources/data/im_still_here/tags/worldgen/structure/jnpc_storm_sheltered.json` | **Lugares subterrâneos sem tempestade** (evento 5): minas abandonadas, cidade antiga, fortaleza e câmaras de provação. |
| `resources/data/im_still_here/tags/worldgen/structure/jnpc_golem_villages.json` | **Vilas com golem** (evento 8): estruturas que contam como vila para a Ajuda do golem; padrão `#minecraft:village` (some vilas de mods aqui). |
| `resources/data/im_still_here/tags/entity_type/jnpc_celebrating_villagers.json` | **Aldeões que comemoram** (evento 9): mobs que comemoram junto com o JNPC no Retorno triunfal; padrão aldeão e mercador ambulante (aldeões de mods pelo datapack) |
| `resources/data/im_still_here/loot_table/events/sos_reward.json` | **Recompensa do ajudante** do Pedido de Socorro (tipo `gift`): pão e esmeraldas, com a sorte do ajudante. O XP vem da config (`events.sos_reward_levels`). |
| `resources/data/im_still_here/tags/item/jnpc_no_square_replant.json` | Mudas que **nunca são plantadas em 2x2** (padrão: muda de pinheiro, porque o pinheiro gigante espalha podzol). |
| `resources/data/im_still_here/tags/item/jnpc_pillar_blocks.json` | Itens que o JNPC pode usar para montar a **torre de blocos** (terra, pedregulho, pedregulho de ardósia, netherrack, pedra-negra, pedra do End e, desde a Fase 5, `#minecraft:planks`, pedra, deepslate, andesito, diorito e granito). Saem da bolsa e, se ela não tiver, do inventário; cada um volta para onde saiu. Exemplo de datapack para somar blocos no `README.md`. |
| `resources/data/im_still_here/tags/item/jnpc_tool_containers.json` | Itens que contam como **cinto de ferramentas**: o JNPC pega emprestadas as ferramentas guardadas neles (padrão: `toolbelt:belt`, opcional). |
| `resources/data/im_still_here/jnpc_hunt_targets/default.json` | Apelidos de animais da tarefa "caçar" ("vaca" → `minecraft:cow`, "animais" → `#im_still_here:jnpc_huntable`...). |
| `resources/data/im_still_here/tags/block/jnpc_hand_breakable.json` | Blocos que o JNPC também quebra com a mão (tronco, terra, folhas, plantas), quando não tem ferramenta melhor. |
| `resources/data/im_still_here/tags/block/jnpc_tree_soil.json` | **Solo de árvore**: blocos onde uma base de tronco conta como árvore natural e onde a muda pode ser plantada (padrão `#minecraft:dirt`, que na 1.21.1 inclui o podzol do pinheiro gigante; na 26.1.2 era `#minecraft:substrate_overworld`). |
| `resources/data/im_still_here/tags/block/jnpc_diggable.json` | Blocos que podem ser "blocos de acesso" (pedras-base, terra, netherrack...): os únicos que o JNPC quebra para alcançar um veio escondido. |
| `resources/data/im_still_here/tags/block/jnpc_shear_vines.json` | Vinhas que o JNPC corta com tesoura ao derrubar uma árvore (`GatherBehavior.nextVine`). Vazia = nunca. |
| `resources/data/im_still_here/tags/entity_type/jnpc_huntable.json` | Animais caçáveis (vaca, porco, galinha, ovelha, coelho, coguvaca). |
| `resources/data/im_still_here/tags/entity_type/jnpc_hunt_unavailable.json` | Mobs que o livro recusa com "não é possível caçar ... no momento" (padrão: Phantom). |
| `resources/data/im_still_here/tags/entity_type/jnpc_risk_ignored.json` | Monstros que **não** contam no perigo da área (Fase 4): chefes e o Warden (Wither, Dragão, Warden, Guardião Ancião). |
| `resources/data/im_still_here/tags/worldgen/structure/jnpc_dragon_areas.json` | **Áreas de dragão** (estruturas): ninhos e cavernas de dragão do Ice and Fire (entradas opcionais). Os lugares da área de perigo que caem na planta dessas estruturas viram a "parte dragão" do perfil (`DangerProfile.dragonShare`); `DangerProfile.dragonAreas` guarda a parte de cada estrutura. Longe, há lutas contra dragão (`risk.dragon_encounters_per_hour`) com a mesma conta de dano dos outros monstros, usando o dragão de `jnpc_dragons`. |
| `resources/data/im_still_here/jnpc_dragons/*.json` | **Dragões por estrutura** (Fase 5): para cada ninho ou caverna, o mob (`entity`), o NBT de idade e cor (`AgeTicks`, `Variant`), a loot table do corpo e quantas vezes ela é sorteada (`rolls`, como o jogador que colhe o corpo várias vezes) e itens extras (o coração). Lido por `DragonRules`. |
| `resources/data/im_still_here/tags/entity_type/jnpc_risk_own_rules.json` | Monstros com regras próprias de criação (slime, blaze, ghast, cubo de magma, piglins, hoglin): o perigo os confere com as regras normais do jogo, sem a conta de luz. |
| `resources/data/im_still_here/tags/entity_type/jnpc_unknown_lands_mobs.json` | Monstros das "terras desconhecidas" (área que não pôde ser olhada): zumbi, esqueleto, aranha e creeper. |
| `resources/data/im_still_here/tags/block/jnpc_chest_refused.json` | Tag dos blocos com inventário que **não** servem de Baú de Expedição (fornalhas, funil, suporte de poções, ejetor, compostor, estantes...). O host muda por datapack. |
| `resources/data/im_still_here/tags/block/jnpc_expedition_blocks.json` | Blocos que a **expedição** recolhe no lugar (padrão: troncos e minérios `#c:ores`). |
| `resources/data/im_still_here/tags/worldgen/biome/jnpc_expedition_ignored.json`, `.../structure/jnpc_expedition_ignored.json` | Biomas e estruturas que nunca viram lugar de expedição (padrão: `the_void` e a dimensão de armazenamento do AE2). |

### `src/main/java/dev/imstillhere`

Comece a leitura por `ImStillHere.java` (liga tudo), depois `jnpc/JnpcManager.java` (nascer e sumir) e `ai/JnpcBrain.java` (o que o JNPC faz a cada tick).

**Raiz, configuração, comandos e rede**

| Arquivo | Papel |
|---|---|
| `ImStillHere.java` | **Classe `@Mod` (entrada do mod).** Registra a config e os attachments e liga todos os eventos. Comece a leitura por aqui. |
| `config/ImStillHereConfig.java` | **A configuração do host** (`config/im_still_here-server.toml`): todas as chaves das áreas `follow`, `potions`, `patrol`, `raids`, `hunger`, `gather`, `far` e `risk` (as duas últimas da Fase 4), mais `combat`, `hunt`, `balance` e `radar` (Fase 5) e `events` (Fase 6), com padrão, limites e comentário. |
| `command/ImStillHereCommand.java` | Comandos `/ish` (o único nome desde 2026-12-12) `list`, `clear` e `debug ...` (tools, tp, walk, restart, hunger, speed, starve, bag, depositfail, fillbag, overflow, break, setchest, huntcheck, pillarblocks, na Fase 4 farclock, risk e combat, na Fase 5 bagitem, worktime, packitem, sleep e places, e na Fase 6 sos, event, journal, status e allList; só OP). Lista completa em `DEBUG_TOOLS.md`. |
| `command/ConfigCommand.java` | `/ish <área> [chave] [valor]`: mostra e muda a configuração, validando e gravando no arquivo. |
| `network/ModNetwork.java` | Canal de rede obrigatório: é o que impede um cliente sem o mod de entrar. |

**`jnpc/`: o jogador falso**

| Arquivo | Papel |
|---|---|
| `jnpc/JnpcManager.java` | **O gerente.** Cria e remove JNPCs, mantém a lista salva em dia, faz a **viagem para casa** e a **viagem de depósito** (sumir, esperar, reaparecer), as saídas por fome e por bolsa cheia, a morte (`requestDeath`) e grava os relógios na ficha. Ao reaparecer, aplica o tempo passado longe (`FarClock.catchUp`). |
| `jnpc/FarSimulation.java` | **A fronteira perto/longe** (Fase 4): a cada 1 s tira do mundo o JNPC sem jogador real na distância de simulação (vira "só dados") e o traz de volta quando alguém chega perto, na hora prevista do fim ou no meio da viagem para casa (no chão seguro mais perto do ponto do caminho). No login do jogador com o JNPC longe, aplica o cálculo direto no jogador. O chão seguro (`isSafeFeet`) nunca fica dentro de um portal; no lugar da expedição, o `sideStep` tenta antes o chão ao lado (2026-12-28). |
| `jnpc/FarClock.java` | **O relógio longe**: calcula de uma vez, "por eventos", o que o tempo longe fez com a fome (comer, vida, "sem comida", bolsa cheia, viagem) e chama as lutas (`FarCombat`) e o rendimento (`FarWork`). Também prevê quando a sessão longe acaba. |
| `jnpc/DangerScanner.java` | **O perigo da área**: na saída para longe, olha a área da tarefa uma vez e anota a chance de cada monstro de dia e de noite, com as regras de criação do jogo (bioma, estrutura, luz). |
| `jnpc/FarCombat.java` | **As lutas esperadas** (na patrulha pacífica, multiplicadas por `risk.pacific_encounter_multiplier`): plano de luta por monstro (golpes, dano tomado, desgaste, XP; espada ou arco, o que tomar menos dano), sorteio repetível das lutas e, no fim, desgaste, flechas, drops e XP aplicados de verdade. Também "terras desconhecidas". |
| `jnpc/JnpcDeath.java` | **A morte e a punição**: perda de parte da bolsa e desgaste dos itens (regras diferentes com keepInventory ou mod de lápide), sem tela de morte; o jogador volta na base com um aviso. Com mod de lápide, `buryInGrave` faz o JNPC morrer de verdade para o mod criar a lápide (com keepInventory, só com os itens da bolsa). |
| `jnpc/WorkScanner.java` | Na saída para longe, anota o que a tarefa pode render: os blocos-alvo à mostra de minerar/coletar e os animais caçáveis (com as regras da caça). |
| `jnpc/DragonRules.java` | **Regras dos dragões** (Fase 5): lê a pasta `jnpc_dragons` do datapack e diz, para uma estrutura, qual dragão luta ali e o que ele deixa. Usado por `FarCombat`. |
| `jnpc/FarEvents.java` | **Eventos na conta longe** (Fase 5): dispara os eventos do NeoForge de velocidade de quebra, drops do bloco e drops do mob, como o jogo faria, para os efeitos de mods (Apothic Enchanting, gemas do Apotheosis) valerem longe. Põe a ferramenta ou a arma na mão principal só durante o evento. Também lê os tiros extras do Crescendo. |
| `jnpc/FarWork.java` | **O rendimento longe** por valor esperado: cada bloco ou animal anotado vira o sorteio da loot table real, com o tempo de trabalho e o freio anti-farm; bolsa cheia → `FarDeposit`. |
| `jnpc/WorkPace.java` | **Ritmo de trabalho do JNPC** (Fase 5, etapa 4): eficiência de 70% e rendimento decrescente a cada 3 h de sessão, com piso de 40% no ritmo final. Marca e apaga o começo da sessão (attachment `work_session_start`) e dá os multiplicadores ao `BlockBreaker`, ao `JnpcBrain` (caça) e ao `FarWork`. |
| `jnpc/ExtraWear.java` | **Desgaste a mais do JNPC** (Fase 5, anti-farm, config `balance.extra_wear`, padrão 15%). Ao vivo, guarda a fração de cada item e só aplica pontos inteiros; longe, a conta já sai arredondada para baixo. Desliga o mixin enquanto aplica o desgaste longe, para não cobrar duas vezes. |
| `jnpc/FarDeposit.java` | A ida ao Baú de Expedição no cálculo longe: tira a ida e volta do tempo de trabalho e guarda a bolsa de verdade (chunk do baú carregado só naquele instante). |
| `jnpc/JnpcPlayer.java` | O JNPC em si: um `ServerPlayer` (jogador falso). Roda a física só quando está "acordado" (com tarefa, luta ou fuga) e chama o cérebro a cada tick. |
| `jnpc/JnpcConnection.java` | A "conexão de mentira" do JNPC: canal embutido de teste, configurado como cliente NeoForge completo; descarta tudo o que o servidor manda. |
| `jnpc/JnpcFoodData.java` | A barra de fome do JNPC: a do jogo (gasta e regenera), com um piso em `hunger.starving_level` para ele nunca morrer de fome. |
| `jnpc/ApothMobs.java` | **Elites e invasores do Apotheosis longe** (Fase 5): lê os dados do Apotheosis (elites, invasores, raridades, chances por nível de mundo) como JSON, lê o nível de mundo do dono pelo nome do attachment e põe os bônus na cópia do monstro que o `FarCombat` mede. Sem o Apotheosis, não faz nada. |
| `jnpc/FtbTeams.java` | Pergunta ao FTB Teams, se instalado, se dois jogadores são do mesmo time (por reflexão, sem depender do mod). |
| `jnpc/JnpcMessages.java` | Lê as falas do JNPC dos arquivos `jnpc_messages` (reload listener, também no `/reload`) e sorteia uma frase por motivo. Motivo sem frase = o JNPC fica calado. |
| `jnpc/JnpcPresence.java` | **O JNPC "não está presente"** (Fase 5, etapa 6): nenhum Phantom por causa dele (evento `PlayerSpawnPhantomsEvent`) e a lista sem JNPCs usada pelos mixins do `/list` e do menu de servidores. |
| `jnpc/RadarExport.java` | **O radar** (ferramenta de debug, fora do jogo e do release): com `radar.enabled`, grava a cada `radar.interval_seconds` um retrato em JSON (`<mundo>/im_still_here/radar/radar.json`, troca atômica) com jogadores, JNPCs (ao vivo, longe ou viajando), bases, tarefas e fila; opções de privacidade (coordenadas deslocadas, nomes anônimos) e histórico em `history.jsonl`. Na Fase 6, cada JNPC leva o campo `event` (Pedido de Socorro em andamento, "acampando (previsto)" ou "nenhum") e a contagem de eventos da sessão contra o teto. A página que desenha é `tools/radar/radar.html`. |
| `jnpc/ActivityLog.java` | **Log de ações do radar:** as últimas 12 ações de cada JNPC, em português, só na memória (troca de ação pelo `JnpcBrain`, itens e mobs mortos pela `ExpeditionBag`, golpes pelo `CombatEvents`, comida pelo `JnpcHunger`, viagens e ida para longe pelo `JnpcManager`, resumo longe pelo `FarClock`, morte pelo `JnpcDeath`). Repetições seguidas com a mesma chave se juntam numa linha. |
| `jnpc/ExpeditionPlaces.java` | **Os lugares da expedição:** desbloqueio quando o jogador real pisa num bioma ou estrutura (a "foto": perigo, blocos, animais, baús e blocos suspeitos, inclusive os do Lootr; `lootIn` olha o bloco suspeito antes do baú), a marca nos blocos suspeitos colocados à mão (`onBlockPlaced`), a contagem dos blocos suspeitos refeita quando um jogador pisa de novo no lugar (`refreshBrushables`, no máximo a cada `expedition.photo_refresh_minutes`), busca pelo texto do livro, lugar mais perto da base, sorteio das terras desconhecidas, dificuldade e recompensa, a ficha do trabalho e do perigo da linha "expedição", tempo de trabalho e login do dono no meio. `atDestination` mede só na horizontal: o lugar pode ter sido gravado numa caverna (2026-12-28). |
| `jnpc/JnpcXpOrbs.java` | As orbes de XP ignoram o JNPC e vão para um jogador real próximo (senão ficariam girando em volta dele). `onPickupXp` cancela o XP que chega ao JNPC por ímãs de mods (Simple Magnets), que tocam a orbe direto. |
| `jnpc/StatusViewer.java` | **Debug Status Viewer** (ferramenta de debug, `/ish debug status`): mostra acima de cada JNPC, só para quem ligou, o nick, a vida, a fome, a ação e a chance de vencer a luta. O texto é um "Text Display" que existe só nos pacotes de rede mandados para aquele cliente: nada entra no mundo nem é gravado. |

**`data/`: o que fica salvo**

| Arquivo | Papel |
|---|---|
| `data/EventSavedData.java` | **Dados dos eventos** (Fase 6; SavedData `world/data/im_still_here/events.dat`): o estado de eventos de cada JNPC, os Pedidos de Socorro em andamento, o cooldown de cada ajudante, as recompensas esperando o ajudante entrar, o kit de aviso (chifre e foguetes) de cada JNPC longe o "lugar de antes" de quem apareceu num pedido da situação B e a permissão do Acampamento de cada JNPC longe (`CampGate`). Fica no mundo, não no `.dat`, porque o JNPC longe não tem entidade. |
| `data/JnpcEventState.java` | O estado de eventos de um JNPC numa sessão: quantos eventos já teve, quantos de cada tipo, quando cada evento pode voltar (cooldown, que passa de uma sessão para a outra), o bônus de menos dano nas lutas longe e os registros para o Diário. |
| `data/CampGate.java` | **Permissão do Acampamento** (Fase 6, evento 4) de uma sessão longe: se as regras comuns deixaram acampar (decidido na saída para longe, para a previsão e o cálculo de verdade darem o mesmo resultado), se o comando de teste forçou, e a janela prevista (começo e fim no relógio do mundo, para o radar). Gravada no `events.dat` (`camps`); `PENDING` = forçado esperando a próxima sessão longe. |
| `data/StormGate.java` | **A tempestade de uma sessão longe** (Fase 6, evento 5), no `events.dat`: de qual sessão e sessão longe é, a hora da chegada ao lugar, se é neve, até quando a trovoada atual já foi sorteada e a janela gravada (começo e fim, no relógio do servidor ligado), se foi forçada e se o Diário já registrou. |
| `data/GolemGate.java` | **Permissão da Ajuda do golem** (Fase 6, evento 8) de uma sessão longe, no `events.dat`: se as regras comuns deixaram, se o comando de teste forçou, a vila conhecida perto do trabalho ou se a base é vila de verdade. Decidida na saída para longe, para a previsão do fim e a conta de verdade darem o mesmo resultado. |
| `data/TreasureMapMemory.java` | **Memória dos mapas do tesouro** do jogador (attachment `treasure_maps`): os tesouros já mapeados (até 50, contra mapas repetidos) e o tesouro mais perto de cada lugar já procurado (até 50, para não repetir a busca, que trava o servidor de 0,4 a 1,4 s). |
| `data/EventRecord.java` | Um registro de evento para o Diário de Expedição: qual evento, como acabou, quando e um detalhe. |
| `data/DeadJnpc.java` | **Ficha de morto** (ferramenta de debug): quando o JNPC morre, guarda quem era, onde e como morreu, para o `/ish debug resurrect` trazê-lo de volta e o `/ish debug allList` mostrar. Gravada pelo `JnpcManager.processDeaths` no `JnpcSavedData`; some no login do jogador ou na ressurreição. |
| `data/JournalSession.java` | O **registro de uma sessão** do JNPC para o Diário (attachment `journal_session` no `.dat`): número da sessão, semente do sorteio, dia Minecraft, duração, totais (blocos, comida, XP, lutas longe, depósitos), contadores por tipo (tarefas, itens, mobs, viagens), morte, eventos, avisos e árvores pela metade. **Armadilha:** o codec tem 15 campos (máximo 16); dado novo entra num record aninhado, como o `Totals`. |
| `data/JournalHistory.java` | O **histórico** do Diário (attachment `journal_history`): o número da edição e as últimas sessões, a mais nova primeiro (`events.journal_sessions`). |
| `data/ExpeditionLog.java` | O **log da última expedição** (attachment `journal_expedition`), sobrescrito pela seguinte: lugar, distância, tempo de trabalho, itens, mobs, baús e como acabou (em casa, morte, interrompida). |
| `data/KindCounter.java` | Contador "tipo → quantidade" com no máximo 16 tipos (os mais frequentes) e o resto somado em "outros", para o `.dat` não crescer com os itens de centenas de mods. |
| `data/JnpcRecord.java` | A "ficha" de um JNPC: perfil (UUID, nome, skin), aparência, hora de criação, linha atual do livro, a viagem (`TravelInfo`), os relógios do "sem comida" e da bolsa cheia, as árvores 2x2 reservadas, os blocos de uma torre em pé (para desfazê-la depois de um crash), a hora da próxima caça e, na Fase 4, a sessão longe: onde (`farPos`), desde quando (`farSince`), o fim previsto (`farEndsAt`), o perigo (`DangerProfile`) e o rendimento possível (`WorkProfile`). **Armadilha:** o codec já tem 16 campos, o máximo; dado novo entra num record aninhado (como o `TravelInfo`). |
| `data/TravelInfo.java` | A viagem para casa ou de depósito: hora da chegada, hora da partida, de onde partiu e quantos ticks dura. Campos soltos na ficha (fichas antigas continuam sendo lidas). |
| `data/DangerProfile.java` | O perigo da área gravado na ficha: cada monstro com a chance de dia, de noite e o tamanho do grupo (ou "desconhecido"). |
| `data/WorkProfile.java` | O que a tarefa pode render longe, gravado na ficha: os blocos-alvo e os animais caçáveis da área, com quantidades. |
| `data/ExpeditionPlace.java` | Um lugar desbloqueado (bioma ou estrutura): onde, quando, perigo, blocos, animais, baús, a hora em que os baús rendem de novo e os blocos suspeitos ainda não escavados (`brushables`, com a hora da última contagem; 0 = nunca contados). |
| `data/ExpeditionState.java` | O andamento da expedição em curso (linha, lugar, destino, fase GOING/DONE/RETURNING, tempo trabalhado, se é às terras desconhecidas). Attachment `expedition_state` no `.dat`. Também conta os blocos e animais que já renderam (`withHarvested`), que o `ExpeditionPlaces.workProfile` desconta na conta seguinte (2026-12-29). |
| `data/ExpeditionCatalog.java` | **Catálogo do mundo** (SavedData `expedition_catalog.dat`): todos os lugares desbloqueados por qualquer jogador; é dele que as terras desconhecidas sorteiam o destino. `updateBrushables` grava a contagem nova dos blocos suspeitos. |
| `data/CompanionBonds.java` | **O laço dos companheiros** (SavedData `companions.dat`): segundos que cada par de jogadores passou perto um do outro, com validade em dias. |
| `data/PendingReplant.java` | Uma árvore 2x2 reservada: onde plantar as 4 mudas e de qual espécie (gravada na ficha até a bolsa ter as mudas; esquecida no login do jogador). |
| `data/JnpcSavedData.java` | A lista de fichas, salva em `world/data/im_still_here/jnpcs.dat`. Também a **fila de JNPCs** (Fase 5, etapa 5): fichas de quem deslogou com o limite cheio, em ordem de chegada. |
| `data/ModAttachments.java` | Os dados que o mod pendura no jogador (gravados no `.dat` dele): "livro já entregue", a bolsa de expedição, os avisos do JNPC ao jogador e a marca da última sessão longe já aplicada (`FAR_CLOCK_APPLIED`, contra cobrança dupla) a árvore em corte (`TREE_CUT`, ver `TreeCut`) e o começo da sessão de trabalho (`WORK_SESSION_START`, ver `WorkPace`). Na Fase 6, os dados do Diário de Expedição (`JOURNAL_SESSION`, `JOURNAL_HISTORY`, `JOURNAL_EXPEDITION` e o livro pendente `JOURNAL_PENDING`) e a memória dos mapas do tesouro (`TREASURE_MAPS`). |
| `data/LegacyNameMigration.java` | **Ponte do nome antigo** (2026-12-12): até o 0.6.0-alpha o mod se chamava I Still Here, com o ID `i_still_here`. Para um mundo antigo não perder nada, esta classe dá um apelido de registro (`addAlias`) com o nome antigo a cada attachment, copia `config/i_still_here-server.toml` e `world/data/i_still_here/*.dat` para o nome novo antes de o jogo lê-los (sem apagar os originais) e lê pelos dois nomes a pasta dos livros, a marca dos blocos suspeitos colocados e a etiqueta dos monstros da emboscada. Pode ser removida quando não houver mais mundos do 0.6.0-alpha (por exemplo, depois da 1.0). |

**`book/` e `task/`: o livro e as tarefas**

| Arquivo | Papel |
|---|---|
| `book/ToDoListBook.java` | O livro To Do List: entrega no primeiro login, jogador gravado no item, Baú de Expedição gravado no item, leitura das tarefas e avisos ao fechar o livro. `warnMissingExpeditionChest` avisa no chat (login e ao fechar o livro) quando há uma linha "expedição" sem Baú de Expedição. |
| `task/JnpcTask.java` | As tarefas que o livro pode ter (`Patrol`, `Follow`, `Gather`, `Hunt`), como dados. |
| `task/TaskParser.java` | Lê o texto do livro, linha por linha, e devolve as tarefas e os problemas (sem acento e sem diferença de maiúsculas; português ou inglês). |
| `task/TargetAliases.java` | Lê os apelidos de minerar/coletar (`data/<namespace>/jnpc_targets/*.json`, ex.: "carvão" → `#c:ores/coal`), ao abrir o mundo e no `/reload`. |
| `task/HuntTarget.java` | O alvo da tarefa "caçar": nenhum (qualquer animal caçável), uma espécie ou uma tag de entidades. |
| `task/HuntTargetAliases.java` | Lê os apelidos de animais (`data/<namespace>/jnpc_hunt_targets/*.json`, ex.: "vaca" → `minecraft:cow`). |

**`ai/`: o cérebro e os comportamentos**

| Arquivo | Papel |
|---|---|
| `ai/JnpcBrain.java` | **O cérebro.** Escolhe a tarefa pela ordem do livro e, a cada tick, roda na ordem: fome → fuga de pillagers → poções → combate → tarefa → quebra de bloco → borda de vila. Guarda os relógios da bolsa cheia e da caça. |
| `ai/JnpcBehavior.java` | O "contrato" de um comportamento (cada tarefa implementa `tick`, `describe` e `workload`). |
| `ai/Workload.java` | O "peso" da atividade (pesada, andar, esperando a caça, parado), que decide o custo de fome. |
| `ai/JnpcHunger.java` | **A fome** (etapa 1): cobra o custo da atividade, faz o JNPC comer (da comida que enche menos para a que enche mais; ferido, come antes para regenerar; em perigo, só abaixo de `hunger.danger_eat_health`, ver `JnpcBrain.isInDanger`) e percebe o "sem comida". |
| `ai/ContainerFood.java` | **Comida dentro de mochilas** (opção B, Fase 5, etapa 8): pela capability de item do NeoForge (`Capabilities.Item.ITEM`), acha e tira comida de dentro de qualquer item com inventário (mochilas de mods, caixa de shulker). Usada pelo `JnpcHunger` (ao vivo) e pelo `FarClock` (na conta longe, chave a partir de `CONTAINER_KEY_BASE`). Também lê os itens vestidos no Curios (capability `curios:item_handler` pelo nome; espaços a partir de `CURIOS_SLOT_BASE` = 1000). |
| `ai/StarvingBehavior.java` | O "sem comida": patrulha a base por `hunger.starving_patrol_time`, fica parado por `hunger.starving_idle_time` e sai do servidor de vez. |
| `ai/PatrolBehavior.java` | Patrulha: pontos aleatórios dentro do raio em volta da base; colhe, corta árvores e caça (só no modo ativo); bolsa cheia → baú ou modo bolsa cheia; evita áreas com pillager e vilas (com Mau Presságio). |
| `ai/FollowBehavior.java` | Seguir: anda atrás do alvo, atravessa o mesmo portal e desiste com aviso (End, `/tp`, logout, longe demais). |
| `ai/GatherBehavior.java` | **Minerar e coletar** (etapa 4): busca os blocos da tag num cubo em volta da base, sem túneis (com a exceção dos blocos de acesso), anda e quebra; bolsa cheia → baú e continua; acabou → baú e próxima linha. Também corta uma árvore da patrulha ("modo árvore"). |
| `ai/HuntBehavior.java` | A tarefa "caçar [alvo] [raio]" (etapa 7c): caça com as regras e o intervalo da patrulha, em qualquer modo; esperando o intervalo, passeia em volta da base (custo de fome `hunger.hunt_wait_cost`); bolsa cheia → guarda e continua; nenhum animal do alvo sobrando → guarda e segue para a próxima linha. |
| `ai/DepositBehavior.java` | O JNPC anda até o Baú de Expedição, guarda a bolsa e volta ao que fazia. Baú cheio, quebrado ou recusado → guarda em **baús temporários** ao lado (`OverflowChests.placeTemporary`); sem solução → próxima linha (ou modo bolsa cheia na patrulha). Baú na mesma dimensão a mais de `gather.chest_max_distance`: **viagem de depósito** (Fase 4): anda um pouco na direção dele, guarda com o clique normal e some pelo tempo de ida e volta. |
| `ai/TreeReplantBehavior.java` | Depois de cortar uma árvore na patrulha: quebra as folhas soltas que alcança (enxada ou mão; pela torre se estiverem altas) para ganhar mudas e replanta com a muda da espécie de folha mais quebrada no lugar do tronco. Sem muda, não replanta; árvore 2x2 com menos de 4 mudas vira uma reserva (`PendingReplant`). Depois volta à patrulha. |
| `ai/ReturnHomeBehavior.java` | Volta para casa: a pé se a base está perto; senão some longe dos jogadores e pede a viagem ao gerente. No fim de uma viagem encontrada no caminho (Fase 4), vai a pé até a base enquanto alguém o vê. Se fica sozinho no meio da caminhada, a `FarSimulation.travelsTheRestHome` troca o resto por uma viagem (2026-12-28). |
| `ai/GreetBehavior.java` | **O gesto da Saudação** (evento 10): ~3 s parado olhando para o jogador, de 2 a 6 agachos sorteados, 2 acenos, o escudo (qualquer item com `BLOCKS_ATTACKS`, em qualquer mão) levantando e abaixando em momentos sorteados e a fala no fim; no modo "encarar", só olha por 5 s. **Não é um JnpcBehavior:** roda por cima do comportamento atual, como o combate (`JnpcBrain.tick`), para o JNPC voltar à mesma tarefa de onde parou. Uma luta interrompe (`cancel`: levanta e abaixa o escudo, sem fala) |
| `ai/CelebrateBehavior.java` | **A comemoração do Retorno triunfal** (evento 9): ~4 s parado olhando para quem viu, 3 saltos agachando no ar, chifre, até 6 foguetes em sequência (gestos do `CelebrationMoves`) e a fala; os aldeões da tag `jnpc_celebrating_villagers` a até 16 blocos saltam, fazem o som e as partículas de comemoração e podem soltar um foguete cosmético (como na raid vencida). No fim devolve o comportamento escolhido na chegada (`JnpcBrain.endCelebration`) |
| `ai/CelebrationMoves.java` | **Os gestos das comemorações** (eventos 1 e 9): saltos agachando, chifre e foguetes com o intervalo de `events.rocket_interval_seconds`. Usado pelo `CelebrateBehavior` e pelo `SosCelebration` |
| `ai/SosCelebration.java` | **A comemoração do Pedido de Socorro vencido** (evento 1): 4 s de festa, o agradecimento e 3 s parado. Roda por cima da tarefa, como o `GreetBehavior`; enquanto dura, o `JnpcManager` segura a viagem. Uma luta no meio a pausa por até 10 s |
| `ai/ExpeditionBehavior.java` | A linha "expedição": escolhe o lugar (o mais perto da base, ou o sorteado das terras desconhecidas), pede a viagem ao gerente, volta para casa quando o trabalho acaba e encerra a expedição na chegada (com o depósito da bolsa). |
| `ai/FarCatchUp.java` | A colheita e as árvores que a patrulha teria feito longe, aplicadas **de verdade** quando o JNPC volta ao mundo, em ritmo acelerado e sem o JNPC andar: plantas a `far.blocks_per_tick` por tick, árvores de `far.trees_per_tick` em `far.trees_per_tick` (cada bloco vai para a bolsa como se o jogador o quebrasse), e árvores com mais de `far.big_tree_blocks` blocos somem aos poucos (`far.big_tree_blocks_per_tick`), contra lag. |
| `ai/HomePoint.java` | A base: ponto de respawn (cama, âncora) ou spawn do mundo. |
| `ai/JnpcNavigator.java` | As "pernas": caminho calculado por um zumbi fantasma (nunca colocado no mundo) e as "teclas" de andar, pular e correr. Modo "correr + pular" (`enableSprintJump`) para fugas mais rápidas. `findPath` só calcula e `follow` anda (o `moveTo` faz os dois). O pulo só sai com chão seguro à frente (`canHopTowards`). |
| `ai/BlockBreaker.java` | **As "mãos"** (etapa 3): quebra um bloco pelo mesmo caminho do servidor para um jogador real (claims, proteção do spawn, loot table, desgaste), escolhendo a melhor ferramenta; folhas não pedidas só com enxada ou mão. |
| `ai/ToolContainers.java` | **Ferramentas do cinto** (ToolBelt e outros da tag `jnpc_tool_containers`): o `BlockBreaker` pergunta se há no cinto (inventário ou Curios) uma ferramenta mais rápida; ela sai do cinto para um espaço vazio, é usada e volta ao mesmo lugar (`returnBorrowed`, chamado pelo `JnpcBrain` e pelo `FarWork`). Lê e grava o componente `minecraft:container` direto, porque a capability do ToolBelt não grava no item. |
| `ai/BlockReach.java` | Contas de "alcançar um bloco" usadas por minerar/coletar, pela colheita e pela torre: face aberta, pontos de mira, linha de visão (`canSee`), onde ficar de pé para quebrar. |
| `ai/TrunkSpiral.java` | **A escada caracol**: em troncos 2x2 altos, o JNPC entra pelo pé do tronco, sobe abrindo degraus (cada um 1 bloco acima, na coluna vizinha) até o topo e corta tudo na descida, inclusive os galhos ao alcance. Interrompida (luta, troca de tarefa, saída do mundo), põe o JNPC no chão da entrada. Usada pelo `GatherBehavior`. Galho ao alcance escondido atrás de folhas: quebra até 3 folhas antes (`hiddenBranch`, com `GatherBehavior.leavesHiding`). |
| `data/TreeCut.java` | A **árvore em corte** (dimensão, troncos e a escada caracol), gravada no jogador para terminar o corte na volta ao mundo. Apagada no fim do corte e no login do jogador. |
| `ai/PillarClimb.java` | **A torre de blocos**: escolhe uma coluna de onde o alvo alto é visível, sobe pulando e colocando blocos embaixo de si (tag `jnpc_pillar_blocks`, até `gather.max_pillar_height`; da bolsa e, se ela não tiver, do inventário, com a "dívida" no attachment `pillar_borrowed`) e depois desmonta quebrando. Interrompida (luta, troca de tarefa, saída, crash), tira os blocos direto. Cada bloco volta para onde saiu. |
| `ai/BridgeBuilder.java` | **A ponte**: planeja uma ponte reta da beira até o chão do outro lado e a constrói agachado, um bloco por vez, clicando na face do bloco embaixo dos pés (`Planting.clickFace`). Mesmos blocos da torre (`PillarClimb.takeMaterial`). Ponte para troncos é temporária: fica anotada para ser desmontada, também no attachment `TEMP_BRIDGES` do .dat (com a origem de cada bloco), para sobreviver a crash, reinício e ida para longe. |
| `ai/BridgeCleanupBehavior.java` | Desmonta as pontes temporárias como um jogador: em pé no bloco vizinho, agachado, tira o último bloco e recua; termina na beira. Chamado no fim do "coletar" e quando a patrulha retoma. |
| `ai/HarvestWork.java` | **Colheita e replantio** (etapa 6) dentro da patrulha: acha plantas maduras num cubo em volta da base, anda, colhe e replanta; anota árvores naturais; com fome, plantas de comida primeiro. |
| `ai/Planting.java` | Planta ou coloca um item da bolsa (semente, muda, bloco da torre) com o clique normal do jogador; usado pela colheita, pelo replantio de árvores e pela torre. |
| `ai/PlantPicking.java` | Colhe frutas doces e brilhantes com o botão direito e a mão vazia; as frutas que o jogo joga no chão vão direto para a bolsa (captura pelo `EntityJoinLevelEvent` só durante o clique). |
| `ai/HuntRules.java` | Regras da caça (etapa 7): quem pode ser caçado. Só animais da tag `jnpc_huntable`; nunca com nome, na guia, domesticado, selado ou filhote; nunca em cercado (teste de saída); nunca deixando a espécie com `patrol.min_adults` adultos ou menos no raio. |
| `ai/HuntWork.java` | A caça dentro da patrulha ativa (etapa 7b) e da tarefa "caçar" (etapa 7c, com o filtro do alvo): a cada segundo procura o animal mais perto que o `HuntRules` libera (só com espaço na bolsa e passado o intervalo `patrol.hunt_interval`), entrega ao combate e vê se o animal morreu (conta e começa o intervalo, gravado na ficha) ou escapou (1 min de lado; na 3ª fuga, ignorado até a patrulha ou a tarefa acabar). |
| `ai/JnpcCombat.java` | **O combate**: autodefesa, defesa do alvo, ajuda no ataque, invasores da patrulha ativa, caça, creepers, escudo e retirada com vida baixa. Com arco ou besta e munição, atira quando o alvo está a mais de 5 blocos e ninguém está na linha de tiro (Fase 4); perto, espada. Passou do limite da perseguição e o alvo está a até 59 blocos: para e atira em parábola (`ballisticPitch`); mais longe, desiste de vez. Contra o homem do Fim, mira as pernas (sorteio). Cocatriz (tag `jnpc_rush_targets`): corre até ela e luta só de espada. Desiste depois de 10 s sem um golpe que **tire vida** (alvo invulnerável ou protegido). |
| `ai/CombatTargets.java` | Quem pode ser atacado (só hostis; nunca jogadores, pets, aldeões e golems) e quem pode ser atacado por iniciativa. |
| `ai/CombatEquipment.java` | Escolhe a melhor arma pelos atributos do item, arco/besta com munição e escudo na mão secundária. |
| `ai/CombatEvents.java` | Eventos de dano: o golpe que mataria é anulado e vira a **morte do JNPC** (Fase 4, `JnpcDeath`); quem bate vira alvo; e a rede de segurança contra raids. |
| `ai/PotionSupport.java` | Poções de arremesso no alvo seguido (cura, fogo, ar, buffs), com mira por simulação do voo. |
| `ai/RaiderAvoidance.java` | Fuga de pillagers e dos mobs da `jnpc_flee_from` (áreas evitadas, encurralado; enquanto o mob persegue o JNPC, a fuga vai até `raids.chased_flee_distance`; correndo e pulando do ciclope ou com 60% da vida ou menos: `sprintJumpFrom`) e Mau Presságio (não entra em vila). |
| `ai/EscapeRoutes.java` | As saídas da fuga (2026-12-29): compara o caminho preferido e mais 8 direções, e devolve o que termina mais longe do perigo sem passar por cima dele. Sem nenhum, o `RaiderAvoidance` considera o JNPC sem saída. |
| `ai/EdgeJump.java` | O pulo de uma beira alta (2026-12-29): decide se compensa (chance de vencer, dano da queda, chão seguro) e conduz o JNPC até o chão. |
| `ai/PortalStepOut.java` | Tira o JNPC de dentro de um portal quando ele para ali por 1 s (2026-12-29); quem segue um jogador pelo portal fica de fora. |
| `ai/PlayerThreat.java` | Jogador atacando o JNPC (2026-12-08): a cada golpe, a chance de vencer (`FarCombat.winChanceAgainstPlayer`, arma e armadura reais dos dois); com `combat.player_min_win_chance` ou mais, luta (`JnpcCombat.defendAgainstPlayer`); abaixo, foge (`RaiderAvoidance.fleeFromPlayer`) por `combat.player_flee_seconds`. |
| `ai/AggressiveMode.java` | **Modo agressivo** do seguir e da patrulha (2026-12-29): escolhe quem atacar por iniciativa, confere a chance de vencer, poupa fazenda, times e amigos e avisa jogadores desconhecidos. O `JnpcCombat` pede o alvo a ele e luta; o `RaiderAvoidance` pergunta se é para enfrentar pillagers. |
| `ai/FollowTolerance.java` | **Golpes de jogadores durante o "seguir"** (2026-12-29): perdoa quem ele segue, tolera companheiros, avisa estranhos; vida crítica: afasta-se sem revidar. O `PlayerThreat` pergunta a ele antes da regra comum; o passo atrás fica no `FollowBehavior.stepBackFrom`. |
| `ai/GazeGuard.java` | Para onde o JNPC **não** olha (2026-12-08): desvia o olhar do rosto da górgona (tag `jnpc_avoid_gaze`) e, com chance de vencer abaixo de `combat.enderman_min_win_chance`, olha para os pés do homem do Fim em vez de encará-lo. Roda no fim de cada tick do JNPC (`JnpcPlayer.tick`), depois da IA. `isStaringAt` diz se ele encara mesmo o mob (ângulo e linha de visão); o `CombatEvents.onEnderManAnger` também usa (2026-12-28). |

**`bag/`: a bolsa de expedição e os baús**

| Arquivo | Papel |
|---|---|
| `bag/ExpeditionBag.java` | **A bolsa de expedição** (etapa 2): itens e XP que o JNPC coletou, separados do inventário, num attachment do `.dat`. Recebe os drops de blocos (`BlockDropsEvent`) e de mobs mortos pelo JNPC (`LivingDropsEvent`, `LivingExperienceDropEvent`). |
| `bag/BagDelivery.java` | No login do jogador: mostra os avisos do JNPC e entrega a bolsa (itens no inventário, sobra no baú de sobra, XP somado). |
| `bag/OverflowChests.java` | O "baú de sobra" (criado perto do jogador quando a bolsa não cabe no inventário) e os **baús temporários** (criados pelo JNPC ao lado do Baú de Expedição que recusou, até `gather.max_temporary_chests`): só o jogador abre primeiro, ninguém quebra, somem quando vazios. |
| `bag/ExpeditionChest.java` | **Baú de Expedição** (etapa 5): escolha com Shift + botão direito segurando o livro (o livro nunca abre nesse clique) e o depósito da bolsa pela capability de itens do NeoForge (pela face virada para o JNPC e, se ela recusar, pelo bloco inteiro). Na Fase 4, `depositByEvent`: o depósito com a permissão pelo evento de clique (sem abrir a tela), usado longe e no login do jogador. |
| `bag/DropClaims.java` | "Reserva" por 5 s as posições acima de uma cana/bambu/cacto cortado: os pedaços de cima caem sozinhos (sem "quem quebrou" no evento) e, com a reserva, vão para a bolsa do JNPC. |
| `bag/BackpackNotice.java` | **Aviso da mochila nunca aberta**: uma vez por segundo conta as mochilas sem armazenamento do jogador (`ContainerFood.isUnopenedContainer`) e avisa no chat quando a conta sobe. A mensagem é traduzível (`assets/im_still_here/lang`), para o cliente poder escondê-la. |
| `client/ImStillHereClient.java` | **Entrada do mod só no cliente** (`@Mod(dist = Dist.CLIENT)`): registra a config do cliente, liga a tela de config do NeoForge (Esc > Mods > I'm Still Here > Config) e esconde o aviso da mochila quando a opção está desligada. |
| `client/ImStillHereClientConfig.java` | **Config do cliente** (`config/im_still_here-client.toml`, no computador de cada jogador): `show_backpack_notice`. |
| `bag/OwnerNotices.java` | Avisos que o JNPC deixa para o jogador ler no próximo login (no máximo 10), guardados num attachment do `.dat`. |

**`event/`: os eventos da Fase 6**

| Arquivo | Papel |
|---|---|
| `event/EventRules.java` | **Regras comuns a todos os eventos**: teto por sessão (`events.max_per_session`), cooldown e contagem de cada evento, registros para o Diário e o bônus de menos dano nas lutas longe (lido pelo `FarClock`). A sessão do JNPC é identificada pela hora de criação da ficha (`JnpcRecord.createdAtMillis`). |
| `event/EventSlots.java` | **As vagas do teto de eventos dentro de uma conta longe** (fechamento da Fase 6): o acampamento e a Ajuda do golem dividem as vagas que sobram (`EventRules.slotsForSimulation`); o primeiro a acontecer no tempo da conta pega a vaga. O que a previsão calculou vira reserva (`CampGate.windowEnd`, `GolemGate.predicted`), contada pelo `EventRules.reservedSlots` no `canStart` dos outros eventos. |
| `event/SosEvent.java` | Um **Pedido de Socorro** guardado como dados: de quem, situação (A, encontro; B, longe), fase (esperando ou em luta), ponto, jogador escolhido, prazo, monstros, ajudantes, dano tomado, o lugar de antes (`Restore`) e o kit de aviso (`Kit`). |
| `event/SosEvents.java` | **O Pedido de Socorro**: nascimento (A em `onMeet`, B em `startFar`), revelação a 48 blocos, emboscada (`startAmbush`: monstros do perigo do lugar pela tag, quantidade pela dificuldade, capacete de dia, `EventHooks.finalizeMobSpawn` para os mods agirem), fins (sucesso, abandono, morte, login do jogador do JNPC, expiração), recompensa e bônus, e a volta ao lugar de antes. Chamado 1 vez por segundo pelo `JnpcManager`. |
| `event/CampEvent.java` | **O Acampamento** (evento 4): a permissão da sessão longe (`gate`, `rememberPrediction`), o planejador usado dentro do `FarClock.simulate` (`Planner`: sorteio por noite com a semente da sessão, janela até o fim da noite, lutas filtradas por `events.camp_fight_multiplier`, contagem de vida e comida), a aplicação na volta (`onApplied`: teto, cooldown, registro `camp` para o Diário, linha do radar), o modo forçado do `/ish debug event 4` (`force`) e o "acampando agora?" do radar (`campingNow`). |
| `event/ExplorationFind.java` | **O Achado de exploração** (evento 6): `tryFind`, chamado pelo `FarClock.catchUp` depois do `FarWork.apply`: regras comuns, chance pelas horas de trabalho com a semente da sessão longe, estruturas com baú no raio (`nearbyStructures`, sobre `knownStructures`, também usado pela Escavação: catálogo e lista do jogador, sem a da própria expedição), baú da foto com peso, até 3 sorteios da loot table, uma pilha para a bolsa (`FarWork.putInBag`), memória dos mapas do tesouro, registro e linha do radar (`announce`). Também o modo forçado do `/ish debug event 6` (`forceNextFarRoll`, `lastForcedResult`). |
| `event/ExcavationEvent.java` | **A Escavação** (evento 7): `tryExcavate`, chamado pelo `FarClock.catchUp` logo depois do Achado: regras comuns, chance pelas horas de trabalho com a semente da sessão longe, pincel, estruturas com blocos suspeitos no raio (`ExplorationFind.knownStructures`, a da própria expedição inclusive), de 1 a 3 blocos cortados pelo que o pincel aguenta, um sorteio de arqueologia por bloco (`rollBlock`, com os mesmos dados do jogo), cada item para a bolsa (`FarWork.putInBag`), desgaste só pelos itens entregues, registro e linha do radar (`announce`). Também o modo forçado do `/ish debug event 7`. |
| `event/ExcavationBrush.java` | **O pincel da Escavação**: acha o de mais durabilidade livre no inventário principal ou na mão secundária (`find`, tag `jnpc_brushes`), diz quantos blocos ele aguenta sem passar do piso `gather.min_tool_durability` (`maxBlocks`) e gasta o pincel real (`wear`, 1 ponto por bloco mais o extra de 15% pelo `ExtraWear`), sem nunca quebrá-lo. |
| `event/GolemHelpEvent.java` | **A Ajuda do golem** (evento 8): `rememberGate` (chamado pelo `FarClock.predictEnd`, antes da conta: permissão e vila, com `isVillage` nas tarefas na base); o `Planner` usado dentro do `FarClock.simulate` (10% por luta no ponto de trabalho, fora da viagem e de dragões; na primeira, dano × 0,5; morte na luta desfaz); `onApplied` (cooldown, registro `golem_help`, linha do radar); `force` do `/ish debug event 8`. |
| `event/Greeting.java` | **A Saudação** (evento 10): `tick`, chamado pelo `JnpcManager.onServerTick` a cada tick, acompanha os agachos dos jogadores (3 em 2 s = cumprimento, `onPlayerGreets`) e, 1 vez por segundo, confere quem ENTROU no raio de cada JNPC (`scan`). Decide a saudação por iniciativa (`tryGreet`: visão, exceções, limite da sessão fora do teto, cooldown do par na ficha de eventos com a chave `greeting@<uuid>`, cooldown de qualquer JNPC no `EventSavedData`, chance), a encarada do jogador agachado (`tryStare`) e a resposta. Guarda **a bandeira** de cada jogador na `Memory` do cérebro (nasce vazia a cada aparição do JNPC), quem atacou o JNPC (`markHostile`, pelo `PlayerThreat`) e o registro do Diário (um por jogador, com `greets` e `replies`, por `JnpcEventState.withRecordMerged`). Modo forçado e último resultado na memória (comando de teste) `answerPending` responde aos cumprimentos guardados enquanto o JNPC estava fora do chão; quem atacou o JNPC na sessão não recebe resposta (2026-12-29). |
| `event/TriumphantReturn.java` | **O Retorno triunfal** (evento 9): `onArrivedHome`, chamado pelo `JnpcBrain.resumeAt` numa chegada ao vivo à base. Confere a testemunha a até 64 blocos, a boa exploração (`expeditionHaul`, pelo log da expedição: 32 itens, outro evento ou terras desconhecidas; ou `stacksHaul`, 4 pilhas de um mesmo item na bolsa), as regras fora do teto, o 1 por sessão, o cooldown e a chance. Depois começa a comemoração e grava o registro (`onCelebrated`) e a linha do radar. A marca do modo forçado e o último resultado ficam na memória (`force`, comando de teste) |
| `event/EventSignals.java` | **Sinais comuns** de chifre e foguete (eventos 1 e 9): tocar o chifre do inventário (não se gasta), soltar um foguete de verdade (até 64 blocos, com som distante além disso), achar e tirar um foguete do inventário |
| `event/MishapEvents.java` | **Os Contratempos** (evento 5): **se perder** (`rollLost`, chamado na partida da viagem por `JnpcManager.startTrip`: chance, × 3 nas terras desconhecidas, tempo a mais) e **tempestade** (`rememberStormPlace` na previsão; `tick` observa a trovoada real a cada tick do servidor e grava a janela; `stormPlan` dá ao `FarClock.simulate` a janela; `onStormApplied` registra na volta). Também o campo do radar (`radarState`) e os comandos de teste (`forceLost`, `forceStorm`). |
| `event/TreasureMaps.java` | **O Mapa do tesouro** (evento 3): o sorteio da loot table do mapa a partir de uma origem, com o tempo medido (`roll`); a leitura do X no mapa (`treasureOf`, componente `map_decorations`, chave "+"); a parte 1, mapas dos baús da expedição (`keepChestMap`: descarta o repetido, guarda o novo); a parte 2, o complemento (`rollComplement`: tag, 1 por expedição, regras comuns, chance com a semente da sessão, tesouro guardado do lugar para não buscar de novo); o aviso e o registro (`announce`); e o modo forçado do `/ish debug event 3`. |
| `event/SosAlerts.java` | **Os avisos** do pedido: chifre (som do instrumento, não se gasta), foguete (de verdade até 64 blocos, som distante até 256; se gasta) e o sussurro com a direção, no ritmo de rajadas. |

**`journal/`: o Diário de Expedição (Fase 6, evento 2)**

| Arquivo | Papel |
|---|---|
| `journal/JournalRecorder.java` | **O registro da sessão**: começa a sessão no nascimento do JNPC (`startSessionIfNew`), recebe as contagens de todo o mod (itens, blocos, mobs, comida, XP, depósitos, viagens, tarefas, morte, avisos, árvore pela metade, expedição) e, no login (prioridade LOW, depois de tudo), fecha a sessão no histórico e chama o `JournalBook`. |
| `journal/JournalTexts.java` | Lê os **trechos** dos arquivos `jnpc_journal` (reload listener, também no `/reload`), sorteia um trecho por chave (`pick`, com o sorteio da sessão) e preenche as lacunas (`fill`, com nomes traduzíveis). Avisa no log de uma chave que o código não usa. |
| `journal/JournalBook.java` | **Monta e entrega o livro**: capa, a sessão mais nova completa (com a aventura da última expedição), uma página de resumo para cada sessão anterior, divisão das páginas por estimativa da largura das letras; troca o Diário de edição mais alta ou dá um novo; com o inventário cheio, fica pendente e é tentado a cada 5 s. |

**`mixin/`: enxertos no código do jogo (só onde não há evento)**

| Arquivo | Papel |
|---|---|
| `mixin/PlayerListMixin.java` | JNPCs fora do limite de jogadores e sem a mensagem "entrou no jogo". |
| `mixin/SleepStatusMixin.java` | O JNPC fora da conta de jogadores dormindo (a noite passa sem ele). |
| `mixin/ListPlayersCommandMixin.java` | O JNPC fora do `/list`. |
| `mixin/MinecraftServerMixin.java` | O JNPC fora do número de jogadores e dos nomes do menu de servidores. |
| `mixin/ServerGamePacketListenerImplMixin.java` | Sem a mensagem "saiu do jogo" quando o JNPC sai. |
| `mixin/ClientboundPlayerInfoUpdatePacketMixin.java` | Esconde os JNPCs do TAB, mantendo a skin. |
| `mixin/BookEditMixin.java` | Avisa o `ToDoListBook` quando um livro é editado ou assinado (não há evento do NeoForge para isso). |
| `mixin/PlayerTouchMixin.java` | O JNPC não pega itens, XP, flechas nem tridentes do chão. |
| `mixin/ItemStackWearMixin.java` | Soma o desgaste a mais (`ExtraWear`) a todo item usado pelo JNPC ao vivo: ferramentas, armas e armadura, inclusive de outros mods. Mixin porque o NeoForge (na 26.1.2 e na 1.21.1) não tem evento de desgaste de item. |
| `mixin/PlayerAdvancementsMixin.java` | O JNPC não ganha conquistas em nome do jogador. |

---

## 2. Fluxo principal

### Ideia central: o estado viaja pelo arquivo do jogador

O jogo guarda cada jogador em `world/playerdata/<uuid>.dat`: inventário, armadura, itens nas mãos, vida, fome, XP, posição, dimensão, montaria etc.
O mod **nunca copia esse estado à mão**. O JNPC nasce lendo esse arquivo e o grava de novo ao sair.
Como nunca existem duas entidades com o mesmo UUID ao mesmo tempo, **não há como duplicar** itens, XP ou durabilidade.

### Do logout até o JNPC aparecer

```
Jogador A sai do servidor
  │
  ├─ O jogo chama PlayerList.remove(A). Logo no começo, o NeoForge dispara
  │  PlayerLoggedOutEvent  ──►  JnpcManager.onPlayerLoggedOut
  │     • se quem saiu é um JNPC: ignora
  │     • se o servidor está desligando: ignora
  │     • senão: anota um "pedido de criação" (PENDING) com a ficha (JnpcRecord.fromPlayer)
  │
  ├─ Ainda dentro de PlayerList.remove: o jogo SALVA o .dat e tira A da lista
  │
  └─ Fim do tick (ServerTickEvent.Post)  ──►  JnpcManager.onServerTick
        • A ainda na lista?            → espera (até 100 ticks)
        • A já voltou?                 → cancela
        • A está no meio de um login?  → cancela (isLoggingIn, usa o access transformer)
        • senão                        → grava a ficha e chama JnpcManager.spawn:
              1. lê o .dat (loadPlayerData)
              2. descobre dimensão e posição; carrega o chunk
              3. cria o JnpcPlayer com o perfil (skin) de A
              4. jnpc.load(...)  → copia inventário, armadura, vida, XP...
              5. dispara PlayerEvent.LoadFromFile (outros mods carregam os dados deles)
              6. placeNewPlayer com uma JnpcConnection → entra no mundo; os outros o veem
              7. recria montaria e pérolas do Ender
```

**Por que esperar o tick?** O evento de logout dispara **antes** de o jogo salvar o `.dat` e de tirar o jogador da lista.
Se o JNPC fosse criado ali, leria um arquivo velho e ficariam dois jogadores com o mesmo UUID.

Os passos 1 a 7 copiam o login normal do jogo, trocando só a conexão. Na 1.21.1 esse login fica dentro de `PlayerList.placeNewPlayer`, que lê o `.dat` de novo; o JnpcManager entrega a ele os dados já lidos (na 26.1.2 o login ficava na classe `PrepareSpawnTask`).

### A conexão falsa no NeoForge

No NeoForge, todo pacote de mod enviado a um jogador passa por `NetworkRegistry.checkPacket`, que lê o **canal de rede** da conexão.
Sem canal, essa checagem quebraria sempre que um mod mandasse um pacote ao JNPC. Por isso a `JnpcConnection`:

1. cria um `EmbeddedChannel` (canal de teste da biblioteca Netty, só na memória), como o próprio jogo faz nos testes automáticos;
2. chama `NetworkRegistry.configureMockConnection`, que faz a conexão aceitar todos os pacotes de mod, como um cliente NeoForge completo;
3. continua descartando todos os pacotes em `send` (nada é escrito no canal).

### Do login até o JNPC sumir

```
Jogador A conecta de novo
  │
  ├─ Login: o jogo vê que já existe alguém com o UUID de A (o JNPC)
  │     → expulsa o JNPC com "You logged in from another location" (código do próprio Minecraft)
  │     → o login de A espera o JNPC sair da lista
  │
  ├─ JnpcConnection.handleDisconnection
  │     1. rotina normal de saída: SALVA o .dat com o estado do JNPC e o tira do mundo
  │     2. JnpcManager.onJnpcRemoved: tira a ficha da lista e escreve no log
  │     3. fecha o canal embutido
  │
  ├─ O jogo carrega A a partir do .dat (por isso ele volta na posição do JNPC)
  │
  └─ PlayerLoggedInEvent  ──►  JnpcManager.onPlayerLoggedIn: log "state restored from their JNPC"
```

**JNPC longe (Fase 4):** ele não está no mundo, então não há nada para expulsar. O jogador entra normalmente
(o `.dat` tem a posição onde o JNPC saiu) e a `FarSimulation` aplica nele, de uma vez, o tempo passado longe:
fome e comida (`FarClock`), lutas (`FarCombat`), rendimento (`FarWork`, com idas ao baú pelo `FarDeposit`) e,
se a conta terminou em morte, a punição (`JnpcDeath`). Depois a ficha é apagada.

### Desligamento, reinício e crash

- **Desligamento normal:** `ServerStoppingEvent` liga a flag `serverStopping` (dispara antes de o jogo gravar e tirar os jogadores).
  - Quem estava online **não** vira JNPC.
  - Os JNPCs que estavam no mundo viram "só dados" onde estão (com o perigo e o rendimento anotados, Fase 4), gravam o `.dat` e **continuam na lista**.
  - O relógio longe conta o tempo do servidor ligado (ticks do mundo): o tempo com o servidor desligado não conta.
- **Início do servidor:** `ServerStartedEvent` → `onServerStarted` recria cada JNPC da lista. Fichas que não servem mais (sem `.dat`, jogador banido) são apagadas.
- **Crash:** jogadores (falsos ou não) não ficam gravados nos chunks, então não sobra JNPC órfão. No reinício, a lista recria os JNPCs a partir do `.dat`, sem duplicar itens.
- **Pior caso:** o servidor cai entre um logout e a gravação da lista. Aquele JNPC não volta, mas o jogador não perde nada.

### `/ish clear <jogador>`

Usa o mesmo caminho de saída: `disconnect` → `handleDisconnection` → grava o `.dat` → tira da lista. O jogador recebe o estado no próximo login.

### O livro To Do List

- **Primeiro login** (`ToDoListBook.onPlayerLoggedIn`): se o attachment "livro já entregue" está falso, entrega um Livro e Pena com nome próprio e o jogador já gravado no item (componente `custom_data`), e marca o attachment.
- **Ao editar ou assinar** (`BookEditMixin` → `ToDoListBook.onBookEdited`): confere o jogador, lê o texto com o `TaskParser` e manda no chat os problemas (em vermelho) e um resumo das tarefas.
- **No logout:** o JNPC nasce com o inventário do jogador; o `JnpcManager.spawn` lê as tarefas do livro do jogador (`ToDoListBook.readTasks`) e cria o cérebro.

### O tick do JNPC

```
JnpcPlayer.tick()  (o mundo chama 20 vezes por segundo)
  ├─ super.tick(): manutenção normal do ServerPlayer
  ├─ dormindo? (sem tarefa, sem luta, sem fuga, parado) → para aqui (congelado, como na Fase 1)
  ├─ a cada 10 ticks: atualiza os chunks e quem vê o JNPC
  ├─ JnpcBrain.tick()
  │     0. JnpcHunger.tick       → cobra a fome da atividade, come; sem comida → StarvingBehavior
  │     1. RaiderAvoidance.tick  → foge de pillager / sai da vila (com Mau Presságio)
  │     2. PotionSupport.tick    → joga uma poção no alvo seguido (um arremesso ocupa o tick)
  │     3. JnpcCombat.tick       → luta ou caça (a tarefa espera; a quebra de bloco é cancelada)
  │     4. comportamento da tarefa (patrulhar, seguir, minerar, caçar, guardar a bolsa, voltar para casa...)
  │     5. BlockBreaker.tick     → avança a quebra do bloco pedido pela tarefa
  │     6. RaiderAvoidance.guardVillageBorder → com Mau Presságio, não dá o passo para dentro de vila
  │     (o primeiro de 1 a 3 que "assume" o tick pula o 4)
  ├─ JnpcNavigator.tick(): escolhe as "teclas" deste tick pelo caminho
  └─ doTick(): física, efeitos e fome, como um jogador com cliente
```

**Armadilha:** nunca chamar o `tick()` da conexão para rodar a física. Ele devolve o jogador à última posição confirmada pelo cliente (que o JNPC nunca manda).

### Escolha de tarefa (`JnpcBrain.resumeAt`)

A ordem das linhas do livro é a prioridade. Uma tarefa que não pode começar agora (ex.: "seguir" com o alvo offline ou a mais de 48 blocos) passa para a próxima linha.
Tarefa abandonada (ex.: o alvo foi para o End) não volta até o jogador relogar: o JNPC volta para casa e segue para a linha de baixo.
O número da linha atual fica na ficha (`JnpcRecord.taskIndex`), então um reinício retoma a mesma tarefa.

### Fome e "sem comida" (Fase 3, etapa 1)

```
JnpcHunger.tick (a cada tick, antes de tudo)
  ├─ custo da atividade (Workload): pesada 1 ponto a cada hunger.work_cost min; andar, a cada hunger.walk_cost min; parado, nada
  ├─ come: da comida que enche menos para a que enche mais, quando cabe inteira (nunca a tag jnpc_inedible)
  │     ferido: come antes, até a fome 18, para a vida voltar
  └─ sem comida aceita e fome até hunger.starving_level (6) → JnpcBrain.onStarving
        StarvingBehavior: patrulha a base (colhe comida primeiro, caça) → parado → JnpcManager.requestStarvationLeave
        relógio gravado na ficha (JnpcRecord.starvingTicks): reinício continua de onde parou
```

### Bolsa de expedição e entrega no login (Fase 3, etapa 2)

```
Tudo que o JNPC quebra (BlockDropsEvent) ou mata (LivingDropsEvent / LivingExperienceDropEvent) → ExpeditionBag
  (attachment no .dat do jogador: a bolsa e o inventário são sempre gravados juntos; o que não cabe cai no chão)
Login do jogador → BagDelivery
  1. avisos do JNPC (OwnerNotices) no chat
  2. itens da bolsa → inventário; o que não cabe → OverflowChests (baú de sobra perto do jogador)
  3. XP da bolsa → XP do jogador; bolsa apagada
```

### Quebrar blocos, minerar e coletar (Fase 3, etapas 3 e 4)

```
GatherBehavior ("minerar/coletar <alvo> [raio]")
  1. busca no cubo do raio em volta da base os blocos da tag (aos poucos, por tick)
  2. só vale bloco com face aberta e visível de onde o JNPC fica de pé ("sem túneis")
       exceção (gather.access_blocks, 2): até N blocos de acesso (tag jnpc_diggable ou folhas naturais)
       para o resto de um veio já começado ou para um tronco atrás de folhas; travas contra água, lava,
       areia em cima, buraco embaixo e poço fundo
  3. anda até perto (JnpcNavigator) e quebra (BlockBreaker → ServerPlayerGameMode, como um jogador)
     alvo alto demais (fora do alcance do chão)? → PillarClimb: torre com blocos da bolsa numa coluna de onde o
     alvo é visível do topo (troncos: as folhas do caminho são quebradas), quebra o que alcança lá de cima e
     desmonta a torre (os blocos voltam para a bolsa); no máximo 8 torres por tarefa
  4. bolsa cheia → depositThen(esta tarefa) | sem mais blocos ou sem ferramenta → depositThen(próxima linha)
```

### Baú de Expedição (Fase 3)

```
Escolha: jogador real, Shift + botão direito num bloco segurando o To Do List
  ExpeditionChest.onRightClickBlock  (prioridade BAIXA: os claims cancelam antes, e evento cancelado não chega aqui)
    ├─ cliente: só cancela o clique (a tela do livro não abre); quem decide é o servidor
    ├─ storageProblem: tem a capability de itens? não está na tag jnpc_chest_refused? não é baú de sobra?
    ├─ jogador do livro (livro sem jogador passa a ser de quem clicou)
    ├─ accessProblem: área protegida (mayInteract) e tranca (canOpen)
    └─ grava dimensão e posição no custom_data do livro (mesmo baú de novo = desmarca)

Depósito: GatherBehavior com a bolsa cheia (ou ao terminar) → JnpcBrain.depositThen
    ├─ bolsa sem itens → segue direto; sem baú no livro → próxima linha (bolsa cheia: aviso ao jogador)
    └─ DepositBehavior: mesma dimensão? até gather.chest_max_distance? anda até o alcance do braço
          ExpeditionChest.deposit: abre o baú com gameMode.useItemOn (claims, tranca)
            → tela abriu? → Transaction: insertStacking de cada pilha → commit → troca a bolsa → fecha o baú
          deu certo → volta ao MESMO comportamento (continua de onde parou) ou à linha seguinte
          face recusou → tenta de novo pelo bloco inteiro (sem lado)
          cheio, destruído ou recusado → baús temporários ao lado: os que já existem, depois um novo
            (OverflowChests.placeTemporary, colocado pelo caminho normal: claims podem recusar; até 3 por jogador)
            → aviso ao jogador e segue como se o depósito tivesse dado certo
          sem solução (longe, outra dimensão, sem lugar, limite de baús) → OwnerNotices.add + próxima linha
          com fome e bolsa cheia: guarda primeiro, depois procura comida
Login do jogador: BagDelivery mostra os avisos (amarelo) e depois entrega a bolsa
Reinício no meio do caminho: resumeAt vê "minerar/coletar com a bolsa cheia" e deposita antes de começar
```

### Colheita na patrulha (Fase 3, etapa 6)

```
PatrolBehavior.tick (patrulha pacífica, ativa e a patrulha "sem comida")
  └─ HarvestWork.tick: tem planta madura no cubo em volta da base (raio da patrulha)?
       procura aos poucos (4096 blocos por tick, de novo a cada 30 s); sem comida → plantas de comida primeiro
       anda até ficar ao alcance → BlockBreaker quebra (caminho normal do jogador: claims e logs)
       drops → bolsa (BlockDropsEvent; a coluna de cana/bambu/cacto pela reserva do DropClaims)
       plantação → replant: pega a semente da bolsa, põe na mão, "clica" no solo (useItemOn), devolve a mão
       (sem plantas comuns: plantas extras, por último: cacau, flor-tocha e jarro quebrados; frutas doces e brilhantes
        colhidas com o botão direito pelo PlantPicking, que manda as frutas soltas para a bolsa)
  └─ sem planta pronta: árvore natural na área? (HarvestWork.takeTree; não na patrulha "sem comida")
       GatherBehavior.forPatrolTree: corta UMA árvore, começando pelo tronco de baixo e seguindo os troncos ligados
         (troncos altos: torre de blocos, PillarClimb; o cubo de trabalho cresce até a árvore inteira, expandAreaTo)
       TreeReplantBehavior: folhas soltas ao alcance (enxada ou mão, nunca tesoura; altas: torre) → mudas na bolsa
         (sem mudas suficientes: outras folhas naturais em volta, nunca de árvore vizinha de pé)
         → muda da espécie de folha mais quebrada no lugar do tronco (Planting) → volta à patrulha
         sem muda: não replanta | 2x2 com menos de 4: reserva (PendingReplant, na ficha) até a bolsa ter 4
  └─ nada: patrulha ativa? caça (HuntWork → JnpcCombat motivo HUNT: corre atrás e bate sem escudo)
       drops e XP de QUALQUER mob morto pelo JNPC → bolsa (ExpeditionBag.onLivingDrops / onLivingExperienceDrop)
  └─ nada: patrulha normal
Com fome ("sem comida"): plantas de comida e frutas → caça → resto da colheita → patrulha normal
  (com uma linha "caçar" no livro: essa caça vem antes de tudo, em qualquer modo)
Tarefa "caçar [alvo] [raio]" (HuntBehavior): HuntWork com o filtro do alvo → combate → bolsa
  esperando o intervalo (gravado na ficha): passeia em volta da base, sem colher (Workload.HUNT_WAIT)
  bolsa cheia → depositThen(esta tarefa) | nenhum animal do alvo sobrando (os de lado por fuga contam;
  recusados pelas regras e fora do raio não) → depositThen(próxima linha) | 3 fugas → animal ignorado
```

### Bolsa cheia na patrulha (Fase 3, etapa 6c)

```
PatrolBehavior.checkFullBag (a cada tick, antes da colheita; não na patrulha "sem comida")
  ├─ já no modo bolsa cheia → JnpcBrain.tickFullBagMode: relógio +1 (gravado na ficha a cada segundo), só patrulha
  │     passou patrol.full_bag_patrol_time (15 min) → aviso ao jogador + JnpcManager.requestFullBagLeave
  │     fim do tick: fala sorteada de jnpc_messages, motivo full_bag_leave ({nick} = nome), e o JNPC sai
  ├─ bolsa com espaço → colhe, corta árvores e patrulha normalmente
  └─ bolsa acabou de encher → entra no modo (relógio 0) ANTES de tentar guardar
        sem baú no livro → aviso ao jogador, só patrulha
        com baú → depositThen(esta patrulha): deu certo → modo acaba, a mesma patrulha continua
                                              (baú recusado: baús temporários resolvem e contam como sucesso)
                                              falhou → aviso ao jogador, a patrulha recomeça já no modo (sem tentar de novo)
Login do jogador: avisos e bolsa entregues (BagDelivery), como sempre
```

### Seguir e portais

1. O alvo atravessa um portal: o NeoForge dispara `PlayerChangedDimensionEvent` → `JnpcManager.onPlayerChangedDimension` avisa o cérebro de cada JNPC.
2. O `FollowBehavior` confere: dimensão na lista `follow.dimensions`? O alvo passou mesmo por um portal (o jogo liga a "espera de portal" só na travessia, não num `/tp`)?
3. O JNPC anda até o bloco de portal por onde o alvo entrou (`portalProcess.getEntryPosition()`), fica parado dentro e o **jogo** faz a travessia, com o atraso normal.
4. Ao chegar, o evento dispara de novo, agora para o JNPC: `hasChangedDimension()` (o aviso que um cliente real daria) e o "seguir" continua.

### Viagem para casa

```
ReturnHomeBehavior: base longe (> patrol.home_walk_distance) ou em outra dimensão
  ├─ anda para longe de quem está vendo; some quando não há jogador real a até 48 blocos (ou após 60 s)
  └─ JnpcBrain.travelHome → JnpcManager.requestTravelHome  (fila; processada no fim do tick)
        1. calcula a base e o tempo: distância ÷ patrol.travel_speed (entre dimensões, com a escala do Nether)
        2. grava na ficha a hora da chegada (antes de sair: um crash logo depois não perde nada)
        3. desce da montaria; marca o destino no JnpcPlayer
        4. disconnect → o jogo grava o .dat; JnpcPlayer.saveWithoutId troca a posição pela da base
        5. onJnpcRemoved: viajando → a ficha FICA na lista
JnpcManager.checkArrivals (a cada 1 s): hora chegou e o jogador não está online
        → jogador real perto da base: spawn (lê o .dat: nasce na base)
        → ninguém perto: continua "só dados" na base (Fase 4), na mesma sessão longe
Jogador entra durante a viagem → aparece na base (o .dat já diz isso) e a ficha é apagada
Reinício durante a viagem → a ficha guarda a hora; o JNPC chega no horário (relógio do computador)
```

**Fase 4:** a viagem é o começo de uma sessão longe (`farSince` = partida). Ela gasta a fome de andar e, depois de
`far.travel_safe_minutes`, tem lutas esperadas. Na mesma dimensão o JNPC "está" num ponto da linha reta da partida
até a base (`FarSimulation.travelPoint`); um jogador real perto desse ponto o faz reaparecer ali e terminar a pé.
A **viagem de depósito** (baú longe, ao vivo) usa o mesmo caminho, com destino no próprio lugar, e não pode ser encontrada.

### Longe dos jogadores: a simulação preguiçosa (Fase 4)

```
JnpcManager.onServerTick → FarSimulation (a cada 1 s)
  ├─ JNPC no mundo, nenhum jogador real na distância de simulação por far.vanish_delay s
  │     1. DangerScanner.scan → DangerProfile (monstros da área, dia e noite)
  │     2. WorkScanner        → WorkProfile (blocos-alvo e animais da área)
  │     3. FarClock.simulate  → prevê o fim (fome, bolsa cheia, morte) → farEndsAt
  │     4. ficha gravada (farPos, farSince) e o JNPC sai do mundo (os chunks descarregam)
  ├─ jogador real chega perto de farPos (ou chega a hora do fim, ou do ponto da viagem)
  │     → JnpcManager.spawn → FarClock.catchUp: fome e comida, FarCombat (lutas), FarWork (rendimento)
  │       → patrulha: FarCatchUp faz a colheita e as árvores de verdade, acelerado
  │       → acabou em morte: JnpcDeath; acabou por fome ou bolsa cheia: sai com a fala de sempre
  └─ jogador entra com o JNPC longe → o mesmo cálculo aplicado direto no jogador (sem o FarCatchUp)
```

- **Sem cobrança dupla:** a sessão aplicada fica marcada no attachment `FAR_CLOCK_APPLIED` do jogador, gravado no `.dat` junto com o inventário.
- **Sorteio repetível:** as lutas usam uma semente fixa da sessão; a previsão do fim e o cálculo de verdade dão o mesmo resultado.
- **Valor esperado:** longe, nenhum bloco é quebrado e nenhum animal morre. A lista anotada na saída vira sorteios das loot tables reais, com o freio anti-farm (`far.work_time_multiplier`, `far.hunt_interval_multiplier`), porque os blocos e animais reais continuam lá.

### Expedição (Fase 5)

```
jogador real pisa num bioma/estrutura → ExpeditionPlaces.onPlayerTick (a cada expedition.check_seconds)
  └─ unlock → snapshot (DangerScanner, WorkScanner, chestsIn) → lista do jogador + ExpeditionCatalog
JNPC chega à linha "expedição" → ExpeditionBehavior.tryStart
  ├─ lugar: ExpeditionPlaces.find + nearest, ou pickUnknown (catálogo) nas terras desconhecidas
  ├─ ExpeditionState (GOING) → JnpcManager.requestExpedition → startTrip (pela conta, sem encontro)
  ├─ longe no lugar: FarClock conta até expedition.work_minutes (End.EXPEDITION_DONE);
  │    FarWork.applyExpedition = blocos + caça + baús (loot tables reais), FarCombat x dificuldade
  ├─ DONE → ReturnHomeBehavior (viagem para casa, encontrável) → RETURNING
  └─ chegada: JnpcBrain.resumeAt → ExpeditionBehavior.finishReturn → depósito → próxima linha
dono entra no meio → ExpeditionPlaces.onOwnerLogin → aparece na base
```

- **Livro:** `ToDoListBook.checkExpeditions` confere cada linha "expedição <lugar>" ao editar; lugar não desbloqueado → erro no chat e a linha vira "expedição desconhecida".
- **Baús do Lootr:** `ExpeditionPlaces.lootTableOf` lê a tabela do jogo e, se vazia, a do Lootr (`getDataLootTable`, por reflexão: o Lootr não é dependência).

### Combate e dano

- **Dano no JNPC:** normal (mobs, queda, lava). `CombatEvents.onLivingDamagePre` pega o golpe que mataria (dano ≥ vida + absorção) e zera o dano; desde a Fase 4 isso é a **morte do JNPC** (`JnpcManager.requestDeath` → `JnpcDeath`: punição na bolsa e nos itens, saída do servidor, o jogador volta na base). Um totem nunca é gasto.
- **Quem o JNPC ataca:** quem o machucou (`CombatEvents.onLivingDamagePost` → `JnpcBrain.onHurtBy`), quem machucou o alvo seguido ou foi atacado por ele (anotações do próprio jogo: `getLastHurtByMob`, `getLastHurtMob`) e os invasores da patrulha ativa.
- **Como:** melhor arma pela "nota" dano × velocidade; golpe só com a barra cheia (`Player.attack`, o mesmo do clique de um jogador); escudo levantado enquanto a barra enche; creeper só de longe (arco/besta) ou fugindo; vida abaixo de 30% → retirada.
- **Arco e besta (Fase 4):** alvo a mais de 5 blocos (até 20), com munição, linha de visão e ninguém que não seja inimigo no caminho → para e atira. Longe, a conta (`FarCombat`) compara espada e arco e usa o que toma menos dano, enquanto houver flechas.
- **Pillagers:** `RaiderAvoidance` os vê a até 24 blocos e foge (para o alvo seguido ou a base); a área fica evitada por 5 min; perto por 2 s seguidos → tenta outras direções (`EscapeRoutes`) por mais 4 s; sem saída, ou ainda com o perigo perto, pula da beira se compensar (`EdgeJump`) ou fica encurralado → luta por 10 s.
- **Mau Presságio:** continua no JNPC; o JNPC não entra em vila (`ServerLevel.isVillage`); se a base fica numa vila, espera fora (a viagem também para fora da vila). Rede de segurança: `CombatEvents.onEffectApplicable` recusa o Presságio de Raid.

### Pedido de Socorro (Fase 6, evento 1)

```
JNPC longe (dados)
  ├─ situação A: um jogador chega perto → FarSimulation.comeBack → SosEvents.onMeet (20%)
  └─ situação B: a cada 10 min longe, 5% → SosEvents.startFar
        escolhe um jogador (mesma dimensão; peso 3 no mesmo bioma) e um ponto a 128-224 blocos dele
        o kit de aviso (chifre, foguetes) foi anotado na saída para longe (SosEvents.onGoFar)
  ↓ pedido gravado em EventSavedData (fase WAITING), expira em 10 min
SosEvents.tick (1 vez por segundo, pelo JnpcManager)
  ├─ SosAlerts: rajadas de chifre e foguetes; sussurro com a direção a cada 60 s
  └─ jogador a 48 blocos do ponto → B: FarSimulation.bringBackAt (o tempo longe é aplicado)
        → startAmbush: monstros do perigo do lugar (tag jnpc_ambush_mobs), fase ACTIVE
  ↓ a luta (JnpcCombat.tickAmbush: o JNPC luta até o fim; JnpcManager segura a viagem)
fins:
  ├─ todos os monstros mortos → succeed: bônus (teto × (1 − dano somado ÷ vida máxima)),
  │     recompensa e cooldown de 360 min de cada ajudante
  │     → SosCelebration (ajudante a até 64 blocos): festa, agradecimento, espera; senão só agradece
  ├─ ninguém perto (goFar) → onJnpcLeaving: abandono, monstros pela conta, "salvo por dados"
  ├─ JNPC morre → onJnpcDeath (JnpcManager.processDeaths): sem recompensa
  └─ jogador do JNPC entra → metade ou mais morta = sucesso; menos = cancelado
        ARMADILHA: o JNPC sai do mundo até ~1 s antes do PlayerLoggedInEvent; tickActive espera
        enquanto JnpcManager.isLoggingIn, senão cancelaria antes de a regra ser olhada
depois (B): ao sair do mundo, o JNPC volta a ser dados no lugar de antes (EventSavedData "returning")
```

### Diário de Expedição (Fase 6, evento 2)

```
logout → JNPC nasce (JnpcManager.spawn) → JournalRecorder.startSessionIfNew
         (sessão = createdAtMillis da ficha; semente; dia Minecraft)
durante a sessão, ao vivo e longe, tudo no .dat do jogador (o mesmo do JNPC):
  ExpeditionBag (itens, XP, blocos, mobs), FarWork/FarClock/FarCatchUp (conta longe),
  JnpcHunger (comida), ExpeditionChest (depósitos), JnpcManager (viagens), JnpcBrain (tarefas),
  JnpcDeath (morte), OwnerNotices (avisos), ExpeditionBehavior (log da expedição),
  FarCatchUp e GatherBehavior/TreeCut (árvore pela metade)
  ARMADILHA: a conta longe dispara os eventos de drop no JNPC; FarEvents.isSimulating evita contar 2 vezes
login do jogador:
  HIGH   FarSimulation (conta longe), ExpeditionPlaces.onOwnerLogin (expedição voltando = "em casa")
  NORMAL JnpcManager (lê o TreeCut antes de apagá-lo), SosEvents, BagDelivery
  LOW    JournalRecorder.finish: copia os registros de eventos (EventRules), fecha a sessão
         (menos de events.journal_min_minutes = descartada), põe no JournalHistory
         → JournalBook.deliver: monta o livro e troca o de edição mais alta (ou dá um novo;
           inventário cheio = pendente, tentado a cada 5 s pelo PlayerTickEvent)
```

### Mapa do tesouro (Fase 6, evento 3)

```
jogador real pisa num naufrágio ou ruína → ExpeditionPlaces (caixa ATUAL das peças: currentBox)
  └─ foto com os baús (ex.: shipwreck_map, shipwreck_supply, shipwreck_treasure)
expedição longe, na conta (FarClock.catchUp → FarWork.applyExpedition):
  1. baús: FarWork.rollChest sorteia com ORIGEM = lugar da expedição (dimensão e ponto)
     └─ cada item → TreasureMaps.keepChestMap: mapa de tesouro já mapeado = descartado;
        novo = memória (TreasureMapMemory) + "mapa resolvido" + aviso e registro (announce)
  2. complemento: TreasureMaps.rollComplement (uma vez por expedição, ExpeditionState.mapRolled)
     tag jnpc_treasure_map_places → EventRules.canStart (teto, 1 por sessão, cooldown)
     → chance (semente da sessão) → tesouro guardado do lugar (sem busca se já mapeado)
     → busca (loot table events/treasure_map) → só tesouro novo: conta o evento, bolsa, aviso
login: avisos (BagDelivery, com o treasure_map_notice) e o Diário (event.treasure_map.chest/found)
```

### Acampamento (Fase 6, evento 4)

```
saída para longe (FarSimulation.goFar, viagem, desligamento) → FarClock.predictEnd
  └─ FarClock.simulate → CampEvent.planner (null fora da expedição no lugar, sem permissão ou
       numa dimensão de hora parada) → CampEvent.gate: regras comuns lidas com o relógio de farSince
     laço do relógio, no trecho de trabalho da expedição (fora da viagem e da bolsa cheia):
       Planner.tryStart  → noite nova? sorteio (semente da sessão + número da noite), com comida
       Planner.camping   → acampado: sem trabalho (taskTicks parado), sem fome da atividade,
                           cura a cada events.camp_heal_interval_ticks custando camp_heal_cost_factor
       luta sorteada     → Planner.keepsFight (camp_fight_multiplier) ou pulada
       Planner.untilChange → o pulo nunca passa do anoitecer nem do fim do acampamento
  └─ CampEvent.rememberPrediction → CampGate (permissão + janela prevista) no events.dat
radar: CampEvent.campingNow (janela prevista) → "acampando (previsto)"
volta ao mundo ou login → FarClock.catchUp → simulate (a MESMA permissão) → CampEvent.onApplied
  → EventRules.markStarted (teto, cooldown; não no forçado) + addRecord("camp") + ActivityLog
login: o Diário conta (event.camp.rested/attacked, _full sem vida recuperada)
```

### Contratempos (Fase 6, evento 5)

```
SE PERDER
partida da viagem (JnpcManager.startTrip: ida e volta da expedição, volta para casa; depósito não)
  └─ MishapEvents.rollLost → semente da viagem; chance (× unknown_multiplier nas terras desconhecidas)
       + EventRules.canStart (teto, 1 por sessão, cooldown) → tempo a mais (25-75%, 2-30 min)
       → TravelInfo com a viagem mais longa + markStarted + addRecord("mishap_lost") + ActivityLog
radar: registro de lost com o tick da saída e o JNPC viajando → "perdido no caminho"

TEMPESTADE
saída para longe → FarClock.predictEnd → MishapEvents.rememberStormPlace (só expedição; sem
  bioma seco, Nether, Fim e tag jnpc_storm_sheltered) → StormGate (lugar, chegada) no events.dat
cada tick do servidor → MishapEvents.tick: trovoada real (WeatherData) e JNPC longe?
  → trovoada nova (rolledUntil) → janela = da chegada (ou agora) até o fim da trovoada, teto
     (acampado agora? a janela começa no fim do acampamento; menos de 1 min de sobra não vale)
  → sorteio da chance + canStart → startStorm: janela gravada, markStarted, fim previsto + duração
FarClock.simulate → MishapEvents.stormPlan: dentro da janela, sem trabalho e sem fome da atividade,
  lutas filtradas por keepsFight (mishap_storm_fight_multiplier), acampamento esperando
volta ao mundo ou login → catchUp → MishapEvents.onStormApplied (Diário uma vez, ActivityLog)
dormir ou /weather clear → a janela gravada não muda ("Time Skip do jogador")
```

### Achado de exploração (Fase 6, evento 6)

```
volta ao mundo ou login → FarClock.catchUp → FarWork.apply (rendimento) → ExplorationFind.tryFind
  ├─ tempo de trabalho > 0 + EventRules.canStart (ligado, teto, 1 por sessão, cooldown)
  ├─ chance = 1 - (1 - exploration_find_chance)^horas, semente da sessão longe (sal próprio)
  ├─ ponto de trabalho: lugar da expedição em curso, senão farPos
  ├─ nearbyStructures: ExpeditionCatalog.places + EXPEDITION_PLACES do jogador → estruturas com
  │    baú na foto, mesma dimensão, até exploration_find_radius blocos, sem a da própria expedição
  ├─ sorteia a estrutura e o baú (peso pela quantidade) → loot table real, sorte do JNPC, origem
  │    na estrutura, até 3 sorteios; pilha ao acaso (sem mapa de tesouro já mapeado)
  └─ FarWork.putInBag (bolsa → Baú de Expedição) → só com item entregue: markStarted (cooldown)
       + addRecord("exploration_find": item, count, lugar) + ActivityLog
Diário: JournalBook.writeEvent → {item} traduzível e {count}; com 1 item, "event.exploration_find.found.one"
```

### Escavação (Fase 6, evento 7)

```
jogador real pisa numa estrutura → ExpeditionPlaces.onPlayerTick
  ├─ primeira vez: unlock → foto (lootIn: blocos suspeitos por loot table, antes dos baús; sem os marcados)
  └─ já conhecida: refreshBrushables (no máximo a cada photo_refresh_minutes) → conta de novo
jogador coloca bloco suspeito → onBlockPlaced → marca "im_still_here:placed" (a foto ignora)

volta ao mundo ou login → FarClock.catchUp → ExplorationFind.tryFind → ExcavationEvent.tryExcavate
  ├─ tempo de trabalho > 0 + EventRules.canStart (ligado, teto, 1 por sessão, cooldown)
  ├─ chance = 1 - (1 - excavation_chance)^horas, semente da sessão longe (sal próprio)
  ├─ ExcavationBrush.find (inventário e mão secundária, tag jnpc_brushes, acima do piso)
  ├─ knownStructures: estruturas com blocos suspeitos na foto, até excavation_radius blocos
  ├─ blocos = 1..excavation_max_blocks, cortados pela foto e por maxBlocks do pincel
  ├─ por bloco: tabela da foto (peso pela quantidade) → rollBlock (ARCHAEOLOGY: origem, JNPC,
  │    pincel, sorte) → FarWork.putInBag
  └─ com item entregue: ExcavationBrush.wear + markStarted (cooldown) + addRecord("excavation":
       items, blocks, wear, lugar) + ActivityLog
Diário: JournalBook.writeEvent → {items} ("Carvão e 2 Esmeralda") e {blocks}; 1 bloco: ".one"
```

### Ajuda do golem (Fase 6, evento 8)

```
JNPC sai para longe → FarClock.predictEnd → GolemHelpEvent.rememberGate (ANTES da conta)
  ├─ EventRules.canStart (ligado, teto, 1 por sessão, cooldown) com o relógio de farSince
  ├─ ponto de trabalho: lugar da expedição (fase GOING) ou farPos (base, ou a casa na volta)
  ├─ vila conhecida: knownStructures da tag jnpc_golem_villages, até golem_help_radius, a mais perto
  ├─ sem ela, fora da expedição: ServerLevel.isVillage(farPos) com a área carregada
  └─ GolemGate (permissão, forçado, vila) no events.dat
FarClock.simulate (previsão e volta) → GolemHelpEvent.planner (null sem permissão ou sem vila)
  └─ cada luta depois da viagem e sem dragão → Planner.onFight: sorteio (semente da sessão
       longe + sal) < golem_help_chance → dano × golem_help_damage_multiplier (só a primeira);
       morte nessa luta → onDeath desfaz
volta ao mundo ou login → FarClock.catchUp → GolemHelpEvent.onApplied
  └─ apaga o GolemGate; com ajuda: markStarted (cooldown) + addRecord("golem_help": mob, hearts,
       lugar; desfecho "helped" ou "base") + ActivityLog
Diário: JournalBook.writeEvent → {mob} traduzível e {hearts}; 0 corações: versão "_full"
```

### Retorno triunfal (Fase 6, evento 9)

```
chegada ao vivo à base depois de uma viagem para casa (viagem de depósito não conta)
  ├─ a pé (viagem encontrada no caminho): ReturnHomeBehavior → brain.markArrivedHome()
  └─ no fim da viagem, com alguém perto: JnpcManager.checkArrivals → TriumphantReturn.expectArrival
JnpcBrain.resumeAt → chooseTask (ExpeditionBehavior.finishReturn fecha o log da expedição)
  └─ DEPOIS: TriumphantReturn.onArrivedHome
       ├─ testemunha (jogador real, não espectador) a até witness_distance; sem ela: nada, nada gasto
       ├─ expedição: terminou agora OU o log acabou em casa nesta sessão e ainda não foi avaliado
       │    (o JNPC encontrado no caminho fecha o log ali e anda o resto)
       ├─ boa exploração: expeditionHaul (min_items, evento de destaque, terras desconhecidas)
       │    ou stacksHaul (min_stacks pilhas de um mesmo item na bolsa)
       ├─ EventRules.canStartOutsideCap (ligado, 1 por sessão, cooldown; fora do teto) + chance
       └─ markStartedOutsideCap → brain.celebrate(CelebrateBehavior)
CelebrateBehavior: olhar, saltos agachando, chifre (EventSignals), foguetes (até max_rockets),
  aldeões da tag a até villager_radius, fala (jnpc_messages) → onCelebrated: registro
  "triumphant_return" + ActivityLog → brain.endCelebration (volta o comportamento escolhido)
Diário: JournalBook.writeTriumphantReturn → chegada + sinal + aldeões
```

### Saudação (Fase 6, evento 10)

```
JnpcManager.onServerTick → Greeting.tick (a cada tick)
  ├─ trackCrouches: agachos de cada jogador real; reply_crouches (3) em reply_window (2 s)
  │    → onPlayerGreets: o JNPC que ele olha (cone de 60°, até 8 blocos, enxergando-o)
  │         ├─ bandeira levantada (Memory.greeted)? → recusa ("flag raised")
  │         ├─ busyReason (luta, fuga, emboscada, comemoração, vida baixa, saindo, comendo...)
  │         └─ levanta a bandeira + cooldowns → start(REPLY)
  └─ a cada 1 s, para cada JNPC no mundo: scan
       ├─ quem ENTROU no raio (Memory.nearby) e quem está agachado
       ├─ entrou de pé → tryGreet: bandeira, exceções (invisível, atacou, alvo do seguir, visão),
       │    EventRules.canStartOutsideCap (limite de 10, fora do teto) + cooldown do par +
       │    cooldown de qualquer JNPC + chance → levanta a bandeira → start(FIRST ou AGAIN)
       └─ agachado olhando para o JNPC → tryStare (5 s, 1 por minuto; não mexe na bandeira)
start → JnpcBrain.startGreeting(GreetBehavior) + registro "greeting" (um por jogador) + ActivityLog
JnpcBrain.tick: fuga/poção/combate assumem → greeting.cancel; senão greeting.tick (o comportamento
  espera parado onde estava e continua quando o gesto acaba)
Diário: JournalBook.writeGreeting → primeiro encontro (greeting ou reply) + "de novo" (again)
```

### Teto de eventos e reservas (Fase 6, fechamento)

```
EventRules.canStart(evento)            ← todo evento que conta no teto pergunta aqui
  ├─ ligado, limite do próprio evento na sessão, cooldown
  └─ eventos já contados + vagas reservadas (reservedSlots) < events.max_per_session

saída para longe (FarClock.predictEnd)
  ├─ GolemHelpEvent.rememberGate: permissão do golem (canStart com o relógio de farSince)
  ├─ simulate: EventSlots = teto − eventos contados; acampamento e golem dividem as vagas
  ├─ CampEvent.rememberPrediction: janela prevista = reserva do acampamento
  └─ GolemHelpEvent.rememberPrediction: predicted = reserva do golem
com o JNPC longe: tempestade (MishapEvents.tick) e Pedido de Socorro contam as reservas
volta (FarClock.catchUp)
  ├─ simulate de verdade (as mesmas vagas) → as reservas viram as da conta de verdade
  ├─ Achado e Escavação (canStart já vê as reservas certas)
  └─ CampEvent.onApplied / GolemHelpEvent.onApplied: markStarted conta o evento e a reserva é apagada
fora do teto: Retorno triunfal e Saudação (canStartOutsideCap / markStartedOutsideCap)
```

Na emboscada do Pedido de Socorro, cada morte de monstro vai para o log com a causa (`SosEvents.onLivingDeath`), e o monstro que sai do mundo sem morrer sai da lista e do total (`SosEvents.dropVanishedMobs`), para a emboscada não ficar presa.

---

## 3. Onde mudar cada coisa

| Quero mudar... | Onde |
|---|---|
| Versão do Minecraft ou do NeoForge | `gradle.properties` (as duas precisam combinar; veja https://projects.neoforged.net/neoforged/neoforge) |
| Pacote Java (hoje provisório `dev.imstillhere`) | `mod_group_id` no `gradle.properties`, as pastas em `src/main/java/`, o `package` de cada arquivo e o `package` no `im_still_here.mixins.json` |
| Id do mod | `mod_id` no `gradle.properties` **e** `ImStillHere.MOD_ID` |
| Nome, descrição e licença do mod | `gradle.properties` (nome, licença) e `templates/META-INF/neoforge.mods.toml` (descrição) |
| Nomes e pastas dos clientes de teste | bloco `runs` do `build.gradle` |
| Quantos chunks o JNPC mantém carregados | `JnpcRecord.JNPC_VIEW_DISTANCE` (mínimo 2) |
| Quanto esperar o jogador real sair antes de desistir | `JnpcManager.MAX_WAIT_TICKS_FOR_LOGOUT` |
| **Qualquer número das regras** (alcances, vida, cooldown, raio, velocidade da viagem, fuga) | `config/im_still_here-server.toml` (comentado), ou no jogo: `/ish <área> <chave> <valor>`. Os padrões e faixas ficam em `ImStillHereConfig` |
| Custo de fome por atividade e o "sem comida" | config `hunger.work_cost`, `walk_cost`, `hunt_wait_cost`, `starving_level`, `starving_patrol_time`, `starving_idle_time` |
| Comidas que o JNPC nunca come | datapack: tag `item/jnpc_inedible.json` (desde o fechamento da Fase 6, com a batata venenosa) |
| Teto de eventos por sessão e as reservas | config `events.max_per_session` (3); a reserva de vaga em `EventRules.reservedSlots` e `event/EventSlots.java` |
| Texto do Diário para os baús temporários | datapack: chave `deposits.temporary` no `jnpc_journal` (lacuna `{items}`) |
| Mobs que o livro avisa que não podem ser caçados no momento | datapack: tag `entity_type/jnpc_hunt_unavailable.json` |
| Raio de minerar/coletar/caçar, blocos de acesso, ferramenta mínima, espaços da bolsa | config `gather.default_radius`, `max_radius`, `access_blocks`, `min_tool_durability`, `bag_slots` |
| Apelidos de minerar/coletar | datapack: `data/<namespace>/jnpc_targets/*.json` |
| O que acontece se o login do dono não termina | `JnpcManager.processInterruptedLogins` |
| Modo agressivo (alcance, jogadores, aviso, chance mínima, lutas longe) | config `follow.aggressive_range`, `combat.aggressive_*`, `combat.player_min_win_chance`, `risk.aggressive_encounter_multiplier`; mobs poupados: tag `entity_type/jnpc_aggressive_ignored.json`; falas `aggressive_warning` |
| Mobs em que flecha não funciona | datapack: tag `entity_type/jnpc_ranged_immune.json` |
| Quando o golpe em área da espada é desligado | `CombatEvents.onSweepAttack` |
| Seguir defensivo (o que ele não ataca) | `JnpcCombat.acquireFollowTarget`; a palavra do livro em `TaskParser.parseFollow` |
| Companheiros do seguir (quantos golpes perdoar, tempo próximo, vida crítica) | config `follow`: `companion_*`, `stranger_warn_seconds`, `step_back_seconds`, `critical_hearts`; as falas do aviso em `jnpc_messages` (`follow_warning`) |
| Vinhas cortadas com tesoura | datapack: tag `block/jnpc_shear_vines.json`; alcance em `GatherBehavior.VINE_SIDE_RANGE` |
| O que pode ser bloco de acesso / o que a mão quebra | datapack: tags `block/jnpc_diggable.json` e `block/jnpc_hand_breakable.json` |
| Raio do baú de sobra | config `gather.overflow_chest_radius` |
| Golpe que mataria (hoje: morte do JNPC) | `CombatEvents.onLivingDamagePre` e `JnpcDeath` |
| Quando o JNPC vira "só dados" e quanto ele rende longe | config `far.vanish_delay`, `work_time_multiplier`, `walk_seconds_per_block`, `hunt_interval_multiplier`, `blocks_per_tick`, `trees_per_tick`, `big_tree_blocks`, `big_tree_blocks_per_tick`, `travel_safe_minutes` |
| Lutas longe, terras desconhecidas e punição da morte | config `risk.encounters_per_hour`, `damage_variation`, `unknown_danger_min`, `unknown_danger_max`, `unknown_reward_multiplier`, `death_bag_loss_min`, `death_bag_loss_max`, `death_wear_min`, `death_wear_max`, `death_keep_xp_factor`, `grave_mods` |
| Desgaste a mais dos itens do JNPC (anti-farm) | config `balance.extra_wear` (0.15 = 15%; 0 = desgaste normal) |
| Velocidade de trabalho do JNPC comparada a um jogador | config `balance.efficiency` (0.7 = 70%) |
| Rendimento decrescente (a cada quantas horas, quanto a mais, piso) | config `balance.fatigue_step_hours` (3), `balance.fatigue_per_step` (0.15), `balance.min_performance` (0.4) |
| Combate do JNPC (autodefesa, desistir, creeper, arco, escudo, invasores, espera depois da barra de ataque cheia, espera entre flechas, rebater bola de fogo, chance mínima contra o homem do Fim, pernas do homem do Fim, tiro em parábola, ghast e blaze de longe) | config `combat.*` (Fase 5, etapa 7; `melee_extra_delay_seconds`, `ranged_shot_cooldown_seconds`, `fireball_deflect_chance`, `enderman_min_win_chance`, `enderman_leg_aim_chance`, `long_shot_max_distance` e `long_sight_distance` em 2026-12-08); datapack `jnpc_ranged_priority`, `jnpc_long_sight_targets`, `jnpc_avoid_gaze` |
| Fuga (distância, perseguido, correr + pular, espera depois da fuga, beira alta) | config `raids.flee_distance`, `raids.chased_flee_distance`, `raids.after_flee_wait_seconds`, `raids.after_flee_max_wait_seconds`, `raids.edge_drop_blocks` (2026-12-08), `raids.edge_threat_distance`, `raids.edge_jump_min_hearts`, `raids.sprint_jump_health`, `raids.cornered_detour_seconds` (2026-12-29); datapack `jnpc_flee_from`, `jnpc_sprint_jump_from` |
| Jogador atacando o JNPC (lutar ou fugir) e mobs atacados correndo (cocatriz) | config `combat.player_min_win_chance`, `combat.player_flee_seconds`, `combat.rush_distance` (2026-12-08); datapack `jnpc_rush_targets` |
| Regras da caça (fugas, recusas, fim da tarefa, altura, intervalo mínimo longe) | config `hunt.*` (Fase 5, etapa 7) |
| Pausas da patrulha, procura de plantações, raios mínimos do livro | config `patrol.pause_min_seconds`, `pause_max_seconds`, `harvest_scan_seconds`, `harvest_retry_minutes`, `patrol.min_radius`, `gather.min_radius` |
| Escada caracol, torres, folhas do replantio, depósito, avisos guardados | config `gather.max_pillars`, `max_spiral_attempts`, `spiral_min_height`, `spiral_branch_radius`, `leaf_max_height`, `leaf_spread`, `leaves_max_seconds`, `max_pending_replants`, `deposit_timeout_seconds`, `max_notices` |
| Fuga dos pillagers e "encurralado"; poções; distâncias do seguir | config `raids.flee_step`, `cornered_*`; `potions.throw_max_distance`, `low_air_fraction`; `follow.keep_distance`, `sprint_distance` |
| Terras desconhecidas e raio do perigo | config `risk.unknown_day_factor`, `unknown_easy_factor`, `unknown_hard_factor`, `danger_radius` |
| Horas de sessão até o JNPC ir embora de vez | config `balance.inactivity_hours` (24; 0 = nunca) |
| Máximo de JNPCs ao mesmo tempo (o resto espera na fila) | config `balance.max_jnpcs` (5) |
| Monstros que não contam no perigo / com regras próprias / das terras desconhecidas | datapack: tags de entidade `jnpc_risk_ignored`, `jnpc_risk_own_rules`, `jnpc_unknown_lands_mobs` |
| Elites e invasores do Apotheosis nas lutas longe | config `risk.apotheosis_mobs` e `risk.apotheosis_chance_multiplier`; os números vêm dos dados do próprio Apotheosis |
| Áreas de dragão, o dragão de cada área e o que ele deixa | datapack: tag de estrutura `jnpc_dragon_areas` e pasta `jnpc_dragons`; config `risk.dragon_encounters_per_hour` |
| Expedição: tempo no lugar, dificuldade por lugar, recompensa, cooldown dos baús, terras desconhecidas | config área `expedition` (`work_minutes`, `place_difficulty`, `danger_reward_bonus`, `loot_cooldown_hours`, `unknown_difficulty_multiplier`, `unknown_reward_multiplier`, `catalog_max_places`...); datapack: tags `jnpc_expedition_blocks` e `jnpc_expedition_ignored` |
| Blocos recusados como Baú de Expedição (fornalhas, funil, baús do Lootr) | datapack: tag de bloco `jnpc_chest_refused` |
| Quantos lugares o perigo olha e o tamanho da área | constantes no topo de `DangerScanner` (`SPOTS`...) |
| Distância mínima e máxima do tiro de arco ao vivo | `JnpcCombat.RANGED_MIN_DISTANCE` (5) e `RANGED_MAX_DISTANCE` (20) |
| Tempo de aproximação de graça na luta de arco longe | `FarCombat.RANGED_APPROACH_TICKS` (40 = 2 s) |
| Margem do encontro no meio da viagem e busca do chão seguro | `FarSimulation.MEET_MARGIN`, `SAFE_GROUND_RADIUS`, `SAFE_GROUND_VERTICAL` |
| Quem o JNPC pode atacar | `CombatTargets` |
| De quem o JNPC foge | datapack: `data/im_still_here/tags/entity_type/jnpc_flee_from.json` |
| Poções que o JNPC nunca joga | datapack: `data/im_still_here/tags/potion/jnpc_blocked.json` |
| Blocos recusados como Baú de Expedição | datapack: `data/im_still_here/tags/block/jnpc_chest_refused.json` |
| Distância máxima até o Baú de Expedição | config `gather.chest_max_distance` (padrão 64) |
| Animais caçáveis | datapack: tag de entidade `jnpc_huntable` |
| Apelidos de animais da tarefa "caçar" | datapack: `data/<namespace>/jnpc_hunt_targets/*.json` |
| Raio do teste de cercado e da contagem de adultos (padrão 16) | config `patrol.pen_radius` |
| Adultos que sempre ficam de cada espécie (padrão 2) | config `patrol.min_adults` |
| Intervalo entre uma caça e a próxima (padrão 2 min) | config `patrol.hunt_interval` |
| Plantas extras (última prioridade) | datapack: tags `jnpc_extra_plants` e `jnpc_pickable_plants` |
| Plantas que a patrulha colhe | datapack: tags `jnpc_crops`, `jnpc_tall_plants`, `jnpc_stem_fruits` (e `jnpc_food_plants` para a prioridade com fome) |
| Ferramenta das folhas não pedidas (hoje: enxada sem Toque Suave, senão a mão) | `BlockBreaker.isFoliageTool` |
| Tempo só patrulhando com a bolsa cheia sem baú (padrão 15 min) | config `patrol.full_bag_patrol_time` |
| Pedido de Socorro: chances, distâncias, quantidade de monstros, bônus, cooldowns, ritmo dos avisos, XP da recompensa | config, área `events` (`/ish events <chave> [valor]`; lista no `PROXIMOS_PASSOS.md`, evento 1) |
| Comemoração do socorro, foguetes e chance de dia | config, área `events`: `sos_celebrate_seconds`, `sos_celebrate_wait_seconds`, `sos_celebrate_min_rockets`, `sos_celebrate_max_rockets`, `rocket_interval_seconds` (também no Retorno triunfal), `sos_day_chance_multiplier` |
| Monstros da emboscada e capacetes de dia | datapack: tags `entity_type/jnpc_ambush_mobs.json` e `item/jnpc_ambush_helmets.json` |
| Recompensa do ajudante | datapack: loot table `loot_table/events/sos_reward.json` |
| Acampamento: chance por noite, cooldown, ligar/desligar | config `events.camp_chance` (0.2), `events.camp_cooldown_hours` (6), `events.camp_enabled` |
| Acampamento: lutas e cura durante ele | config `events.camp_fight_multiplier` (0.25), `events.camp_heal_cost_factor` (0.5), `events.camp_heal_interval_ticks` (40) |
| Acampamento: o que a noite é | `CampEvent.NIGHT_START` e `NIGHT_END` (13 000 a 23 000, os mesmos do `FarCombat`) |
| Tempestade: chance, duração máxima, cooldown, lutas, ligar/desligar | config `events.mishap_storm_chance` (0.3), `events.mishap_storm_max_minutes` (13), `events.mishap_storm_cooldown_hours` (4), `events.mishap_storm_fight_multiplier` (0.5), `events.mishap_storm_enabled` |
| Tempestade: lugares subterrâneos sem ela | datapack: tag de estrutura `jnpc_storm_sheltered` |
| Achado de exploração: chance por hora, cooldown, raio, ligar/desligar | config `events.exploration_find_chance` (0.06), `events.exploration_find_cooldown_hours` (6), `events.exploration_find_radius` (128), `events.exploration_find_enabled` |
| Achado de exploração: textos do Diário | datapack: `jnpc_journal`, chaves `event.exploration_find.found` e `.found.one` |
| Escavação: chance por hora, cooldown, raio, máximo de blocos, ligar/desligar | config `events.excavation_chance` (0.10), `events.excavation_cooldown_hours` (6), `events.excavation_radius` (128), `events.excavation_max_blocks` (3), `events.excavation_enabled` |
| Escavação: quais itens contam como pincel | datapack: tag de item `im_still_here:jnpc_brushes` |
| Escavação: textos do Diário | datapack: `jnpc_journal`, chaves `event.excavation.found` e `.found.one` (lacunas `{place}`, `{blocks}`, `{items}`) |
| Ajuda do golem: chance por luta, cooldown, raio da vila, quanto do dano fica, ligar/desligar | config `events.golem_help_chance` (0.10), `events.golem_help_cooldown_hours` (4), `events.golem_help_radius` (96), `events.golem_help_damage_multiplier` (0.5), `events.golem_help_enabled` |
| Ajuda do golem: quais estruturas são vila | datapack: tag de estrutura `im_still_here:jnpc_golem_villages` |
| Ajuda do golem: textos do Diário | datapack: `jnpc_journal`, chaves `event.golem_help.helped`, `.base` e as versões `_full` (lacunas `{place}`, `{mob}`, `{hearts}`) |
| Retorno triunfal: chance, cooldown, itens da expedição, pilhas da bolsa, foguetes, duração, testemunha, raio dos aldeões, ligar/desligar | config `events.triumphant_return_chance` (0.5), `_cooldown_hours` (2), `_min_items` (32), `_min_stacks` (4), `_max_rockets` (6), `_pause_seconds` (4), `_witness_distance` (64), `_villager_radius` (16), `_enabled` |
| Saudação: chance, raio, cooldowns, limite, duração, agachos, quem ouve a fala, encarada, cumprimento do jogador, ligar/desligar | config `events.greeting_reply_wait_seconds` (10, espera da resposta atrasada), `events.greeting_chance` (0.4), `_distance` (8), `_player_cooldown_minutes` (20), `_any_jnpc_cooldown_minutes` (1), `_max_per_session` (10), `_pause_seconds` (3), `_min_crouches` (2), `_max_crouches` (6), `_hear_distance` (16), `_stare_seconds` (5), `_stare_cooldown_minutes` (1), `_reply_crouches` (3), `_reply_window_seconds` (2), `_enabled` |
| Saudação: falas e textos do Diário | datapack: `jnpc_messages`, motivos `greeting`, `greeting_again` e `greeting_reply` (lacuna `{player}`); `jnpc_journal`, chaves `event.greeting.greeting`, `.reply`, `.again` (com `.one`; lacunas `{player}`, `{count}`) e `older.greeting` |
| Retorno triunfal: quais mobs comemoram junto | datapack: tag de entidade `im_still_here:jnpc_celebrating_villagers` |
| Retorno triunfal: falas e textos do Diário | datapack: `jnpc_messages`, motivos `triumphant_return_expedition`, `_stacks` e `triumphant_return` (lacunas `{place}`, `{count}`); `jnpc_journal`, chaves `event.triumphant_return.*` (lacunas `{place}`, `{item}`, `{count}`, `{witnesses}`, `{rockets}`, `{villagers}`) |
| De quanto em quanto tempo a contagem dos blocos suspeitos é refeita ao pisar no lugar | config `expedition.photo_refresh_minutes` (30) |
| Se perder: chance, terras desconhecidas, tempo a mais, cooldown, ligar/desligar | config `events.mishap_lost_chance` (0.05), `events.mishap_lost_unknown_multiplier` (3), `events.mishap_lost_extra_min`/`_max` (0.25/0.75), `events.mishap_lost_min_minutes`/`_max_minutes` (2/30), `events.mishap_lost_cooldown_hours` (4), `events.mishap_lost_enabled` |
| Mapa do tesouro: chance, cooldown, ligar/desligar | config `events.treasure_map_chance` (0.15), `events.treasure_map_cooldown_hours` (6), `events.treasure_map_enabled` |
| Mapa do tesouro: raio da busca, destino do X | datapack: loot table `loot_table/events/treasure_map.json` (`search_radius`, `destination`) |
| Mapa do tesouro: onde pode acontecer | datapack: tag de estrutura `jnpc_treasure_map_places` |
| Mapa do tesouro: quantos tesouros e lugares a memória guarda | `TreasureMapMemory.MAX_MAPPED` e `MAX_PLACES` (50) |
| Textos do Diário de Expedição | datapack: `data/<namespace>/jnpc_journal/*.json` (chaves e lacunas no `default.json` do mod; `<chave>.one` para o número 1) |
| Quantas sessões o Diário guarda e a sessão mínima | config: `events.journal_sessions` (padrão 5), `events.journal_min_minutes` (padrão 1) |
| Linhas por página e largura da letra do Diário | `journal/JournalBook.java`: `PAGE_LINES`, `LINE_WIDTH`, `charWidth` |
| Textos do Pedido de Socorro (sussurro, direções, agradecimento, recompensa) | datapack: `jnpc_messages`, motivos `sos_whisper`, `sos_directions`, `sos_thanks`, `sos_reward` |
| Falas do JNPC (saída por fome, saída com a bolsa cheia, desistência do seguir, saída depois de 24 h) | datapack: `data/<namespace>/jnpc_messages/*.json` (`{nick}` = o nome; `"replace": true` troca as anteriores) |
| Quantos baús temporários por jogador (padrão 3; 0 = nunca) | config `gather.max_temporary_chests` |
| Altura máxima da torre de blocos (padrão 8; 0 = nunca) | config `gather.max_pillar_height` |
| Altura máxima da torre para troncos, reserva da escada caracol (padrão 24; 0 = nunca) | config `gather.max_tree_pillar_height` |
| Mudas que nunca são plantadas em 2x2 | datapack: tag `item/jnpc_no_square_replant.json` |
| Solo onde a árvore nasce e a muda é plantada | datapack: tag `block/jnpc_tree_soil.json` |
| Blocos que a torre pode usar | datapack: tag `item/jnpc_pillar_blocks.json` |
| Cintos de ferramentas que o JNPC usa | datapack: tag `item/jnpc_tool_containers.json` |
| Quantas torres por tarefa | `GatherBehavior.MAX_PILLARS` |
| Custo de fome esperando o intervalo da caça (padrão 8 min por ponto) | config `hunger.hunt_wait_cost` |
| Fugas até um animal ser ignorado (3) | `HuntWork.MAX_ESCAPES` |
| Altura e largura das folhas procuradas para mudas | config `gather.leaf_max_height` e `gather.leaf_spread` (a busca vai também até o tronco cortado mais alto + `leaf_spread`) |
| Folha alta demais para o chão (vai direto para a torre) | `TreeReplantBehavior.GROUND_LEAF_HEIGHT` (5) |
| Folga do cubo de trabalho em volta de uma árvore | `GatherBehavior.TREE_AREA_MARGIN` (2) |
| Folhas de mods sem `persistent` (propriedade `natural`) | `GatherBehavior.isNaturalLeaves` (`NATURAL_PROPERTY`) |
| Frequência e tamanho da busca de plantas | constantes no topo de `HarvestWork` (`SCAN_INTERVAL_TICKS`, `SCAN_BLOCKS_PER_TICK`...) |
| Quantos avisos guardar para o jogador | `OwnerNotices.MAX_NOTICES` (10, decidido no `DESIGN.md`) |
| Ingredientes do livro To Do List | `data/im_still_here/recipe/to_do_list.json` e a tag `item/animal_meat.json` |
| Palavras do livro (patrulhar, seguir, minerar, coletar, caçar...) | `TaskParser` |
| Ordem do que o JNPC faz a cada tick | `JnpcBrain.tick` |
| Tempos fixos menores (pausa da patrulha, distância do creeper, mira) | constantes no topo de cada classe de `ai/`, cada uma com comentário |
| Permissão dos comandos | `Commands.LEVEL_GAMEMASTERS` em `ImStillHereCommand.register` |
| Textos dos comandos | `ImStillHereCommand` e `ConfigCommand` |
| JNPC no TAB, no limite ou nas mensagens de entrada e saída | apagar o mixin correspondente do `im_still_here.mixins.json` |
| Exigir ou não o mod no cliente | `ModNetwork` (um pacote `optional()` deixaria entrar sem o mod) |
| Versão do protocolo de rede do mod | `ModNetwork.PROTOCOL_VERSION` |

---

## 4. Como testar

1. **Build:** `./gradlew build` (o `.jar` fica em `build/libs/im_still_here-<versão>.jar`).
2. **Servidor:** `./gradlew runServer`. Na primeira vez, aceite a EULA em `run-1.21.1/eula.txt`; para contas sem login, `online-mode=false` em `run-1.21.1/server.properties`.
3. **Clientes:** `./gradlew runClientAlice` e `./gradlew runClientBob` entram sozinhos em `localhost` com esses nomes. `./gradlew runClient` abre um cliente comum, no menu. `./gradlew runClientWatcher` (Fase 5) entra como "Watcher" só para assistir: no console, `gamerule spectators_generate_chunks false` e `gamemode spectator Watcher` (assim ele não carrega chunks nem conta como "perto"). Não feche a janela do Watcher com o servidor ligado: ele viraria um JNPC (remova com `/ish clear Watcher`).
4. **Skins:** no modo offline não há skin própria; o jogo escolhe uma skin padrão pelo UUID. Como o JNPC tem o mesmo UUID, a skin padrão bate.

### Teste automático (console por arquivo)

O servidor lê comandos de um arquivo, e derrubar o processo do cliente simula o logout:

```
tail -f run-1.21.1/console-in.txt | ./gradlew runServer      # num terminal (Git Bash)
echo "ish list" >> run-1.21.1/console-in.txt           # manda um comando ao servidor
```

Comandos de teste do mod: `/ish debug walk <jogador> <x y z>` (anda até um bloco) e `/ish debug restart <jogador>` (relê o livro e recomeça da primeira linha, sem relogar o jogador). `/ish debug huntcheck <jogador>` lista os animais perto do JNPC e diz se cada um pode ser caçado ou por que não (não caça nada).

Comandos de teste da Fase 4:
- `/ish debug risk <jogador>`: mostra o perigo da área (calculado agora, ou o gravado na ficha se o JNPC está longe).
- `/ish debug combat <jogador> <minutos> [unknown]`: simula as lutas de N minutos com o JNPC no mundo, sem aplicar nada (com `unknown`, como terras desconhecidas). No fim, mostra os números de UMA luta contra cada monstro (golpes, dano tomado, desgaste), que não dependem do sorteio: troque um equipamento e rode de novo para comparar.
- `/ish debug farclock <jogador> <minutos>`: adianta o relógio de um JNPC longe (como se tivesse passado esse tempo).

**Armadilhas de teste:** com o relógio do mundo parado (`gamerule advance_time false`), o perigo só noturno nunca gera lutas; mob com `NoAI` não cai (flutua onde nasceu).

### Roteiro da Fase 4 (critérios de aceite)

1. **Fronteira:** Bob longe do JNPC da Alice → depois de `far.vanish_delay` s ele sai do mundo ("now data only"); Bob volta → ele reaparece onde estava e `ish list` mostra a tarefa.
2. **Relógio:** `debug farclock Alice 60` com o JNPC longe e o Bob voltando → a comida comida sai do inventário, na ordem certa.
3. **Perigo e lutas:** `debug risk Alice` e `debug combat Alice 120` → monstros, chances, lutas e dano; à noite, a sessão longe aplica desgaste, drops e XP na bolsa.
4. **Morte:** `debug combat` ou uma sessão longe longa sem armadura → "died ... a bolsa perdeu N%"; a Alice entra na base, com o aviso.
5. **Rendimento:** "minerar carvão 8" longe por 30 min → blocos "minerados" viram carvão na bolsa; com a bolsa pequena, idas ao Baú de Expedição.
6. **Viagem:** base longe → viagem com fome; o Bob no caminho → o JNPC aparece no chão perto dele e termina a pé.
7. **Arco:** husk a 11 blocos → o JNPC atira; alguém na linha de tiro → não atira; sem flechas → espada.

### Roteiro da Fase 2 (critérios de aceite)

1. **Livro:** Bob entra pela primeira vez → recebe o To Do List (uma vez só, mesmo morrendo). Escreve `patrulhar 8 ativo` e `seguir Alice` → o chat mostra o resumo; uma linha errada aparece em vermelho.
2. **Patrulha:** com o livro do Bob, Bob sai → o JNPC anda dentro do raio em volta da cama; `/ish list` mostra "patrulhando (raio 8, ativo)".
3. **Seguir:** livro com `seguir Alice`, Alice online e perto → o JNPC anda atrás dela; ela entra num portal do Nether → ele atravessa o mesmo portal.
4. **Desistência:** Alice vai para o End → "Não posso ir para lá."; Alice usa `/tp` longe → "Estou voltando para casa."; o JNPC volta a pé (perto) ou some e reaparece na base (longe).
5. **Viagem:** `/ish list` mostra "viajando para casa (chega em N s)"; reinício no meio da viagem → chega no horário; o jogador entra durante a viagem → aparece na base.
6. **Chão e conquistas:** itens, XP e flechas jogados no pé do JNPC ficam no chão; uma conquista dada ao JNPC não é gravada.
7. **Combate:** zumbi dentro do raio da patrulha ativa → o JNPC pega a melhor espada e o mata; `damage <jnpc> 100` → o golpe é anulado e ele viaja para casa; vida abaixo de 30% → "recuando de ..."; creeper → flechas de longe (com arco) ou fuga.
8. **Poções:** alvo seguido com pouca vida, pegando fogo ou no começo de uma luta → poção certa jogada nele; poção de veneno nunca é jogada.
9. **Pillagers:** pillager à vista → "fugindo de Pillager"; preso numa caixa com ele → "cornered" no log e luta.
10. **Mau Presságio:** JNPC com o efeito anda até uma vila → para na borda, mantém o efeito e não começa raid.
11. **Config:** `/ish follow defend_range 20` muda e grava o arquivo; valor fora da faixa é recusado.

### Roteiro da Fase 1 (critérios de aceite)

1. **Logout:** Alice entra, recebe itens e XP (`/give`, `/xp`), fecha o jogo → o log mostra "JNPC created for Alice" e `/data get entity Alice Inventory` mostra os mesmos itens.
2. **Login:** Alice entra de novo → log "JNPC of Alice removed (You logged in from another location)" e "state restored"; inventário, XP e posição iguais.
3. **Reinício:** com o JNPC ativo, `stop` e `runServer` → "JNPC ... saved for server shutdown" e depois "Restoring 1 JNPC(s)".
4. **Crash:** mate o processo do servidor com o JNPC ativo e ligue de novo → o JNPC volta.
5. **Comandos:** `/ish list` mostra os JNPCs; `/ish clear Bob` remove o do Bob.
6. **Limite:** com `max-players=1` e um JNPC ativo, um jogador real ainda entra.
7. **Mensagens:** o JNPC não gera "joined/left the game".
8. **Visual (manual):** skin e equipamento visíveis para o Bob; o JNPC fora do TAB; dois JNPCs; entra e sai rápido.

---

## 5. Mini glossário

| Termo | O que é |
|---|---|
| **NeoForge** | Carregador de mods (loader) usado pelo modpack All The Mods: lê os mods e os injeta no Minecraft. |
| **MDK** | "Mod Development Kit": o projeto-modelo oficial do NeoForge, de onde este projeto partiu. |
| **ModDevGradle** | Plugin do Gradle que baixa o Minecraft, aplica os patches do NeoForge, gera os fontes do jogo e cria as tarefas `run...`. |
| **Nomes oficiais da Mojang** | O NeoForge usa os nomes legíveis das classes (`ServerPlayer`, não `class_3222`), inclusive na 1.21.1. O Parchment acrescenta nomes legíveis aos parâmetros dos métodos. |
| **Classe `@Mod`** | A classe de entrada do mod (`ImStillHere`). O NeoForge cria um objeto dela ao carregar o jogo. |
| **Evento / event bus** | Um evento é um aviso de que algo aconteceu (jogador saiu, tick, servidor ligou). O event bus é o "quadro de avisos": o mod se inscreve com `addListener`. O `NeoForge.EVENT_BUS` traz os eventos do jogo; o bus do mod, os do carregamento (registros). |
| **Tick** | Uma "batida" do servidor; são 20 por segundo. |
| **Thread principal** | A linha de execução que roda os ticks. Mexer no mundo fora dela causa erros. A rede usa outras threads. |
| **Mixin** | Código enxertado dentro de um método do Minecraft. Mais poderoso e mais frágil que um evento; só usado quando não há evento. |
| **@WrapOperation / @WrapWithCondition** | Injetores da biblioteca MixinExtras (já vem com o NeoForge): embrulham uma chamada do jogo para mudar o resultado ou cancelá-la. |
| **Access transformer (AT)** | Arquivo que pede ao NeoForge para tornar público um campo ou método privado do jogo. Mais simples que um mixin quando só é preciso ler um valor. |
| **Jogador falso** | Um `ServerPlayer` sem pessoa conectada. Para o jogo e para outros mods, é um jogador comum. (O `FakePlayer` do NeoForge é outra coisa: um jogador invisível para máquinas de mods.) |
| **ServerPlayer** | A classe do jogo que representa um jogador no servidor. |
| **Connection** | A "linha" de rede entre servidor e cliente. O JNPC usa uma falsa (`JnpcConnection`). |
| **EmbeddedChannel** | Canal de rede "de mentira" da biblioteca Netty, feito para testes; existe só na memória. |
| **Pacote / payload** | Mensagem enviada pela rede. "Payload" é um pacote de mod, registrado no `RegisterPayloadHandlersEvent`. |
| **Negociação de rede** | Na conexão, servidor e cliente comparam os pacotes de mod que conhecem; faltando um obrigatório, a conexão é recusada. |
| **GameProfile** | Perfil do jogador: UUID, nome e "properties", onde fica a skin assinada pela Mojang. |
| **UUID** | Identificador único e permanente de uma conta (o nome pode mudar; o UUID não). |
| **NBT** | Formato binário dos arquivos salvos do Minecraft (uma árvore de nomes e valores). |
| **`.dat` do jogador** | `world/playerdata/<uuid>.dat`: todo o estado do jogador, em NBT. |
| **SavedData** | Dados de um mod salvos junto com o mundo. Na 1.21.1 fica no armazenamento da dimensão principal (`server.overworld().getDataStorage()`), em `world/data/im_still_here_<nome>.dat` (ex.: `im_still_here_jnpcs.dat`); na 26.1.2 o servidor tinha um armazenamento próprio. |
| **Codec** | "Receita" que converte um objeto Java em NBT (ou JSON) e de volta. |
| **Brigadier** | Biblioteca de comandos do Minecraft (árvore de `literal` e `argument`). |
| **OP / nível de permissão** | Operador do servidor. Os comandos do mod exigem o nível padrão de OP. |
| **Config do NeoForge (`ModConfigSpec`)** | Arquivo `.toml` comentado que o NeoForge cria e relê sozinho quando é editado. "SERVER" = vale para o servidor; uma cópia em `world/serverconfig/` vale só para aquele mundo. |
| **Attachment** | Dado extra que um mod "pendura" numa entidade (aqui, no jogador) e que é salvo junto com ela. |
| **Capability** | "Serviço" que um bloco, entidade ou item oferece a outros mods por um nome comum. `Capabilities.Item.BLOCK` é o inventário de itens de um bloco: baús de qualquer mod respondem do mesmo jeito. |
| **Transação** | Grupo de mudanças num inventário que só valem no `commit()`; sem ele, tudo é desfeito (tudo ou nada). Evita duplicar ou perder itens. |
| **Tag** | Lista com nome, definida em arquivos de dados (datapack): `#minecraft:illager` junta todos os illagers. Usar tags em vez de IDs fixos deixa o host e outros mods mudarem as listas. |
| **Datapack** | Pasta de arquivos de dados (receitas, tags, loot tables) que o host pode trocar sem mexer no código. |
| **Componente de dados** | Informação guardada num item (nome, jogador, efeitos de poção...). Ex.: `custom_data`, `potion_contents`, `blocks_attacks` (escudo). |
| **Atributo** | Número de uma entidade (dano, velocidade de ataque, vida máxima). Itens trazem modificadores que mudam esses números na mão. |
| **Pathfinding (caminho)** | Cálculo da rota de um ponto a outro. O JNPC usa o de um zumbi "fantasma", que nunca entra no mundo. |
| **Simulação preguiçosa** | Em vez de rodar o JNPC longe dos jogadores, o mod calcula o resultado pelo tempo passado (Fase 4: `FarSimulation`, `FarClock`). |
| **"Só dados" / sessão longe** | O JNPC fora do mundo, existindo só na ficha. A sessão começa quando ele sai (ou na partida de uma viagem) e termina quando o tempo é aplicado. |
| **Ticket (de chunk)** | "Pedido" que mantém um chunk carregado. Todo jogador no mundo, o JNPC também, ganha um; por isso o JNPC sai do mundo quando ninguém está perto. |
| **Distância de simulação** | Até quantos chunks em volta de um jogador o mundo "roda" (mobs, plantas). É a régua de "perto" da Fase 4. |
| **Valor esperado** | A média do que aconteceria se a mesma coisa se repetisse muitas vezes. Longe, o mod usa médias e sorteios em vez de rodar o mundo. |
| **Semente (do sorteio)** | Número que fixa a sequência de um sorteio: a mesma semente dá sempre os mesmos resultados. |
| **Terras desconhecidas** | Área cujo perigo não pôde ser olhado: o perigo é sorteado pela dificuldade, e as recompensas contam em dobro. |
| **MapCodec** | Variante do codec que grava os campos soltos dentro de outro objeto (usado pelo `TravelInfo` para não passar do limite de 16 campos da ficha). |
| **Mau Presságio / Presságio de Raid** | Efeitos do jogo: com Mau Presságio, entrar numa vila troca o efeito pelo Presságio de Raid, que começa uma raid. |
| **Vila (para o jogo)** | Área perto de pontos ocupados por aldeões (camas, sinos, locais de trabalho). Teste: `ServerLevel.isVillage`. |
| **Heightmap** | Para cada coluna do mundo, a altura do bloco mais alto de cada tipo (usado para achar o chão). |
| **Exaustão** | O "cansaço" do jogo: cada 4,0 de exaustão gasta 1 de saturação ou, sem ela, 1 de fome. O mod cobra a fome do JNPC em exaustão. |
| **Loot table** | Tabela do jogo (arquivo de dados) que decide o que um bloco ou mob solta, levando em conta a ferramenta (Fortuna, Toque Suave). |
| **Torre de blocos (pillar)** | Truque de jogador: pular e colocar um bloco embaixo de si, várias vezes, para subir. O JNPC usa para alcançar troncos e folhas altos e desmonta depois. |
| **Reload listener** | "Leitor" de arquivos de dados que o jogo chama ao abrir o mundo e no `/reload` (os apelidos usam um). |
| **Aparição** | Cada vez que o JNPC entra no mundo como entidade (no logout, na volta do estado de dados ou depois de um reinício). Cada aparição tem um `JnpcBrain` novo, com a memória da Saudação vazia. |
| **Bandeira de cumprimento** | Regra da Saudação (evento 10): por jogador, "abaixada" quando o JNPC aparece; levanta depois de um cumprimento ou de uma resposta e só abaixa na próxima aparição. É a lista `Greeting.Memory.greeted`. |
| **Reserva de vaga (teto de eventos)** | Vaga do teto de eventos por sessão guardada para um evento que a previsão da saída para longe calculou (acampamento, Ajuda do golem), mas que só é contado na volta. Os eventos que nascem no meio da sessão longe (tempestade, Pedido de Socorro) contam as reservas. |
| **`TODO(faseN)`** | Marcação no código de algo que será feito na fase N. |
