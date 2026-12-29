# I'm Still Here — o que o JNPC faz e o que está planejado

Lista para a **demonstração final com o Watcher** antes do primeiro grande release: cada item da parte 1 vira uma cena, na ordem em que aparece. A parte 2 lista o que ainda vai ser feito.

Este arquivo é atualizado a cada etapa. Regras detalhadas: `DESIGN.md`. Andamento e decisões: `PROXIMOS_PASSOS.md`. A mesma lista contada fase por fase, com os testes pendentes agrupados por sessão: `STORYLINE.md`.

Legenda: ✅ feito e testado · 🟡 feito, mas com teste pendente · ⬜ planejado

> **Versão: Minecraft 1.21.1 (All The Mods 10), desde o port de 2026-12-13** (branch `neoforge-1.21.1`; plano em `PLANO_PORT_1.21.1.md`). As marcas ✅ valem na 1.21.1: os testes de aceite das Fases 1 a 6 e o teste com uma seleção de mods do ATM 10 foram refeitos no port (resultados no `HISTORICO.md`). O que ainda falta testar na 1.21.1 está no "Acompanhamento das fases" do `DESIGN.md` (linhas "Port 1.21.1").

---

## Parte 1 — O que o JNPC já faz (roteiro da demonstração)

### Cena 1. Nascer e sumir (Fase 1)
- ✅ O jogador sai do servidor e o personagem continua no mundo como JNPC, com a mesma skin, o mesmo inventário e o mesmo equipamento.
- ✅ O JNPC não aparece no TAB nem gera "entrou/saiu do jogo" no chat, e não ocupa vaga no limite de jogadores.
- ✅ Quando o jogador volta, o JNPC some e o jogador aparece onde o JNPC estava, sem duplicar nem perder itens.
- ✅ O JNPC sobrevive a um reinício e a um crash do servidor e é recriado no próximo início.
- ✅ Jogador banido ou fora da whitelist não gera JNPC; entrar e sair rápido não deixa JNPC sobrando. Se a conexão cai no meio do login, o JNPC volta (2026-12-29).
- ✅ Quem sai no modo criativo ou espectador não vira JNPC.
- ✅ O JNPC não pega itens, XP nem flechas do chão e não ganha conquistas em nome do jogador.

### Cena 2. O livro To Do List (Fase 2)
- ✅ O livro é entregue no primeiro login e pode ser refeito por crafting (livro + pena + carne, grade 2x2).
- ✅ Uma tarefa por linha, em português ou inglês. A ordem das linhas é a prioridade. Linha com erro é avisada no chat e ignorada.
- ✅ Shift + botão direito num baú com o livro escolhe o Baú de Expedição, só se o jogador puder abrir esse baú.

### Cena 3. Patrulhar (Fases 2 e 3)
- ✅ `patrulhar [raio] [pacifico|ativo]`: anda em volta da base (cama, âncora ou spawn).
- ✅ **Colheita:** colhe só o que está maduro e replanta com a semente da própria colheita. Cana, bambu e cacto ficam com a base; melão e abóbora ficam com o caule.
- ✅ **Árvores:** corta só árvores naturais (troncos ligados a folhas naturais, sobre solo de árvore, inclusive podzol). Quebra as folhas até ter a muda e replanta a espécie certa. Árvore 2x2: quebra folhas só até ter as 4 mudas; com menos, fica reservada. O pinheiro gigante nunca é replantado (espalha podzol); as mudas ficam na bolsa.
- ✅ **Árvores altas 2x2:** sobe por uma escada caracol aberta dentro do tronco e corta tudo na descida, como um jogador. Corta os galhos ao alcance de dentro do tronco; a ponta de um galho escondida atrás de folhas (até 3) é destapada antes. Tronco fino alto: torre de blocos de até 24 (`gather.max_tree_pillar_height`).
- ✅ **Árvores de mods (testadas em 2026-12-08):** Terralith, Regions Unexplored, Croptopia, EvilCraft, Integrated Dynamics, Occultism, Ars Magica, Thaumaturge, Aether II, Undergarden e Allthemodium. A árvore é cortada inteira mesmo com a copa fora do raio da patrulha; a busca de folhas vai até o topo da árvore; folhas de mod sem as marcas do jogo (ex.: Joshua) são reconhecidas. Ficam de fora: árvores de cogumelo (validação manual no futuro), árvores sem folhas (edelwood) e partes de árvores gigantes acima dos limites (sequoia, greatwood).
- ✅ **Replantio da selva gigante:** testado numa plataforma de arenito e grama; com as 4 mudas, para as folhas e planta o 2x2.
- ✅ **Corte interrompido:** se o JNPC sai do mundo no meio de uma árvore, desce para o chão antes e, na volta, termina a mesma árvore pelos mesmos degraus.
- ✅ **Torre de blocos:** para alcançar troncos e blocos altos, sobe colocando blocos embaixo de si (da bolsa e, se ela não tiver, do inventário do jogador; terra, pedras, pedregulho e tábuas) e depois desmonta a torre. Cada bloco volta para onde saiu. Do topo, sobe mais quando um tronco revelado ainda está alto.
- ✅ **Pontes agachado:** quando um bloco-alvo fica do outro lado de um buraco ou da água, o JNPC anda até a beira, agacha e põe blocos à frente como um jogador (mesmos blocos da torre, até `gather.max_bridge_length`, padrão 12). Ponte feita para alcançar troncos é desmontada depois do trabalho: ele volta pela ponte tirando um bloco por vez e termina no chão firme; cada bloco volta para onde saiu. A ponte temporária fica gravada com o personagem: depois de um crash, de um reinício ou de uma ida para longe, o JNPC volta e a desmonta. Ponte para outro bloco (ex.: minério do outro lado de uma ravina) fica no mundo.
- ✅ **Patrulha ativa:** caça animais comestíveis fora de cercados, nunca abaixo de 2 adultos por espécie, e ataca monstros dentro do raio.
- ✅ **Patrulha pacífica:** evita a luta. Foge de monstros que o veem ou o têm como alvo; luta só com quem o ataca primeiro (e foge com a vida baixa). Atirador que ataca primeiro: revida se tiver arco ou besta; sem eles, foge. Creeper: sempre foge, nunca para ao lado dele. Vale também durante o corte de árvore e o replantio. Colhe, replanta e corta árvores, mas não caça.

