# I Still Here — histórico de problemas e soluções

Registro, para estudo, dos problemas encontrados desde a Fase 1, com a causa e a solução aplicada. Cada entrada segue o formato:

- **Problema:** o que deu errado ou o que travava o caminho.
- **Causa:** por que acontecia.
- **Solução:** o que foi feito.
- **Lição:** o que levar para os próximos mods ou fases.

Onde ver mais: `PROXIMOS_PASSOS.md` (achados de cada etapa), `GUIA_DO_CODIGO.md` (onde está cada coisa no código) e o próprio código (comentários em português).

Este arquivo é atualizado a cada etapa. Entradas novas entram no fim da fase em andamento.

---

## 0. O começo: versão e loader errados

**Problema:** as Fases 1 a 3 foram feitas em **Fabric** na **Minecraft 1.21.11**, mas o modpack alvo (All The Mods) roda em **NeoForge** na **26.1.2**. O erro só foi descoberto depois.
**Causa:** a versão e o loader não foram conferidos com o modpack antes de começar.
**Solução:** o código Fabric ficou guardado na tag `v0.3.0-mc1.21.11`, como referência de lógica. O mod foi reconstruído em NeoForge 26.1.2, fase por fase, com os mesmos critérios de aceite. O Sinytra Connector (ponte Fabric → NeoForge) foi descartado: o mod mexe a fundo no jogador, na conexão e no salvamento.
**Lição:** antes da primeira linha de código, confira a versão exata do jogo e o loader **do modpack alvo** e fixe os dois no `CLAUDE.md`. Uma API de mod não roda em outro loader.

## 0.1 A segunda troca de versão: da 26.1.2 para a 1.21.1 (2026-12-13)

**Problema:** com as Fases 1 a 6 prontas, a Minecraft 26.1.2 (e o ATM da 26.x) se mostrou instável em vários computadores e com vários mods.
**Causa:** a 26.1.2 é uma versão nova; boa parte dos mods e dos modpacks ainda está se ajustando a ela. O ATM 10 (Minecraft 1.21.1, NeoForge) é o modpack maduro, com mais mods e mais jogadores.
**Solução:** a versão da 26.1.2 ficou guardada na tag `v0.6.0-mc26.1.2`, e o mod é portado para a 1.21.1 no branch `neoforge-1.21.1`, antes da Fase 7 (o código de cliente é o que mais muda entre as versões). Plano em `PLANO_PORT_1.21.1.md`.
**Lição:** escolha a versão pelo que os jogadores usam hoje, não pela mais nova. Faça o port **antes** das partes que mais mudam entre versões (telas, modelos, renderização), para não fazê-las duas vezes.

**Build da 1.21.1 (etapa 1 do port):** os arquivos de build seguem o MDK oficial da 1.21.1 (Java 21, ModDevGradle 2.0.150, NeoForge 21.1.268, a mesma versão do ATM10 8.7). Diferença que pega: na 1.21.1 o `neoforge.mods.toml` **exige** `modLoader="javafml"` e `loaderVersion`, que a 26.1 deixou de pedir. A primeira compilação deu 1.132 erros, quase todos de nomes que mudaram entre as versões.
**Lição:** compare o projeto com o MDK da versão nova arquivo por arquivo (`diff`), em vez de confiar na memória do que mudou.

**Código da 1.21.1 (etapa 2 do port, 2026-12-13):** de 1.132 erros a zero. A maior parte foi troca de nome (`Identifier` → `ResourceLocation`, pacotes de entidades, efeitos, regras do jogo). As mudanças que pediram código novo:
- **Inventários de blocos e itens:** a 1.21.1 não tem a API de transferência com transações da 26.1; usa `IItemHandler`. Sem transação, o mod **simula antes de tirar** (`extractItem(..., true)`) e só depois tira de verdade, e devolve à bolsa o que não coube no baú.
- **Dados salvos do mundo:** sem `SavedDataType`; a classe `CodecSavedData` refaz o "salvar por codec". Os arquivos passam a ser `world/data/im_still_here_<nome>.dat`.
- **JSON de datapack:** o leitor da 1.21.1 entrega o JSON cru; a classe `CodecJsonReloadListener` refaz a leitura por codec, com as condições do NeoForge.
- **Leitura do .dat do jogador:** a classe `PlayerDataFile` lê o arquivo e atualiza os dados de versões antigas do jogo.
- **Entrada do JNPC no mundo:** na 1.21.1, o `placeNewPlayer` lê o .dat do disco **de novo** e o aplica ao jogador, o que desfaria a posição e o tempo longe calculados pelo mod. Um mixin (`PlayerListMixin`) entrega ao jogo os dados já lidos, sem aplicá-los outra vez.
- **Dano de queda:** a 1.21.1 só calcula a queda de um jogador quando chega o pacote de movimento do cliente; o JNPC não tem cliente. Ele chama a mesma conta a cada movimento (como o jogador falso do Carpet).
- **Itens sem os componentes da 26.1:** escudo pela habilidade `SHIELD_BLOCK` do NeoForge; comida pelo componente `FOOD` (a sobra, como a tigela, vem dele); a tag do jogo `burn_in_daylight` não existe e virou a tag do mod `jnpc_burn_in_daylight`.
**Lição:** um método com o mesmo nome pode fazer outra coisa em outra versão. O `compute` dos modificadores de atributo da 1.21.1 soma **todos** os atributos juntos (a 26.1 filtrava por atributo), e o `placeNewPlayer` da 1.21.1 relê o .dat. Compilar não pega isso: é preciso ler o método nos fontes.

**Mixins, access transformer e dados (etapa 3 do port, 2026-12-13):** dos 10 mixins, 9 acham o ponto de encaixe na 1.21.1 sem mudança. O do desgaste extra (`ItemStackWearMixin`) não achava, porque o método da 26.1.2 não existe; ele passou a "embrulhar" a conta do Inquebrável dentro de `ItemStack.hurtAndBreak`, que recebe o mesmo número. Os três campos do access transformer existem com os mesmos nomes. A receita do To Do List foi para o formato da 1.21.1 (cada ingrediente vira `{"item": ...}` ou `{"tag": ...}`, e o nome do item é um texto em JSON). Uma checagem automática comparou os IDs das tags e dos arquivos de datapack com os dados da 1.21.1 e achou 5 que só existem em versões mais novas: as prateleiras (saíram de `jnpc_chest_refused`), `#minecraft:grass_blocks` e `#minecraft:substrate_overworld` (trocadas por `#minecraft:dirt`, que na 1.21.1 já tem grama, podzol, micélio, lama e musgo) e o carvalho pálido (os apelidos "carvalho pálido" e "pale oak" saíram de `jnpc_targets`).
**Lição:** uma tag que cita um ID obrigatório (sem `"required": false`) que não existe não carrega inteira, e o jogo só avisa no log. Conferir as tags por script, contra os dados da versão, é mais seguro que ler à mão.

**Pasta de testes e primeira partida (etapa 4 do port, 2026-12-13):** a pasta `run/` tinha os mundos e cerca de 60 mods da 26.1.2. Os testes da 1.21.1 passaram para `run-1.21.1/` (nome em `testRunDir`, no `build.gradle`), com mundo novo (`world_1211`) e sem mods extras. Primeira partida: o servidor ligou sem erro do mod; a Alice entrou e recebeu o livro; ao sair, o JNPC nasceu no lugar dela e, sem ninguém perto, virou só dados; ao voltar, ela entrou onde o JNPC saiu do mundo. Os arquivos do mundo saíram com os nomes novos (`im_still_here_jnpcs.dat` e os outros).
**Lição:** antes do primeiro teste numa versão mais antiga, separe a pasta de testes. Abrir um mundo salvo numa versão mais nova pode estragá-lo, e os mods da outra versão nem carregam.

**Testes das Fases 2 e 3 na 1.21.1 (etapa 5 do port, 2026-12-13):** com a Alice como JNPC e o Bob online, no mundo `world_1211`. Funcionou: livro com tarefas por página; `coletar madeira 16` (52 troncos, folhas e blocos de acesso); depósito no Baú de Expedição (52 troncos e 1 muda no baú, bolsa vazia, sem item duplicado); patrulha ativa com colheita e replantio do trigo, luta com zumbi (espada com 3 pontos de desgaste), caça de vaca respeitando a população mínima (carne e couro na bolsa); comer pão para se curar; fuga e defesa quando o Bob atacou; `seguir Bob` a pé, revide a um ataque do Bob e poção de cura jogada no Bob com vida abaixo de 40%; volta ao mundo depois de um reinício do servidor; de quebra, um Pedido de Socorro sorteado e a morte do JNPC (bolsa perdeu 74%, jogador entrou na base com vida e fome cheias, Diário entregue).
Dois problemas achados e corrigidos:
- **Olhar preso no chão** (visto pelo usuário): a regra do homem do Fim (`GazeGuard`) não conferia a linha de visão. Um homem do Fim numa caverna, uns 70 blocos abaixo, fazia o JNPC olhar "para os pés dele", e de tão longe esse ângulo é quase o mesmo da cabeça, então ele ficava preso olhando para baixo. Agora valem as mesmas condições do jogo (`EnderMan.isLookingAtMe`): linha de visão e nada na cabeça que o proteja. O problema já existia na 26.1.2.
- **"Display entity Not a string" no log** (do port): o painel do `/ish debug status` não mandava o campo de alinhamento do texto, que a 1.21.1 sempre tenta ler. Agora manda `"alignment": "center"`.
**Lição:** uma regra de "olhar" precisa das mesmas condições que o jogo usa, inclusive as que parecem óbvias (enxergar através de blocos). E o F3+B desenha uma linha azul por entidade: o painel de status, montado na cabeça do JNPC, também ganha a sua (o usuário viu "duas linhas de visão").

**Testes das Fases 4 a 6 na 1.21.1 (etapa 5 do port, 2026-12-13):** no mesmo mundo, com o radar aberto. Funcionou, sem correção de código:
- **Fase 4:** saída para "só dados" com o perigo anotado; 2 h de conta longe (269 troncos por valor esperado); volta ao mundo com o Bob perto; bolsa e Diário no login; **reinício do servidor com o JNPC longe** (a ficha voltou e a conta seguiu); fim da comida longe, com a saída e a fala.
- **Fase 5:** expedição a um lugar desbloqueado e às terras desconhecidas (viagem de ida e de volta, trabalho e lutas longe, recompensa do lugar); `/list` sem o JNPC; saída no criativo e com o jogador morto sem JNPC; 24 h de sessão encerram com a fala.
- **Fase 6:** se perder na viagem (forçado e sorteado), acampamento (com a chance em 100% na config), retorno triunfal (forçado, chegada à base pelo fim da viagem com o Bob a 56 blocos), saudação (forçada); antes, um Pedido de Socorro sorteado.
Observações para depois (o código dessas partes é o mesmo da 26.1.2; o port só trocou nomes):
- **Retorno triunfal no encontro do caminho:** quando um jogador encontra o JNPC voltando de uma expedição, ele já se dá por "em casa" ao reaparecer (`ExpeditionBehavior.finishReturn`) e vai direto guardar a bolsa; o `goHomeOnFoot` não roda e a chegada não é avisada, então não há comemoração. **Corrigido no mesmo dia** (abaixo).
- **Expedição repetida:** chegando em casa como dados e voltando ao mundo depois (um jogador chegou perto), o JNPC guardou a bolsa e partiu de novo para a mesma expedição, em vez de passar para a linha seguinte do livro. Na chegada ao vivo, ele passou ("sem tarefa, parado"). **Corrigido no mesmo dia** (abaixo).
- **Depósito interrompido:** o JNPC a caminho do baú sai do mundo se ninguém está perto; a bolsa fica com ele e é entregue no login (nada se perde, mas o baú não recebe).
- **Acampamento forçado durante a viagem:** a marca do `/ish debug event 4` fica presa à sessão longe da viagem e se perde na chegada (só o comando de teste).
- **Radar:** 2 avisos "Could not write the JNPC radar file" quando o navegador lia o arquivo no mesmo instante (Windows trava o arquivo aberto); a próxima gravação funciona.
**Lição:** antes de testar algo que depende da noite, confira o `doDaylightCycle`: neste mundo ele estava desligado, o relógio parado em 12.000 (dia), e o acampamento "não funcionava" só por isso.

**Correção da volta da expedição (2026-12-13, pedida pelo usuário depois dos testes):**
- **Causa do Retorno triunfal perdido:** ao reaparecer no mundo, o cérebro encerrava a expedição onde o JNPC estivesse. Agora `ExpeditionBehavior.returningAwayFromHome` confere se ele ainda está no caminho, e nesse caso o cérebro o manda andar até a base: a expedição, o depósito e a comemoração acontecem na chegada. O encontro no caminho avisa antes do nascimento (`expectMetOnTheWay`), e a chegada da volta para casa avisa que ele está em casa (`JnpcBrain.markReachedHome`). Nos outros casos vale a distância, com folga.
- **Causa da expedição repetida:** a volta a pé gravava na ficha a linha da própria expedição (o `chooseTask` grava a linha do comportamento escolhido). Se o JNPC virava dados no caminho, a volta ao mundo seguia o livro dessa linha e partia de novo. Agora o fim da expedição (`finishReturn`) devolve a linha dela, e o livro segue no mínimo da linha seguinte; no caminho, a linha seguinte já fica gravada.
- **Armadilha achada no teste:** sem cama, a base é o spawn do mundo com o espalhamento do jogo (gamerule `spawnRadius`, 10 blocos), e cada cálculo dela sorteia um ponto diferente. Com uma folga fixa de 16 blocos, o JNPC que acabava de chegar "estava longe" e comemorou como se não viesse de uma expedição. A folga agora é 16 blocos mais o dobro do raio do spawn, e a chegada pela volta para casa sempre conta como "em casa".
- **Testado:** encontrado pelo Bob a 45 blocos da base, o JNPC andou até ela, só lá encerrou a expedição, comemorou ("expedition minecraft:beach x40") e guardou a bolsa, e o livro seguiu ("sem tarefa, parado"). Com o Bob indo embora logo depois do encontro, o JNPC virou dados a 17 blocos da base. Na volta do Bob ao mundo, guardou a bolsa e não repetiu a expedição. De quebra, uma morte longe (enderman, bolsa perdeu 65%) e um Pedido de Socorro sorteado com sucesso.