### Cena 4. Seguir um jogador (Fase 2)
- ✅ `seguir <jogador> defensivo` (2026-12-29; `pacifico` nos livros antigos): só ataca quem machucar o jogador seguido ou o próprio JNPC; não ajuda nos ataques do jogador.
- ✅ `seguir <jogador> agressivo` e `patrulhar [raio] agressivo` (2026-12-29): ataca o que estiver à vista, se tiver 55% ou mais de chance de vencer: monstros, pillagers, neutros, animais soltos e jogadores desconhecidos. Nunca ataca aldeões, golens, pets, animais de cercado, gente do time ou com laço de amizade. Jogador desconhecido: aviso e espera de 3 a 10 s, ou ataque sem aviso (25%). 🟡 Falta o retorno de partidas com vários jogadores.
- ✅ O golpe em área da espada sai só no alvo quando pegaria alguém que o JNPC não deve ferir (2026-12-29).
- ✅ Tiros que não acertam (4 seguidos) fazem o JNPC mudar de tática; contra o enderman, só espada (2026-12-29).
- ✅ Golpes de jogadores enquanto segue (2026-12-29): perdoa quem ele segue, tolera companheiros (time ou tempo juntos), avisa estranhos antes de reagir e se afasta com 3 corações ou menos. 🟡 Falta o retorno de partidas com vários jogadores.
- ✅ `seguir <jogador>`: acompanha o alvo e atravessa portais do Nether atrás dele. Não vai para o End: avisa e volta para casa. Indo até o portal ou dentro dele, o JNPC não vira dados por falta de jogador perto (o alvo já está do outro lado; corrigido em 2026-12-13).
- ✅ Defende o alvo: ataca o monstro que machucou o alvo ou que o alvo está atacando.
- ✅ Contra creeper, mantém distância e usa arco se tiver. **Sem arco** (2026-12-08): um golpe e recua correndo, repetindo até abater; testado, 4 golpes sem levar dano.
- ✅ **Arco primeiro** contra blaze, esqueleto wither e ghast (tag `jnpc_ranged_priority`): perto demais, recua para atirar; sem arco, luta normal. Testado: os três abatidos com o arco, sem o efeito Wither no JNPC.
- ✅ **Espera entre flechas:** 2 s depois de cada flecha (`combat.ranged_shot_cooldown_seconds`), ao vivo e longe. Testado: um tiro a cada 2,5 a 3 s.
- ✅ **Bola de fogo de ghast:** 50% de chance de rebatê-la de volta com um golpe (`combat.fireball_deflect_chance`). Testado: uma bola rebatida.
- ✅ **Neutros bravos e golem de ferro:** o JNPC revida quem está atrás dele (antes só revidava monstros hostis e um golem o matou). Testado: lobo, urso polar e piglin zumbi derrotados; contra o golem ele revida.
- ✅ **Homem do Fim:** com chance de vencer abaixo de 55% (`combat.enderman_min_win_chance`), o JNPC evita provocá-lo: olha para os pés dele em vez de encará-lo. O homem do Fim ainda pode ficar bravo se provocado de outro jeito (um golpe). Testado: 0% sem armadura (olhou para os pés, ficou calmo); 72% com armadura de ferro (provocou). Só conta o homem do Fim que o JNPC enxerga de verdade (linha de visão) e sem abóbora na cabeça, as mesmas condições do jogo (corrigido em 2026-12-13: um homem do Fim numa caverna, bem abaixo, prendia o olhar do JNPC no chão). Desde 2026-12-28, só desvia o olhar do mob que encara de verdade: parado, não fica mais olhando para o chão por causa de um homem do Fim numa caverna.
- ✅ **Pernas do homem do Fim:** lutando contra ele, cada golpe tem 75% de chance de ser mirado nas pernas (`combat.enderman_leg_aim_chance`), como um jogador experiente. Testado: a maioria dos golpes olhando para baixo, alguns na altura do peito; homem do Fim abatido.
- ✅ **Górgona (Ice and Fire):** o JNPC foge dela e não olha para o rosto dela (tag `jnpc_avoid_gaze`). Testado: fugiu duas vezes com a vida cheia.
- ✅ **Ciclope (Ice and Fire):** o JNPC foge correndo e pulando ao mesmo tempo (tag `jnpc_sprint_jump_from`), e a fuga continua enquanto o ciclope o persegue (`raids.chased_flee_distance`, 64). Testado: abriu 33 a 39 blocos e ficou com a vida cheia (antes: morto 3 vezes).
- ✅ **Tiro em parábola:** já lutando, se o inimigo passa do limite da perseguição (ou não há caminho até ele, ou ele foge mais rápido) e está a até 59 blocos (`combat.long_shot_max_distance`), o JNPC para e atira em parábola, compensando a queda da flecha. Mais longe que isso, desiste dele de vez. Testado: bruxa a 42 blocos levada de 19 a 7 de vida (ela se curava); bruxa a 72 blocos, desistiu na hora.
- ✅ **Ghast e blaze de longe:** o JNPC os nota até 59 blocos (`combat.long_sight_distance`, tag `jnpc_long_sight_targets`) e ataca primeiro, tentando chegar perto para atirar melhor. Testado: ghast notado a 45 blocos e acertado; fugiu voando e o JNPC desistiu a 59 (resultado aceito pelo usuário).
- ✅ **Cocatriz (Ice and Fire):** quando ela mira o JNPC (até `combat.rush_distance`, 48), ele corre até ela e luta só de espada, porque de perto o olhar dela não funciona (tag `jnpc_rush_targets`; opção 1 escolhida pelo usuário). Testado: correu até ela e a deixou com 1,7 de vida; a luta custou caro (o JNPC caiu para 5,3).
- 🟡 **Jogador atacando o JNPC:** a cada golpe, o JNPC faz a conta da chance de vencer (a arma e a armadura reais dos dois, a mesma conta das lutas longe). Com 55% ou mais (`combat.player_min_win_chance`), revida; abaixo, foge do jogador por 30 s depois do último golpe (`combat.player_flee_seconds`), e encurralado se defende. Primeiro teste com jogador real (2026-12-08): chance de 0% contra espada de netherite, com e sem armadura; o comportamento pareceu confuso ao usuário (fuga, 2 golpes encurralado, parado na espera). Mais testes nos próximos releases. Caçar jogadores fica para uma atualização futura.
- ✅ **Piglins e ouro:** vestindo uma peça de ouro (ou outra que acalma piglins), o JNPC não ataca piglins por iniciativa, a não ser que o piglin já esteja atrás dele; sem ouro vestido (mesmo com ouro na mochila), luta. O piglin bruto ignora o ouro, como no jogo. Testado: os quatro casos.
- ✅ **Espera depois da fuga:** acabada a fuga, o JNPC fica parado olhando para onde estava o perigo por 5 s (`raids.after_flee_wait_seconds`); enquanto o perigo continua vivo e à vista, a espera se renova, até 60 s (`raids.after_flee_max_wait_seconds`). Testado: fugiu do ciclope e ficou observando a 45–50 blocos, vida cheia (antes, voltava à base e era pego). **2026-12-29:** a espera inteira recomeça enquanto o perigo está à vista; fugindo de um **jogador**, espera longe até o medo passar (30 s) e volta uma vez só.
- ✅ **Beira alta na fuga:** com uma queda de 4 blocos ou mais ao lado (`raids.edge_drop_blocks`) e o perigo a até 16 blocos (`raids.edge_threat_distance`), o JNPC procura primeiro outra saída. Sem saída: se está perdendo e a queda deixa pelo menos 1 coração e meio (`raids.edge_jump_min_hearts`), num chão seguro ou em água funda, ele **pula**; senão, se defende ali. Testado (2026-12-29): correu ao lado da beira sem parar; pulou de 5 blocos com a vida cheia; recusou com 2 corações e com lava embaixo; caiu 22 blocos em água funda sem dano.
- ✅ **Outras saídas antes de se encurralar:** com o perigo colado por 2 s, tenta outras direções por mais 4 s (`raids.cornered_detour_seconds`); só então se defende. Vale para qualquer perigo. Testado (2026-12-29).
- ✅ **Correr pulando:** com 60% da vida ou menos (`raids.sprint_jump_health`), fugindo ou recuando de qualquer perigo; acima disso, só corre. Testado: ~7 blocos por segundo, contra ~5,5 só correndo.
- ✅ **Empurrão (knockback):** golpes de jogadores empurram o JNPC. Corrigido e confirmado pelo usuário em 2026-12-29.
- ✅ **Portal perto da base:** parado dentro de um portal, o JNPC sai depois de 1 s (`PortalStepOut`). Testado 4 vezes; seguindo um jogador, atravessou o portal do Nether atrás dele (com o usuário).
- ✅ **Ritmo do golpe:** depois que a barra de ataque enche, o JNPC ainda espera 0,75 s (`combat.melee_extra_delay_seconds`) antes de bater, ao vivo e na conta longe. Antes ele batia no ritmo máximo da arma, rápido demais.
- ✅ Joga poções de arremesso benéficas: cura com vida baixa, resistência ao fogo, respiração aquática e buffs no início da luta. Nunca joga se houver monstro no raio do respingo.
- ✅ Com vida baixa, para de atacar e se afasta.