**Etapa 9 do port, o que faltava (2026-12-13):**
- **Prova de itens:** a Alice saiu com 10 diamantes, 5 esmeraldas, nível 5 e uma espada com 100 de desgaste. Depois de um relogin em 35 s, no meio do depósito no baú, voltou com os mesmos itens, os 17 troncos que o JNPC cortou e a espada com 3 pontos a mais. Depois, com o JNPC trabalhando, o servidor foi derrubado à força (sem salvar). O JNPC voltou do último salvamento, e a Alice voltou com os mesmos diamantes, esmeraldas e nível: nada duplicado. Os troncos cortados depois do salvamento sumiram junto com o corte das árvores (o mundo também voltou), então nada se perdeu de verdade.
- **Pillagers:** o JNPC fugiu de dois pillagers e, encurralado na beira de um barranco, se defendeu. O Mau Presságio da Alice passou para o JNPC. Sem armadura, ele morreu para eles, e a morte seguiu as regras.
- **Seguir pelo portal (corrigido):** o JNPC ia até o portal atrás do Bob, mas virava dados no Overworld antes de atravessar. O Bob já estava no Nether, e os 5 s de `far.vanish_delay` venciam os 4 s da travessia (o servidor estava atrasado). Agora, indo ao portal ou dentro dele, ele não conta como "sozinho" (`FollowBehavior.isGoingThroughPortal`, usado pela `FarSimulation`). Testado: atravessou e seguiu o Bob no Nether.
- **Baús extras:** com o Baú de Expedição cheio (27 pilhas) e a bolsa cheia (`/ish debug fillbag`), o JNPC pôs um baú temporário ao lado, guardou nele os 1.728 itens e deixou o aviso para o jogador.
- **Eventos com estruturas** (lugares desbloqueados pela Alice: ruína oceânica fria, naufrágio e vila): na expedição à ruína, Escavação forçada (2 blocos para pincel, pepita de ouro e trigo, 2 pontos de desgaste no pincel) e Achado de exploração forçado (abóboras do baú do naufrágio; o raio foi a 256 só para o teste, porque o naufrágio fica a 200 blocos). Um baú da ruína rendeu um mapa do tesouro (a busca do tesouro funciona na 1.21.1). Na expedição à vila, Ajuda do golem forçada (1,9 de dano evitado numa luta com afogados; `risk.encounters_per_hour` foi a 1000 só para o teste), e um acampamento sorteado. Os valores voltaram ao padrão. O Mapa do tesouro forçado (`/ish debug event 3`) só vale no jogo: fica para o teste com o usuário.

**Etapa 10 do port: teste com os mods do ATM 10 (2026-12-13).** Seleção de 13 mods copiados do ATM 10 8.0 do usuário para `run-1.21.1/mods` (servidor) e para as pastas dos clientes: Corail Tombstone 9.5.4, FTB Chunks 2101.1.21 (com FTB Library e FTB Teams), Curios 9.5.1, Sophisticated Backpacks 3.25.77 (com Sophisticated Core), Apotheosis 8.7.0 (com Apothic Attributes, Apothic Enchanting e Placebo), Lootr e Architectury. O servidor e os dois clientes abriram sem erro do mod. O único erro no log é do Apotheosis: o livro dele precisa do Patchouli, que não entrou na seleção.
- **Lápide (Tombstone):** com o mod de lápide, o JNPC morre de verdade e o Tombstone cria a lápide com tudo: inventário, bolsa de expedição, livro e a mochila do espaço do Curios. O jogador entra na base, com vida cheia, e recebe a chave da lápide (regra do próprio Tombstone). O XP segue a regra do Tombstone (`xp_loss_on_death = 95`). Morte por monstro ao vivo e morte longe (o JNPC volta e morre) também funcionaram. **Atenção ao ler o teste:** o Tombstone junta uma morte nova na lápide antiga do mesmo jogador, se houver uma por perto, em vez de criar outra. Por isso parecia que algumas mortes não tinham lápide; os itens estavam na lápide anterior.
- **Claims (FTB Chunks):** com a área da base protegida pelo Bob, o JNPC da Alice não quebrou nenhum tronco ("a quebra foi recusada") e não depositou no Baú de Expedição nem nos baús temporários dentro da área ("o baú não abriu"); a bolsa ficou com ele e o aviso foi guardado para a Alice.
- **Mochila (Sophisticated Backpacks) e Curios:** com comida só dentro da mochila, o JNPC comeu pão de dentro dela, primeiro com a mochila no inventário e depois no espaço de costas do Curios (o log mostra o espaço 1000, o primeiro do Curios). Para o teste, a mochila foi criada com `sophisticatedcore:storage_uuid` no `/item replace`, porque uma mochila nunca aberta ainda não tem inventário.
- **Apotheosis (corrigido):** os dados de elites, invasores e raridades não eram lidos na 1.21.1. No Apotheosis 8.7 eles ficam em `data/<ns>/apothic_elites/` (e `apothic_invaders/`, `rarities/`), sem a pasta `apotheosis/` a mais que a versão da 26.1.2 usa. Sem erro no log: as lutas longe só seguiam com monstros comuns. Agora o log mostra "Loaded Apotheosis far-fight data: 4 elite(s), 23 invader(s), 5 rarities" (os mesmos números que o Apotheosis registra), e numa hora longe com o nível de mundo Pinnacle o JNPC enfrentou um elite (Honeyed Archer). Arquivos de outra pasta `rarities/` com outro `type` ficam de fora.
- **Observações:** (1) no começo do teste, a primeira lápide da Alice sumiu sem explosão por perto, enquanto o Bob estava no criativo ao lado, e o Bob ganhou as conquistas "Diamonds!" e "Stone Age" sem ter os itens no inventário depois. Não deu para reproduzir; fica para o teste com o usuário. (2) `/damage Alice 100 minecraft:generic` não machucou o JNPC com os mods (vida continuou 20); `minecraft:out_of_world` e os golpes de monstros funcionaram. (3) Com a área protegida, o aviso diz "os 3 baús temporários estão cheios", mas na verdade estavam protegidos. (4) A Alice ficou com o nível de mundo Pinnacle do Apotheosis (o comando para voltar ao Haven precisa dela online).

**Etapa 11 do port: documentos (2026-12-13).** O `CLAUDE.md`, o `README.md`, o `DESIGN.md`, o `GUIA_DO_CODIGO.md`, o `PROXIMOS_PASSOS.md`, o `FUNCIONALIDADES.md` e o plano do port passaram a dizer 1.21.1 (NeoForge 21.1.268, Java 21, fontes em `neoforge-21.1.268-sources.jar`, clientes `runClientAlice` e `runClientBob`, mods do ATM 10 na pasta de testes). O que ficou para depois entrou no "Acompanhamento das fases" do `DESIGN.md` (linhas "Port 1.21.1"). As seções antigas do `PROXIMOS_PASSOS.md` continuam como histórico, com um aviso de que os achados delas são dos fontes da 26.1.2. Um Javadoc do `JnpcManager.spawn` ainda citava a classe `PrepareSpawnTask` da 26.1.2: agora explica que na 1.21.1 o login normal fica dentro de `PlayerList.placeNewPlayer`.
- **Lição:** num port, os documentos envelhecem em lugares que o compilador não aponta (versões, nomes de classes do jogo nos comentários, comandos de teste). Uma busca por "26.1" em todos os arquivos achou cada ponto.
- **Textos de partida das pendências da Fase 6** (`PROMPTS_FASE_6.md`, eventos 1, 5, 9 e 10): agora citam a 1.21.1, o branch `neoforge-1.21.1`, a pasta certa do projeto (estava "Minecraft I'm Still Here"), a pasta de testes `run-1.21.1` e a seção do port no `PROXIMOS_PASSOS.md`. Como os quatro usam a mesma pasta de testes e o mesmo branch, são feitos um de cada vez.

---

## Fase 1 — JNPC no logout e no login

### Ordem do logout
**Problema:** criar o JNPC no evento de logout fazia ele existir ao mesmo tempo que o jogador real.
**Causa:** o evento de logout dispara **antes** de o jogo gravar o arquivo do jogador (`.dat`) e tirá-lo da lista. Na Fabric, às vezes fora da thread principal.
**Solução:** o JNPC é criado no **tick seguinte**, quando o jogador real já sumiu (`JnpcManager.onServerTick`). No NeoForge, `PlayerLoggedOutEvent` dispara no começo de `PlayerList.remove`, e a mesma solução vale.
**Lição:** num evento, descubra em que momento exato ele roda (antes ou depois de quê) lendo os fontes. "Logout" não quer dizer "já saiu".

### Copiar o estado do jogador
**Problema:** copiar inventário, vida, efeitos etc. à mão perderia dados (e dados de outros mods).
**Solução:** o JNPC **lê e grava o próprio `playerdata/<uuid>.dat`**. No login, o caminho do jogo para "logado de outro lugar" faz a troca. Nunca existem duas entidades com o mesmo UUID.
**Lição:** use o caminho de salvamento do próprio jogo em vez de copiar campo por campo. Assim os dados de outros mods vêm junto.

### JNPC aparecendo no TAB
**Problema:** o JNPC aparecia na lista de jogadores (TAB).
**Causa:** na 1.21.11, `allowsListing()` só esconde da lista de servidores. O campo `listed` do pacote de informações do jogador é sempre verdadeiro.
**Solução:** mixin no pacote (`ClientboundPlayerInfoUpdatePacketMixin`). O limite de jogadores e as mensagens de entrar e sair também precisaram de mixin, porque não há evento equivalente.
**Lição:** um método com nome promissor pode não fazer o que parece; confira nos fontes. Mixin só quando não existe evento.

### Conexão falsa
**Problema 1 (Fabric):** sem canal de rede, a conexão original nunca terminava a desconexão.
**Solução:** `JnpcConnection.handleDisconnection` faz a limpeza direto.
**Problema 2 (NeoForge):** o NeoForge confere todo pacote de mod lendo `connection.channel()`, e o JNPC não tem canal.
**Solução:** sem mixin, com `new EmbeddedChannel(connection)` (como faz o `GameTestHelper` do NeoForge) mais `NetworkRegistry.configureMockConnection`.
**Lição:** quando o loader tem utilitários de teste, procure neles. Eles costumam resolver o problema de "jogador sem cliente".

### O servidor esperando um cliente que não existe
**Problema:** na 26.1.2 o servidor espera o cliente avisar que carregou (`hasClientLoaded()`), e o JNPC nunca avisa.
**Solução:** `markClientLoaded` e `isClientAuthoritative() = false` (resolvido de vez na Fase 2).
**Lição:** um jogador falso precisa "fingir" cada passo que o cliente faria. A cada versão nova, procure novos passos desse tipo.

### Teclado do servidor de teste
**Problema:** os comandos digitados no console do `runServer` não chegavam ao jogo.
**Causa:** o ModDevGradle não repassa o teclado.
**Solução:** `standardInput = System.in` no `build.gradle`. Isso permite o teste automático com `tail -f run/console-in.txt | ./gradlew runServer`.

### Desligamento e crash
**Problema:** `PlayerList.removeAll()` percorre a lista por índice e pode pular um JNPC no desligamento.
**Solução:** sem perda, porque o `saveAll()` já gravou antes. Os JNPCs ativos ficam numa lista salva (`world/data/i_still_here/jnpcs.dat`) e são recriados no início seguinte, inclusive depois de um crash.

---

## Fase 2 — Livro, patrulhar, seguir, pillagers

### O JNPC não andava
**Problema:** o jogador falso ficava parado ou voltava para a posição anterior.
**Causa:** o `tick()` da conexão devolve o jogador à última posição confirmada pelo cliente.
**Solução:** chamar `doTick()` no `tick()` do JNPC, preencher `zza`/`xxa` (frente e lado) e o pulo, como no Carpet. A cada ~10 ticks, atualizar o rastreio de chunks (`getChunkSource().move`).
**Lição:** o jogador do servidor é movido pelo cliente. Sem cliente, é preciso fazer o que o cliente faria.

### Pathfinding sem ser um mob
**Problema:** o pathfinding do jogo (`PathFinder`, `GroundPathNavigation`) exige um `Mob`, e o JNPC é um jogador.
**Solução:** um **mob "fantasma"** do tamanho de um jogador, nunca adicionado ao mundo, posicionado no JNPC só para calcular o caminho. O JNPC segue os nós do caminho.
**Lição:** dá para reaproveitar uma peça do jogo "emprestando" uma entidade que nunca entra no mundo.

### Edição do livro sem evento
**Problema:** não existe evento para "o jogador editou um livro" (nem na Fabric, nem no NeoForge).
**Solução:** mixin no fim de `updateBookContents` (`BookEditMixin`), para validar o texto e avisar os erros no chat.

### Troca de dimensão travada
**Problema:** depois de atravessar um portal, o JNPC ficava "trocando de dimensão" para sempre.
**Causa:** `ServerPlayer.teleport` liga `isChangingDimension` e espera o cliente confirmar.
**Solução:** chamar `hasChangedDimension()` logo após a troca (no `PlayerChangedDimensionEvent`), como o Carpet.

### Distinguir portal de /tp
**Problema:** o JNPC seguindo precisava saber se o alvo entrou num portal ou foi teleportado.
**Solução:** `Entity.portalProcess` diz por qual bloco de portal o alvo entrou. Só a travessia por portal liga a "espera de portal" (`isOnPortalCooldown`).

### "Vila" sem aldeão
**Problema:** um sino sozinho não fazia o jogo reconhecer uma vila.
**Causa:** `ServerLevel.isVillage` só conta pontos **ocupados** por aldeões.
**Solução:** usar a mesma regra do jogo. Para o Mau Presságio, `MobEffectEvent.Applicable` com `DO_NOT_APPLY` é a rede de segurança contra raid.

### Vida baixa depois do golpe letal
**Problema (teste manual):** o JNPC voltava para casa com 1/3 de coração e não se curava. Parecia "passivo", e o próximo golpe o mandava para casa de novo.
**Causa:** a fome estava congelada (Fase 2), então não havia regeneração.
**Solução:** aceito até a Fase 3, quando a fome real trouxe a regeneração.
**Lição:** desligar um sistema do jogo (fome) desliga também o que depende dele (cura).

---

## Fase 3 — Coleta, Baú de Expedição, fome

### Capturar os drops do que o JNPC quebra
**Problema (Fabric):** não havia evento para capturar os itens e o XP de um bloco quebrado.
**Solução (Fabric):** mixins em `Block.popResource` e `popExperience`, ativos só enquanto um JNPC quebra.
**Solução (NeoForge):** o `BlockDropsEvent` faz isso sem mixin.
**Lição:** ao trocar de loader, procure de novo os eventos. Um mixin antigo pode virar evento.

### Quebrar "como um jogador"
**Problema:** quebrar o bloco direto (`removeBlock`) ignoraria claims, proteção do spawn e logs.
**Solução:** quebrar pelo `ServerPlayerGameMode` (START, esperar o progresso real da ferramenta, STOP), o mesmo caminho do clique do jogador. Ele dispara `LeftClickBlock` e `BreakBlockEvent` (claims e logs). No ar, a quebra é 5x mais lenta, então o JNPC precisa estar no chão.

### Fome que não descia
**Problema:** o JNPC andando não gastava fome.
**Causa:** andar só gasta fome pelo pacote de movimento do cliente (`checkMovementStatistics`).
**Solução:** um custo-base de fome por tarefa (`hunger.work_cost`, `walk_cost`, `hunt_wait_cost`).

### Crash no meio de um depósito
**Problema:** um crash entre "tirar da bolsa" e "pôr no baú" poderia duplicar ou perder itens.
**Solução:** **não forçar gravações avulsas.** A bolsa (no `.dat`) e o baú (no chunk) são gravados juntos na gravação automática; num crash, os dois voltam ao mesmo ponto.
**Lição:** consistência vem de gravar as duas pontas juntas, não de gravar mais vezes.

---

## Fase 4 — Simulação longe, risco, morte