### Cena 5. Pillagers (Fase 2)
- ✅ Foge de pillagers e companhia (tag `jnpc_flee_from`) e evita a área por 5 min. Encurralado, se defende.
- ✅ Com Mau Presságio, evita áreas de vila, sem disparar raid com o jogador offline.

### Cena 6. Minerar e coletar (Fase 3)
- ✅ `minerar <alvo> [raio]` / `coletar <alvo> [raio]`: alvo por apelido ("carvão", "madeira", "pedra") ou por tag. Funciona com blocos de outros mods.
- ✅ Só blocos à mostra, sem cavar túneis, com até 2 "blocos de acesso" para chegar a um veio já começado.
- ✅ Escolhe a ferramenta mais rápida; não usa ferramenta quase quebrada; Fortuna e Toque Suave valem.
- ✅ Não quebra bloco encostado em lava nem o bloco em que está pisando: fica ao lado e quebra de lado, sem cavar buraco para baixo de si.
- ✅ Quebra pelo caminho normal do jogador, então proteção de spawn, claims e logs funcionam.

### Cena 7. Caçar (Fase 3)
- ✅ `caçar [alvo] [raio]`: um animal a cada 2 min. Animal que foge 3 vezes é deixado de lado. A tarefa acaba quando não sobra animal.

### Cena 8. Fome (Fase 3)
- ✅ Come da comida que menos enche para a que mais enche, sem desperdício. Ferido, come antes para regenerar.
- ✅ Nunca come comida que faz mal ou que vale guardar (maçã dourada, carne podre, olho de aranha, baiacu, batata venenosa, fruta do coro, ensopado suspeito). A lista é a tag `jnpc_inedible` e pode ser mudada por datapack. A batata venenosa entrou no fechamento da Fase 6.
- ✅ Só come em segurança: fugindo, lutando ou atacado há pouco, espera o perigo passar, a menos que a vida esteja abaixo de 6 corações (`hunger.danger_eat_health`); aí come para a regeneração voltar e ele sobreviver.
- ✅ Sem comida: patrulha 10 min, fica 2 min parado, fala uma frase dramática no chat e sai de vez.

### Cena 9. Bolsa e Baú de Expedição (Fase 3)
- ✅ Tudo que o JNPC junta vai para a bolsa de expedição, separada do inventário. No login, a bolsa vai para o inventário, e o que não couber vai para um baú de sobra.
- ✅ Bolsa cheia: o JNPC leva ao Baú de Expedição e continua a tarefa.
- ✅ Baú cheio, quebrado ou recusado: cria um baú temporário ao lado (máx. 3), que some quando fica vazio.
- ✅ Na patrulha, sem baú: 15 min só patrulhando e depois sai com uma fala.
- ✅ Encontrado por um jogador no caminho de volta de uma expedição, o JNPC anda até a base e guarda a bolsa no Baú de Expedição (corrigido no fechamento da Fase 6). Desde 2026-12-13, a expedição só termina quando ele chega à base (antes, terminava onde ele reaparecia), e é essa chegada que pode virar o Retorno triunfal. Se fica sozinho no fim da caminhada, viaja o resto e a expedição termina do mesmo jeito (2026-12-28).
- ✅ Depois de uma expedição, o livro segue sempre da linha seguinte, mesmo que o JNPC tenha virado dados no meio da volta para casa (corrigido em 2026-12-13: antes ele podia partir de novo para a mesma expedição).