### O JNPC mantinha o mundo carregado
**Problema:** o JNPC carregava chunks e fazia monstros nascerem em volta dele, como um jogador real.
**Causa:** todo jogador no mundo ganha do jogo (`DistanceManager.addPlayer`) um ticket de carregamento e um de simulação, e conta para o spawn natural.
**Solução:** a simulação preguiçosa. Sem jogador real por perto, o JNPC **sai do mundo** e vira só dados (`FarSimulation`); a conta é feita pelo tempo decorrido.

### JNPC piscando no morro
**Problema:** um jogador 40 blocos acima, num morro, fazia o JNPC aparecer e sumir a cada segundo.
**Causa:** a distância "perto" era medida só na horizontal.
**Solução:** distância em 3D, com uma folga de 4 blocos.
**Lição:** em regras de "perto/longe" com histerese (entrar e sair), use a mesma régua nos dois sentidos e uma folga.

### Previsão e conta de verdade diferentes
**Problema:** o fim previsto na saída e a conta feita na volta precisavam dar o mesmo resultado.
**Solução:** o sorteio usa uma **semente fixa da sessão**.

---

## Fase 5 — Equilíbrio (concluída em 2026-12-08)

### Animais longe "sumindo" da conta
**Problema (teste):** a caça longe anotava 0 ou 1 animal, com vacas perto do JNPC.
**Causa:** a contagem mede a distância a partir da **base**, não do JNPC. As vacas estavam a mais de 16 blocos da base.
**Solução:** nenhuma no código (a regra está certa). As vacas do teste foram postas perto da base.
**Lição:** antes de achar um bug, confira de onde a regra mede.

### Itens perdidos com a bolsa de 1 espaço
**Problema (teste):** 2 itens perdidos na luta longe.
**Causa:** o esqueleto solta osso e flecha, e a flecha não cabia nem na bolsa recém-esvaziada (uma ida ao baú só).
**Solução:** `FarDeposit.depositAndInsert`, que repete a ida ao baú enquanto sobrar item e o baú aceitar.
**Lição:** teste com o caso extremo (bolsa de 1 espaço). Ele mostra o que o caso normal esconde.

### Lag com todas as árvores de uma vez
**Problema:** na volta ao mundo, todas as árvores da patrulha longe sumiam no mesmo tick.
**Solução (pedido do usuário):** uma fila de 2 árvores por tick; árvores com mais de 128 blocos somem aos poucos, 32 blocos por tick.

### O pinheiro gigante não era árvore
**Problema (teste):** o pinheiro gigante não era cortado, nem ao vivo nem longe.
**Causa:** na 26.1.2, a tag `#minecraft:dirt` tem só terra, terra grossa e terra enraizada. O pinheiro gigante nasce em **podzol**, que fica em `#minecraft:grass_blocks`.
**Solução:** a tag própria `i_still_here:jnpc_tree_soil` (padrão `#minecraft:substrate_overworld`: terra, grama, podzol, micélio, lama, musgo).
**Lição:** o conteúdo das tags do jogo muda entre versões. Abra o JSON da tag na versão certa em vez de confiar no nome.

### Desgaste 15% maior sem evento
**Problema:** o NeoForge 26.1.2 não tem evento de desgaste de item.
**Solução:** um mixin em `ItemStack.processDurabilityChange`, por onde passa todo desgaste do jogo (`ItemStackWearMixin`). Ao vivo, a fração de cada item fica guardada e só pontos inteiros são aplicados. Longe, a conta já sai arredondada. Enquanto a conta longe aplica o desgaste, o mixin fica desligado, para não cobrar duas vezes.
**Lição:** "15% de 1 ponto" arredondado para baixo é sempre zero. Quando o valor chega aos poucos, acumule a fração.

### Testes atrapalhados pela própria tarefa
**Problema (teste):** comandos `debug break` se perdiam porque o JNPC estava ocupado cortando árvores na patrulha.
**Solução:** testar com uma tarefa controlada e medir pela estatística do próprio jogo ("picareta usada").
**Lição:** num teste, isole o que está medindo e use um contador do jogo como referência.

### O JNPC cava embaixo dos próprios pés
**Problema (visto no Watcher):** no "minerar pedra" com chão de pedra, o JNPC quebrava o bloco em que pisava, caía e repetia, até a camada 111.
**Causa:** num chão liso, a única face aberta de cada bloco é a de cima, e o "lugar para ficar de pé" escolhido era em cima do próprio alvo. A regra "não abre buraco para baixo" valia só para os blocos de acesso.
**Solução:** `BlockReach.canHitSafely` recusa o bloco que segura o JNPC (pela caixa de colisão dele, que pode pisar em até 4 blocos), e o `approachPoint` nunca põe o JNPC em cima do alvo: ele fica no bloco vizinho e alcança de lado, como um jogador. Testado: 14 pedras do chão quebradas e o JNPC sempre na mesma altura.
**Lição:** um teste visual (o Watcher) mostra o que o log não mostra; o log só dizia "bloco quebrado".

### Troncos flutuando: árvores altas e cortes interrompidos
**Problema (teste e Watcher):** o JNPC começou a cortar um pinheiro ao vivo e saiu do mundo no meio. Os troncos de cima ficaram flutuando, e o corte não era retomado. Mesmo sem interrupção, a torre de blocos (até 8) não chegava ao topo de troncos de 20 a 30 blocos.
**Causa:** duas. (1) A torre comum foi pensada para galhos e folhas, não para um tronco gigante. (2) Sem a base, a árvore nem era mais reconhecida como "natural" (a regra procura o tronco de baixo e as folhas), então ninguém terminava o resto.
**Solução (decisões do usuário: "caracol e torre de reserva" e "terminar na volta"):** em troncos 2x2 altos o JNPC sobe por uma **escada caracol** aberta dentro do próprio tronco (`TrunkSpiral`: cada degrau sobe 1 bloco e passa para a coluna vizinha) e corta tudo na descida, como um jogador. Se a escada não serve, a torre tem um limite próprio para troncos (`gather.max_tree_pillar_height`, 24). Ao começar o corte, os troncos da árvore são anotados no jogador (`TreeCut`, um attachment gravado no `.dat`); se ele sai do mundo no meio, a escada o põe no chão da entrada antes de gravar, e na volta a patrulha retoma a mesma árvore pelos mesmos degraus. Um degrau que falha duas vezes vira "topo": ele corta dali para baixo. Testado: pinheiro gigante (21 andares, 85 troncos) e árvore da selva gigante interrompida no meio e retomada; nenhum tronco sobrou e o JNPC terminou com a vida cheia.
**Lição:** um estado que só existe na memória (a lista de troncos a cortar) some quando o JNPC sai do mundo; se o trabalho pode ser interrompido, anote o que falta em algo que é gravado.

### Folhas demais e o podzol do pinheiro gigante
**Pedido do usuário (Watcher):** depois de uma árvore grande, o JNPC passava muito tempo quebrando a copa inteira (mais de 250 folhas), e replantar o pinheiro gigante espalha podzol em volta.
**Solução:** numa árvore 2x2, ele para de quebrar folhas assim que tem as 4 mudas; sem mudas suficientes e sem folhas ao alcance, ignora o resto. Mudas da tag `i_still_here:jnpc_no_square_replant` (padrão: muda de pinheiro) nunca são plantadas em 2x2: as mudas ficam na bolsa. O pinheiro comum 1x1 continua sendo replantado.
**Lição:** uma tag no lugar de "se for pinheiro" deixa o host incluir árvores de outros mods que tenham o mesmo problema.

### Rendimento decrescente: medir um tempo pelo console
**Problema (teste):** para conferir os 70% e o cansaço, era preciso cronometrar a quebra de um bloco, e o log do servidor só tem segundos.
**Solução:** um bloco lento (obsidiana com picareta de diamante, 9,4 s para um jogador), um script que pergunta ao servidor a cada 0,25 s se o bloco ainda está lá, e a comparação entre rodadas (o atraso do console, ~1,5 s, é o mesmo em todas). Longe, o freio e o tempo de andar foram mudados só durante o teste, para o tempo (e não a falta de blocos) ser o limite.
**Lição:** num teste de tempo, escolha um caso em que o efeito medido domina o resto (andar, atraso do console) e compare rodadas iguais.

### Baú de teste "quebrado" e Baú de Expedição apagado
**Problema (visto no Watcher):** o baú duplo de teste apareceu partido ao meio, e o JNPC dizia "não há Baú de Expedição" logo depois de ele ser gravado.
**Causa:** erros do teste, não do mod. As metades `type=left/right` estavam invertidas (virado para o norte, a "esquerda" fica a oeste). E o Baú de Expedição fica gravado no próprio livro: trocar o livro por comando logo depois apagou a gravação.
**Solução:** metades certas e `debug setchest` sempre DEPOIS de trocar o livro.
**Lição:** quando o estado mora num item (o livro), substituir o item apaga o estado.

### A palavra "dono"
**Problema (apontado pelo usuário):** falas e avisos do mod chamavam o jogador de "dono" do JNPC. Fora de contexto, isso pode remeter a temas como escravidão.
**Solução:** as falas, os avisos, os comentários da config e os comentários do código passaram a dizer "jogador" ("o Jogador" nas falas do JNPC). Os nomes em inglês do código (`owner`) ficaram, por serem identificadores. O `DESIGN.md` e o `CLAUDE.md` mudam no fechamento da fase. Falta o comando para o jogador escolher como quer ser chamado.
**Lição:** o vocabulário do mod também é design: palavras com peso histórico pedem cuidado mesmo em comentários.

### 24 h longe: o JNPC voltou e continuou trabalhando
**Problema (teste):** o cálculo longe disse "sessão acabou por inatividade", mas o JNPC voltou ao mundo e retomou a patrulha.
**Causa:** o comando de teste `debug farclock` adianta só o relógio longe; a checagem ao vivo usa o começo da sessão, que não andou. Duas contas do mesmo fato discordaram. (Antes disso, o JNPC tinha saído do mundo com o Watcher por perto: espectador não segura o JNPC no mundo, só um jogador "de verdade".)
**Solução:** quando o cálculo longe termina em inatividade, o JNPC fica marcado para sair na volta, sem depender da segunda conta.
**Lição:** quando duas partes do código decidem a mesma coisa, a primeira decisão deve ser levada adiante, não recalculada.


### A noite que não passava
**Problema (teste da etapa 6):** o Watcher deitou à meia-noite com o JNPC no mundo e o relógio não andou: parecia que o JNPC ainda impedia a noite de passar.
**Causa:** a gamerule `advance_time` estava desligada, sobra de testes anteriores. Sem ela, o jogo acorda quem dormiu, mas não pula a noite.
**Solução:** ligar a gamerule só durante o teste (e desligar depois). A noite passou, com o JNPC presente.
**Lição:** antes de concluir que o código falhou, confira o estado do mundo de teste; regras mudadas em testes antigos continuam valendo.
### A patrulha pacífica que lutava cortando árvore
**Problema:** com a patrulha pacífica pronta, o JNPC fugia dos monstros, mas no meio do corte de uma árvore levava flechadas, comia pão para se curar e não fugia.
**Causa:** o corte de árvore da patrulha é outro comportamento (o mesmo do "coletar"), que devolve o controle à patrulha no fim. Enquanto ele rodava, o cérebro perguntava "qual é a patrulha atual?" e a resposta era "nenhuma": as regras do modo pacífico sumiam.
**Solução:** cada comportamento diz quem ele vai retomar (`resumesTo`), e o cérebro segue essa cadeia até achar a patrulha.
**Lição:** um "trabalho de dentro" de outra tarefa precisa herdar as regras dela. Também nesse teste: parar para se defender ao lado de um creeper matou o JNPC; para o creeper, fugir é sempre melhor que lutar encurralado.

### Troncos flutuando e a torre que não subia
**Problema:** coletando madeira, o JNPC pulava troncos altos ("o caminho acabou antes de chegar") e não montava a torre, mesmo com tábuas no inventário.
**Causa:** três coisas juntas. A torre só usava blocos da bolsa, e a bolsa estava vazia. A lista de blocos da torre não tinha tábuas. E, depois de corrigidas essas duas, a conta "quantos blocos a mais para alcançar aquele tronco" começava do chão: encontrava os blocos da própria torre na coluna, achava a coluna "ocupada" e respondia 0. O JNPC descia e montava outra torre baixa.
**Solução:** a torre usa a bolsa e depois o inventário, e cada bloco volta para onde saiu (a "dívida" fica gravada junto com o inventário). A tag ganhou tábuas e pedras. A conta de subir mais começa da altura atual da torre.
**Lição:** um teste novo (bolsa vazia, inventário cheio) revelou um defeito antigo escondido: o "subir mais" nunca tinha funcionado, porque os testes anteriores sempre tinham árvores baixas.

### A ponte que não começava e a ponte que sumia com o JNPC em cima
**Problema (teste e relato do usuário):** o JNPC via a árvore do outro lado do vão, corria até a beira e desistia sem fazer a ponte. Depois de corrigido, desmontou a ponte inteira de uma vez com ele em cima, e caiu.
**Causa:** (1) o machado de ferro do Bob estava quase quebrado (3 de durabilidade, abaixo do mínimo de 10). Sem ferramenta, o JNPC achava que não conseguiria quebrar as tábuas de volta, e um bloco que ele não consegue quebrar não serve para torre nem ponte. As tábuas não estavam na lista de blocos que saem com a mão (os troncos estavam). (2) A desmontagem considerava "chegou à beira" com o JNPC a 1,5 bloco dela, o que incluía o primeiro bloco da ponte, e tirava todos os blocos de uma vez.
**Solução:** tábuas entraram na tag `jnpc_hand_breakable`. A desmontagem agora é como a de um jogador: em pé no bloco vizinho, agachado, tira o último bloco, recua um, tira o próximo, até a beira; nunca tira o bloco em que pisa. O log agora diz por que uma ponte foi recusada.
**Lição:** "não começou" sem mensagem custa caro: toda recusa deve dizer o motivo no log. E uma ação que o jogador faz em passos (desmontar uma ponte) não deve ser feita de uma vez só. Depois disso, a pedido do usuário, os testes passaram a usar ferramentas inquebráveis (`/ish debug tools`): uma ferramenta gasta ao longo de muitos testes muda o comportamento sem ninguém perceber.

### Compatibilidade com o ATM11: o que cada mod fez com o JNPC
**Contexto:** etapa 8 da Fase 5, com 20 jars do All The Mods 11 no servidor de teste.
**Resultado:** quase tudo funcionou sem código novo, porque o JNPC é um jogador e usa os caminhos do jogo: o FTB Chunks recusou quebras, o baú e os baús temporários num claim alheio; os armazenamentos de mods receberam a bolsa pela capability de itens. Só a lápide precisou de uma linha (o id `epitaphs` na config) e a opção B das mochilas, de uma classe nova (`ContainerFood`).
**Surpresas:** as "interfaces" do Refined Storage e do AE2 aceitam só 9 pilhas por vez (o resto vai para um baú temporário, pela regra do baú cheio). A mochila do Sophisticated Backpacks recusou itens pelo comando antes de ser aberta pela primeira vez: o conteúdo dela é criado na primeira abertura. Para separar "defeito nosso" de "jeito do mod", o mesmo teste foi feito numa caixa de shulker, que funcionou.
**Lição:** escolher o caminho do jogo (jogador falso, capabilities) paga em compatibilidade: cada mod já sabe lidar com um jogador. E um teste de controle com um item vanilla separa rápido o que é nosso do que é do outro mod.

### O galho escondido nas folhas e o machado que sumia nos testes
**Problema:** na árvore gigante da selva, a escada caracol cortava 82 troncos e deixava 1: a ponta de um galho coberta de folhas nos 6 lados. No teste seguinte, o usuário viu o JNPC cortando troncos sem a ferramenta certa.
**Causa:** (1) de dentro do tronco o JNPC só corta o que vê, e a busca de "folhas na frente" só considerava faces do tronco que davam para o ar. (2) A ferramenta: o comando de teste que entrega o livro (`item replace ... hotbar.2`) apagava o que estava no espaço 2, e era ali que o JNPC tinha posto o Debug Axe (o espaço selecionado). Sem machado bom, ele cortava com a mão (segurando a enxada). Não era defeito do mod.
**Solução:** a escada destapa um galho escondido ao alcance quebrando até 3 folhas; a busca de folhas aceita faces que dão para folhas. Nos testes, o livro passa a ser entregue com `give`.
**Lição:** um comando de teste que escreve num espaço fixo do inventário briga com o JNPC, que troca itens de lugar. Já tinha apagado o arco antes; agora apagou o machado.

### A lápide que não aparecia na morte do JNPC
**Problema:** com o Epitaphs instalado, o JNPC "morria" sem lápide: a regra antiga guardava os itens com o jogador. O usuário decidiu que a lápide deve aparecer onde o JNPC morreu, com os itens.
**Causa:** o golpe que mataria o JNPC é anulado, e o mod de lápide só age numa morte de verdade (ele escuta o evento de morte do NeoForge). Além disso, com keepInventory ligado os mods de lápide não criam lápide, e o Epitaphs marca o jogador como "morto" até o evento de renascimento, que um jogador falso nunca dispara.
**Solução:** com mod de lápide, o JNPC morre de verdade (`ServerPlayer.die`) depois do desgaste. Para o caso keepInventory (só a bolsa na lápide), o inventário é guardado à parte e a gamerule é desligada só durante a chamada. Depois, o JNPC "renasce" e o evento de renascimento é disparado, para o Epitaphs tirar a marca. Testado nos dois casos e com a morte seguinte do jogador real.
**Lição:** para outro mod reagir a algo, faça a coisa acontecer pelo caminho do jogo, e confira nos `.class` do outro mod o que ele lê e o que ele guarda (aqui, a gamerule e uma marca de "morto").

### A área de dragão que não aparecia
**Problema:** no teste da área de dragão (uma vila no lugar do ninho), o perfil de perigo não marcava nenhum lugar, mesmo com o `/locate` achando a vila pela tag.
**Causa:** três coisas. (1) O `/place structure` monta os blocos, mas não grava a estrutura no chunk; para o jogo, ali não há estrutura. (2) A busca por "peça da estrutura" só aceita um ponto dentro de uma peça (uma casa), não entre elas. (3) A caixa da vila ia só até y=107, e o chão da área ficava em y≈120, num morro.
**Solução:** a área de dragão é a planta (x e z) da caixa da estrutura inteira, lida das referências que o chunk guarda. O `debug risk` mostra as estruturas do chunk do centro, o que revelou o problema da altura.
**Lição:** o `/locate` diz onde uma estrutura PODERIA estar, não o que foi gravado no chunk. Para conferir, liste o que o chunk realmente guarda.

### A luva que não contava longe
**Problema (teste com equipamentos de mods):** com a Feral Claws (Artifacts) no Curios, a velocidade de ataque do JNPC subia de 4,0 para 5,2, mas a conta das lutas longe dava o mesmo resultado.
**Causa:** a conta partia do valor BASE do atributo e somava só os bônus da arma. Tudo o que vem de outra fonte (acessórios, poções, outros mods) ficava de fora.
**Solução:** `FarCombat.withWeapon` copia o atributo de verdade do JNPC, tira os bônus do item que está na mão e põe os da arma escolhida. O `debug combat` passou a mostrar os números de uma luta por monstro, que não dependem do sorteio, para comparar equipamentos.
**Lição:** valor base é "o jogador pelado". Para saber o que o personagem faz, parta do valor final e troque só a peça que muda. E alguns mods (Power Glove) nem usam atributo: somam o dano na hora do golpe, e só uma simulação do golpe veria isso.

### Nomes anônimos que trocavam de lugar no radar
**Problema (teste do radar):** com `radar.show_names false`, o Watcher virou "Jogador 1" e o JNPC do Bob virou "JNPC 2": uma só contagem para os dois tipos, refeita a cada retrato.
**Causa:** a lista de nomes anônimos nascia vazia a cada gravação. Se a ordem dos jogadores mudasse, os números trocariam de dono, e os rastros e o replay da página iriam ligar pontos de pessoas diferentes.
**Solução:** uma contagem por tipo, guardada na memória enquanto o servidor estiver ligado (zerada ao desligar).
**Lição:** o que identifica alguém numa série de dados precisa ser estável no tempo, mesmo quando é anônimo.

### Um mod que vai virar base de outros mods
**Problema:** o usuário decidiu que o I Still Here vai ser a base de uma família de mods (dele e de outros desenvolvedores), mas o código foi escrito só para o JNPC: as tarefas são uma lista fechada (`sealed interface JnpcTask` e um `switch` fixo no `JnpcBrain`), as peças de IA recebem o cérebro do JNPC e um `ServerPlayer`, e o mod não dispara eventos próprios.
**Causa:** a ideia de reaproveitar o mod surgiu depois de cinco fases; até ali, nada pedia uma API.
**Solução:** nada é reescrito. Depois da Fase 7, uma fase própria separa um mod-biblioteca (ISH Core) com API pública, por refatoração aos poucos, sem mudar o comportamento e repetindo os testes de aceite. Até lá, código novo já nasce separado. Detalhes no `PROXIMOS_PASSOS.md`.
**Lição:** se um mod pode virar base de outros, decida cedo o que é "público e estável" e o que é interno. Uma API mudando sem aviso quebra todos os mods que dependem dela; por isso ela só deve ser aberta quando as regras estiverem firmes.

### A pirâmide sem baús
**Problema (tarefa expedição):** a foto da pirâmide do deserto saía com zero baús, mesmo com o jogador dentro dela.
**Causa:** eram três coisas juntas. (1) Logo depois de um teleporte, os chunks em volta ainda não existiam, e a foto era tirada vazia. (2) Um chunk recém-carregado guarda os baús numa lista "em espera" (só os dados), e `getBlockEntities()` só mostra os já montados. (3) O **Lootr** troca os baús das estruturas pelos dele (`lootr:chest`); cada jogador tem o próprio loot, então o campo do jogo com a loot table fica vazio e a tabela fica num campo do Lootr. E (4) a caixa que o jogo guarda para a pirâmide começa no chão: a sala dos baús fica uns 20 blocos abaixo dela.
**Solução:** a foto espera os chunks em volta carregarem; os baús vêm de `getBlockEntitiesPos()` (inclui os "em espera"); a loot table do Lootr é lida pelo método `getDataLootTable` por reflexão (o Lootr não é dependência do mod); a busca desce 24 blocos além da caixa (`CHEST_SEARCH_MARGIN_BELOW`). Resultado: 4 baús e 7 blocos de areia suspeita.
**Lição:** para descobrir o que existe num lugar, confira no próprio mundo (`clone ... filtered <bloco>` e `data get block` mostram o bloco e os dados de verdade). A caixa de uma estrutura não garante que tudo o que ela construiu está dentro.

### A mansão que nunca combinava
**Problema:** a dificuldade padrão da mansão (`minecraft:woodland_mansion=2.5`) nunca se aplicava.
**Causa:** o ID da estrutura no jogo é `minecraft:mansion`; "woodland mansion" é só o nome em inglês.
**Solução:** a lista dos lugares possíveis foi tirada dos próprios jars (as pastas `worldgen/biome` e `worldgen/structure`), e o padrão foi corrigido.
**Lição:** IDs se conferem nos arquivos do jogo, não pelo nome que aparece na tela.

### Terras desconhecidas na própria base
**Problema:** a primeira `expedição desconhecida` sorteou a selva onde o JNPC morava: viagem de 0 blocos.
**Causa:** o sorteio usava todos os lugares do catálogo do mundo, e o bioma da base é o primeiro lugar que qualquer jogador desbloqueia.
**Solução:** o sorteio prefere as regiões que o dono ainda não desbloqueou; só se ele conhece todas vale qualquer uma.
**Lição:** "sortear qualquer coisa" quase nunca é o que o jogador espera; pense no que dá sentido ao nome da regra ("desconhecida").

### Ações que piscavam no log do radar
**Problema (log de ações):** ao escolher a tarefa, o radar mostrava "patrulhando", "cortando uma árvore", "quebrando folhas" e "patrulhando" de novo, tudo no mesmo segundo.
**Causa:** o JNPC testa as ações possíveis em sequência (a patrulha acha uma árvore, a árvore pede as folhas, a primeira tentativa volta para a patrulha), e cada troca virava uma linha.
**Solução:** uma ação nova só entra no log depois de durar 1 s (`ACTION_LOG_STABLE_TICKS`), e a chave da ação ignora números e o que está entre parênteses (contadores que mudam a cada planta colhida).
**Lição:** um log para pessoas lerem precisa filtrar o "ruído" do código: anote o que durou, não cada passo intermediário.

### Ímã dava o XP das orbes ao JNPC
**Problema (teste com Simple Magnets):** com um ímã ligado no inventário do JNPC, as orbes de XP em volta iam para ele e somavam no XP do jogador.
**Causa:** o mixin `PlayerTouchMixin` só bloqueia o toque normal da orbe. O ímã puxa a orbe e chama o toque direto (`ExperienceOrb.playerTouch`), e aí o XP entra pelo caminho do jogo.
**Solução:** o `JnpcXpOrbs.onPickupXp` cancela o evento `PlayerXpEvent.PickupXp` quando quem pega é o JNPC. O evento dispara dentro de `playerTouch`, então vale para qualquer mod que use esse caminho. Os itens soltos não eram problema: o JNPC já não pega itens do chão.
**Lição:** bloquear "o jeito normal" de algo acontecer não basta com mods; bloqueie no evento mais perto do resultado (aqui, ganhar o XP).

### Mochila vestida no Curios
**Problema (teste com Sophisticated Backpacks):** com a mochila no espaço de costas do Curios e nenhuma comida solta, o JNPC dizia "sem comida", mesmo com bifes dentro dela.
**Causa:** o `ContainerFood` só olhava os 36 espaços do inventário do jogador. Os espaços do Curios ficam em outro inventário, ligado à entidade.
**Solução:** o `ContainerFood` também lê os itens do Curios pela capability de entidade `curios:item_handler`, criada só pelo nome (sem depender do Curios para compilar; sem o mod, ela volta vazia). Esses espaços recebem números a partir de 1000 (`CURIOS_SLOT_BASE`). Testado: "comeu Steak de um item no espaço 1002".
**Lição:** capabilities por nome deixam o mod conversar com outro sem colocá-lo como dependência.

### Cinto do ToolBelt "duplicava" a ferramenta
**Problema (ferramentas do cinto):** na primeira versão, o JNPC tirava a picareta do cinto pela capability de item do NeoForge. A picareta aparecia na mão dele, mas o cinto continuava mostrando a mesma picareta dentro. Na volta, a picareta gasta sumia.
**Causa:** o cinto do ToolBelt responde à capability ("tirei 1", "pus 1"), mas a mudança não é gravada no item: o jogo entrega ao mod uma cópia do cinto, e é a cópia que muda. Com a mochila do Sophisticated Backpacks isso não aparecia, porque o conteúdo dela fica guardado fora do item.
**Solução:** o `ToolContainers` lê e grava direto o componente `minecraft:container` do cinto (o mesmo da caixa de shulker), sempre nesta ordem: primeiro o cinto, depois o inventário. Testado no inventário e no Curios: a picareta sai, gasta 1 de durabilidade e volta, sem cópia.
**Lição:** "a operação disse que deu certo" não basta para inventários de outros mods. Confira o item depois (`/data get entity`), principalmente quando a regra é nunca duplicar.

### Aviso "antes do logout"
**Problema (pedido do usuário):** avisar o jogador, antes de ele sair, que o livro tem uma expedição e não há Baú de Expedição escolhido.
**Causa:** o servidor só fica sabendo do logout depois que ele aconteceu, quando o jogador já não lê o chat.
**Solução:** por enquanto, o aviso vai pelo chat nos momentos em que o jogador está olhando: ao entrar no servidor e ao fechar o livro (`ToDoListBook.warnMissingExpeditionChest`). Uma tela de confirmação ao clicar em "Desconectar" fica para a Fase 7, no cliente.
**Lição:** um aviso precisa chegar quando o jogador ainda pode agir; se o servidor não vê o momento certo, avise antes e mais de uma vez.

### "Minerar" pulando pedra por pedra com a picareta no cinto
**Problema (teste do baú infinito):** com o inventário do Bob cheio de pedregulho, o JNPC no "minerar pedra" pulava um bloco atrás do outro com "sem ferramenta adequada", mesmo com uma picareta no cinto do ToolBelt.
**Causa:** para usar a ferramenta do cinto, ela precisa sair para um espaço vazio do inventário. A pergunta "consegue quebrar?" (usada pelas tarefas para escolher o bloco) dizia que sim, mas na hora de quebrar não havia espaço.
**Solução:** a pergunta só conta o cinto quando há um espaço vazio (`ToolContainers.canBorrow`). Agora a tarefa diz uma vez que não tem ferramenta e o JNPC fica parado.
**Lição:** a pergunta "dá para fazer?" e a ação "fazer" precisam usar as mesmas condições; senão o JNPC escolhe trabalho que não consegue fazer.

### Estatísticas do jogo e mods que leem o jogador
**Problema (ANALISES_PENDENTES.md):** o JNPC somava as estatísticas do jogo (blocos minerados, distância andada) para o jogador, e missões de estatística do FTB Quests avançavam sozinhas com o jogador offline.
**Causa:** o JNPC é um jogador de verdade para o jogo; tudo que ele faz conta como do jogador.
**Solução:** `JnpcPlayer.awardStat` e `resetStat` ficaram vazios (o NeoForge não tem evento de estatística, mas o JNPC é uma classe do mod). Para o Spice of Life, bastou conferir no jar qual evento ele escuta: o JNPC já não passa por ele.
**Lição:** antes de bloquear algo de outro mod, descubra por onde ele "ouve" o jogador (evento, mixin, estatística); às vezes o JNPC já está fora desse caminho.

### Elites e invasores do Apotheosis nas lutas longe
**Problema (ANALISES_PENDENTES.md):** longe, a conta de perigo via só monstros comuns, mas com o Apotheosis alguns nascem como elites ou invasores (chefes), muito mais fortes.
**Causa:** o FarCombat cria uma cópia "pura" de cada monstro para medir a luta; os bônus do Apotheosis só entram quando o monstro nasce de verdade no mundo.
**Solução:** `ApothMobs` lê os mesmos arquivos de dados do Apotheosis (como JSON, sem usar classes dele) e o nível de mundo do dono pelo nome do attachment. O FarCombat sorteia em cada luta se ela é contra um invasor ou um elite e põe os bônus na cópia antes de medir. No primeiro teste, alguns arquivos não foram lidos: `entities` às vezes é um texto só, `weights` às vezes é um peso único para todos os níveis, e o nome do Craig é um componente de texto. O leitor passou a aceitar as três formas.
**Lição:** ao ler dados de outro mod, abra vários arquivos dele antes de escrever o leitor (não só o primeiro), e faça o leitor pular um arquivo com aviso no log em vez de parar.