### Cena 10. Longe dos jogadores (Fase 4)
- ✅ Sem jogador real por perto, o JNPC sai do mundo e vira só dados. Quando alguém chega perto, ele volta onde estaria.
- ✅ Longe, o tempo é calculado: fome, comida, lutas esperadas pelo perigo da área (bioma, estruturas, luz, dia e noite) e rendimento.
- ✅ Minerar e caçar longe por valor esperado: sorteio da loot table real, nada é quebrado nem morto no mundo.
- ✅ Patrulha pacífica longe: menos lutas esperadas, mas não nenhuma (encontro raro; `risk.pacific_encounter_multiplier`, padrão 0,25).
- ✅ Patrulha longe: na volta, a colheita e as árvores acontecem de verdade e aceleradas, 2 árvores por vez; as grandes somem aos poucos.
- ✅ Viagem para casa e ida ao Baú de Expedição longe; um jogador perto do caminho encontra o JNPC a pé.
- ✅ Terras desconhecidas (área não olhada): perigo sorteado, recompensas em dobro.
- ✅ O jogador entrando com a bolsa cheia de drops das lutas longe.

### Cena 11. Combate e morte (Fase 4)
- ✅ Com arco ou besta e flechas, atira de longe; perto, usa a espada.
- ✅ O golpe que mataria o JNPC vira a "morte do JNPC":
  - sem keepInventory e sem lápide, perde de 60% a 80% da bolsa e os equipados perdem durabilidade;
  - com keepInventory e sem lápide, nada se perde, mas tudo perde durabilidade e o XP da bolsa chega pela metade;
  - com mod de lápide, o JNPC morre de verdade e a lápide aparece onde ele morreu (longe: onde ele estava, quando volta ao mundo para morrer). Sem keepInventory vai tudo para a lápide (inventário e bolsa); com keepInventory, só os itens da bolsa. O desgaste e a metade do XP da bolsa continuam valendo.
- ✅ O jogador volta na base, com vida e fome cheias, e recebe um aviso. Sem tela de morte.

### Cena 12. Equilíbrio (Fase 5)
- ✅ Itens do JNPC gastam 15% a mais, ao vivo e longe (config `balance.extra_wear`).
- ✅ Drops das lutas longe vão ao Baú de Expedição quando a bolsa enche.
- ✅ O JNPC trabalha a 70% da velocidade de um jogador (a ferramenta continua contando) e, a cada 3 h de sessão, cada bloco ou animal leva 15% a mais. O ritmo final nunca fica abaixo de 40% de um jogador (`balance.min_performance`). Ao vivo e longe; `/ish list` mostra o ritmo (testado em 2026-12-13: 70% no começo, 61% com 3 h, 48% com 9 h, 44% com 12 h e 40% com 15 h ou mais).
- ✅ Depois de 24 h de servidor ligado sem o jogador, o JNPC diz uma fala e vai embora de vez (ao vivo e longe; a bolsa fica para o jogador). Config `balance.inactivity_hours`.
- ✅ Limite de JNPCs (padrão 5, `balance.max_jnpcs`). Acima dele, quem desloga espera numa fila, sem fazer nada; abriu vaga, o primeiro da fila vira JNPC ao lado da cama. Entrar no servidor tira o jogador da fila.
- ✅ O JNPC não conta para dormir (a noite passa sem ele), não aparece no `/list` nem no número de jogadores do menu de servidores, e o tempo dele acordado não soma na "insônia" do jogador.
- ✅ Nenhum Phantom nasce por causa do JNPC; o livro avisa que não é possível caçar Phantoms.
- ✅ Desgaste a mais da arma, do arco, da besta e da armadura nas lutas longe.

### Cena 12b. Expedição (Fase 5)
- ✅ Pisar num bioma ou estrutura (do jogo ou de mods) desbloqueia o lugar para expedições, com um aviso no chat que cada jogador pode desligar. O mod guarda uma "foto" do lugar: o perigo dos monstros de lá, os troncos e minérios, os animais e os baús fechados da estrutura.
- ✅ `expedição <lugar>`: o JNPC viaja pela conta até o lugar desbloqueado mais perto da base, trabalha lá (`expedition.work_minutes`), volta e guarda a bolsa no Baú de Expedição, seguindo para a próxima linha do livro. Com um jogador perto do lugar, o JNPC espera parado sem perder o trabalho, mesmo num lugar gravado em caverna ou no portal do Nether (corrigido em 2026-12-28). Visitas no meio não fazem os mesmos blocos e animais renderem de novo na mesma expedição (2026-12-29).
- ✅ **Aviso sem Baú de Expedição:** se o livro tem uma linha `expedição` e o jogador não escolheu um Baú de Expedição, ele lê um aviso amarelo no chat ao entrar no servidor e ao fechar o livro. 🟡 O aviso na hora de desconectar (uma tela no cliente) fica para a Fase 7.
- ✅ Recompensa pelo lugar real: troncos, minérios e caça pela foto, e os baús da estrutura sorteados pelas loot tables deles (inclusive baús e areia suspeita do Lootr). Mais perigo e lugares difíceis (`expedition.place_difficulty`) rendem mais. Os baús só rendem de novo depois de `expedition.loot_cooldown_hours`.
- ✅ `expedição desconhecida`: um lugar já gerado do mundo, desbloqueado por qualquer jogador, de preferência um que o dono ainda não conhece; mais lutas (x1,5) e mais recompensa (x2). Sem nenhum lugar no servidor, vai a um ponto sorteado longe da base, só com lutas.
- ✅ Livro com lugar ainda não desbloqueado: erro no chat e a linha vira `expedição desconhecida`.
- ✅ Entrar no servidor no meio de uma expedição: o jogador aparece na base.
- 🟡 Correção do livro e login no meio da expedição: falta o teste com o cliente editando o livro.