### Lista do Apothic Enchanting: nomes que não existem
**Problema:** a primeira versão da lista trazia quatro encantamentos (Golpe Montado, Perdição dos Illagers, Aversão Oculta, Pesca com Lança) que não existem nesta versão do mod.
**Causa:** os nomes foram tirados do arquivo de tradução, que guarda textos de versões antigas.
**Solução:** a lista foi conferida com o comando do próprio mod no servidor (`/apoth dump_enchantment_info`, que lista os encantamentos carregados) e com a pasta `enchantment` dos dados.
**Lição:** a tradução não prova que algo existe; confira no registro do jogo (comando, dados carregados).

### Ponte temporária esquecida depois de um crash
**Problema:** a lista das pontes temporárias ficava só na memória; depois de um crash ou reinício, a ponte ficava no mundo e as tábuas não voltavam.
**Causa:** a ficha do JNPC já estava no limite de 16 campos do codec, então a lista não foi gravada na Fase 5 de início.
**Solução:** a lista vai para um attachment do jogador (`TEMP_BRIDGES`), no mesmo .dat do inventário, como a dívida da torre. O primeiro teste de crash não provou nada: o JNPC cortou a árvore e desmontou a ponte antes de o servidor cair. O teste certo derrubou o servidor durante a construção.
**Lição:** num teste de crash, derrube o servidor no meio da ação que você quer provar (e confira no .dat o que ficou gravado), senão o teste passa sem testar.

### Teste só com o ISH sem estragar o mundo de teste
**Problema (pergunta do usuário):** confirmar que, sem os mods do ATM, o I Still Here segue funcionando.
**Causa:** abrir o mundo de teste sem os mods apagaria para sempre os blocos e itens deles.
**Solução:** um mundo novo (`level-name=ish_only` no `server.properties`) e as pastas `mods` do servidor e do Bob trocadas por pastas vazias só durante o teste; depois tudo voltou e o mundo novo foi apagado.
**Lição:** antes de tirar mods de um servidor, troque de mundo; um mundo aberto sem um mod perde o conteúdo daquele mod.

### Efeitos de encantamento que só existiam ao vivo
**Problema:** com o JNPC longe, a Dádiva da Terra, o Fervor do Minerador, o Saqueador e o Crescendo não contavam, e o rendimento longe ficava menor que ao vivo.
**Causa:** esses efeitos não estão nas loot tables. O mod os aplica nos eventos que o jogo dispara ao quebrar um bloco ou matar um mob, e a conta longe sorteava as loot tables direto, sem eventos. Pior: a Pilhagem longe lia a arma da mão do jogador no login, que podia ser qualquer coisa.
**Solução:** `jnpc/FarEvents.java` dispara os mesmos eventos (velocidade de quebra, drops do bloco, drops do mob) com itens que nunca entram no mundo. A ferramenta ou a arma vai para a mão principal só durante o evento e volta no mesmo instante. A espada com Conhecimento das Eras, que troca os drops por XP no chão, passou a ser evitada fora do seguir. Testado: 193 pedras longe com Dádiva da Terra alta deram 699 itens; 2 zumbis com Saqueador deram 8 carnes podres (o máximo sem ele é 4); a espada evitada ficou sem desgaste.
**Lição:** quando um efeito de mod não aparece na conta longe, procure o evento em que ele age e dispare o evento, em vez de copiar a regra de cada mod.

### JNPC sem reação contra creeper, neutros e golem
**Problema (teste dos monstros, 2026-12-08):** sem arco, o JNPC ficava parado e o creeper explodia ao lado dele; lobo, urso polar, abelha e golem de ferro bravos o atacavam sem resposta (o golem o matou).
**Causa:** o creeper só virava alvo com arma de longe. A autodefesa aceitava só monstros "hostis" (`Enemy`), e esses mobs não são.
**Solução:** creeper vindo para cima vira alvo em qualquer tarefa, com "bate e recua". A autodefesa aceita qualquer mob que tem o JNPC como alvo (`CombatTargets.isSelfDefenseTarget`), menos jogadores, aldeões e pets.
**Lição:** "hostil" no código do jogo (`Enemy`) não é o mesmo que "está me atacando"; para revidar, pergunte ao mob quem é o alvo dele.

### Testar o olhar de um jogador falso
**Problema:** para testar o homem do Fim, teleportar o JNPC "olhando para ele" não provocava nada; com o Watcher, sim.
**Causa:** a IA do JNPC escolhe para onde ele olha a cada tick, e desfaz o olhar do teleporte antes de o homem do Fim conferir.
**Solução:** um cenário de verdade: um zumbi parado na frente e o homem do Fim num buraco logo atrás, na linha do olhar do JNPC enquanto ele luta. O evento do NeoForge (`EnderManAngerEvent`) disparou e a regra pôde ser testada.
**Lição:** para testar o que o JNPC faz, monte a situação; comandos que mexem nele direto são desfeitos pela IA dele.

### JNPC batendo rápido demais
**Problema (usuário, teste dos monstros em 2026-12-08):** o JNPC batia muito rápido.
**Causa:** ele batia assim que a barra de ataque enchia, todo golpe no ritmo máximo da arma. Um jogador de verdade quase nunca faz isso.
**Solução:** depois da barra cheia, o JNPC espera mais `combat.melee_extra_delay_seconds` (0,75 s; primeiro 1,5 s, reduzido pelo usuário). A conta longe soma a mesma espera ao intervalo dos golpes, para os dois lados darem o mesmo resultado.
**Lição:** um ritmo "perfeito" fica artificial; ao mudar um ritmo ao vivo, mude também a conta longe.

### Armadura ignorada na conta feita no login
**Problema:** no teste do dragão, o JNPC que saía para longe logo no login levava cerca de 36 de dano por luta; o mesmo equipamento, no `debug combat`, levava 13.
**Causa:** os bônus de atributo da armadura e da arma (armadura, vida, dano) não ficam gravados no jogador: o jogo os aplica de novo no primeiro tick, quando compara o equipamento com o do tick anterior. A conta longe do login rodava antes desse tick, com armadura zero.
**Solução:** `FarCombat.syncEquipmentAttributes` aplica os bônus do equipamento vestido antes da conta, do mesmo jeito que o jogo faria. Testado: 11 lutas com 152,9 de dano no total (cerca de 14 por luta).
**Lição:** atributo vindo de equipamento é passageiro; antes de ler um atributo de um jogador recém-carregado, confira se o jogo já aplicou o equipamento.

### Despojos da luta fatal
**Problema:** a luta em que o JNPC morria contava como vitória: o monstro entrava na lista de derrotados e dava despojos e XP.
**Causa:** a luta era somada antes de a conta descobrir que a vida tinha acabado.
**Solução:** cada luta guarda como se desfazer (`Tally.loseLastFight`); a morte desfaz a última. Testado: a luta fatal ficou sem XP e sem despojos.
**Lição:** quando um resultado só se sabe no fim, deixe o passo anterior reversível.

### Dragão com chance fixa
**Problema (pedido do usuário):** a luta contra dragão era um sorteio fixo de 10%, e o equipamento não mudava nada.
**Causa:** ler os números do próprio dragão não funcionava: um dragão criado só para leitura nasce filhote (20 de vida, 1 de dano). A idade vem do ninho, na geração do mundo.
**Solução:** a pasta `jnpc_dragons` diz, para cada estrutura, o dragão com a idade e a cor (NBT gravado na cópia antes da conta) e a loot table do corpo. A luta usa a mesma conta de dano dos outros monstros. A cor precisou ir no NBT: sem ela, um dragão elétrico deixava escamas vermelhas.
**Lição:** quando um mob depende de dados da geração do mundo, crie a cópia com esses dados (NBT) antes de ler os atributos.

### JNPC desistindo da fuga
**Problema (usuário, 3ª rodada, 2026-12-08):** fugindo do ciclope, o JNPC "desistia de correr e avançava em direção a ele".
**Causa:** a fuga só valia com o mob a até `raids.flee_distance` (24) e à vista. Nos 24 blocos o JNPC esquecia a ameaça, a patrulha o levava de volta para a base, onde estava o ciclope, e ele era alcançado.
**Solução:** enquanto o mob tem o JNPC como alvo (está perseguindo), a fuga continua até `raids.chased_flee_distance` (64), mesmo sem vê-lo.
**Lição:** "fora de perigo" não é só distância: pergunte ao mob se ele ainda está atrás de você.

### Correr + pular mais lento que correr
**Problema:** com o pulo contínuo ligado, o JNPC ficava parado de tempos em tempos e o ciclope o alcançava.
**Causa:** correndo e pulando ele anda ~0,35 bloco por tick e passa metade do tempo no ar. O ponto do caminho só contava como "alcançado" a 0,5 bloco e perto do chão: ele passava por cima, voltava para pegá-lo e perdia terreno.
**Solução:** no modo correr + pular, o ponto conta como alcançado a 1,5 bloco e 2 de altura. Velocidade medida: ~7 blocos por segundo, contra 5,4 do ciclope.
**Lição:** ao mudar a velocidade de quem segue um caminho, revise também a tolerância de chegada em cada ponto.

### Cocatriz que troca de alvo
**Problema:** o JNPC corria até a cocatriz e, no meio do caminho, voltava para a patrulha.
**Causa:** a cocatriz troca de alvo a toda hora (o alvo dela fica vazio e volta, visto com um log de teste). A autodefesa só vale enquanto o mob mira o JNPC, então a luta acabava sozinha.
**Solução:** para os mobs da tag `jnpc_rush_targets`, depois de começada, a luta continua mesmo sem o mob mirar o JNPC naquele instante (desde que não seja domesticado).
**Lição:** o "alvo" de um mob de outro mod pode piscar; quando a regra depende dele, olhe por um tempo, não só no tick atual.

### Voltar ao trabalho com o perigo à vista
**Problema:** com a espera depois da fuga, o JNPC esperava 5 s e voltava para a base, onde o ciclope ainda estava, e era pego.
**Causa:** a espera tinha tempo fixo e não olhava se o perigo ainda estava lá.
**Solução:** enquanto o perigo está vivo e à vista, a espera se renova, até um teto (`raids.after_flee_max_wait_seconds`).
**Lição:** "esperar e observar" (nota do usuário) é olhar de verdade, não só contar o tempo.

### Piglins provocados pelo JNPC de ouro
**Problema:** a patrulha ativa atacava qualquer piglin, mesmo com o JNPC vestindo ouro, e provocava o bando.
**Causa:** para o código, o piglin é um monstro hostil comum (`Enemy`, não `NeutralMob`); a regra do ouro fica no cérebro do piglin.
**Solução:** com uma peça que acalma piglins vestida (`PiglinAi.isWearingSafeArmor`, a regra do próprio jogo), o piglin só é alvo se já estiver atrás do JNPC.
**Lição:** "hostil" no código nem sempre é hostil no jogo; quando o jogo tem uma regra pronta, use a dele.

### Copa fora do cubo da patrulha
**Problema:** nas árvores altas ou largas dos mods (bordo e bétula alta do Terralith, árvores do Regions Unexplored), o JNPC subia e descia a torre várias vezes e a copa ficava de pé.
**Causa:** no modo árvore, o corte só aceitava troncos dentro do cubo da patrulha (raio em volta da base, inclusive na altura); a copa saía do cubo e virava "invisível". A lista de troncos da árvore também parava na primeira folha achada.
**Solução:** a árvore é uma unidade: o cubo de trabalho cresce até cobrir todos os troncos ligados à base, mais 2 blocos de folga (`GatherBehavior.expandAreaTo`, `collectTreeLogs`, `TREE_AREA_MARGIN`).
**Lição:** um limite pensado para "onde procurar" não serve para "até onde terminar"; quando o trabalho começa dentro da área, decida se ele pode terminar fora dela.

### Copa alta sem folhas para mudas
**Problema:** depois de cortar árvores altas, o JNPC dizia que não havia folhas, com muitas à vista.
**Causa:** a busca das folhas ia só até 14 blocos acima da base (6 + a torre comum de 8), e a torre das folhas também parava em 8. Na kapok, ele ainda gastava os 60 s tentando andar até folhas fora do alcance do chão.
**Solução:** a busca vai até o tronco cortado mais alto + `gather.leaf_spread`; a torre das folhas sobe até `gather.max_tree_pillar_height`; folhas a mais de 5 blocos da base vão direto para a torre (`TreeReplantBehavior.GROUND_LEAF_HEIGHT`).
**Lição:** números pensados para as árvores do jogo base viram tetos escondidos com árvores de mods.

### Folhas de mod sem as marcas do jogo
**Problema:** a árvore de Joshua (Regions Unexplored) não era reconhecida como árvore.
**Causa:** as Joshua Leaves estão na tag de folhas, mas não têm `persistent` nem `distance`; usam uma propriedade própria `natural`. O código só aceitava `persistent=false`.
**Solução:** sem `persistent`, vale a propriedade booleana `natural`; sem nenhuma das duas, a folha conta como natural. Folha que não seca é "solta" quando não há tronco encostado nela (`GatherBehavior.isNaturalLeaves`, `TreeReplantBehavior.isLooseLeaf`).
**Lição:** "estar na tag" não garante as mesmas propriedades; confira os estados do bloco de cada mod.

### Teste que se confunde com o mod
**Problema:** no teste das árvores, o JNPC parecia ignorar árvores ou repetir o mesmo corte.
**Causa:** todas as árvores nasciam no mesmo ponto, e uma posição já entregue fica anotada por 5 min (`patrol.harvest_retry_minutes`); o script também colocava a árvore seguinte antes de o JNPC terminar a anterior.
**Solução:** no teste, `harvest_retry_minutes` em 0,1 (depois voltou a 5) e o script espera o JNPC voltar a patrulhar.
**Lição:** antes de chamar algo de defeito, confira se o próprio teste não está criando a situação.

### Log que dizia "árvore cortada" sem cortar nada
**Problema:** o log dizia "stopped cutting after 0 log(s): árvore cortada" quando a árvore nem tinha sido alcançada.
**Causa:** o motivo do fim do modo árvore era sempre o mesmo texto, qualquer que fosse o resultado.
**Solução:** sem nenhum bloco quebrado, o motivo é "a árvore não pôde ser alcançada"; senão, "nada mais da árvore ao alcance" (`GatherBehavior`).
**Lição:** um log que mente atrasa a investigação; o texto do motivo precisa vir do que de fato aconteceu.

### Entregas esquecidas no fechamento
**Problema:** a Fase 5 foi dada como fechada sem a lista de bloqueio e o baú duplo, que estavam nas entregas da fase no `DESIGN.md`.
**Causa:** o fechamento olhou o plano de etapas da fase, não as entregas do roteiro; as pendências ficavam espalhadas pelo `PROXIMOS_PASSOS.md`.
**Solução:** os dois itens foram para "Atualizações futuras" (decisão do usuário) e o `DESIGN.md` ganhou a seção "Acompanhamento das fases", com o que ficou para depois em cada fase.
**Lição:** no fechamento, confira as entregas do roteiro e mantenha um lugar só para as pendências.

---

## Antes da divulgação

### Licença herdada do template
**Problema:** o mod estava público no GitHub sob a CC0, que coloca o código em domínio público: qualquer pessoa podia copiar e republicar sem dar crédito.
**Causa:** a licença veio do template da primeira versão e ficou marcada como "a escolher", sem prazo.
**Solução:** em 2026-12-09 a licença passou a ser a **Apache 2.0**, com um arquivo `NOTICE` de autoria do mod original, a regra do nome no `README` e os dois arquivos dentro do `.jar`. As versões já publicadas continuam CC0 (uma licença dada não pode ser retirada).
**Lição:** escolha a licença antes do primeiro push público. Ela vale para o que já foi publicado, para sempre.

### O nome errado em inglês (2026-12-12)
**Problema:** o nome "I Still Here" soa como erro para quem fala inglês. Em 2026-12-09 o mod passou a se chamar **I'm Still Here**, mas o código, os recursos e o comando ainda usavam o nome antigo: o ID `i_still_here`, o pacote `dev.istillhere`, as classes `IStillHere*` e o comando `/istillhere`. E o 0.6.0-alpha já estava publicado (sem anúncio), com mundos gravando dados pelo ID antigo.
**Causa:** o ID do mod não é só um rótulo: ele vai para dentro do mundo salvo. Os attachments do jogador (`i_still_here:expedition_bag` e os outros) ficam no `playerdata`, os JNPCs longe ficam em `world/data/i_still_here/*.dat`, a config em `config/i_still_here-server.toml`, e os livros guardam os dados numa "pasta" `i_still_here` do item. Trocar o ID sem cuidado faria um mundo antigo perder a bolsa, a expedição, os lugares e os ajustes do host.
**Solução:** a troca foi feita de uma vez: ID `im_still_here`, pacote `dev.imstillhere`, classes `ImStillHere*`, pastas `data/` e `assets/` movidas com `git mv` e o comando só como `/ish` (os nomes longos deixaram de existir, decisão do usuário). A nova classe `LegacyNameMigration` faz a ponte para os mundos do 0.6.0-alpha: dá um **apelido de registro** (`addAlias`) com o nome antigo a cada attachment, copia a config e os `.dat` para o nome novo antes de o jogo os ler (sem apagar os originais) e lê os livros, a marca dos blocos suspeitos e a etiqueta dos monstros da emboscada pelos dois nomes. Testado numa cópia do mundo natural de testes: o Bob entrou sem ganhar livro novo, manteve os 6 lugares de expedição, o `playerdata` foi regravado com `im_still_here:*` e o JNPC dele leu as tarefas do livro antigo.
**Lição:** escolha o ID do mod antes da primeira versão pública. Se precisar trocar depois, não basta trocar o texto: liste tudo o que o mod grava no mundo e dê a cada coisa um caminho de leitura pelo nome antigo.

### O teste geral de estabilidade e o falso alarme da expedição (2026-12-12)
**Problema:** no teste geral (dois clientes, reinício, logins rápidos, longe, morte, eventos), três coisas pareciam erradas: (1) o jogador que entrava no meio da ida de uma expedição parecia aparecer no lugar da expedição, e não na base; (2) o `/ish list` e o `/ish debug allList` diziam "viajando para casa" em qualquer viagem; (3) o `/ish debug worktime <jogador> 9` mostrava "ritmo 70%", como se o cansaço não existisse.
**Causa:** (1) não era defeito: a linha "logged in ... at (x, y, z)" do jogo mostra a posição do `.dat`, de ANTES do teleporte do mod (`ExpeditionPlaces.onOwnerLogin` manda o jogador para a base logo depois). Além disso, sem cama, a "base" é um ponto sorteado em volta do spawn do mundo, e as terras desconhecidas do mundo novo caíram nessa mesma área, o que misturou as posições. Num teste com a floresta escura a 403 blocos, o jogador foi mesmo para a base. (2) A ficha só guarda o ponto de partida na volta para casa; o texto não olhava isso. (3) O comando calculava "agora - 9 h" no relógio do mundo e cortava o resultado para 1; num mundo com 15 min de vida, a conta dava negativa e a sessão virava a idade do mundo.
**Solução:** (1) o log do mod agora diz para onde o jogador foi mandado ("sent home to x, y, z") e a posição de agora no fim do login. (2) As viagens sem ponto de partida mostram o destino ("viajando para 64, 81, 128 (minecraft:overworld)"), como o radar. (3) O começo da sessão pode ser negativo (só o 0 é proibido, porque quer dizer "sem sessão"): 9 h dão 48% e 30 h dão 28% (70% de eficiência vezes o piso de 40%).
**Lição:** antes de chamar algo de defeito, confira de que momento é a informação do log (antes ou depois de qual passo) e repita o teste num caso em que as posições não se confundam (aqui, um lugar a centenas de blocos). E uma ferramenta de teste precisa funcionar num mundo recém-criado, que é onde os testes começam.

### O piso de 40% que dava 28% (2026-12-13)
**Problema:** o primeiro teste de verdade do cansaço (depois da correção do `worktime`) mostrou o JNPC a 28% de um jogador com 30 h de sessão, embora a regra dissesse "piso de 40%".
**Causa:** o piso (`balance.min_performance`) segurava só o cansaço, e o resultado ainda era multiplicado pela eficiência de 70%: 40% × 70% = 28%. Era o que o código e os textos diziam, mas não o que o usuário queria.
**Solução:** decisão do usuário: o piso vale para o ritmo FINAL. O `WorkPace.blockTimeMultiplier` agora corta o tempo por bloco em 1 / 0,4 = 2,5x. Com os padrões: 3 h → 61%, 9 h → 48%, 12 h → 44%, 15 h ou mais → 40%. Se o host puser a eficiência abaixo do piso, vale a eficiência (o piso nunca deixa o JNPC mais rápido). A caça não muda: lá só o cansaço conta, e ele já parava em 2,5x.
**Lição:** um "piso" precisa dizer de quê. Quando duas regras se multiplicam, escreva o exemplo com o número final que o jogador vai ver.

---

## Fase 6 — Eventos

### Contexto demais numa conversa só
**Problema:** a Fase 6 tem dez eventos. Discutir e programar todos na mesma conversa enche o contexto, que acaba resumido sozinho, e detalhes das decisões se perdem ou são "lembrados" errado.
**Causa:** cada evento traz as suas perguntas, testes e achados; somados, passam do que uma conversa guarda com folga.
**Solução:** as decisões foram gravadas no `PROXIMOS_PASSOS.md` (seção da Fase 6) e cada evento ganhou um texto de partida em `PROMPTS_FASE_6.md`, para ser feito num chat separado, um por vez, com uma sessão de testes antes de fechar.
**Lição:** decisão que vale para outra conversa vai para um arquivo do repositório antes de a conversa acabar. O arquivo é a memória; o chat não.

### Alcance do aviso do Pedido de Socorro
**Problema:** o evento pede que o jogador ouça o JNPC de longe sem vê-lo, mas o JNPC sai do mundo fora da distância de simulação, e os fogos de artifício do jogo não chegam longe.
**Causa:** nos fontes da 26.1.2, o foguete só é enviado aos clientes a até 64 blocos (`clientTrackingRange(4)`); o chifre de bode vai a 256 blocos (`Instruments.GOAT_HORN_RANGE_BLOCKS`); e o jogador falso só fica no mundo com um jogador real na distância de simulação (regra da Fase 4).
**Solução:** o evento nasce como dados; o mod toca ele mesmo o som de explosão distante dos fogos (com o volume que o cliente usa, 20) para quem está a mais de 64 blocos, o chifre com o alcance do instrumento e um sussurro no chat com a direção; o JNPC e os monstros só são criados quando o jogador chega a 48 blocos.
**Lição:** antes de prometer "dá para ouvir de longe", confira no código do jogo até onde cada coisa chega ao cliente.

### A emboscada que virava "abandono"
**Problema:** no primeiro teste, o pedido acabou como "abandonado" com o ajudante ainda lutando ao lado do JNPC.
**Causa:** o JNPC apareceu longe da área da patrulha e quis voltar para casa. A volta tem um prazo (`patrol.vanish_timeout`): passado o prazo, ele "some e viaja" mesmo com gente perto. O prazo correu durante a luta, e a saída para viajar contou como abandono.
**Solução:** com uma emboscada em andamento, o pedido de viagem volta para a fila até a luta acabar; e, depois de um pedido longe, a volta para casa virou "voltar a ser dados no lugar de antes".
**Lição:** um evento novo precisa ser conferido contra todas as saídas do mundo que já existem (distância, viagem, morte, login), não só contra a que ele mesmo criou.

### O JNPC fugindo da emboscada
**Problema:** no meio da emboscada, o JNPC largava a luta e se afastava.
**Causa:** três regras antigas do combate valiam também ali: retirada com vida baixa, desistência do inimigo (longe ou 10 s sem acertar) e a fuga dos monstros "de medo". Sem inimigo, a tarefa voltava a mandar nele.
**Solução:** a pedido do usuário, um modo de luta próprio da emboscada (`JnpcCombat.tickAmbush`): enquanto houver monstro vivo dela, o JNPC tem um deles como alvo, sem retirada, sem desistir e sem fugir.
**Lição:** regras de preservação da vida são boas no dia a dia, mas um evento com narrativa ("ele luta pela vida") pode precisar desligá-las. Nesse caso, desligue num lugar só e com nome claro.

### Emboscada de dia que nunca acontecia
**Problema:** a regra "de dia, os monstros que queimam no sol vêm de capacete" nunca era vista: todo pedido de dia ao ar livre era cancelado.
**Causa:** a lista de monstros vem do perigo da área no horário atual, e de dia, na luz, o jogo não faz nascer quase nenhum monstro: os pesos do dia saíam zerados.
**Solução:** de dia, sem nenhum monstro de emboscada no peso do dia, valem os pesos da noite do mesmo lugar.
**Lição:** quando uma regra depende de outra (capacete só existe se houver monstro de dia), teste o caso em que ela deveria aparecer, não só o caso comum.

### Cliente sem os mods do servidor
**Problema:** o cliente da Alice foi recusado pelo servidor de teste ("Incompatible client").
**Causa:** o servidor carrega os mods do pacote em `run/mods`; a pasta `run/alice/mods` estava vazia (só o Bob e o Watcher tinham os mods).
**Solução:** os mods de `run/mods` foram copiados para `run/alice/mods`.
**Lição:** cada cliente de teste tem a sua pasta; ao pôr um mod novo no servidor, ponha em todas as pastas de cliente.

### Mundo de teste para gravar vídeo
**Problema:** o primeiro mundo natural de teste nasceu numa montanha nevada, difícil de andar e lenta para o evento começar; o Bob entrou no criativo e não virou JNPC.
**Causa:** a semente é aleatória, e o ponto de nascimento do mundo cai onde o gerador quiser; o modo de jogo do Bob não seguiu o padrão do `server.properties`.
**Solução:** o mundo foi apagado e gerado de novo; antes de os clientes entrarem, o spawn foi posto numa planície (`locate biome` e `setworldspawn`, conferindo que não era água). Os jogadores de teste são postos no modo sobrevivência pelo console.
**Lição:** para gravar, prepare o cenário antes de ligar a câmera: lugar fácil de andar, modo de jogo conferido e o chat sem avisos de comando.

### O Thaumaturge derrubando o servidor no fim de uma expedição
**Problema:** no teste do Diário de Expedição, o servidor caiu quando o JNPC longe terminou a expedição e voltou ao mundo.
**Causa:** a conta longe roda no nascimento do JNPC, **antes** de ele ter conexão. Ela dispara o evento `BreakSpeed` (para os mods mudarem a velocidade de mineração), e o Thaumaturge, instalado depois dos testes da Fase 5, supõe que todo jogador tem conexão: `NullPointerException` dentro do evento, e o NeoForge passa o erro adiante.
**Solução:** `FarEvents.breakSpeed` segura o erro, usa a velocidade sem o evento e escreve um aviso no log uma vez por execução.
**Lição:** um evento disparado de forma "artificial" (fora do caminho normal do jogo) precisa aguentar mods que supõem o caminho normal. Mod novo no pacote = repetir os testes do que já passou.

### A expedição "interrompida" que tinha voltado para casa
**Problema:** o Diário contou que a aventura terminou no meio, mas o JNPC tinha acabado a expedição e voltado para casa.
**Causa:** a chegada em casa era anotada só no mundo (`ExpeditionBehavior.finishReturn`). Sem ninguém perto, o JNPC chega em casa como dados e esse código não roda; no login, o log ainda estava "em andamento" e virou "interrompida".
**Solução:** no login, uma expedição que já estava voltando (`RETURNING`) é anotada como "em casa" (`ExpeditionPlaces.onOwnerLogin`).
**Lição:** tudo que acontece "no mundo" tem um caminho paralelo "em dados". Um registro novo precisa ser ligado nos dois.

### "1 monstros" e a página que só tinha um título
**Problema:** o Diário escrevia "1 monstros acharam que eu era o jantar" e gastava uma página inteira só com o título "Sessões anteriores".
**Causa:** os trechos foram escritos no plural; e cada resumo abria uma página nova logo depois da página do título.
**Solução:** versão no singular por chave (`<chave>.one`, usada quando o número é 1) e o título na mesma página do primeiro resumo.
**Lição:** texto montado de pedaços precisa ser lido no resultado final, com números pequenos (0 e 1), não só no arquivo de trechos.

### Sessões de teste curtas demais
**Problema:** no teste da árvore pela metade, a sessão do Bob foi descartada ("shorter than the minimum") e nada apareceu no Diário.
**Causa:** o cliente de teste passou a abrir em ~50 s, abaixo do mínimo de 1 min de sessão (`events.journal_min_minutes`).
**Solução:** esperar uns 20 s antes de abrir o cliente de novo. A regra ficou como está (foi decisão do usuário).
**Lição:** quando uma regra tem um mínimo de tempo, o roteiro de teste precisa respeitá-lo; senão o teste prova a regra do mínimo, não a funcionalidade.

### O mapa do naufrágio que apontava para perto da base
**Problema:** antes do evento 3, uma expedição a um naufrágio já podia trazer um mapa do tesouro (o baú do mapa do jogo sempre tem um), mas o X ficava perto da base, não do naufrágio; expedições seguidas traziam mapas do mesmo tesouro.
**Causa:** a função do mapa (`minecraft:exploration_map`) procura o tesouro mais perto da **origem do sorteio**, e o `FarWork.rollChest` usava como origem a posição de quem recebe na hora da conta longe (no login, o jogador na base). E o tesouro mais perto de um lugar é sempre o mesmo.
**Solução:** o sorteio dos baús usa o mundo e o ponto do lugar da expedição; o mod lê o X gravado no mapa (`map_decorations`, chave "+") e guarda os tesouros já mapeados de cada jogador (`TreasureMapMemory`), descartando o mapa repetido no sorteio.
**Lição:** loot tables podem depender de onde são sorteadas (mapas, condições de bioma). Ao sortear "de longe", passe a origem do lugar que a loot table imagina, não a de quem recebe.