### Cena 13. Para o host do servidor
- ✅ `/ish list` mostra os JNPCs pelo nome (sem o UUID). `/ish debug tools <jogador>` dá ferramentas de teste inquebráveis (itens do jogo com o nome "Debug ...").
- ✅ `/ish <área> <chave> [valor]` muda as regras sem reiniciar. As áreas são follow, potions, patrol, raids, combat, hunt, hunger, gather, far, risk, balance e radar.
- ✅ Configuração completa: distâncias de combate, creeper, arco e escudo, fuga dos pillagers, alcance das poções, regras da caça, escada caracol, folhas do replantio, terras desconhecidas e outros 41 valores saíram do código para a config.
- ✅ `/ish list` e `/ish clear <jogador>`. Desde 2026-12-12 o comando se chama só `/ish` (a sigla de I'm Still Here).
- ✅ Mundos do 0.6.0-alpha (quando o mod se chamava I'm Still Here) continuam funcionando no I'm Still Here: bolsa, expedição, lugares, JNPCs longe, livros e config são lidos pelo nome antigo e regravados pelo novo.
- ✅ `/ish debug tp <jogador> <x y z>` (ou `here`) traz o JNPC de volta à área de testes.
- ✅ **Radar dos JNPCs** (ferramenta de debug, fora do release; para ver o que os JNPCs longe dos jogadores fazem): com `/ish radar enabled true`, o servidor grava `radar.json` na pasta do mundo e a página `tools/radar/radar.html` mostra os JNPCs (trabalhando, longe ou viajando), a base, o raio da tarefa, os jogadores e a fila, com rastros, replay do histórico e modo demonstração. Privacidade: coordenadas deslocadas por padrão, nomes anônimos e jogadores de fora são opcionais. Viagens mostram o destino (casa, lugar da expedição ou baú), e `radar.html?src=...` abre já ao vivo por um servidor web local. Cada cartão tem o **log de ações** do JNPC: troca de ação, itens coletados, golpes dados e levados, mobs mortos, comida, viagens, saída para longe e o resumo da sessão longe, com a idade de cada linha.
- ✅ Apelidos de alvo, falas do JNPC, comidas proibidas e blocos da torre podem ser trocados por datapack.

### Compatibilidade com o All The Mods 11 (Fase 5, etapa 8; testado com os mods do pack)
- ✅ **Lápide (Epitaphs):** com o mod instalado, o JNPC morre de verdade e a lápide aparece onde ele morreu, com os itens (sem keepInventory: tudo; com keepInventory: só a bolsa). O jogador entra na base, com vida cheia, e lê onde está a lápide. A próxima morte do jogador real também gera lápide normalmente.
- ✅ **Lápide no login (confirmado pelo usuário):** se o JNPC morreu longe e o jogador entra antes de o JNPC voltar ao mundo (caso raro), não há lápide: vale a regra "guarda os itens" (desgaste e metade do XP da bolsa).
- ❌ **Waypoint de morte:** a morte do JNPC não marca waypoint (nenhum mod de mapa instalado no teste; os de mapa marcam a morte no cliente, que estava fora). O aviso do login diz as coordenadas da lápide.
- ✅ **XP, Curios e mensagem na morte com lápide (confirmados pelo usuário):** sem keepInventory, o XP cai em orbes onde o JNPC morreu; os itens do Curios vão para a lápide mesmo com keepInventory (o mod de lápide os lê direto); a mensagem de morte aparece no chat para todos.
- ✅ **Claims (FTB Chunks):** dentro do claim de outro time, o JNPC não quebra blocos, não abre o Baú de Expedição e não põe baú temporário. Ele desiste do bloco uma vez, sem ficar tentando.
- ✅ **Armazenamentos de mods como Baú de Expedição:** baú e barril do Sophisticated Storage e gaveta do Functional Storage recebem a bolsa inteira. A "interface" do Refined Storage e do AE2 recebe 9 pilhas por vez (passa para a rede aos poucos), e o resto vai para um baú temporário, como num baú cheio.
- ✅ **Comida dentro de mochilas (opção B):** sem comida solta no inventário, o JNPC come a de dentro de itens com inventário (mochilas de mods, caixa de shulker), ao vivo e na conta longe. Primeiro a comida solta. Testado com a mochila do Sophisticated Backpacks (depois de aberta uma vez).
- ✅ **Baús do Lootr:** não podem ser escolhidos como Baú de Expedição (cada jogador vê um conteúdo próprio neles). Tag `jnpc_chest_refused`.
- ✅ **ToolBelt:** o cinto já tem inventário sem ser aberto, então não recebe o aviso abaixo.
- ✅ **Baú de Expedição com funil embaixo ("baú infinito"):** o JNPC reconhece o baú normalmente. Se ele voltar antes de o funil esvaziar o baú, guarda o que cabe e põe o resto num baú temporário, como num baú cheio. 🟡 O funil só funciona com um jogador por perto: com o JNPC longe, ele para.
- ✅ **Estatísticas do jogo:** o JNPC não soma nenhuma estatística ao jogador (blocos minerados, distância andada...), então missões de estatística e placares não andam com o jogador offline.
- ✅ **Spice of Life (diário de comidas):** o que o JNPC come não entra no diário do jogador.
- ✅ **Só com o I'm Still Here:** sem nenhum outro mod instalado, tudo funciona; as compatibilidades acima só entram quando o mod delas está presente.
- ✅ **Elites e invasores do Apotheosis longe:** nas lutas longe, um monstro pode ser um elite ou um invasor (chefe), com as chances e os bônus dos dados do Apotheosis e o nível de mundo do dono (no Haven não há invasores). Um invasor derrotado deixa os despojos de chefe (gemas, sigilos) na bolsa. Config `risk.apotheosis_mobs` e `risk.apotheosis_chance_multiplier`. 🟡 O equipamento deles ainda não conta na força. Na 1.21.1 (Apotheosis 8.7 do ATM 10) os dados ficam em `data/<ns>/apothic_elites/`, `apothic_invaders/` e `rarities/`, sem a pasta `apotheosis/` a mais da 26.1.2 (corrigido em 2026-12-13).
- ✅ **Encantamentos do Apothic Enchanting:** os níveis maiores (Inquebrável VIII, Eficiência IX, Fortuna VIII, Afiação IX...) valem ao vivo e longe. Os efeitos novos que agem por evento (Fervor do Minerador, Dádiva da Terra, Saqueador, Crescendo de Virotes) valem ao vivo e longe: a conta longe dispara os mesmos eventos do NeoForge. A espada com Conhecimento das Eras é evitada fora do seguir. A Motosserra não age no JNPC. 🟡 O Remendo não repara com o XP do JNPC (o XP vai para a bolsa, sem orbes). Lista completa em `ANALISE_APOTHIC_ENCHANTING.md`.
- ✅ **Corações extras:** com mais vida máxima (Heart Canisters, Apotheosis), o "comer em perigo só com pouca vida" sobe na mesma proporção.
- ✅ **Ferramentas do cinto (ToolBelt):** o JNPC usa as ferramentas guardadas no cinto, no inventário ou vestido no Curios. A melhor ferramenta sai do cinto, é usada e volta para o mesmo lugar quando a quebra acaba. Outros cintos podem entrar pela tag `jnpc_tool_containers`. 🟡 O espaço de cinto próprio do ToolBelt (sem o Curios) ainda não é lido, e as armas do cinto não entram nas lutas.
- ✅ **Ímãs (Simple Magnets) e Clumps:** um ímã ligado no JNPC não traz itens nem XP para ele (o JNPC não pega nada do chão, e o XP das orbes vai para um jogador real perto, como antes). Com o Clumps (orbes juntas) também.
- ✅ **Mochila vestida (Curios):** a mochila no espaço de costas do Curios também serve de despensa: o JNPC come dela como das mochilas do inventário.
- ✅ **Ferramentas de mods:** o JNPC escolhe e usa picaretas do Just Dire Things e do Silent Gear (gastando a durabilidade delas). Uma ferramenta que no próprio mod não serve para o bloco (por exemplo uma picareta de slime do Silent Gear, mais lenta que a mão) é recusada, como faria um jogador.
- ✅ **FTB Quests e Apotheosis:** o JNPC não completa nem avança missões. O FTB Quests já ignora jogadores falsos (matar, coletar, dimensão, abrir baú); os níveis de mundo do Apotheosis são liberados por conquistas, que o JNPC não ganha. 🟡 As estatísticas do jogo continuam contando (decisão antiga), e missões de estatística as leem: ver `PROXIMOS_PASSOS.md`.
- ✅ **Áreas de dragão (Ice and Fire):** perto de um ninho ou caverna de dragão, longe dos jogadores, há lutas contra dragão com a mesma conta de dano dos outros monstros: o dragão tem a idade e a cor do ninho (ou da caverna), e o equipamento do JNPC decide a luta. Vencer dá os despojos do corpo (escamas da cor certa, carne, ossos) e o coração; a luta fatal não dá nada. Um dragão que o equipamento não fere é evitado. Testado no ninho de dragão elétrico: netherite com Afiação V morre; com Afiação 30, 11 dragões derrotados em uma sessão, com escamas elétricas, 11 corações e 1650 de XP.
- ✅ **Equipamento de mods na luta longe:** encantamentos, afixos do Apotheosis e acessórios do Curios que mudam atributos (vida, armadura, velocidade e dano de ataque) entram na conta das lutas longe. 🟡 Bônus que só agem na hora do golpe (Power Glove, dano de fogo ou raio de afixos) ainda não contam. A armadura vestida conta desde o login (antes, a conta feita no login ignorava a armadura e o JNPC levava quase o triplo de dano).
- ✅ **Aviso da mochila nunca aberta:** ao pegar uma mochila que ainda não foi aberta (o armazenamento dela só existe depois da primeira abertura), o jogador lê no chat, com o nome do item, que precisa abri-lo uma vez para o JNPC usá-lo (vale para qualquer item com armazenamento). O aviso pode ser desligado em Esc > Mods > I'm Still Here > Config (opção do cliente de cada jogador).

---

## Parte 2 — O que está planejado

### Fase 5 — Equilíbrio: concluída em 2026-12-08
Feitos no fechamento: mochila do Sophisticated Backpacks (comeu de dentro depois de aberta), baú infinito, monstros hostis e neutros (4 rodadas), piglins e ouro, árvores de mods.

Ficaram para "Atualizações futuras" do `DESIGN.md`: lista de bloqueio configurável e baú duplo construído pelo JNPC. Acompanhamento completo, fase por fase: seção "Acompanhamento das fases" do `DESIGN.md`.

Testes que ficaram para a fase de testes visuais (antes do primeiro grande release):
- ✅ Corte das árvores do Minecraft vanilla, ao vivo e longe (2026-12-29); do mangue sobram troncos, por causa das raízes. Com tesoura no inventário, o JNPC também colhe as vinhas da árvore que derruba.
- ✅ Perigo longe: a conta do risco contra o equipamento, com a morte e a punição na bolsa (sem keepInventory, com keepInventory e com lápide).
- ⬜ Mais testes contra jogadores reais.

### Fase 6 — Eventos (concluída em 2026-12-12; um evento por vez, do mais complexo ao mais simples)
- ✅ **Teto de eventos** (corrigido no fechamento, 2026-12-12): no máximo 3 eventos por sessão do JNPC (`events.max_per_session`). O acampamento e a Ajuda do golem, calculados na conta longe, reservam a vaga deles na saída, e uma tempestade ou um Pedido de Socorro no meio da sessão longe respeitam essa reserva. O Retorno triunfal e a Saudação ficam fora do teto.
- ✅ **Pedido de Socorro** (2026-12-10): o JNPC longe é emboscado quando um jogador o encontra (1 em cada 5 encontros), ou perto de um jogador escolhido (a 128-224 blocos dele); chifre, fogos e um sussurro com a direção guiam o jogador até lá; os monstros (o dobro por dificuldade; de dia, os da noite do lugar, de capacete se queimam no sol) aparecem quando ele chega a 48 blocos; o JNPC luta até o fim; quem ajuda ganha recompensa se o JNPC sobreviver, e o JNPC ganha até 20% de bônus, menor se apanhar muito. Se ninguém vier, nada muda; se o ajudante abandonar a luta, o JNPC é "salvo por dados" e o Diário registra. Depois, o JNPC volta a ser dados no lugar de antes. Desde 2026-12-28: o JNPC salvo **comemora** (saltos, chifre, 1 a 3 foguetes e o agradecimento) e espera 3 s antes de seguir; o dano segurado pela absorção conta no bônus; de dia, a emboscada tem metade da chance. Testado: o pedido perto do jogador do começo ao fim, o encontro, a comemoração, a morte do JNPC na luta e o login do jogador do JNPC no meio (com metade e com menos da metade dos monstros mortos). 🟡 Não testados (para "Atualizações futuras"): a chance de dia, o abandono, a expiração, o reinício, dois ajudantes e a entrega ao ajudante offline.
- ✅ **Diário de Expedição** (2026-12-10): ao entrar, o jogador recebe um livro escrito pelo JNPC, em primeira pessoa e bem-humorado, com as últimas 5 sessões (a mais nova completa, as outras resumidas): tarefas, itens (os mais comuns, no idioma do jogador), blocos, monstros e animais, comida, depósitos, tempo longe, a última expedição contada como aventura, eventos, a árvore que ficou pela metade (com coordenadas), a morte e os avisos do chat. Cada livro tem número de edição; só o mais novo do inventário é trocado; com o inventário cheio, o livro espera um espaço. Sessões de menos de 1 min não geram Diário. Os itens guardados nos baús temporários (quando o Baú de Expedição encheu ou recusou) aparecem num trecho próprio desde o fechamento da Fase 6. Textos num datapack (`jnpc_journal`), sem IA. Testado: sessão ao vivo, sessão curta, árvore pela metade, duas edições, inventário cheio, expedição completa longe, seguir, caçar, morte com lápide, avisos, Pedido de Socorro cancelado (longe e no encontro), o limite de 5 sessões, o teto de páginas e o visual no cliente. 🟡 Não testados: Pedido de Socorro vencido com os nomes dos ajudantes e a árvore grande pela metade na volta de longe.
- ✅ **Mapa do tesouro** (2026-12-10): na expedição a naufrágios e ruínas do oceano, os mapas que os baús do jogo já dão apontam para o tesouro perto do lugar (não da base), sem repetir um tesouro já mapeado, com aviso no chat e trecho no Diário; quando os baús não dão mapa novo, há 15% de chance de o JNPC achar um mesmo assim (1 por sessão, 6 h entre um e outro). De quebra, naufrágios e ruínas do fundo do mar passaram a ser desbloqueados com os baús certos. Testado: mapa do baú, repetição, complemento, cooldown e o comando de teste. 🟡 Não testados: ruína do oceano e o mapa visto no cliente.
- ✅ **Acampamento** (2026-12-10): longe, numa noite da expedição, o JNPC acampa até o fim da noite: luta bem menos (1 em cada 4 lutas) e descansa, recuperando vida mais rápido e com metade da comida, mesmo com fome (20% por noite, 1 por sessão, 6 h entre um e outro; a expedição termina mais tarde, e a previsão do fim já conta isso). O Diário conta o acampamento; o radar mostra "acampando" no cartão do JNPC. Testado: acampamento sorteado (previsão com o acampamento, radar, Diário), cooldown bloqueando a sessão seguinte, acampamento forçado pelo comando e a cura (20 de vida com 2 frangos). 🟡 Não testados: luta durante o acampamento, expedição no Nether e o ciclo do dia desligado.
- ✅ **Contratempos** (2026-12-11): **tempestade**: quando cai uma trovoada de verdade no mundo, há 30% de chance de ela pegar o JNPC na expedição longe; ele se abriga até ela passar (no máximo 13 min): não trabalha, não gasta a fome do trabalho e luta pela metade (a expedição termina mais tarde). Dormir ou limpar o clima não encurta a tempestade dele. Não há tempestade em bioma seco, no Nether, no Fim ou em lugares subterrâneos (minas, fortalezas...); com neve, vira nevasca. **Se perder**: 5% por viagem (15% nas terras desconhecidas), na ida e na volta da expedição e na volta para casa: a viagem demora de 25% a 75% a mais (2 a 30 min). Cada um no máximo 1 vez por sessão, com 4 h entre um e outro. Sem aviso no chat: o Diário conta, e o radar mostra "tempestade" ou "perdido no caminho". Testado: se perder (sorteado e forçado), trovoada real durante a viagem, `/weather clear` sem efeito, tempestade forçada, deserto sem tempestade e o Diário. Desde 2026-12-28, a trovoada que começa durante o acampamento vale na parte que sobra depois dele. Testado também: luta na tempestade, nevasca, lugar subterrâneo, Nether e Fim (sem tempestade), dormir no meio, segunda sessão (cooldown), terras desconhecidas e a volta para casa comum.
- ✅ **Achado de exploração** (2026-12-11): longe, trabalhando perto de uma estrutura que algum jogador já descobriu (até 128 blocos), o JNPC acha um baú esquecido e traz uma pilha dele, sorteada da loot table de verdade do baú, com a sorte dele; nenhum baú do mundo é tocado. 6% por hora de trabalho longe, 1 por sessão, 6 h entre um e outro. Sem aviso no chat: o Diário conta o que veio e de onde, e o radar mostra uma linha. Testado: achado forçado com e sem estrutura perto, achado pela chance, cooldown na sessão seguinte e a expedição à própria estrutura (fica de fora). 🟡 Não testados: estruturas de mods e Lootr, mapa do tesouro no achado, bolsa cheia e outras tarefas longe (o teto de eventos foi testado no fechamento da Fase 6).
- ✅ **Escavação** (2026-12-11): longe, trabalhando perto de uma estrutura conhecida com blocos suspeitos (até 128 blocos; a da própria expedição vale), o JNPC com pincel no inventário escava de 1 a 3 deles: cada um é um sorteio da loot table de arqueologia de verdade, com a sorte dele. Nenhum bloco do mundo é tocado. O pincel real se gasta (1 ponto por bloco mais 15%), sem nunca quebrar. 10% por hora de trabalho longe, 1 por sessão, 6 h entre uma e outra. A foto das estruturas passou a contar os blocos suspeitos (também os do Lootr), refeita quando um jogador pisa de novo no lugar, e ignora os colocados à mão. Sem aviso no chat: o Diário lista o que veio, e o radar mostra uma linha. Testado: escavação forçada e pela chance, cooldown, sem pincel e pincel no limite, blocos colocados à mão. 🟡 Não testados: pirâmide do deserto, ruínas do oceano, mundo sem o Lootr, bolsa cheia e outras tarefas longe (o teto de eventos foi testado no fechamento da Fase 6).
- ✅ **Ajuda do golem** (2026-12-11): longe, trabalhando perto de uma vila (uma vila que algum jogador já descobriu, a até 96 blocos, ou, nas tarefas na base, uma vila de verdade com aldeões), um golem de ferro pode entrar numa luta do JNPC: nessa luta ele toma metade do dano. 10% por luta, só uma por sessão, 4 h entre uma e outra; nunca na viagem nem contra dragões. Não usa um golem de verdade: o mod supõe que a vila tem um. Sem aviso no chat: o Diário conta (monstro, vila e corações poupados), e o radar mostra uma linha. Testado: ajuda pela chance e forçada numa vila de taiga, cooldown na sessão seguinte, sem vila (forçada recusada com o motivo), vila de verdade montada na base (camas, sino e composteira com um fazendeiro) e os trechos do Diário. 🟡 Não testados: morte na luta com o golem, teto de eventos cheio, vilas de mods, elites do Apotheosis na luta.
- ✅ **Retorno triunfal** (2026-12-11): ao vivo, depois de uma boa exploração (expedição com 32 itens ou mais, outro evento nela ou terras desconhecidas; ou uma volta com 4 pilhas ou mais de um mesmo item na bolsa), o JNPC chega à base e comemora com alguém a até 64 blocos: saltos agachando, chifre, até 6 foguetes e uma fala. Os aldeões perto comemoram junto, com fogos. 50%, 1 por sessão, 2 h entre um e outro; não conta para o teto de eventos. Conta no Diário de Expedição. Pendências testadas e visual aprovado pelo usuário em 2026-12-28.
- ✅ **Saudação** (2026-12-12): ao vivo, quando um jogador chega a até 8 blocos, o JNPC pode parar, olhar para ele, agachar de 2 a 6 vezes, acenar e dizer uma fala; com escudo na mão, levanta e abaixa o escudo junto. Depois volta à mesma tarefa, de onde parou. O jogador também pode cumprimentar primeiro, agachando 3 vezes rápido olhando para o JNPC, e ele sempre responde. Quem passa agachado não é cumprimentado: o JNPC só o encara por 5 s. Uma "bandeira" garante uma interação por jogador a cada vez que o JNPC aparece no mundo. 40% por aproximação, 20 min por jogador, 10 por sessão; não conta para o teto de eventos. O Diário conta os encontros como relato ("encontrei o Bob de novo..."). Testado: encarada, resposta, saudação "de novo", o gesto completo, interrupção por um zumbi, a bandeira e o Diário. 🟡 Não testados: o seguir, dois JNPCs perto, jogador invisível ou que atacou o JNPC, o limite da sessão e os valores padrão. Ocupado fora do chão, ele responde ao seu cumprimento em até 10 s; quem o atacou na sessão fica sem resposta (2026-12-29).
- Para depois: encontro entre JNPCs, presença na base, presente de aldeão, tarde de pesca, lua cheia, mercador ambulante e companheiro.
- Para depois: versões no mundo (visíveis para quem estiver perto) da tempestade, da escavação, da ajuda do golem e do acampamento.

### Fase 7 — Cliente
- ⬜ Tela com botões para o To Do List; itens e blocos com visual próprio.

### Depois da Fase 7 — Família de mods (decisão de 2026-12-07)
- ⬜ **ISH Core:** mod-biblioteca com as partes reaproveitáveis da IA (andar, quebrar blocos respeitando claims, lutar, poções, fugir, bolsa e baús, simulação longe).
- ⬜ **API pública:** outros mods (do usuário ou de outros desenvolvedores) registram tarefas novas e são avisados do que o JNPC faz.
- ⬜ O I'm Still Here reorganizado para usar o Core, com o mesmo comportamento de antes.

## Atualização antes do release final
- ✅ Licença **Apache 2.0** com o `NOTICE` do mod original (2026-12-09): derivados são permitidos, mas precisam dar o crédito e não podem usar o nome "I'm Still Here". O `LICENSE` e o `NOTICE` vão dentro do `.jar`.
- 🟡 Chamar o jogador de "Jogador" (nunca "dono"), com um comando para escolher como ser chamado. Feito: nenhum texto do mod usa mais a palavra (falas, avisos, config, comentários). Falta: o comando.

### Versão beta 0.2 (depois do primeiro grande release)
- ⬜ Falas do JNPC na voz dele, como um ser vivo daquele mundo.

- ⬜ Blocos para chamar, invocar ou negociar com o JNPC.
- ⬜ Ao ir embora, o JNPC para e joga uma Ender Pearl visual para justificar o sumiço.
- ⬜ Interação jogador × JNPC: ver a bolsa e o estado atual dele.
- ✅ `DEBUG_TOOLS.md` documenta todas as ferramentas de debug: comandos `/ish debug`, radar, log de ações, clientes de teste e log do servidor.
- ⬜ Debug no nome do JNPC: tarefa atual, espaços da bolsa, fome e vida.
- ⬜ **Safe Zones:** áreas em que o JNPC nunca quebra nada, mesmo com tarefa no livro.
- ⬜ **Tarefas cotidianas de base**, primeiro só visual: assar na fornalha, olhar os animais, brincar com os pets, ler perto das estantes, tomar leite com biscoitos.
- ⬜ Comportamento próprio perto do Warden.
- ✅ ~~Tarefa "expedição": explorar longe da base atrás de recursos raros.~~ Feita na Fase 5 (Cena 12b).
- ⬜ Reconhecer blocos de fungo e verruga do Nether naturais.
- ⬜ Replantio das plantas extras (cacau, frutas, flor-tocha, jarro).
- ⬜ O JNPC dormindo na cama enquanto espera na fila.
- ⬜ O JNPC dormir sozinho à noite (zerando a insônia), a analisar.
- ⬜ Tarefa para caçar mobs hostis (análise feita; falta decidir a palavra, os mobs e o freio anti-farm).
- ⬜ Esvaziar a bolsa no Baú de Expedição antes de uma tarefa que o leva para longe ou que deve encher a bolsa.