### A busca do tesouro trava o servidor
**Problema:** medida no mundo natural (2026-12-10), a busca do tesouro leva de 0,4 a 1,4 s, com o servidor parado.
**Causa:** `findNearestMapStructure` olha chunk a chunk até 50 chunks, no fio principal, calculando onde as estruturas nasceriam.
**Solução:** o tesouro mais perto de cada lugar fica guardado depois da primeira busca; o complemento do evento não busca de novo um lugar já conhecido. A busca dos baús do jogo continua (é a mesma que o jogo faz quando um jogador abre o baú), no máximo uma vez a cada 24 h por lugar.
**Lição:** "pode ser lento" vira número antes do código: um comando de teste que mede o tempo resolveu a dúvida em minutos.

### Naufrágios no fundo do mar que nunca eram desbloqueados
**Problema:** no teste do evento 3, o jogador ficou dentro de um naufrágio no fundo do oceano e o lugar não era desbloqueado; só foi, sem nenhum baú na foto, com o jogador **no ar**, em y 95. O naufrágio encalhado também saiu só com um dos baús.
**Causa:** naufrágios e ruínas do oceano nascem numa altura provisória e só descem até o fundo (ou a praia) quando o chunk é montado. As peças atualizam a própria caixa nessa hora, mas `StructureStart.getBoundingBox()` guarda a caixa calculada da primeira vez, ainda na altura provisória. O `ExpeditionPlaces` usava essa caixa para o "jogador está dentro" e para procurar os baús.
**Solução:** `ExpeditionPlaces.currentBox`: a união das caixas das peças (o que o próprio jogo usa no predicado de estrutura). Achado com o predicado `location_check` do jogo varrendo uma grade de pontos pelo console.
**Lição:** uma caixa "guardada" pode ficar velha. Quando algo do jogo diz que você está numa estrutura e o mod discorda, compare as duas fontes (aqui, a caixa da estrutura e as caixas das peças).

### O servidor que parava sozinho no teste
**Problema:** no teste do evento 3, com o Bob deslogado e ninguém online, o JNPC ficou parado no meio da viagem.
**Causa:** o servidor da 26.1 se pausa depois de 60 s vazio (`pause-when-empty-seconds` no `server.properties`); sem ticks, nada anda.
**Solução:** manter o cliente Watcher (espectador) conectado durante os testes longe.
**Lição:** um teste "sem jogadores" precisa de alguém online que não atrapalhe; um espectador longe do JNPC serve.

### A previsão do fim e o cálculo de verdade com um evento que muda o tempo (evento 4)
**Problema:** o Acampamento muda o tempo longe (menos lutas, trabalho parado, vida e comida). A previsão do fim é feita na saída para longe e o cálculo de verdade na volta; se as regras comuns dos eventos (teto, cooldown) mudassem no meio (um Pedido de Socorro nascendo com o JNPC longe), as duas contas dariam resultados diferentes.
**Causa:** a resposta "pode acampar?" dependia do estado dos eventos na hora de cada conta.
**Solução:** a permissão é decidida uma vez, com o relógio do começo da sessão longe, e gravada no `events.dat` (`CampGate`) até a volta; o sorteio de cada noite usa a semente da sessão mais o número da noite; as lutas puladas no acampamento saem de um sorteio próprio ("afinamento": tirar lutas ao acaso equivale a sorteá-las com a frequência multiplicada).
**Lição:** num cálculo que precisa se repetir igual, congele as entradas que podem mudar entre uma conta e outra, e grave o que foi congelado.

### O jogador que não levava dano no teste
**Problema:** no teste do evento 4, `/damage Bob 10` e a poção de dano instantâneo não tiravam vida do Bob.
**Causa:** na 26.1.2, o jogador fica invulnerável até o cliente avisar que terminou de carregar o mundo (`ServerPlayer.isInvulnerableTo`, `hasClientLoaded`); o cliente de teste, em segundo plano, não tinha avisado.
**Solução:** para deixar o JNPC "ferido" no teste, a vida máxima do Bob foi para 40 (`attribute ... max_health base set 40`), com a vida em 20, e voltou a 20 no fim.
**Lição:** quando um comando "funciona" (a mensagem aparece) mas nada muda, procure nos fontes a regra que o ignora em silêncio.

### O comando de teste que exigia um jogador
**Problema:** `/ish debug event 4 Bob` no console do servidor respondia "use este comando no jogo".
**Causa:** o comando de eventos checava se quem digitou era um jogador antes de olhar o número do evento; o Pedido de Socorro precisa disso (nasce perto de quem digita), o Acampamento não.
**Solução:** o evento 4 é tratado antes dessa checagem.
**Lição:** checagens de um caso não devem barrar os outros: valide perto de quem precisa da validação.

### A expedição que não terminava no fim previsto (evento 5)
**Problema:** no teste do evento 5, o JNPC voltou ao mundo no fim previsto da expedição, mas não foi para casa: saiu de novo para longe "sem fim previsto" e ficou preso como dados até o jogador entrar.
**Causa:** o relógio longe (`FarClock.simulate`) só marcava o fim da expedição dentro do laço, numa volta depois de o trabalho chegar ao limite. Quando o JNPC voltava exatamente no tick do fim previsto, o laço acabava (o tempo pedido tinha chegado) antes dessa volta: o trabalho estava todo feito, mas a expedição continuava "em andamento".
**Solução:** depois do laço, se o trabalho da expedição chegou ao limite e nenhum fim foi marcado, o fim da expedição é marcado ali.
**Lição:** num laço que avança o tempo, confira o que acontece quando o limite cai exatamente no último instante: a condição de saída do laço pode vencer a condição que marcava o resultado.

### A trovoada que o jogador pula dormindo (evento 5)
**Problema:** a tempestade do JNPC segue o clima real, mas dormir ou `/weather clear` acabam com a trovoada; o usuário quis que a tempestade, uma vez começada, ficasse no cálculo ("Time Skip do jogador").
**Causa:** o clima da 26.1.2 é um só para o servidor e muda na hora em que alguém dorme (`resetWeatherCycle`).
**Solução:** quando a trovoada pega o JNPC, a janela (começo e fim) é calculada com o tempo que o jogo sorteou para ela e gravada no `events.dat` (`StormGate`), no relógio do servidor ligado, que dormir não pula; a previsão e o cálculo de verdade leem a mesma janela.
**Lição:** quando um efeito depende de algo que o jogador pode mudar na hora, grave o efeito no momento em que ele começa, em vez de reler a causa depois.

### A tag que a foto já resolvia (evento 6)
**Problema:** a proposta do Achado de exploração previa uma tag de datapack para ligar cada estrutura à loot table do baú dela, o que daria trabalho a quem monta o servidor (uma linha por estrutura, de cada mod).
**Causa:** a proposta foi escrita antes de olhar o que os dados do mod já guardavam.
**Solução:** a "foto" de cada estrutura desbloqueada (`ExpeditionPlace.chests`, da Fase 5) já guarda as loot tables reais dos baús fechados, inclusive as do Lootr. O achado sorteia direto dessas tabelas, sem tag, e vale para estruturas de qualquer mod.
**Lição:** antes de criar um dado novo (tag, config, arquivo), confira se o próprio mod ou o jogo já o tem guardado.

### O comando de teste que responde depois (evento 6)
**Problema:** o achado forçado só acontece na próxima conta longe, então a resposta do `/ish debug event 6` não podia dizer o que veio.
**Solução:** o resultado fica guardado na memória e a próxima chamada do comando o mostra ("Último achado forçado: 8x Carrot de minecraft:shipwreck"), além do log.
**Lição:** quando o efeito de um comando acontece mais tarde, guarde o resultado para mostrá-lo na próxima consulta, em vez de mandar o usuário procurar no log.

### O bloco suspeito que o Lootr disfarçava de baú (evento 7)
**Problema:** no teste, as ruínas de trilha apareceram com zero blocos suspeitos e com duas "tabelas de baú": as de arqueologia (66 comuns e 24 raras).
**Causa:** o Lootr troca também os blocos suspeitos das estruturas pelos dele (`lootr:brushable_block`). O bloco dele responde ao mesmo método do Lootr que a foto já usava para reconhecer os baús do Lootr (`getDataLootTable`), e a foto perguntava "é baú?" antes de "é bloco suspeito?". O bloco suspeito do jogo era lido certo, mas no modpack ele quase não existe.
**Solução:** a foto pergunta primeiro se o bloco é suspeito, pela classe do bloco do jogo que o do Lootr estende (`BrushableBlock`), sem citar o Lootr no código; a loot table vem do NBT (bloco do jogo) ou do método do Lootr (bloco dele). A correção também tirou as tabelas de arqueologia da lista de baús, que os eventos 3 e 6 usam.
**Lição:** teste com os mods do modpack alvo. Um mod que "toma conta" de um tipo de bloco (o Lootr com baús) pode tomar conta de outros parecidos, e uma detecção pelo nome de um método pega mais coisas do que se espera. Quando dois testes podem dar certo para o mesmo bloco, a ordem deles é uma decisão, e merece um comentário.

### O bloco colocado à mão que não aparecia (evento 7)
**Problema:** depois que o usuário colocou cascalho suspeito nas ruínas, a busca por `minecraft:suspicious_gravel` em volta não achou nenhum bloco.
**Causa:** o Lootr troca o bloco colocado pela versão dele, sem a loot table. A marca do mod (dados persistentes do NeoForge) foi gravada no bloco do Lootr e continuou lá.
**Solução:** nenhuma mudança: a busca por blocos com `NeoForgeData` mostrou a marca nos blocos do Lootr, e a contagem da foto continuou a mesma (66 + 24).
**Lição:** para conferir uma marca, procure pela marca, não pelo nome do bloco. Outro mod pode ter trocado o bloco no caminho.

### O comando de teste que se perdia na viagem (evento 8)
**Problema:** a ajuda do golem forçada com `/ish debug event 8` antes de o Bob sair não aconteceu: na volta, a ajuda que apareceu veio do sorteio de 10%, sem o "(forced)".
**Causa:** a expedição tem duas sessões longe: a viagem de ida (uma sessão) e a chegada sem ninguém perto (outra, aberta sem passar pela conta da volta). A marca do comando ficava gravada na primeira e a segunda não a herdava.
**Solução:** uma marca "forçado" ainda não usada vale para a próxima sessão longe, seja qual for. Depois veio o problema contrário: a marca valia de novo em todas as sessões seguintes, porque a volta só apagava a permissão da própria sessão. Agora toda conta aplicada apaga a permissão gravada (`GolemHelpEvent.onApplied`).
**Lição:** uma marca que precisa atravessar várias sessões precisa de um único lugar que a consuma. Teste o caminho completo (sair, viajar, chegar, voltar) e também a sessão seguinte, para ver se a marca sumiu.

### A vila de verdade que precisa de aldeão (evento 8)
**Problema:** no teste da vila de verdade, camas e sino colocados com aldeões em volta não faziam a base contar como vila.
**Causa:** para o jogo (`ServerLevel.isVillage`), um ponto só é vila perto de um ponto de aldeão **ocupado** (cama, sino ou local de trabalho que um aldeão reivindicou). Em 5 min os aldeões não tinham pegado as camas.
**Solução:** nenhuma mudança no mod: uma composteira ao lado de um aldeão sem profissão foi reivindicada em segundos (ele virou fazendeiro), e a base passou a contar como vila.
**Lição:** antes de montar um cenário de teste com mobs, confira nos fontes o que o jogo exige (aqui, ponto ocupado, não só colocado) e escolha o caminho mais rápido para chegar lá.

### O trabalho longe que aparecia como "0 itens" (evento 9)
**Problema:** no teste da expedição do Retorno triunfal, o trabalho longe quebrou 587 blocos e o log disse "0 item(s) in the bag". O registro da expedição também ficou com 0 itens, e por isso o evento recusou a volta ("far work was not good enough"). Mas a bolsa tinha os 664 itens. Os logs antigos mostravam o mesmo nas voltas pelo "fim previsto da sessão longe" desde a Fase 5.
**Causa:** a conta longe roda às vezes com o jogador real (no login) e às vezes com o próprio JNPC (quando ele volta ao mundo: fim previsto, jogador chegando perto, reinício). Com o JNPC, o tratador do próprio mod (`ExpeditionBag.onBlockDrops`, que manda para a bolsa o que um JNPC quebra) também agia dentro do evento de drops simulado. Ele levava os itens para a bolsa por fora da conta, e o `FarWork` ficava com a lista vazia: nada contado, nada no Diário. Nada se perdeu nem duplicou (o XP também só entrava uma vez). Um log temporário mostrou a diferença: 632 itens da loot table, 1 depois do evento.
**Solução:** `onBlockDrops` e `onLivingDrops` não agem durante a conta longe (`FarEvents.isSimulating()`). Quem guarda, conta e anota é quem chamou (`FarWork`, `FarCombat`). O comentário do `FarEvents`, que dizia "longe, é o jogador real", foi corrigido.
**Lição:** quando um mesmo código roda com dois "donos" diferentes (aqui, jogador real ou JNPC), teste os dois caminhos. E desconfie de um contador zerado com o resultado certo: algum outro caminho está fazendo o trabalho sem avisar.

### A expedição que terminava no encontro do caminho (evento 9)
**Problema:** com a contagem corrigida, a volta da expedição continuou recusada. A conta era a das pilhas da bolsa, não a da expedição.
**Causa:** um jogador encontrou o JNPC no caminho de volta. O fim da expedição (o log fechado como "voltou para casa") foi registrado nesse encontro, e o JNPC andou o resto. Na chegada a pé, o cérebro já não sabia que ela vinha de uma expedição.
**Solução:** na chegada, o `TriumphantReturn` pergunta ao próprio log da expedição: acabou em casa, nesta sessão e ainda não foi avaliada numa chegada? Uma marca na memória (`EVALUATED_EXPEDITIONS`) impede avaliar a mesma volta duas vezes.
**Lição:** quando um fato pode acontecer em mais de um momento (aqui, o fim da expedição: no encontro ou na chegada), guarde-o num lugar só e leia de lá. Não dependa de quem estava olhando no instante.

### A saudação que se repetia (evento 10)
**Problema:** no teste da Saudação, o JNPC cumprimentava o mesmo jogador várias vezes por minuto, às vezes com o jogador parado.
**Causa:** duas coisas juntas. A config de teste tinha os cooldowns zerados, para cada aproximação gerar uma saudação. E a regra era "o jogador ENTROU no raio de 8 blocos", mas quem se mexia era o próprio JNPC: a patrulha (raio de 8) o fazia entrar e sair dos 8 blocos em volta de um jogador parado, e cada volta contava como uma chegada nova.
**Solução:** a "bandeira de cumprimento" (pedido do usuário): uma interação, cumprimentar ou responder, por jogador a cada aparição do JNPC no mundo. A lista fica no `JnpcBrain`, que nasce com cada aparição, então "abaixar a bandeira" é só a lista começar vazia. Os cooldowns continuam por cima dela.
**Lição:** um gatilho de "chegou perto" precisa valer quando os DOIS lados se mexem. E teste com os freios desligados: é assim que o spam aparece antes de chegar a um servidor de verdade.

### O cliente de teste sem os mods (evento 10)
**Problema:** o primeiro `runClient` do teste foi recusado pelo servidor ("Incompatible client"), com canais de mods faltando (Item Collectors, Simple Magnets, Artifacts).
**Causa:** o log do cliente listava só o I Still Here, o Minecraft e o NeoForge: a pasta `run/client/mods` recebeu os mods depois de o cliente já ter aberto (a pasta tinha a data de alguns segundos depois).
**Solução:** abrir o cliente de novo, que leu os 59 mods.
**Lição:** com "Incompatible client" ou canal faltando, olhe primeiro a lista de mods no começo do log do cliente ("Mod List"), antes de desconfiar do código.

### Os monstros que sumiam da emboscada (fechamento)
**Problema:** o log anunciava 6 ou 7 monstros na emboscada do Pedido de Socorro, e 3 segundos depois só 4 estavam vivos.
**Causa:** o JNPC de diamante mata cerca de um monstro por segundo. A conta estava certa, mas o log não dizia nada sobre as mortes. Na investigação apareceu um risco de verdade: um monstro que sai do mundo sem morrer (apagado por outro mod, levado para outra dimensão ou para um chunk descarregado) não dispara o evento de morte e ficava na lista para sempre, então a emboscada nunca acabava.
**Solução:** cada morte vai para o log com a causa e quem matou. A cada tick, o monstro que não está mais no mundo sai da lista e do total, com uma linha no log.
**Lição:** antes de chamar uma conta de errada, ponha no log cada coisa que muda o número. E toda lista de entidades que espera "todas morrerem" precisa de um caminho para as que somem sem morrer.

### O depósito trocado pela volta a pé (fechamento)
**Problema:** no teste dos baús temporários, o JNPC voltou da expedição, encontrou um jogador no caminho, andou até a base e ficou parado, sem guardar a bolsa.
**Causa:** ao reaparecer, o cérebro relê o livro, vê a expedição acabada e começa a levar a bolsa ao Baú de Expedição. Logo depois, o código do encontro no caminho mandava "terminar a viagem a pé", e isso trocava o depósito pela volta para casa. Nada se perdia, porque a bolsa ia para o jogador no login.
**Solução:** com um depósito já começado, a volta a pé o mantém. O depósito já anda até o baú, que fica na base.
**Lição:** quando duas partes do código dão uma ordem ao JNPC no mesmo instante, a última apaga a primeira sem avisar. Confira o que já estava em andamento antes de trocar o comportamento.

### "Guardei no Baú de Expedição" (fechamento)
**Problema:** o Diário dizia que os itens foram para o Baú de Expedição quando eles tinham ido para os baús temporários ao lado dele.
**Causa:** os dois depósitos usam a mesma função (`ExpeditionChest.deposit`), e ela avisava o Diário sem dizer qual baú era. Cada baú temporário ainda contava como mais uma "ida" ao baú.
**Solução:** a função passa a dizer se o baú é temporário. O Diário conta esses itens à parte, com o trecho `deposits.temporary`, e não conta uma ida a mais.
**Lição:** quando uma função é reaproveitada para um caso parecido, confira o que ela avisa aos outros. O aviso pode estar falando só do caso original.

### A batata venenosa (fechamento)
**Problema:** num teste do evento 3, o JNPC comeu uma batata venenosa trazida do baú de suprimentos de um naufrágio.
**Causa:** a lista de comidas que ele nunca come (tag `jnpc_inedible`) não tinha a batata venenosa. Antes da Fase 6, ele nunca tinha recebido uma.
**Solução:** a batata entrou na tag. A regra é a mesma ao vivo, longe e na comida de dentro das mochilas.
**Lição:** um evento que traz itens novos para a bolsa (baús de estruturas) também testa as regras antigas. Vale olhar o que ele faz com cada item que chega.

### O teto de eventos que passava de 3 (fechamento)
**Problema:** no teste do fechamento, uma sessão terminou com 4 eventos e o teto era 3.
**Causa:** o acampamento e a Ajuda do golem acontecem dentro da conta longe, mas só são contados quando ela é aplicada, na volta. Na saída, cada um olhava o teto como estava naquela hora e os dois eram liberados. Uma tempestade no meio também via o teto "vazio".
**Solução:** as vagas que sobram no teto são divididas dentro da conta (`EventSlots`): o primeiro a acontecer pega a vaga. O que a previsão calculou fica gravado como reserva, e a tempestade e o Pedido de Socorro contam as reservas. Na volta, as reservas viram as da conta de verdade.
**Lição:** um limite só funciona se todo mundo que o consome o veja na mesma hora. Quando um evento é decidido num momento e contado em outro, reserve a vaga no momento da decisão.

### A viagem depois do Pedido de Socorro (fechamento)
**Problema:** depois de um Pedido de Socorro perto de um jogador, o JNPC que estava numa expedição fazia uma viagem de 1 200 blocos do ponto do pedido até o lugar da expedição.
**Causa:** ao aparecer no ponto do pedido, o cérebro releu o livro, viu que o JNPC não estava no lugar e começou a expedição de novo, pedindo a viagem. Nos testes do evento 1 o JNPC patrulhava, por isso não apareceu.
**Solução:** com o "lugar de antes" do pedido gravado, a expedição continua a mesma, e o pedido de viagem vira a volta aos dados no lugar de antes.
**Lição:** um evento que tira o JNPC do lugar precisa ser testado com cada tarefa, não só com a mais simples.

### A ferramenta de teste que apagava a tempestade (fechamento)
**Problema:** com `/ish debug farclock`, a tempestade era contada no teto e no cooldown, mas não aparecia na conta nem no Diário.
**Causa:** o comando adianta o relógio mudando o começo da sessão longe (farSince), e as permissões gravadas (acampamento, golem, tempestade) são procuradas por esse valor.
**Solução:** o comando muda junto a chave das permissões.
**Lição:** uma ferramenta de teste que mexe numa chave precisa mexer em tudo que usa essa chave. Senão o teste mostra um defeito que o jogo não tem, ou esconde um que tem.

### O login que cancelava a emboscada (pendências do evento 1, 2026-12-28)
**Problema:** o jogador do JNPC entrou no meio da emboscada e o pedido acabou como "cancelado, o JNPC saiu", sem olhar quantos monstros tinham morrido. Com quase todos mortos, o ajudante perderia a recompensa.
**Causa:** no login, o JNPC sai do mundo antes de o jogador real entrar, com até cerca de 1 s entre as duas coisas. A checagem do pedido roda 1 vez por segundo: quando caía nesse intervalo, não achava o JNPC e cancelava. A regra dos 50% fica no evento de login, que chegava tarde.
**Solução:** com um login desse jogador em andamento (`JnpcManager.isLoggingIn`), a checagem espera, e o evento de login decide.
**Lição:** a troca do JNPC pelo jogador não é instantânea. Todo código que roda por tempo e procura o JNPC precisa saber distinguir "sumiu" de "está sendo trocado". E um erro que depende do instante pode passar em vários testes antes de aparecer.

### O dano que a absorção escondia (pendências do evento 1, 2026-12-28)
**Problema:** com corações de absorção (maçã dourada, poção), o JNPC apanhava e o bônus do Pedido de Socorro continuava quase cheio.
**Causa:** o evento de dano do NeoForge informa o dano que chegou à vida, já sem a parte que a absorção segurou.
**Solução:** o mod soma também a parte absorvida (`getReduction(ABSORPTION)`). No teste, 12,8 de dano contado com 12 pontos de absorção: bônus de 5,4%, em vez de uns 14%.
**Lição:** "dano" tem vários números no caminho do golpe. Antes de usar um, veja em que ponto da conta ele é medido.

### A trovoada que o acampamento apagava (pendências do evento 5, 2026-12-28)
**Problema:** uma trovoada que começava com o JNPC acampado era descartada inteira. Se ela continuasse depois do acampamento, ele trabalhava normalmente no meio da trovoada.
**Causa:** a trovoada é sorteada uma vez só, no instante em que é vista. Nesse instante ele estava acampado, e a regra "os dois nunca juntos" a marcava como passada.
**Solução:** a janela da tempestade passa a começar no fim do acampamento, que já está gravado na previsão. Uma sobra de menos de 1 minuto não conta.
**Lição:** quando dois eventos não podem acontecer juntos, decida também o que acontece com a parte que não se sobrepõe.

---

### A caminhada que parava no meio (pendências do evento 9, 2026-12-28)

- **Problema:** com o lugar do trabalho a poucos blocos da base e ninguém perto, o JNPC às vezes virava dados no meio da caminhada para casa. A expedição não era encerrada e o livro parava até alguém chegar perto.
- **Causa:** uma corrida entre a caminhada e o prazo de 5 s sem jogador perto (`far.vanish_delay`). Quem chegava antes não mostrava o defeito.
- **Solução:** se o prazo vence no meio da caminhada, o resto do caminho vira uma viagem comum.
- **Lição:** para repetir um defeito que só aparece às vezes, vale encurtar o prazo da corrida (aqui, 1 s).

### O JNPC que encarava o chão (2026-12-28)

- **Problema:** parado, o JNPC olhava para o chão; andando, olhava para a frente. Achado pelo usuário, com fotos.
- **Causa:** o NeoForge dispara o `EnderManAngerEvent` antes de o jogo conferir o olhar, para todo homem do Fim a até 64 blocos. O mod entendia o evento como "ele está me encarando" e virava a cabeça para os pés do mob, em geral numa caverna embaixo. Andando, o navegador endireitava a cabeça a cada tick.
- **Solução:** o mod confere se o JNPC aponta para a cabeça do mob e o enxerga antes de desviar (`GazeGuard.isStaringAt`).
- **Lição:** o nome de um evento não diz quando ele dispara; é preciso ler no código do jogo o ponto exato. Uma correção parecida de 2026-12-13 cobriu só o outro caminho.

### A expedição que recomeçava e a que atravessava o portal (2026-12-28)

- **Problema:** com um jogador perto do lugar, a viagem recomeçava a cada 2 s, zerando o trabalho; no Nether, o JNPC ia parar no mundo normal.
- **Causa:** a chegada contava a altura (lugar numa caverna, JNPC na superfície); e o portal, que não tem colisão, passava por espaço livre.
- **Solução:** chegada medida só na horizontal; portal não é chão seguro.
- **Lição:** a primeira correção do portal passou no teste, mas pôs o JNPC em cima da moldura. Confira o lugar exato, não só se o defeito sumiu.

### Os minérios que rendiam duas vezes (2026-12-29)

- **Problema:** cada visita de um jogador ao lugar da expedição fazia os mesmos minérios renderem de novo.
- **Causa:** longe, nada é quebrado no mundo, e cada conta usava a foto inteira do lugar.
- **Solução:** a expedição guarda o que já rendeu, e a conta seguinte desconta.
- **Lição:** ao corrigir uma conta, procure quem guarda uma cópia do dado. O Pedido de Socorro guardava a anotação antiga e devolveria o lugar cheio por outro caminho.

### O JNPC que ia e voltava diante do jogador (2026-12-29)

- **Problema:** depois de fugir de um jogador, o JNPC esperava 5 s, voltava, via o jogador e fugia de novo: 5 idas e voltas em 30 s.
- **Causa:** a espera era mais curta que o medo (30 s depois do último golpe).
- **Solução:** com um jogador, ele espera longe até o medo passar e volta uma vez só.
- **Lição:** quando dois relógios cuidam do mesmo comportamento, um precisa conhecer o outro.

### O JNPC que não era empurrado (2026-12-29)

- **Problema:** golpes de jogadores machucavam o JNPC sem empurrá-lo.
- **Causa:** quando um jogador acerta outro, o servidor manda o empurrão para o computador da vítima e desfaz a velocidade do lado dele. O JNPC não tem computador do outro lado.
- **Solução:** o JNPC não liga a marca que faz o jogo desfazer a velocidade (`JnpcPlayer.markHurt`).
- **Lição:** com um jogador falso, desconfie de tudo que o servidor entrega para o cliente resolver (o dano de queda já tinha sido assim).

### As viagens para casa sem motivo (2026-12-29)

- **Problema:** patrulhando a base, o JNPC sumia por 8 s e "viajava para casa" de 36 blocos.
- **Causa:** ele parava por acaso dentro do portal do Nether ao lado da base e atravessava. A primeira suspeita (uma caverna) estava errada: a distância registrada era a mesma das voltas do Nether.
- **Solução:** a primeira correção proibia atravessar portais; o usuário preferiu manter a travessia e fazer o JNPC sair do portal quando para nele.
- **Lição:** prefira corrigir o acidente a tirar a capacidade.

### O baú trancado que derrubava o servidor (2026-12-29)

**Sintoma:** com o Baú de Expedição trancado, o servidor caía quando o JNPC voltava de longe com a bolsa cheia, e podia cair de novo a cada religada.
**Causa:** a conta do tempo longe roda antes de o JNPC ganhar a conexão. O jogo tentava mandar a ele a mensagem "o baú está trancado" por uma conexão que ainda não existia.
**Solução:** `JnpcPlayer` ignora mensagens e sons enquanto não tem conexão, e um erro na conferência da permissão (por exemplo, de um mod de claim) vira recusa, antes de qualquer item sair da bolsa.
**Lição:** código que roda antes de o jogador falso estar completo não pode supor que ele tem conexão.

### O golpe de espada que acertava o aldeão (2026-12-29)

- **Problema:** o modo agressivo nunca escolhe um aldeão como alvo, mas o aldeão perdia vida.
- **Causa:** o golpe em área da espada, regra do próprio jogo, fere quem está ao lado do alvo.
- **Solução:** o evento `SweepAttackEvent` do NeoForge desliga o golpe em área quando alguém que não é inimigo está perto.
- **Lição:** não basta escolher bem o alvo; confira também quem mais o ataque alcança.

### O JNPC que sumia quando o login caía no meio (2026-12-29)

- **Problema:** o jogo do dono caía no carregamento e o JNPC não estava mais no mundo.
- **Causa:** o JNPC sai assim que o login começa, para não haver dois jogadores iguais, e a ficha era apagada ali, antes de o jogador entrar de fato.
- **Solução:** a ficha fica guardada até o login terminar; se a conexão some antes, o JNPC renasce com ela.
- **Lição:** só apague um estado quando o próximo já estiver garantido.

## Lições gerais

1. **Não invente API.** Toda classe e método foi conferido nos fontes da 26.1.2 (`build/moddev/artifacts/minecraft-patched-*-sources.jar`) e na lista de eventos do jar do NeoForge.
2. **Evento primeiro, mixin por último.** Cada mixin do mod explica no cabeçalho por que não há evento.
3. **Orientado a dados.** Nada de ID fixo no código: tags, loot tables e config. O podzol mostrou por quê: uma tag do mod corrigiu o problema sem mexer na regra.
4. **Teste de verdade, com casos extremos.** Bolsa de 1 espaço, baú quebrado, servidor reiniciado no meio, jogador num morro. A maioria dos problemas acima só apareceu assim.
5. **Ver o que acontece.** O cliente Watcher (espectador) mostrou problemas que o log não mostrava: o JNPC cavando embaixo dos pés, os troncos flutuando e a copa inteira sendo quebrada.
