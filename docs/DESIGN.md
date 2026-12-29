I'm Still Here — Documento de Design

Dec 8, 2026 · @Felps

Visão geral

I'm Still Here é um mod multiplayer em que o personagem de um jogador deslogado continua no mundo como NPC (o JNPC) e executa tarefas simples por um tempo limitado.

| Campo | Valor | Notas |
| Nome | I'm Still Here | Título de trabalho |
| Tipo | Mod de Minecraft para multiplayer | Pensado para servidores |
| Conceito | Ao deslogar, o personagem vira JNPC: coleta recursos, minera, patrulha ou segue um jogador | Traz vida ao mundo |
| Escopo atual | Apenas JNPCs | NPCs genéricos ficam para um complemento à parte |
| Desenvolvimento | Claude Code, com ajustes conforme a necessidade | O autor não é especialista em Java |

Decisões técnicas

O loader, a versão do Minecraft e a forma de implementar o JNPC precisam ser fixados antes de programar, porque as APIs mudam entre versões.

| Item | Decisão atual | Observações |
| Loader | NeoForge | O modpack alvo, All The Mods, roda em NeoForge. As Fases 1 a 3 foram feitas antes em Fabric (tag v0.3.0-mc1.21.11) e foram refeitas em NeoForge |
| Versão do Minecraft | 1.21.1 | A versão do All The Mods 10 (port de 2026-12-13; a versão anterior, 26.1.2, está congelada na tag `v0.6.0-mc26.1.2`); fixar também no contexto do Claude Code |
| Modpack alvo | All The Mods 10 (NeoForge 21.1 na 1.21.1) | Compatibilidade com os mods do pack é objetivo (testada na Fase 5 com os mods do ATM11, na 26.1.2, e no port com uma seleção do ATM 10: Corail Tombstone, FTB Chunks, Curios, Sophisticated Backpacks e Apotheosis) |
| Implementação do JNPC | Jogador falso (como no Carpet) | Decidido pelo autor; compatibilidade nativa com lápides, claims e gamerules |
| Alternativa | Entidade customizada | Mais controle de IA, mas exige integração manual com outros mods |
| Instalação | Cliente e servidor obrigatórios | Decidido pelo autor; pensado para modpacks; permite GUIs e materiais personalizados; jogadores sem o mod não entram |
| Dependências | Nenhuma obrigatória | Compatibilidade com outros mods é opcional |
| Testes | Servidor local com duas contas | Modo offline apenas para teste |

Ciclo do JNPC

O JNPC nasce no logout do jogador e some no login seguinte.

1. Logout: o servidor salva o estado do jogador e cria o JNPC com a skin, o inventário e o equipamento dele.
2. Offline: o JNPC executa as tarefas configuradas no livro To Do List, enquanto houver comida.
3. Sem comida: ele patrulha os arredores da base, fica parado um pouco e depois sai do servidor de vez (decidido na Fase 3).
4. Login: o JNPC é removido e o estado volta ao jogador.

| Campo | Valor | Notas |
| Dados salvos no logout | Posição, inventário, equipamento, sorte, livro To Do List, baú de expedição | Persistidos em NBT, para sobreviver a reinício do servidor |
| Duração máxima | Limitada pela comida do inventário | Ver seção de fome |
| Relatório ao logar | Diário de Expedição (feito na Fase 6, evento 2) | Resume tarefas e eventos |

Regras do ciclo decididas na Fase 1

| Caso | Comportamento | Notas |
| Transferência de estado | O JNPC nasce lendo o arquivo do jogador (playerdata/<uuid>.dat) e o salva ao sair; o jogador real carrega esse arquivo | Nunca existem duas entidades com o mesmo UUID: sem duplicação |
| Login com JNPC ativo | O JNPC é removido pelo caminho vanilla de "logado de outro lugar"; o jogador volta na posição do JNPC | |
| Desligamento do servidor | Quem estava online no desligamento não vira JNPC; JNPCs já ativos são salvos e recriados no próximo início | Decidido na Fase 1 |
| Crash do servidor | JNPCs da lista salva são recriados no início; sem JNPC órfão nem duplicação | Se o crash ocorrer entre um logout e a gravação da lista, aquele JNPC não volta (o jogador não perde nada) |
| Lista de jogadores (TAB) | O JNPC não aparece no TAB, mas a skin continua visível | Decidido na Fase 1 |
| Limite de jogadores | O JNPC não ocupa vaga no limite de jogadores do servidor | Evita que o jogador fique preso do lado de fora |
| Mensagens de entrada e saída | O JNPC não gera "entrou/saiu do jogo" no chat | Decidido na Fase 1 |
| Jogador banido ou fora da whitelist | Não gera JNPC | Decidido na Fase 1 |
| Login no meio da criação do JNPC | A criação é cancelada | Entra e sai rápido não gera JNPC sobrando |
| Comandos de depuração | /ish list e /ish clear <jogador>, só para operadores | "list" e "clear" são palavras reservadas do comando; os ajustes de configuração usam /ish <área> <chave> [valor] (ver "Configuração pelo usuário") |

Simulação

Perto de um jogador o JNPC é uma entidade real com IA; longe, ele é só dados e o resultado é calculado quando o chunk carrega (simulação preguiçosa).

| Campo | Valor | Notas |
| Modo perto | Entidade real, age como um mob com simulação real da tarefa | Quando há jogador no alcance |
| Modo longe | Dados salvos; cálculo por tempo decorrido quando um jogador real chega perto, quando o jogador entra ou na hora prevista do fim | Evita carregar chunks só para o JNPC (decidido na Fase 4: ele sai do mundo sem efeito visível) |
| Posição ao materializar | Onde ele estaria pela simulação | Nunca puxado para perto do jogador |
| Distância de ativação | Alcance de simulação do servidor | Distância em que o servidor simula entidades |
| Alterações no mundo (blocos minerados) | Nenhuma: minerar/coletar e caçar longe são por valor esperado | Decidido na Fase 4; ver "Simulação longe" |
| Teto de tempo simulado | Baseado no alimento no inventário do jogador | Também limitado pela comida |

Simulação longe (decidida na Fase 4)

| Caso | Comportamento | Notas |
| Quando vira dados | Nenhum jogador real (não JNPC, não espectador) na distância de simulação do servidor, por 5 s seguidos | far vanish_delay |
| O que é olhado na saída | O perigo da área (ver "Risco e combate") e o que a tarefa pode render: blocos-alvo à mostra de minerar/coletar e animais caçáveis (com as regras dos animais protegidos e a população mínima) | Uma vez só; longe, os chunks estão descarregados |
| Relógio | O tempo do servidor ligado (o tempo com o servidor desligado não conta), calculado por eventos: fome com o custo da atividade, comida na ordem de sempre, vida, "sem comida" e bolsa cheia | Mesmas regras de quando o JNPC está no mundo |
| Fim previsto | Na saída, o mod prevê quando a sessão acabaria (fome, bolsa cheia, morte); nessa hora o JNPC volta ao mundo por um instante só para sair pelo caminho normal | O sorteio usa uma semente fixa da sessão: a previsão e a conta de verdade dão o mesmo resultado |
| Minerar e coletar longe | Valor esperado: cada bloco anotado vira um sorteio da loot table real (com a ferramenta que ele usaria: Fortuna e Toque Suave valem), o XP e 1 de desgaste; nenhum bloco é quebrado no mundo | Freio anti-farm: cada bloco custa 3 vezes o tempo normal (far work_time_multiplier), porque os blocos reais continuam lá. A sobra da lista se perde (o tempo longe conta só para a linha atual) |
| Caça longe | Valor esperado: a cada intervalo da caça vezes 3 (far hunt_interval_multiplier), um animal da lista vira um sorteio da loot table dele, o XP e o desgaste da arma; nenhum animal morre | Só com espada |
| Patrulha longe | A colheita e as árvores são feitas de verdade quando o JNPC volta ao mundo, em ritmo acelerado (no máximo 4 blocos por tick, far blocks_per_tick), sem ele andar até elas; o tempo de cada uma vem do tempo de quebra mais a caminhada | Na entrada do jogador, nada disso acontece: as plantas e as árvores ficam para ele |
| Jogador entrando com o JNPC longe | O jogador aparece onde o JNPC saiu do mundo, com o tempo longe aplicado nele (fome, lutas, rendimento, morte) | Sem cobrança dupla: a sessão aplicada fica marcada no arquivo do jogador |
| Viagem para casa | É o começo da sessão longe: gasta a fome de andar; os primeiros 3 min são seguros (far travel_safe_minutes) e o resto tem lutas esperadas | Na mesma dimensão, o JNPC está num ponto da linha reta da partida até a base; um jogador real perto desse ponto o faz aparecer no chão seguro mais perto e terminar a pé. Entre dimensões, só aparece na base |
| Chegada sem ninguém perto | Continua como dados na base, na mesma sessão | |

Livro To Do List

O livro To Do List, entregue ao jogador no início, define as tarefas que o JNPC fará quando ele deslogar.

| Campo | Valor | Notas |
| Entrega | Ao iniciar o jogo (primeiro login) | Reposição se for perdido: Crafting (pena + livro + carne de animal, em qualquer grade de crafting 2x2) |
| Vínculo | Ao jogador, pelo UUID guardado no item | Um livro por jogador |
| Seleção do baú | Shift + botão direito num baú ou bloco de armazenamento, com o livro na mão | Define o Baú de Expedição |
| Formato (MVP) | Livro com texto, lido pelo servidor | Mais simples de implementar; a tela pode vir depois |
| Formato (futuro) | Tela com botões | Possível porque o cliente é obrigatório |
| Validação | Ao fechar o livro; erros avisados no chat | Decidido na Fase 2: linha com erro é avisada e ignorada, as outras valem; raio opcional (padrão 16), acima do máximo da config (padrão 64) é reduzido com aviso |
| Item (Fase 2) | Livro e Pena comum, com nome próprio e marca escondida (UUID do jogador) | Sem textura própria; tela na Fase 7 |
| Formato do texto (Fase 2) | Uma tarefa por linha, palavras em português ou inglês; a ordem das linhas é a prioridade | Ex.: "patrulhar 16", "patrulhar 16 ativo", "seguir Bob". Na patrulha, a palavra de modo (pacifico, ativo ou agressivo; inglês: peaceful, active, aggressive) é opcional; sem ela vale o modo padrão da config |
| Linha "caçar" depois de patrulha pacífica | Recusada (a ordem das linhas é a prioridade, e a patrulha pacífica não caça) | Decidido no fechamento da Fase 3 |

Tarefas

| Tarefa | Parâmetros | Status |
| Minerar | Alvo por apelido ou tag (ex.: "minerar carvão 16"), raio em volta da base | Implementada (Fase 3) |
| Coletar madeira | Alvo por apelido ou tag (ex.: "coletar madeira"), raio em volta da base | Implementada (Fase 3) |
| Patrulhar | Raio ao redor da base ou cama; modo opcional (pacífico, ativo ou agressivo; padrão: ativo) | Implementada (Fases 2 e 3 em NeoForge), com colheita, replantio, árvores e caça |
| Caçar | Alvo opcional por apelido, tipo de animal ou tag (ex.: "caçar vaca 12"), raio em volta da base | Implementada (Fase 3 em NeoForge) |
| Seguir como companion | Jogador alvo e modo opcional (defensivo ou agressivo) | Implementada (Fase 2 em NeoForge; modos em 2026-12-29), com defesa do alvo e apoio com poções |
| Expedição | "expedição <bioma, estrutura ou desconhecida>": viaja pela conta até um lugar que o jogador já pisou, trabalha longe e volta | Implementada (Fase 5); ver "Expedição" |

Regras de patrulha e seguir (decididas no início da Fase 2)

| Caso | Comportamento | Notas |
| Base | Ponto de respawn do jogador: cama (mundo normal) ou âncora de renascimento (Nether, com atividades no Nether); sem nenhum dos dois, o spawn original do mundo | A patrulha é sempre em volta da base |
| Alvo atravessa portal do Nether | O JNPC anda até o mesmo portal, atravessa (atraso natural do portal) e continua seguindo | Sem teleporte direto para perto do jogador |
| Alvo vai para o End ou para dimensão fora da lista permitida | O JNPC desiste e avisa o jogador seguido que não pode ir | Lista de dimensões permitidas configurável; padrão: mundo normal e Nether. Dimensões de outros mods tratadas como o End |
| Não chega ao portal em 10 s, ou alvo some sem portal (/tp, pérola, morte, logout) | O JNPC desiste | |
| Mensagem ao desistir | Do JNPC para o jogador seguido: "estou voltando para casa" (ou "não posso ir para lá") | |
| Voltar para casa | Anda visivelmente até não haver jogador por perto, some e "viaja" pela simulação preguiçosa (tempo = distância ÷ velocidade de caminhada); reaparece na base | Primeira peça da simulação preguiçosa, antecipada da Fase 4 |
| Jogador entra durante a viagem | Aparece na base | Evita posição calculada dentro de bloco ou lava |
| Fome na Fase 2 | Congelada: o JNPC anda sem gastar comida | Substituída pela fome real na Fase 3 |
| Prioridade entre tarefas | Tarefa que não pode começar passa para a próxima linha; "seguir" só começa com o alvo online, na mesma dimensão e a até 48 blocos; tarefa abandonada não é tentada de novo até o jogador relogar; sem tarefa sobrando, fica parado | Decidido durante a Fase 2 |
| Patrulha com o JNPC longe da base | Em outra dimensão ou a mais de 64 blocos da base: viagem para casa; mais perto, anda até a área | Decidido durante a Fase 2; distância configurável |
| Sumir na viagem para casa | "Por perto" = jogador real a até 48 blocos; se depois de 60 s ainda houver alguém perto, some assim mesmo | Decidido durante a Fase 2; valores configuráveis |
| Conquistas (advancements) | O JNPC não ganha conquistas em nome do jogador nem gera anúncio no chat | Decidido no fim da Fase 2; o progresso que o jogador já tinha fica intacto |
| Itens e XP do chão | O JNPC não pega itens, XP nem flechas do chão | Fase 2, para o jogador voltar com inventário e XP idênticos; desde a Fase 3, o que ele quebra vai direto para a bolsa de expedição; o mesmo vale para os drops de colheita e de caça da patrulha |
| Caça de animais | Só na patrulha ativa; animais passivos comestíveis, fora de cercados | Decidido; ver "Seguir, patrulha e pillagers" |
| Plantação e colheita | Dentro do raio da patrulha; colhe o que está maduro e replanta | Decidido; ver "Seguir, patrulha e pillagers" |
| Plantas extras | Cacau, frutas doces e brilhantes, flor-tocha e jarro são colhidos por último, sem replantio | Decidido na Fase 3 em NeoForge; alga e coro ficam de fora; replantio em "Atualizações futuras" |
| Armas e ferramentas gastas | Com 10 ou menos de durabilidade restante não são usadas | Decidido na Fase 2 em NeoForge (gather min_tool_durability) |
| Estatísticas do jogo | Não contam: nenhuma estatística do jogo (nem o placar ligado a ela) muda enquanto o JNPC age | Decidido na Fase 2 (contavam); mudado na Fase 5, porque missões de estatística (FTB Quests) avançariam pelo trabalho do JNPC |
| Comandos de teste | /ish debug ... (só operadores); "debug" também é palavra reservada | Decidido na Fase 2 em NeoForge |

Regras de minerar e coletar (decididas na Fase 3)

| Caso | Comportamento | Notas |
| Formato no livro | "minerar <alvo> [raio]" e "coletar <alvo> [raio]" (inglês: mine, collect); as duas palavras fazem a mesma coisa | Raio padrão 16, máximo 32 (config) |
| Alvo | Apelido de um arquivo de dados que liga palavra a tag ("carvão" = #c:ores/coal), ou tag direta ("#c:ores/iron") | Apelidos sem acento e sem diferença de maiúsculas; o host acrescenta apelidos por datapack (data/<namespace>/jnpc_targets/) |
| Área | Cubo com o raio da tarefa em volta da base (também para cima e para baixo) | Só chunks já carregados |
| Sem túneis | Só blocos com uma face aberta que o JNPC consiga ver de onde está, como um jogador | Ao quebrar um bloco, os vizinhos que ficam à mostra entram na lista |
| Árvores | Só troncos ligados a folhas naturais (persistent=false; folha de mod sem persistent: a propriedade natural dela, ou natural por padrão, decidido na Fase 5); troncos de construção ficam | Sem replantar nas tarefas minerar e coletar (quem replanta é a patrulha, ver "Seguir, patrulha e pillagers"). Caules do Nether nunca contam como árvore natural |
| Ferramenta | A mais rápida do inventário para o bloco; sem ferramenta adequada a tarefa não começa | Troncos e terra (e variantes) podem ser quebrados com a mão |
| Durabilidade | Ferramenta com 10 ou menos de durabilidade não é usada | Configurável |
| Segurança | Não quebra bloco encostado em lava | |
| Quebra | Pelo caminho normal do jogador; drops pela loot table real (Fortuna e Toque Suave) | Proteção do spawn, claims e logs funcionam; bloco recusado não é tentado de novo na mesma tarefa |
| Fim da tarefa | Sem nada ao alcance, sem ferramenta ou com a bolsa cheia sem baú: leva a bolsa ao Baú de Expedição (se houver) e passa para a próxima linha | Bolsa cheia com baú: guarda e continua a mesma tarefa |
| Longe da base | Em outra dimensão ou a mais de 64 blocos: viagem para casa (igual à patrulha) | |
| Blocos de acesso | Exceção ao "sem túneis": até 2 blocos de acesso (gather access_blocks; 0 = sem túneis puro) para alcançar um bloco escondido de um veio já começado ou um tronco atrás de folhas naturais | Decidido na Fase 3 em NeoForge. Nunca um minério isolado e escondido; não abre caminho para lava nem água, não derruba areia ou cascalho, não abre buraco para baixo. Os blocos de acesso vão para a bolsa |
| Folhas | Nunca usa tesoura nem Toque Suave em folhas; só quebra folhas naturais, e só as guarda como bloco se a tarefa pedir folhas | Decidido na Fase 3 em NeoForge |
| Blocos de fungo do Nether | "coletar" ignora blocos de verruga e de fungo (não há como saber se são naturais) | Decidido no fechamento da Fase 3; ver "Atualizações futuras" |
| Bloco alto | Constrói uma torre de blocos embaixo de si (ver "Árvores, replantio e torre de blocos") | Decidido no fechamento da Fase 3 |

Seguir, patrulha e pillagers (decididas após a Fase 3)

Estas regras ampliam as tarefas "seguir" e "patrulhar". Entram na refação das Fases 2 e 3 em NeoForge; a simulação com o JNPC longe fica para a Fase 4. Todos os números abaixo são valores iniciais e ajustáveis (ver "Configuração pelo usuário"). Mochilas de outros mods ficam de fora por enquanto.

| Caso | Comportamento | Notas |
| Seguir | "seguir <jogador> [defensivo ou agressivo]" (inglês: follow <player> [defensive ou aggressive]). Sem modo (padrão): defende o alvo e ajuda nos ataques dele. Defensivo ("pacifico" nos livros antigos): só ataca quem machucar o alvo ou o próprio JNPC. Agressivo: também ataca por iniciativa o que estiver a até 12 blocos do alvo | Decidido (modos: 2026-12-29) |
| Patrulhar | "patrulhar [raio] [pacifico, ativo ou agressivo]" (inglês: patrol [radius] [peaceful, active ou aggressive]) | Decidido; sem a palavra de modo, vale o modo padrão da config (patrol default_mode, valor inicial: ativo, decidido depois do teste da Fase 2 em NeoForge) |
| Modo agressivo | No seguir e na patrulha (2026-12-29): ataca o que estiver à vista, se tiver 55% ou mais de chance de vencer: monstros, pillagers, neutros, animais soltos e jogadores desconhecidos. Nunca ataca aldeões, golens, pets, animais de cercado, gente do time ou com laço de amizade. Neutros e pillagers contam com o grupo em volta. Creeper, só com arma de longe e munição. Desconhecido: 25% de ataque sem aviso; senão, aviso e espera sorteada de 3 a 10 s; sair da área encerra a luta. Longe: 1,5 vez as lutas esperadas, sem jogadores | Decidido e implementado; os números esperam partidas de verdade |
| Patrulha pacífica | Só realiza ações hostis (atacar) para se defender. Pode colher e replantar plantas e árvores, mas não caça | Decidido |
| Patrulha ativa | Realiza todas as ações abaixo, por ordem de prioridade | Decidido |

Seguir: defesa do alvo

| Caso | Comportamento | Notas |
| Gatilho | Quando um mob hostil causa dano ao jogador seguido, o JNPC passa a atacar esse mob | Só um dos comportamentos do lobo; sem afugentar mobs e sem caçar por conta própria; a IA do lobo não é copiada |
| Ajudar no ataque do alvo | Também ataca o mob que o jogador seguido está atacando | Padrão: ligado; ajustável |
| Alvos válidos | Só mobs hostis. Nunca animais, aldeões, pets de qualquer jogador, golems nem jogadores | Pillagers seguem a seção própria abaixo |
| Alcance | Só defende se estiver a até 16 blocos do alvo; se estiver mais longe, anda até ele. Desiste da perseguição a mais de 24 blocos do alvo | Ajustável |
| Creepers | Não ataca corpo a corpo: mantém distância e usa arco ou besta se tiver; sem arma de longe, se afasta | Evita explosões no alvo |
| Armas e escudo | Usa a melhor arma do inventário e escudo, se houver; arco ou besta se tiver munição | Fase 2: melhor arma corpo a corpo e escudo; arco ou besta só contra creepers. Arma de longe como preferência geral na Fase 4 |
| Vida baixa do JNPC | Abaixo de 30% de vida, para de atacar e se afasta atrás do alvo | Ajustável |
| Dano no JNPC (até a Fase 4) | O JNPC leva dano normal, inclusive de queda. Um golpe que o mataria é anulado e ele faz a viagem para casa | Decidido no início da Fase 2 em NeoForge; a morte de verdade entra na Fase 4 |
| Desgaste | Mesma regra do anti-farm: 15% a mais de desgaste | |

Seguir: apoio com poções

| Caso | Comportamento | Notas |
| Poções usadas | Poções de arremesso (respingo) do inventário do JNPC, só com efeitos da categoria benéfica. Nunca poções nocivas | Funciona com poções de outros mods; o host bloqueia algumas por datapack. Poções persistentes (nuvem no chão) ficam para depois |
| Cura | Alvo com menos de 40% de vida: joga cura instantânea ou regeneração | Ajustável |
| Fogo | Alvo pegando fogo ou na lava: resistência ao fogo | |
| Ar | Alvo sem ar: respiração aquática | |
| Buffs de combate | No início de um combate: força, velocidade, resistência, uma vez por combate | Não sobrepõe efeito igual que o alvo já tenha |
| Segurança do respingo | Só joga com o alvo ao alcance e em linha de visão. Não joga se houver mob hostil no raio do respingo | Cura machuca mortos-vivos; buff fortalece o monstro |
| Cooldown | 3 s entre arremessos | Ajustável |
| Consumo | 1 poção do inventário do JNPC por arremesso | |

Patrulha ativa: recursos renováveis e invasores

| Ação | Regra | Notas |
| Árvores | Reaproveita a regra da Fase 3: só troncos ligados a folhas naturais, sem túneis. Replanta com a muda que a árvore deu, no solo válido do mesmo ponto | A muda vem da bolsa de expedição. Sem muda, não replanta. Árvore 2x2 com menos de 4 mudas fica reservada (ver "Árvores, replantio e torre de blocos") |
| Plantações | Colhe só o que estiver maduro e replanta com uma semente da própria colheita | Cana, bambu e cacto: corta e deixa a base. Melão e abóbora: quebra o fruto e deixa o caule. Cultura desconhecida de outro mod: ignorada |
| Caça | Só animais passivos comestíveis, fora de cercados | Ver "Animais protegidos" abaixo |
| Invasores | Ataca mobs hostis dentro do raio da patrulha, com as regras de defesa de "Seguir: defesa do alvo" | Creepers e pillagers seguem as exceções |
| Onde atua | Só dentro do raio da patrulha em volta da base e só onde o jogador poderia quebrar o bloco | Claims valem |
| Itens obtidos | Vão para a bolsa de expedição, como na Fase 3. Sementes e mudas usadas saem da bolsa | |
| Fome em ação ativa | Custo igual ao de minerar: 1 ponto a cada 1,5 min | Ver "Custo por tarefa" em "Fome e limite de tempo" |
| Simulação longe (por enquanto) | Colheita, caça e invasores só acontecem ao vivo | O cálculo por valor esperado fica para a Fase 4 |

Prioridade entre ações da patrulha

| Situação | Ordem | Notas |
| Normal | 1) defender-se e atacar invasores, 2) colher, 3) replantar, 4) caçar, 5) patrulhar | Decidido |
| JNPC faminto ("sem comida": nenhuma comida no inventário e fome ≤ 6) | 1) defender-se, 2) ações que rendem comida (colher plantações comestíveis, depois as demais fontes de comida), 3) as outras ações, 4) caça por último entre as ações de comida | Decidido |
| Destino da comida | Vai para a bolsa de expedição, para o jogador não precisar sair atrás de comida ao voltar ao servidor | Decidido; não prolonga o tempo offline: o "sem comida" da Fase 3 continua valendo e o relógio de 10 min não recomeça se o JNPC achar comida |

Animais protegidos (nunca caçados)

| Critério | Como identifica | Notas |
| Com nome, atrelado, domesticado, selado, filhote | Dados da própria entidade | |
| Em cercado ou fazenda | Teste de saída: se o animal não tem caminho até espaço aberto num raio de 16 blocos, está cercado | Heurística: acha a maioria dos casos, não todos |
| População mínima | Nunca reduz uma espécie abaixo de 2 adultos no raio | Decidido; é a segunda proteção quando o teste de cercado falha |
| Espécies caçáveis | Tag im_still_here:jnpc_huntable (vaca, porco, galinha, ovelha, coelho, coguvaca), mudável por datapack | Decidido na Fase 3 em NeoForge |

Caça (decidida na Fase 3 em NeoForge)

| Caso | Comportamento | Notas |
| Onde caça | Na patrulha ativa e na tarefa "caçar [alvo] [raio]" (inglês: hunt), em qualquer modo de patrulha | A patrulha pacífica não caça |
| Intervalo | Entre um animal morto e o próximo, 2 min (patrol hunt_interval) | Gravado na ficha: sobrevive a um reinício |
| Animal que escapa | Fica de lado por 1 min; depois de 3 fugas, é ignorado até a patrulha ou a tarefa acabar | |
| Fim da tarefa "caçar" | Quando não sobra animal do alvo no raio (os de lado por fuga contam como restantes; os recusados pelas regras e os que saíram do raio não) | Guarda a bolsa e segue para a próxima linha |
| Esperando o intervalo | A tarefa "caçar" passeia em volta da base, dentro do raio, sem colher | Custo de fome reduzido: 1 ponto a cada 8 min (hunger hunt_wait_cost) |
| Com fome | A primeira linha "caçar" do livro vem antes das plantas de comida | |
| Desistência no combate | Desiste se o animal sai do raio, com vida baixa, ou depois de 10 s sem um golpe que tire vida | Só um golpe que tira vida conta: um alvo invulnerável ou protegido faz o JNPC desistir (vale também para mobs hostis) |
| Drops e XP | De qualquer mob morto pelo JNPC vão para a bolsa | O que não couber cai no chão |

Árvores, replantio e torre de blocos (decididos na Fase 3 em NeoForge)

| Caso | Comportamento | Notas |
| Árvores na patrulha | Nas duas patrulhas (pacífica e ativa), uma árvore por vez; a patrulha "sem comida" não corta árvores | Árvore só conta se o tronco de baixo estiver sobre terra |
| Mudas | Depois dos troncos, quebra as folhas naturais ao alcance, com enxada ou na mão, até ter as mudas; nunca quebra folhas de uma árvore vizinha de pé | |
| Qual muda | A da espécie de folha mais quebrada | Resolve árvores misturadas |
| Sem muda | Não replanta | |
| Árvore 2x2 com menos de 4 mudas | Fica reservada: o lugar é gravado na ficha e as mudas ficam na bolsa até chegarem a 4; aí a patrulha volta e planta as quatro | A reserva é esquecida no login do jogador |
| Torre de blocos | Para alcançar troncos, folhas e blocos altos (patrulha e coletar), o JNPC pula e coloca blocos embaixo de si: da bolsa primeiro e, se ela não bastar, do inventário do jogador; cada bloco volta para onde saiu (tag de item im_still_here:jnpc_pillar_blocks: terra, pedregulho, pedregulho de ardósia, netherrack, pedra-negra, pedra do End, tábuas, pedra, ardósia, andesito, diorito e granito) | Até 8 blocos de altura (gather max_pillar_height; 0 = nunca); para troncos e folhas de árvore, até 24 (gather max_tree_pillar_height). Só onde o alvo é visível do topo, exceto troncos (as folhas no caminho são quebradas). Inventário e tábuas: Fase 5 |
| Árvores altas 2x2 (Fase 5) | Tronco 2x2 com 8 andares ou mais: o JNPC abre uma escada caracol dentro do tronco, sobe até o topo e corta na descida, com os galhos ao alcance (gather spiral_branch_radius); um galho escondido atrás de até 3 folhas é destapado | Pinheiro gigante nunca é replantado (espalha podzol; tag jnpc_no_square_replant); as mudas ficam na bolsa |
| Árvore inteira (Fase 5) | A árvore é uma unidade: começando dentro da área, o corte vai até o último tronco ligado, mesmo fora do raio; a busca de folhas para mudas vai até o tronco mais alto | Até 256 troncos por árvore |
| Corte interrompido (Fase 5) | Se o JNPC sai do mundo no meio de uma árvore, desce antes e, na volta, termina a mesma árvore pelos mesmos degraus | Anotado no arquivo do jogador; o login apaga a anotação |
| Pontes (Fase 5) | Alvo do outro lado de um buraco ou da água: o JNPC anda até a beira, agacha e põe blocos à frente (mesmos blocos da torre, até gather max_bridge_length, 12). Ponte para troncos é desmontada depois; ponte para outro bloco fica no mundo | A ponte temporária fica gravada e é desmontada mesmo depois de crash, reinício ou ida para longe |
| Árvores de mods (Fase 5) | Testadas com 13 mods do ATM11; árvores de cogumelo (blocos de cogumelo) ficam de fora até uma validação manual | Ver "Atualizações futuras" |
| Fim da torre | Desmontada pelo caminho normal de quebrar; os blocos voltam para a bolsa | E vão para o Baú de Expedição como qualquer item |
| Torre interrompida | Luta, troca de tarefa, saída do mundo ou crash: os blocos são tirados direto (sem quebrar) e voltam para a bolsa; o JNPC fica na base da torre | A torre é gravada na ficha para ser desfeita depois de um crash |

Falas do JNPC (decididas no fechamento da Fase 3)

| Caso | Comportamento | Notas |
| Onde ficam | Num datapack: data/<namespace>/jnpc_messages/*.json, por motivo (saída por fome, saída com a bolsa cheia, desistência do seguir) | O host e outros mods somam frases; "replace": true troca as anteriores; {nick} vira o nome do jogador |
| Como aparecem | Como fala do JNPC no chat: "<Nick> frase" | Motivo sem frase: o JNPC fica calado |

Pillagers e raids

| Caso | Comportamento | Notas |
| Quem conta | Pillager, vindicator, evoker, ravager e illusioner (e qualquer um que carregue estandarte) | Por tag de datapack (im_still_here:jnpc_flee_from), sem IDs fixos. A bruxa fica fora da lista de fuga: é tratada como mob hostil comum (decidido no início da Fase 2 em NeoForge) |
| Reação | O JNPC não os ataca por iniciativa. Ao ver um a até 24 blocos, se afasta em direção à base (ou ao alvo seguido) e evita a área por 5 min | Decidido |
| Encurralado | O JNPC tenta se defender por 10 s e depois volta a fugir | Vale para todo perigo do qual ele foge (decisão de 2026-12-29). Só está encurralado quem **não acha saída** em 8 direções (numa beira alta, ou com o perigo a até 6 blocos por 2 s) ou quem **tentou outras direções** por mais 4 s (`raids.cornered_detour_seconds`) e continua com o perigo colado. As áreas evitadas ficam só na memória (somem num reinício) |
| Capitães | Só os ataca em autodefesa | Desde a 1.21 (vale na 1.21.1), matar um capitão (quem carrega o estandarte) não dá Mau Presságio: ele deixa cair uma Garrafa Sinistra, e o efeito só vem ao beber. O JNPC não pega itens nem bebe |
| Mau Presságio do jogador | Se o jogador deslogou com Mau Presságio, o efeito continua no JNPC e corre até acabar (continuidade). Enquanto ele durar, o JNPC não entra em área de vila; se a base fica numa vila, ele espera fora dela | Decidido no início da Fase 2 em NeoForge (substitui a remoção do efeito ao devolver o estado). Evita raid disparada offline |
| Revisão futura | Reavaliar quando existir o complemento They Are Here | |

Combate e sobrevivência (decididos na Fase 5)

| Caso | Comportamento | Notas |
| Regra geral | O JNPC age como um ser vivo: diante de uma agressão, preservar a vida vem antes de tudo (fuga, poções, combate, tarefa) | Decidido pelo autor; a ordem de decisão fica no PRIORIDADES.md |
| Patrulha pacífica | Foge de monstros que o veem ou o têm como alvo (patrol pacific_flee_distance); luta só com quem o ataca primeiro e foge com a vida baixa; atirador que ataca primeiro: revida com arco ou besta, sem eles foge | Longe, menos lutas, mas não nenhuma (risk pacific_encounter_multiplier 0,25) |
| Autodefesa | Revida qualquer mob que o tem como alvo, inclusive neutros bravos e golens; nunca provoca um neutro calmo | Jogadores, aldeões e pets ficam fora da autodefesa |
| Jogador que ataca o JNPC | Luta se a chance de vencer for de 55% ou mais; senão foge | Mais testes contra jogadores nos próximos releases |
| Jogador que bate no JNPC enquanto ele segue alguém | Quem ele segue: sempre perdoado. Companheiro (mesmo time do jogo ou do FTB Teams, ou 10 min somados a até 16 blocos de quem ele segue): 3 golpes em 30 s; no 4º, o laço pelo tempo se quebra e o JNPC fica atrás de quem segue, sem revidar. Estranho: no 1º golpe, aviso e passo atrás; no 2º em até 10 s, a regra comum. Com 3 corações ou menos, afasta-se de qualquer agressor, sem revidar | Decidido em 2026-12-29; tudo em `follow` na config. Números à espera de testes em multiplayer |
| Ritmo do golpe | Espera a barra de ataque cheia mais 0,75 s; 2 s entre flechas | combat melee_extra_delay_seconds e ranged_shot_cooldown_seconds |
| Creeper | Com arco, atira de longe; sem arco, golpe e recuo, repetindo; nunca para ao lado dele | Creeper vindo para cima vira alvo em qualquer tarefa |
| Homem do Fim | Com chance de vencer abaixo de 55%, evita provocá-lo (olha para os pés dele); bravo, 75% dos golpes miram as pernas | Limitação aceita: olhando para os pés dele, não mira outro alvo na mesma direção |
| Monstros que pedem medo | Tag jnpc_flee_from (ex.: ciclope, górgona): foge; jnpc_avoid_gaze: não olha o rosto; jnpc_sprint_jump_from: foge correndo e pulando | Fuga perseguida continua até raids chased_flee_distance (64) |
| Correr pulando | Com 60% da vida ou menos, fugindo ou recuando de qualquer perigo, o JNPC corre pulando para ganhar velocidade; acima disso, só corre (do ciclope, sempre pulando) | `raids.sprint_jump_health`; não pula se não houver chão seguro à frente (2026-12-29) |
| Pular da beira | Sem saída, numa beira alta e com menos de 55% de chance de vencer, o JNPC pula se sobrar pelo menos 1 coração e meio depois da queda | `raids.edge_jump_min_hearts`; o chão embaixo precisa ser seguro (sem lava, fogo, cacto) e não ficar mais perto do perigo; água de 2 blocos ou mais conta como queda sem dano (2026-12-29) |
| Empurrão (knockback) | O JNPC é empurrado pelos golpes, também os de jogadores | Corrigido em 2026-12-29 |
| Portal | O JNPC pode atravessar portais, mas não fica parado dentro de um por acidente: depois de 1 s, anda para fora | Seguindo um jogador que atravessou, ele espera a travessia; lutando ou fugindo, a regra espera (2026-12-29) |
| Depois da fuga | Fica longe observando enquanto vê o perigo, sem voltar ao trabalho; a espera (5 s) só corre depois que o perigo some de vista, até o teto de 60 s | Fugindo de um **jogador**, espera longe até o medo passar (30 s depois do último golpe) e volta uma vez só. Beira alta (queda de 4 blocos ou mais) só conta com o perigo a até 16 blocos (`raids.edge_threat_distance`) e sem outra saída (2026-12-29) |
| Tiro em parábola | Já lutando com um inimigo que passou do limite da perseguição, a até 59 blocos: para e atira em arco; mais longe, desiste dele | combat long_shot_max_distance |
| Ghast e blaze | Notados de longe (combat long_sight_distance) e atacados primeiro, com arco | Tag jnpc_long_sight_targets |
| Cocatriz | Corre até ela e luta de espada (o olhar dela só fere de longe) | |
| Piglins | Vestindo uma peça que acalma piglins (regra do próprio jogo), o JNPC não os ataca, a não ser que já estejam atrás dele | Ouro só no inventário não acalma |
| Arma evitada | Uma arma com encantamento da tag jnpc_avoided_weapon_enchantments (ex.: Conhecimento das Eras) só é usada no seguir; fora dele, o JNPC usa o melhor outro item que ganhe da mão vazia (machado, picareta, pá) | Decidido na Fase 5; ao vivo e longe |
| Comer em perigo | Só come em segurança, salvo com menos de 6 corações (proporcional à vida máxima) | hunger danger_eat_health |

Presença no servidor (decidida na Fase 5)

| Caso | Comportamento | Notas |
| Criativo e espectador | Quem sai nesses modos não vira JNPC | |
| Sono | O JNPC não conta na porcentagem de jogadores dormindo | |
| /list e menu de servidores | O JNPC não aparece | A pausa do servidor vazio continua contando o JNPC |
| Phantoms | Nenhum nasce por causa do JNPC; o tempo dele acordado não conta na insônia do jogador | O livro recusa "caçar phantom" |
| Saída da fila | O JNPC nasce perto da cama (ou da âncora, ou do spawn), não onde o jogador saiu | |

Expedição (decidida na Fase 5)

| Caso | Comportamento | Notas |
| Linha do livro | "expedição <bioma, estrutura ou desconhecida>" | Lugar ainda não desbloqueado: erro no chat e o livro vira "expedição desconhecida" |
| Desbloqueio | Biomas e estruturas (inclusive de mods) que o jogador real pisa; guardados na lista dele e num catálogo do mundo | Tag jnpc_expedition_ignored tira lugares |
| Viagem | Pela conta: a ida não é encontrável; a volta para casa é encontrável | Só lugares já gerados; nenhum chunk é criado |
| Trabalho | Longe, por valor esperado: blocos, caça e baús do lugar (baús uma vez por expedição, com espera de 24 h); dificuldade = perigo do lugar x multiplicador do lugar | expedition work_minutes (60) |
| Terras desconhecidas | Sorteio de um lugar do catálogo (de preferência não desbloqueado pelo jogador): dificuldade x1,5 e recompensa x2 | O lugar não fica desbloqueado |
| Fim | Volta para casa, guarda a bolsa no Baú de Expedição e segue para a próxima linha | Regras novas pedidas para a expedição longa em "Atualizações futuras" |
| Visita no meio | Cada visita de um jogador ao lugar encerra uma conta longe; a seguinte desconta os blocos e animais que já renderam nesta expedição. Uma expedição nova começa com o lugar cheio | Decisão do usuário (2026-12-29) |

Configuração pelo usuário

| Caso | Comportamento | Notas |
| Valores ajustáveis | Todos os números das regras acima: alcances (16 e 24 blocos), vida do JNPC (30%) e do alvo (40%), cooldown das poções, custo de fome, população mínima, tempo de fuga | Ficam no arquivo de config do mod (NeoForge: config/im_still_here-server.toml, comentado; uma cópia em world/serverconfig/ vale só para aquele mundo). Cada chave entra na fase da regra que ela ajusta |
| Comando | /ish <área> <chave> [valor], com a área indicando a função ajustada (follow, potions, patrol, raids, hunger, gather, far, risk, balance, combat, hunt, expedition, radar). Sem valor, mostra o atual; com valor, altera e grava no arquivo | Decidido; nomes em inglês, como list e clear (palavras reservadas). Só regras de jogo vão para a config; física, mira e tempos de segurança ficam como constantes comentadas no código (Fase 5) |
| Quem ajusta | Só operadores | Decidido; ajuste por jogador, pelo livro, fica para depois |

Chaves sugeridas (nomes e padrões iniciais; o Claude Code pode ajustar)

| Área | Chaves e padrões | Notas |
| follow | defend_range 16 blocos, chase_limit 24 blocos, retreat_health 30%, assist_attack ligado | |
| potions | heal_below 40%, cooldown 3 s | |
| patrol | default_mode ativo, min_adults 2, pen_radius 16 blocos, hunt_interval 2 min, full_bag_patrol_time 15 min | |
| raids | flee_distance 24 blocos, avoid_time 5 min | |
| hunger | work_cost 1 ponto a cada 1,5 min (minerar, coletar, colher, caçar, lutar), walk_cost 1 ponto a cada 4 min (andar), hunt_wait_cost 1 ponto a cada 8 min (esperando o intervalo da caça) | Nomes reais da Fase 3 em NeoForge |
| gather | default_radius 16, max_radius 32, min_tool_durability 10, bag_slots 27, access_blocks 2, chest_max_distance 64, overflow_chest_radius 5, max_temporary_chests 3, max_pillar_height 8 | Área criada na Fase 3 |
| far | vanish_delay 5 s, work_time_multiplier 3, walk_seconds_per_block 3 s, hunt_interval_multiplier 3, blocks_per_tick 4, travel_safe_minutes 3 | Área criada na Fase 4 (simulação longe) |
| balance | extra_wear 15%, efficiency 70%, fatigue_step_hours 3, fatigue_per_step 15%, min_performance 40%, inactivity_hours 24, max_jnpcs 5 | Área criada na Fase 5 (anti-farm) |
| combat | self_defense_range 16, give_up_seconds 10, creeper_safe_distance 7, ranged_min_distance 5, ranged_max_distance 20, melee_extra_delay_seconds 0,75, ranged_shot_cooldown_seconds 2, enderman_min_win_chance 55%, enderman_leg_aim_chance 75%, long_shot_max_distance 59, long_sight_distance 59 | Área criada na Fase 5 |
| hunt | max_escapes 3, escape_retry_seconds 60, rejected_seconds 30, empty_scans_to_finish 3 | Área criada na Fase 5 |
| expedition | work_minutes 60, unknown_difficulty_multiplier 1,5, unknown_reward_multiplier 2, loot_cooldown_hours 24 | Área criada na Fase 5 |
| radar | enabled desligado, hide_coordinates ligado, show_names, include_players, history | Ferramenta de debug, fora do release (Fase 5) |
| risk | encounters_per_hour 40, damage_variation 25%, unknown_danger_min 30%, unknown_danger_max 50%, unknown_reward_multiplier 2, death_bag_loss_min 60%, death_bag_loss_max 80%, death_wear_min 75%, death_wear_max 90%, death_keep_xp_factor 50%, grave_mods (gravestone, tombstone, yigd) | Área criada na Fase 4 (risco, morte e punição) |

Campos de cada tarefa

| Campo | Descrição |
| Tipo | Minerar, coletar, patrulhar ou seguir |
| Modo | Patrulha: pacífico, ativo ou agressivo (opcional; padrão da config). Seguir: defensivo ou agressivo (opcional; sem ele, o padrão) |
| Alvo | Tag de blocos ou itens |
| Área | Centro e raio (base, cama ou coordenadas) |
| Prioridade | Ordem entre tarefas |
| Condição de parada | Ex.: voltar se a vida ficar abaixo de um percentual |

Fome e limite de tempo

O tempo que o JNPC trabalha é limitado pelo gasto real de comida do inventário do jogador.

| Campo | Valor | Notas |
| Limite de tempo | Gasto real de comida no inventário | Usa a mecânica de fome do jogo |
| Custo por tarefa | Além dos gastos normais do jogo: minerar e coletar, 1 ponto de fome a cada 1,5 min; patrulhar, seguir e voltar para casa, 1 ponto a cada 4 min enquanto só anda; parado, nada. Ações ativas da patrulha e do seguir (colher, caçar, lutar) custam como minerar: 1 ponto a cada 1,5 min | Decidido na Fase 3; o custo por ação ativa foi decidido depois (ver "Seguir, patrulha e pillagers"); configurável (hunger work_cost e walk_cost). Esperando o intervalo da caça, 1 ponto a cada 8 min (hunger hunt_wait_cost) |
| Ordem de consumo | Da comida que enche menos a barra de fome para a que mais enche. | Ordem fixa, sem escolha do jogador |
| Quando come | Assim que a comida cabe inteira na barra (sem desperdício) | Decidido na Fase 3 |
| Comidas excluídas | Tag de datapack (jnpc_inedible): maçã dourada, maçã dourada encantada, fruta do coro, carne podre, olho de aranha, baiacu, batata venenosa, ensopado suspeito | Decidido na Fase 3; a batata venenosa entrou no fechamento da Fase 6 (achada no teste do evento 3) |
| Piso da fome | "Sem comida" = nenhuma comida no inventário e fome ≤ 6; a fome nunca desce abaixo de 6 | Decidido na Fase 3; configurável |
| Sem comida (opção A) | Patrulha os arredores da base por 10 min | Decidido na Fase 3; configurável. Na patrulha ativa o JNPC já busca comida para o jogador (ver "Seguir, patrulha e pillagers"), mas isso não prolonga o tempo offline nem reinicia este relógio |
| Sem comida (opção B) | Depois da patrulha, fica 2 min parado e desloga de vez do servidor | Remove o JNPC e salva o estado; o jogador volta onde o JNPC estava |
| Vida baixa | Ferido e com comida, o JNPC come mesmo desperdiçando um pouco, para a fome chegar a 18 e a vida voltar pela regeneração normal | Decidido na Fase 3 em NeoForge; sem descanso forçado na base |
| Relógio do "sem comida" | Gravado na ficha: um reinício continua a contagem | Decidido na Fase 3 em NeoForge |
| Escolha entre A e B | A e depois B (decidido na Fase 3) | Ao sair, o JNPC fala no chat (só para quem estiver online) uma frase dramática sobre a fome, sorteada de uma lista num datapack (ver "Falas do JNPC") |

Risco e combate

O risco da expedição é calculado a partir da armadura e do DPS do jogador, e a punição por falha é parcial, nunca a perda total do inventário.

| Campo | Valor | Notas |
| Entradas do cálculo | Armadura (incluindo dureza e encantamentos de proteção) + a melhor arma do jogador (dano, velocidade e encantamentos; espada ou arco/besta) | Mais o perigo da área e do horário, e a dificuldade do mundo |
| Modo perto | Combate real, com a IA da entidade | Com arco ou besta e munição, atira com o alvo a mais de 5 blocos e ninguém na linha de tiro; perto, espada (decidido na Fase 4) |
| Modo longe | Valor esperado: dano recebido, tempo para matar cada mob, encontros por hora (40 numa área de perigo 100%; a área real usa a fração dela) | Sem simular golpe a golpe. Em cada luta vale a arma que toma menos dano (arco enquanto houver flechas); as flechas gastas saem do inventário |
| Mobs prováveis | Pelas regras de spawn do próprio jogo: listas do bioma e das estruturas, luz, de dia e de noite; funciona com mobs de outros mods | Decidido na Fase 4. Tag jnpc_risk_ignored tira da conta chefes e o Warden |
| Terras desconhecidas | Área que não pôde ser olhada: perigo sorteado pela dificuldade entre 30% e 50% à noite, com zumbi, esqueleto, aranha e creeper; drops e XP contam em dobro | Decidido na Fase 4 |
| Aleatoriedade | Sorteio com base nos valores esperados (dano de cada luta de 75% a 125% da média) | Variação entre expedições |
| Resultados | Vida restante, fome, durabilidade gasta, drops (loot table real) e XP na bolsa |  |
| Falha | Só a morte do JNPC; não há "sorteio ruim" sem morte | Decidido na Fase 4 |
| Inventário original | Protegido; sofre apenas desgaste (e as regras da morte) |  |

Morte e drops

Revisto na Fase 4: o JNPC não morre "pelo jogo" (nada cai no chão e não há tela de morte); o mod aplica a punição por conta própria.

| Campo | Valor | Notas |
| Quando morre | Ao vivo, o golpe que o mataria; longe, quando a vida acaba nas lutas esperadas | O golpe letal é anulado e vira a morte |
| Sem keepInventory e sem mod de lápide | Perde de 60% a 80% da bolsa de expedição (itens e XP); os itens equipados (armadura e mãos) perdem de 75% a 90% da durabilidade que ainda resta | Configurável (risk death_bag_loss e death_wear) |
| Com keepInventory e sem mod de lápide | Nenhum item se perde; todo item com durabilidade do inventário perde de 75% a 90% da durabilidade que resta; o XP da bolsa chega ao jogador pela metade | O XP que o jogador já tinha fica intacto |
| Com mod de lápide (mudado na Fase 5) | O JNPC morre de verdade e o mod cria a lápide onde ele morreu. Sem keepInventory, vai tudo para a lápide (inventário e bolsa); com keepInventory, só a bolsa. O desgaste de 75% a 90% e a metade do XP da bolsa continuam valendo | Mods de lápide pela lista risk grave_mods (padrão inclui epitaphs). Morte longe: a lápide aparece quando o JNPC volta ao mundo na hora da morte; se o jogador entrar antes, vale a regra sem lápide. A morte não marca waypoint; o aviso do login dá as coordenadas |
| Desgaste | Nunca quebra um item (sobra pelo menos 1) | |
| Efeito no jogador real | Sem tela de morte: no próximo login ele aparece na base, com vida e fome cheias, e lê um aviso de que o JNPC morreu na exploração | O Diário de Expedição também conta a morte (Fase 6, evento 2) |
| Cobrança dupla | Nenhuma: a punição é aplicada uma vez e gravada junto com o inventário | |

Baús

O JNPC guarda o que coleta num Baú de Expedição escolhido pelo jogador e pode construir, no máximo, um baú duplo próprio.

| Campo | Baú de Expedição | Baú construído pelo JNPC |
| Origem | Qualquer baú ou bloco de armazenamento, selecionado com Shift + botão direito segurando o To Do List | Construído pelo JNPC quando o baú de expedição enche |
| Quantidade (por enquanto) | 1 | 1 baú duplo (2 baús) |
| Materiais | Não se aplica | Madeira procurada nos baús perto de uma crafting table no perímetro da base |
| Baú cheio | O JNPC para de coletar, ou usa o baú construído |  |
| Compatibilidade | API de inventário do loader | Funciona com baús e barris de outros mods |

| Caso | Comportamento |
| Baú destruído | Usar a regra do baú duplo |
| Chunk do baú descarregado | O chunk do baú é carregado só no instante do depósito (decidido na Fase 4) |
| Baú longe, na mesma dimensão (Fase 4) | Longe dos jogadores: a ida e volta (pela velocidade da viagem) sai do tempo de trabalho, a bolsa é guardada e o trabalho continua. Ao vivo, baú a mais de 64 blocos: viagem de depósito (anda um pouco na direção dele, guarda e some pelo tempo de ida e volta, voltando ao mesmo lugar) |
| Permissão longe (Fase 4) | O mesmo evento de clique com o botão direito que os mods de claim escutam, sem abrir a tela; vale também no login do jogador |
| Baú em outra dimensão | O JNPC não conhece portais: não vai; a bolsa fica para o login (baú de sobra se não couber) |
| Permissão de acesso | Só baús que o jogador já poderia abrir normalmente; checado na seleção e a cada depósito, com aviso no chat se for recusado |

Regras da bolsa e do Baú de Expedição decididas na Fase 3

| Caso | Comportamento | Notas |
| Bolsa de expedição | Guardada no arquivo do jogador, junto com o inventário; 27 espaços | Configurável |
| XP dos blocos | Guardado na bolsa e entregue ao jogador no login | Não vai para o baú |
| Entrega no login | Itens da bolsa vão para o inventário do jogador; o que não couber vai para um baú de sobra | Sem lugar livre, a sobra cai aos pés do jogador |
| Baú de sobra | Gerado no bloco livre mais próximo, num raio de 5 blocos; só o jogador abre na primeira vez, depois qualquer um; some (sem dropar o bloco) quando é fechado vazio; não pode ser quebrado | Nenhum item se perde |
| Escolha do baú | Só o dono do livro escolhe; livro sem dono passa a ser de quem escolheu; o baú fica gravado no livro | Baú trancado é sempre recusado na escolha (a mão está com o livro) |
| Armazenamentos aceitos | Qualquer um que a API de inventário do loader reconhece (capabilities de itens no NeoForge) (baú, barril, baús de outros mods) | Armazenamento de outro mod sem tela conta como recusado |
| Quando deposita | Quando a bolsa enche (depois continua a mesma tarefa) e ao terminar cada minerar/coletar | |
| Depósito | O JNPC anda até o baú e o abre como um jogador (tranca e claims valem) | Na Fase 3, só a pé, na mesma dimensão e a até 64 blocos |
| Como guarda | Pela face do baú virada para o JNPC; se ela recusar, pelo bloco inteiro (sem lado) | Decidido no fechamento da Fase 3 |
| Baú cheio, destruído ou recusado | O JNPC cria um baú temporário ao lado do Baú de Expedição e guarda nele, e segue como se o depósito tivesse dado certo | Decidido no fechamento da Fase 3; ver "Baús temporários" |
| Baú inalcançável (outra dimensão, longe, sem caminho) ou sem lugar para o baú temporário | O que não coube fica na bolsa; na patrulha, vale o "modo bolsa cheia" | O jogador recebe um aviso no chat no próximo login (no máximo 10 avisos guardados) |
| Bolsa cheia na patrulha | Leva ao Baú de Expedição e a mesma patrulha continua. Sem baú, ou com o depósito falhando: só patrulha (sem colher, cortar árvores nem caçar) por 15 min e depois sai do servidor com uma fala sorteada | Relógio gravado na ficha (um reinício continua a contagem); só um depósito que dá certo encerra o modo; a patrulha "sem comida" ignora este modo |
| Com fome e bolsa cheia | Guarda a bolsa primeiro e depois procura comida | Decidido no fechamento da Fase 3 |
| Clique com o livro | Shift + botão direito com o livro em qualquer bloco nunca abre a tela do livro; num bloco que não serve de Baú de Expedição não faz nada (um armazenamento recusado pela tag ainda mostra a mensagem) | Decidido no fechamento da Fase 3 |
| Baú duplo construído pelo JNPC | Adiado para "Atualizações futuras" (decidido no fechamento da Fase 5) | Os baús temporários cobrem o baú cheio |

Baús temporários (decididos no fechamento da Fase 3)

| Caso | Comportamento | Notas |
| Quando aparece | O JNPC chega ao Baú de Expedição e não consegue guardar (cheio, quebrado, trancado, área protegida) | |
| Onde e como | Ao lado do Baú de Expedição, colocado pelo caminho normal de colocar bloco (mods de claim podem recusar) | |
| Quantos | No máximo 3 por jogador (gather max_temporary_chests; 0 = nunca cria) | Os próximos depósitos tentam primeiro o Baú de Expedição, depois os temporários que já existem, e só então criam outro |
| Regras do baú | As mesmas do baú de sobra: só o jogador abre na primeira vez, ninguém quebra, some (sem soltar o bloco) quando fica vazio e fechado | O jogador recebe um aviso no login com o lugar dos baús |
| Sem lugar ou no limite | Vale a regra de baú inalcançável (bolsa fica com os itens; na patrulha, modo bolsa cheia de 15 min) | |

Anti-farm

A progressão offline é a recompensa do mod; os mecanismos abaixo só impedem exploração sem limites.

| Mecanismo | Valor | Status |
| Bolsa de expedição separada | Punição recai só sobre o que o JNPC coletou | Decidido |
| Chance de punição ligada ao risco | Armadura + DPS vs perigo da área | Decidido |
| Baú cheio para a coleta | Limite natural de coleta | Decidido |
| Rendimento decrescente por tempo | A cada 3 h de sessão (servidor ligado), cada bloco ou animal leva 15% mais tempo, ao vivo e longe. Piso de 40% no ritmo FINAL (eficiência e cansaço juntos; decisão do usuário em 2026-12-13: o JNPC nunca trabalha abaixo de 40% de um jogador; se a eficiência configurada for menor que o piso, vale a eficiência) (balance fatigue_*, min_performance). O cansaço só zera quando o jogador entra | Implementado (Fase 5) |
| Rendimento decrescente por área | Perigo da área | Implementado (Fase 4) |
| Eficiência menor que a do jogador ativo | O JNPC quebra blocos a 70% da velocidade de um jogador; ferramenta e encantamentos continuam contando. Soma com o freio longe (far work_time_multiplier) | Implementado (Fase 5) |
| Desgaste de ferramentas, arma e armadura | 15% maior para o JNPC, em todo item que ele desgasta; frações arredondadas para baixo (acumuladas por item ao vivo; na conta longe, de uma vez) | Implementado (Fase 5) |
| Itens raros | Sem restrição: a sorte do jogador (inclusive a de mods) vale para o JNPC, ao vivo e longe | Decidido na Fase 5 (substitui "itens raros restritos") |
| Limite de JNPCs ativos no servidor | balance max_jnpcs (padrão 5). Acima dele, quem desloga entra numa fila: nada acontece com o personagem; abrindo vaga, o primeiro vira JNPC perto da cama; entrar tira da fila; o tempo na fila não conta para as 24 h | Implementado (Fase 5) |
| Descanso após sessão offline longa | Com 24 h de servidor ligado desde o logout, o JNPC diz uma fala e sai do servidor (balance inactivity_hours) | Implementado (Fase 5) |

Compatibilidade com outros mods

O mod é orientado a dados, sem listar blocos ou itens específicos no código, para funcionar com blocos, minérios e madeiras de outros mods.

| Mecanismo | Como funciona | Status |
| Tags em vez de IDs | Tarefas usam tags (ex.: minérios, troncos); mods que seguem a convenção entram sozinhos | Implementado (Fase 3) |
| Loot tables reais | Ao quebrar um bloco, usa a loot table dele com a ferramenta carregada; Fortuna e Toque Suave funcionam | Implementado (Fase 3) |
| Nível de ferramenta | Usa as tags de mineração e de ferramenta necessária | Implementado (Fase 3) |
| Lista de bloqueio configurável | Datapack ou config; por padrão exclui blocos com BlockEntity e blocos especiais | Adiado (Atualizações futuras) |
| Proteção de terreno | Jogador falso quebra blocos pelo caminho normal; mods de claim e log funcionam | Implementado (Fase 3); testado com o FTB Chunks na Fase 5 (quebra e baú recusados) |
| Lápides | Epitaphs na lista risk grave_mods; a lápide é criada pelo próprio mod (ver "Morte e drops") | Implementado (Fase 5) |
| Armazenamentos de mods | Sophisticated Storage, Functional Storage, Refined Storage e AE2 aceitos como Baú de Expedição pela capability; baús do Lootr recusados (tag jnpc_chest_refused) | Testado (Fase 5) |
| Mochilas e caixas | A mochila é um item; sem comida solta, o JNPC come de dentro de itens com inventário (caixa de shulker, Sophisticated Backpacks), também vestidos no Curios. Mochila nunca aberta: aviso no chat ao jogador (desligável na config de cliente) | Implementado (Fase 5) |
| Acessórios e atributos | Bônus de atributo de acessórios (Curios) e afixos (Apotheosis) contam na conta longe; bônus aplicados na hora do golpe, por evento de dano, não contam | Implementado (Fase 5) |
| Cinto de ferramentas | ToolBelt: o JNPC usa a ferramenta do cinto e a devolve ao mesmo lugar (tag jnpc_tool_containers) | Implementado (Fase 5) |
| Monstros do Apotheosis | Elites, invasores e nível de mundo do jogador entram nas lutas longe, lidos dos arquivos de dados do Apotheosis | Implementado (Fase 5) |
| Dragões do Ice and Fire | Ninhos e cavernas (tag jnpc_dragon_areas, pasta jnpc_dragons) entram no perigo longe; a luta usa a mesma conta das outras criaturas, com os despojos do dragão | Implementado (Fase 5) |
| Encantamentos por evento (Apothic Enchanting) | Os eventos de velocidade de quebra e de drops são disparados também na conta longe | Implementado (Fase 5); rever a cada atualização do mod |
| Missões e ímãs | FTB Quests já ignora o JNPC; ímãs não dão XP ao JNPC (o evento de recolher XP é cancelado) | Testado (Fase 5) |
| Armazenamento | API de inventário do loader, não checagem de tipo de baú | Implementado (Fase 3) |
| Mods que derrubam a árvore inteira (tipo Tree Capitator) | O JNPC confere o bloco de novo antes de quebrar e antes de contar como quebrado | Implementado (Fase 3); teste com esses mods pendente |
| Mods com mineração própria | Ajuste caso a caso | A definir |

Eventos aleatórios

Os eventos são raros, com cooldown, e servem para mostrar que o mundo não está vazio; o primeiro definido é o Pedido de Socorro. Regra de raridade (2026-12-09): no máximo 2 a 3 eventos por sessão do JNPC (configurável, área `events`), além do cooldown de cada evento (padrão: 3, `events.max_per_session`). O acampamento e a Ajuda do golem, calculados na conta longe e só contados na volta, reservam a vaga deles na saída para longe; a tempestade e o Pedido de Socorro que nascem no meio da sessão longe respeitam essa reserva (decisão do usuário no fechamento da Fase 6). O Retorno triunfal e a Saudação ficam fora do teto. Longe, os sorteios usam a semente fixa da sessão, para a previsão do fim continuar igual ao cálculo de verdade. Cada evento deixa um registro para o Diário de Expedição. Decisões completas e ordem de desenvolvimento: `PROXIMOS_PASSOS.md`, seção da Fase 6.

Diário de Expedição (Fase 6, evento 2, concluído em 2026-12-10)

| Regra | Decisão |
| O livro | Livro escrito do jogo, título "Diário de Expedição", autor = nome do jogador, com a marca interna da edição; só o JNPC escreve; cópias na bancada liberadas |
| Forma | Um livro só, com as últimas sessões, a mais nova primeiro: a mais nova completa, as anteriores com uma página de resumo cada (padrão 5 sessões, `events.journal_sessions`; no máximo 100 páginas) |
| Onde fica a história | Contadores no `.dat` do jogador (não o texto); o livro é refeito a cada login |
| Edições | Só o Diário de edição mais alta do inventário é trocado, no mesmo espaço; sem Diário, um novo; o mod não procura nos baús |
| Inventário cheio | O livro espera e é entregue quando abrir um espaço (a cada 5 s), com aviso no chat |
| Sessão curta | Menos de 1 min (`events.journal_min_minutes`) não gera Diário novo |
| Cabeçalho | `[data real] - Dia [N] Mc - [tempo fora]` (dia da saída; dia do mundo principal; tempo de servidor ligado) |
| Texto | Português, primeira pessoa, bem-humorado; trechos do datapack `jnpc_journal` por parte e situação, com versões e lacunas; sorteio fixo por sessão; versão no singular (`.one`) para o número 1; sem IA |
| Conteúdo | Tarefas, itens (os mais comuns, com nomes traduzíveis), blocos, monstros e animais, comida, depósitos, tempo longe, viagens, a última expedição em forma de aventura, eventos, árvore pela metade (com coordenadas), morte e os avisos do chat |

Estrutura de cada evento

| Campo | Descrição |
| Id | Nome único do evento |
| Condições | Bioma, horário, tarefa atual, risco |
| Chance | Percentual configurável |
| Cooldown | Tempo mínimo entre ocorrências |
| Efeito | O que acontece com o JNPC e o mundo |
| Recompensa | Loot table (ver seção de recompensas) |
| Fatores da chance | Tempo offline (quanto mais tempo, mais fácil encontrar o JNPC na base) e tarefa atual (patrulhando ou trabalhando na base = mais chance; andando pelo mundo = menos chance) |

Lista de eventos

| Evento | Resumo | Chance | Status |
| Pedido de Socorro | JNPC longe emboscado; jogador perto pode ajudar | 1 por exploração; 5 a 12 h entre pedidos do mesmo JNPC | Feito (Fase 6, evento 1, 2026-12-10) |
| Diário de Expedição | Livro com o relato ao logar; só o JNPC escreve | Sempre | Feito (Fase 6, evento 2, 2026-12-10) |
| Mapa do tesouro | Na expedição a naufrágios e ruínas do oceano, os mapas dos baús do jogo apontam para perto do lugar, sem repetir tesouro; se os baús não dão mapa novo, o JNPC ainda pode achar um | 15% por expedição (só sem mapa novo dos baús); 1 por sessão; 6 h entre um e outro | Feito (Fase 6, evento 3, 2026-12-10) |
| Acampamento | Longe, numa noite da expedição, o JNPC acampa até o fim da noite: luta menos e recupera vida mais rápido, com metade da comida | 20% por noite de expedição; 1 por sessão; 6 h entre um e outro | Feito (Fase 6, evento 4, 2026-12-10) |
| Contratempos | Tempestade (na trovoada real, o JNPC se abriga e pausa) e se perder (a viagem demora mais, sobretudo nas terras desconhecidas) | Tempestade 30% por trovoada; se perder 5% por viagem (× 3 nas terras desconhecidas); cada tipo 1 por sessão e 4 h entre um e outro | Feito (Fase 6, evento 5, 2026-12-11) |
| Achado de exploração | Longe, perto de uma estrutura conhecida, o JNPC acha um baú esquecido e traz uma pilha (loot table real do baú, com a sorte dele) | 6% por hora de trabalho longe; 1 por sessão e 6 h entre um e outro | Feito (Fase 6, evento 6, 2026-12-11) |
| Escavação | Longe, perto de uma estrutura conhecida com blocos suspeitos, o JNPC escava de 1 a 3 com o pincel (loot tables de arqueologia reais, com a sorte dele); o pincel se gasta | 10% por hora de trabalho longe; 1 por sessão e 6 h entre um e outro | Feito (Fase 6, evento 7, 2026-12-11) |
| Ajuda do golem | Longe, perto de uma vila (conhecida, ou a vila de verdade da base), um golem de ferro entra numa luta e o JNPC toma metade do dano nela | 10% por luta perto de vila; 1 por sessão e 4 h entre uma e outra | Feito (Fase 6, evento 8, 2026-12-11) |
| Retorno triunfal | Ao vivo, o JNPC chega à base depois de uma boa exploração e comemora com alguém perto: saltos agachando, chifre, até 6 foguetes e uma fala; os aldeões perto comemoram junto | 50% por chegada boa; 1 por sessão; 2 h entre um e outro; fora do teto de eventos | Feito (Fase 6, evento 9, 2026-12-11) |
| Saudação | Ao vivo, um jogador passa perto: o JNPC para, olha, agacha, acena (e levanta o escudo, se tiver) e diz uma fala; o jogador também pode cumprimentar primeiro, agachando 3 vezes | 40% por aproximação; 20 min por jogador; 10 por sessão; 1 cumprimento ou resposta por jogador a cada aparição do JNPC; fora do teto de eventos | Feito (Fase 6, evento 10, 2026-12-12) |
| Encontro entre JNPCs | Dois JNPCs se cruzam e dividem comida ou conversam | 15% | Atualizações futuras (depende de análise de desempenho) |
| Presença na base | JNPC patrulha, rega plantação ou fica perto da cama | 60% (cresce com o tempo offline) | Atualizações futuras (o JNPC fica como está hoje) |

Pedido de Socorro

| Campo | Valor | Notas |
| Quando acontece | Com o JNPC longe, em qualquer tarefa (ele estava no meio da viagem ou do trabalho e foi emboscado) | Decisão de 2026-12-09 |
| Situação A | Um jogador chega perto do JNPC longe; na volta ao mundo, há chance de emboscada (não todas as vezes) | Os donos podem combinar fora do jogo para onde mandaram os JNPCs |
| Situação B | Um jogador online é sorteado (mesma dimensão, fora do espectador, de preferência em bioma ou estrutura parecido com o lugar do JNPC) e o evento acontece num raio grande em volta dele | **Exceção à regra "nunca puxar o JNPC para perto de um jogador"**; raio: ouve o chifre e os fogos, mas não vê o JNPC de imediato (proposta: 128 a 224 blocos) |
| Condução | O evento nasce como dados a 128-224 blocos do jogador; chifre, fogos (ponto fixo, sem trajeto) e um sussurro com a direção guiam até lá; o JNPC e os monstros só são criados quando o jogador chega a 48 blocos | Sugestão do usuário (2026-12-09); valores no `PROXIMOS_PASSOS.md` |
| Emboscada | Monstros do perigo da área nascem em volta do JNPC, marcados como da emboscada; luta real; morte pelas regras das Fases 4 e 5 | Quantidade pela dificuldade: fácil 4-6, normal 6-8, difícil 8-12 |
| Chance de dia | De dia (relógio do mundo), metade da chance de emboscada, nas duas situações e em qualquer lugar | Decisão de 2026-12-28; `events.sos_day_chance_multiplier` (0,5) |
| Equipamento dos monstros | Os monstros da emboscada ficam com o equipamento que os outros mods derem (ex.: Apotheosis), sem limite do mod | Decisão de 2026-12-28; elites do Apotheosis podem vir (0,5% a 2%), invasores não |
| De dia | Num lugar sem monstro de emboscada de dia (superfície com luz), valem os monstros da noite do mesmo lugar; os que queimam no sol vêm de capacete (0% de chance de cair) | Decidido no fechamento do evento 1 (2026-12-10) |
| Luta | Durante toda a emboscada o JNPC fica em estado de luta: sem retirada por vida baixa, sem desistir e sem fugir; a viagem espera a luta acabar | Pedido do usuário no teste (2026-12-09) |
| Frequência | 1 pedido por exploração; de 5 a 12 h de jogo entre pedidos do mesmo JNPC (sorteado a cada pedido) | Cooldown por JNPC |
| Efeito da ajuda | Bônus na taxa de vitória da exploração (o JNPC toma menos dano nas lutas longe), de **no máximo 20%**, variando com a dificuldade | Resolve o antigo "teto de sucesso": a ajuda nunca garante a vitória |
| Dano que conta no bônus | A soma do dano tomado na emboscada, com o que os corações de absorção seguraram; curar não apaga o dano; armadura e proteção não contam | Decisão de 2026-12-28; bônus = teto × (1 − dano ÷ vida máxima) |
| Comemoração | Depois do sucesso, com um ajudante a até 64 blocos: 4 s (3 saltos agachando, chifre, 1 a 3 foguetes sorteados, agradecimento) e mais 3 s parado | Decisão de 2026-12-28; chaves `events.sos_celebrate_*`; não conta no teto nem tem cooldown |
| Jogador do JNPC entra no meio | Metade ou mais dos monstros mortos: sucesso e recompensa aos ajudantes; menos: cancelado. Os que sobraram somem | Testado em 2026-12-28 |
| Depois do evento | Situação A: o JNPC retoma a tarefa. Situação B: ao sair do mundo (por distância ou ao querer voltar para casa), volta a ser dados no lugar de antes, com o perigo e o rendimento de lá | Como se a viagem tivesse sido interrompida |
| Aviso | JNPC usa fogos de artifício ou chifre de bode, se tiver | Fogos são consumidos; cooldown entre avisos: 2s; o chifre é ouvido a até 256 blocos, o foguete só chega aos clientes a até 64 (o mod toca o som distante) |
| Ajudantes | Todo jogador que acertar um monstro da emboscada; vários podem ajudar | Só ganham se o JNPC sobreviver |
| Recompensa do ajudante | Loot table, para quem ajuda, não para o jogador do JNPC, com a sorte do ajudante | **Exceção:** as únicas coisas "criadas" pelo mod para um jogador real; o jogador do JNPC é beneficiado pelo sucesso do JNPC |
| Cooldown por ajudante | 360 minutos | Evita farm entre amigos ou contas |

Mapa do tesouro

| Campo | Valor | Notas |
| Mapas dos baús (parte 1) | Os baús de naufrágio e de ruína do oceano do jogo já trazem um mapa do tesouro; na expedição, a busca do X parte do lugar da expedição | Antes, partia de quem recebia na hora da conta (ex.: a base); regra do jogo, não conta como evento |
| Sem repetição | O mod guarda os tesouros já mapeados de cada jogador (até 50); um mapa para um deles é descartado no sorteio | O tesouro mais perto de um lugar não muda: cada lugar rende no máximo um mapa por jogador |
| Complemento (parte 2, o evento) | Na expedição a uma estrutura da tag `jnpc_treasure_map_places` (naufrágios e ruínas do oceano), se os baús não deram mapa novo: 15% de chance, sorteada com a semente da sessão longe | 1 por sessão, 6 h entre um e outro (servidor ligado), conta para o teto de eventos; busca sem tesouro ou tesouro repetido não conta |
| O mapa | Loot table `events/treasure_map` (datapack), feita pela função do próprio jogo; vai para a bolsa | O raio da busca (50 chunks) e o destino ficam na loot table |
| Velocidade | A busca do tesouro trava o servidor de 0,4 a 1,4 s (medido em 2026-12-10); o tesouro de cada lugar fica guardado para não buscar de novo | A busca dos baús é a mesma que o jogo faz ao abrir o baú do mapa |
| Aviso e Diário | Aviso no chat no login ("trouxe um mapa do tesouro... o X fica perto de X, Z") e um trecho no Diário (baú ou achado) | Textos `treasure_map_notice` (jnpc_messages) e `event.treasure_map.chest`/`.found` (jnpc_journal) |
| Fora do escopo | O JNPC não cava o tesouro | |

Acampamento

| Campo | Valor | Notas |
| A ideia | Longe, numa noite da expedição, o JNPC acampa até o fim da noite: descansa, luta menos e recupera vida com pouca comida | Pedido do usuário: um evento bom, não um contratempo |
| Onde | Só na tarefa expedição, trabalhando no lugar (inclui as terras desconhecidas); nunca na viagem | Outras tarefas longe: "Atualizações futuras" |
| Quando | Um sorteio por noite (13 000 a 23 000 no relógio do dia), com a semente da sessão longe; só em dimensões com dia e noite; só com comida | Com o ciclo do dia desligado, um sorteio só, se a hora parada for de noite |
| Chance e limites | 20% por noite; 1 por sessão; 6 h (servidor ligado) entre um e outro; conta para o teto de eventos | `events.camp_chance`, `events.camp_cooldown_hours`, `events.camp_enabled` |
| Duração | O resto da noite (no máximo ~8 min) | Não conta como trabalho: a expedição termina mais tarde (entra na previsão do fim) |
| Lutas | A frequência das lutas longe vezes 0,25 | `events.camp_fight_multiplier` |
| Cura | Cada ponto de vida custa metade do cansaço do jogo (a mesma comida cura o dobro) e volta a cada 40 ticks; vale com a fome abaixo de 18 (o JNPC come para pagar) e com a regeneração natural desligada; sem teto de vida | `events.camp_heal_cost_factor`, `events.camp_heal_interval_ticks` |
| Previsão igual ao cálculo | A permissão (teto, 1 por sessão, cooldown) é decidida na saída para longe e gravada para aquela sessão longe | Um Pedido de Socorro no meio não muda a conta |
| Aviso e Diário | Sem aviso no chat; registro `camp` e trechos `event.camp.rested`/`.attacked` (e `_full`, sem vida recuperada) | Encontro ao vivo com o JNPC acampado: "Atualizações futuras" |
| Radar | O cartão de cada JNPC diz se ele está num evento ("acampando (previsto)", Pedido de Socorro) e quantos teve na sessão | Ferramenta de debug |

Contratempos

| Campo | Valor | Notas |
| Tipos | Tempestade (`mishap_storm`) e se perder (`mishap_lost`), cada um com o seu limite: 1 por sessão e 4 h (servidor ligado) entre um e outro; os dois contam para o teto de eventos | Limite compartilhado: não (reavaliado em 2026-12-28; os dois juntos já são raros) |
| Tempestade: quando | Segue a trovoada real do mundo: quando ela começa (ou se já está acontecendo quando o JNPC sai para longe), 30% de chance de pegar o JNPC; dura o que o jogo sorteou para ela, no máximo 13 min | `events.mishap_storm_chance`, `events.mishap_storm_max_minutes` |
| Tempestade: "Time Skip do jogador" | Uma vez começada, fica definitiva no cálculo: dormir e `/weather clear` não a encurtam | Medida no relógio do servidor ligado |
| Tempestade: onde | Só na expedição, trabalhando no lugar; nunca em bioma seco, no Nether, no Fim ou nos lugares da tag `jnpc_storm_sheltered`; em bioma com neve vira "nevasca"; na viagem de ida, vale a parte depois da chegada | Outras tarefas longe: não (decisão de 2026-12-28) |
| Tempestade: durante o acampamento | Os dois nunca juntos: a trovoada que começa com o JNPC acampado só vale na parte que sobra depois do fim do acampamento (os mesmos 30%); menos de 1 min de sobra é ignorado | Decisão de 2026-12-28 |
| Tempestade: efeito | Sem trabalho (a expedição termina mais tarde, e o fim previsto é empurrado), sem a fome da atividade, lutas × 0,5; o acampamento espera a tempestade acabar | `events.mishap_storm_fight_multiplier` |
| Se perder: quando | Sorteado na partida da viagem da expedição (ida e volta) e da volta para casa comum; 5%, × 3 nas terras desconhecidas | A viagem de depósito fica de fora |
| Se perder: efeito | A viagem fica de 25% a 75% mais longa, de 2 a 30 min a mais (mais fome de andar e mais chance de luta) | `events.mishap_lost_*` |
| Aviso e Diário | Sem aviso no chat; trechos `event.mishap_storm.*` (e `_snow`) e `event.mishap_lost.*` | |
| Radar | "tempestade", "nevasca" ou "perdido no caminho" | Ferramenta de debug |

Achado de exploração

| Campo | Valor | Notas |
| Onde | Em todo trabalho longe com tempo de trabalho (coletar ou minerar, caçar, patrulhar, expedição); nunca na viagem, no "sem comida" ou com a bolsa cheia | |
| Estrutura | Uma estrutura desbloqueada (catálogo do mundo ou lista do jogador), com baú na foto, na mesma dimensão, a até 128 blocos do trabalho longe; na expedição a uma estrutura, ela mesma fica de fora | `events.exploration_find_radius`; sem tag: a foto do lugar já guarda as loot tables dos baús (inclusive do Lootr) |
| Chance | 6% por hora de trabalho: uma conta por sessão longe, 1 − 0,94^(horas), com a semente fixa da sessão longe; não muda o tempo longe | `events.exploration_find_chance` |
| O que vem | Um sorteio da loot table de um baú da foto (peso pela quantidade de baús), com a sorte do JNPC e a origem na estrutura; uma pilha inteira ao acaso vai para a bolsa; até 3 sorteios se nada servir; mapa de um tesouro já mapeado não serve | Nenhum baú do mundo é tocado; o cooldown de saque do lugar não vale nem é marcado |
| Limites | 1 por sessão, 6 h (servidor ligado) entre um e outro, conta para o teto de eventos; só conta se algum item entrou | `events.exploration_find_cooldown_hours` |
| Aviso e Diário | Sem aviso no chat; registro com item, quantidade e estrutura; trechos `event.exploration_find.found` (e `.one`) | |
| Radar | Linha no log de ações | Ferramenta de debug |

Escavação

| Campo | Valor | Notas |
| Onde | Em todo trabalho longe com tempo de trabalho, como o Achado; nunca na viagem | |
| Estrutura | Uma estrutura desbloqueada (catálogo do mundo ou lista do jogador) com blocos suspeitos ainda não escavados na foto, na mesma dimensão, a até 128 blocos do trabalho longe; a própria estrutura da expedição conta | `events.excavation_radius` |
| Foto | A foto da estrutura conta os blocos suspeitos por loot table (também os do Lootr); a contagem é refeita quando um jogador real pisa de novo no lugar, no máximo a cada 30 min; blocos suspeitos colocados por alguém ganham uma marca e não contam (`/setblock` e `/fill` não marcam) | `expedition.photo_refresh_minutes` |
| Pincel | No inventário principal ou na mão secundária, pela tag `jnpc_brushes` (inclui `c:tools/brush`); o de mais durabilidade livre | Cintos e mochilas: "Atualizações futuras" |
| Chance | 10% por hora de trabalho: uma conta por sessão longe, 1 − 0,90^(horas), com a semente fixa da sessão longe; não muda o tempo longe | `events.excavation_chance` |
| O que vem | De 1 a 3 blocos (nunca mais que os da foto nem do que o pincel aguenta); cada bloco é um sorteio da loot table de arqueologia (peso pela quantidade de blocos), com a sorte do JNPC e o pincel como ferramenta | `events.excavation_max_blocks`; nenhum bloco do mundo é tocado |
| Desgaste | 1 ponto por bloco mais o extra de 15%, no pincel de verdade, só pelos blocos cujo item entrou na bolsa; nunca abaixo do piso `gather.min_tool_durability` (nunca quebra) | |
| Limites | 1 por sessão, 6 h (servidor ligado) entre um e outro, conta para o teto de eventos; só conta se algum item entrou | `events.excavation_cooldown_hours` |
| Aviso e Diário | Sem aviso no chat; registro com os itens, os blocos e a estrutura; trechos `event.excavation.found` (e `.one`) | |
| Radar | Linha no log de ações | Ferramenta de debug |

Ajuda do golem

| Campo | Valor | Notas |
| Onde | Em qualquer luta longe no ponto de trabalho (coletar/minerar, caçar, patrulhar, expedição; também no acampamento e na tempestade); nunca na viagem nem contra dragões; elites e invasores do Apotheosis valem | O mod não usa um golem de verdade: supõe que a vila tem um |
| Vila conhecida | Estrutura desbloqueada (catálogo do mundo ou lista do jogador) da tag `jnpc_golem_villages` (padrão `#minecraft:village`), a até 96 blocos do ponto de trabalho; a vila da própria expedição conta; a mais perto | `events.golem_help_radius`; vilas de mods entram pelo datapack |
| Vila de verdade | Nas tarefas na base (fora da expedição), sem vila conhecida: o teste do jogo `isVillage` (cama, sino ou local de trabalho ocupado por aldeão, a até uma seção de 16 blocos) no ponto onde o JNPC sai do mundo | Olhado na saída para longe, com a área carregada |
| Chance | 10% em cada luta perto de vila, com semente própria tirada da semente da sessão longe (as outras lutas não mudam) | `events.golem_help_chance` |
| Efeito | Numa luta, o dano é multiplicado por 0,5 (junto com o bônus do Pedido de Socorro); drops e XP normais; entra na previsão do fim | `events.golem_help_damage_multiplier` |
| Morte | Se o JNPC morre na própria luta com o golem, vale a morte normal e o evento não conta | |
| Previsão | A permissão (regras comuns) e a vila são decididas na saída para longe e gravadas para a sessão longe (como o acampamento) | |
| Limites | 1 por sessão, 4 h (servidor ligado) entre uma e outra, conta para o teto de eventos | `events.golem_help_cooldown_hours` |
| Aviso e Diário | Sem aviso no chat; registro com o monstro, o dano evitado em corações e a vila; trechos `event.golem_help.helped` (vila conhecida) e `.base` (vila da base), com as versões `_full` quando o golem evitou menos de 1 coração | |
| Radar | Linha no log de ações (monstro, vila e dano evitado) | Ferramenta de debug |

Retorno triunfal

| Campo | Valor | Notas |
| Quando | Na chegada **ao vivo** à base depois de uma viagem para casa: aparece na base no fim da viagem com alguém perto, ou termina a pé uma viagem encontrada no caminho. Chegada só como dados não tem evento; viagem de depósito não conta | |
| Boa exploração (expedição) | Terminou voltando para casa e trouxe 32 itens ou mais, **ou** teve outro evento nela (mapa do tesouro, achado, escavação, Pedido de Socorro vencido), **ou** foi às terras desconhecidas. Vale também quando o fim foi registrado no encontro no caminho (o JNPC anda o resto); cada volta é avaliada uma vez | `events.triumphant_return_min_items` |
| Boa exploração (outras viagens) | Na bolsa, um mesmo item soma 4 pilhas cheias ou mais (o tamanho máximo daquele item); vale o que a bolsa tem na chegada, também do trabalho ao vivo longe da base | `events.triumphant_return_min_stacks` |
| Quem vê | Um jogador real (não espectador) a até 64 blocos; sem ninguém, nada acontece e nada é gasto | `events.triumphant_return_witness_distance` |
| Chance e limites | 50% por chegada boa; 1 por sessão; 2 h (servidor ligado) entre um e outro; **não conta para o teto de eventos por sessão** (para não avisar jogadores próximos; a analisar) | `events.triumphant_return_chance`, `_cooldown_hours` |
| Comemoração | ~4 s: olha para quem viu, 3 saltos agachando no ar, toca o chifre (não se gasta) e solta todos os foguetes que tiver, até 6, em sequência rápida (se gastam); sem foguetes, só o chifre; no fim, a fala; atacado, interrompe | `events.triumphant_return_max_rockets`, `_pause_seconds` |
| Aldeões | Os da tag `jnpc_celebrating_villagers` a até 16 blocos saltam, fazem o som e as partículas de comemoração, olham para o JNPC e podem soltar um foguete (cosmético, criado como na raid vencida; exceção à regra de não criar itens). O JNPC não ganha o Herói da Vila | `events.triumphant_return_villager_radius` |
| Fala | `jnpc_messages`: `triumphant_return_expedition` (`{place}`), `_stacks` (`{place}` = o item, `{count}`) e `triumphant_return` (genérica), no formato de chat de jogador, para os jogadores a até 64 blocos | |
| Aviso e Diário | Sem aviso no chat do jogador; registro com o lugar ou o item, o sinal usado, quantos aldeões e quem viu; trecho em três partes (chegada, sinal, aldeões) | `event.triumphant_return.*` |
| Radar | Linha no log de ações | Ferramenta de debug |

Saudação

| Campo | Valor | Notas |
| Quando | Só **ao vivo**: um jogador real **entra** no raio de 8 blocos do JNPC (quem já estava perto não conta de novo) e o JNPC o enxerga | `events.greeting_distance` |
| Quem não é cumprimentado | Espectador, invisível, outro JNPC, quem atacou o JNPC na sessão e o jogador que o JNPC está seguindo (ele cumprimenta os outros que encontra no caminho) | |
| Quando o JNPC não cumprimenta | Lutando ou caçando, fugindo, atacado há pouco, na emboscada do Pedido de Socorro, comemorando, com vida baixa, saindo para longe, comendo, dormindo, fora do chão ou em cima da torre, da escada caracol ou da ponte | |
| Chance e limites (o JNPC começa) | 40% por aproximação; 20 min (servidor ligado) entre saudações do mesmo JNPC ao mesmo jogador; 1 min entre saudações de qualquer JNPC ao mesmo jogador; 10 por sessão; **fora do teto de eventos por sessão** (só cosmético) | `events.greeting_chance`, `_player_cooldown_minutes`, `_any_jnpc_cooldown_minutes`, `_max_per_session` |
| A bandeira | Quando o JNPC entra no mundo, a "bandeira de cumprimento" de cada jogador está abaixada: ele pode cumprimentar o jogador ou responder ao cumprimento dele. Feita **uma** das duas, a bandeira daquele jogador levanta e ele não cumprimenta nem responde mais a esse jogador; ela só abaixa quando o JNPC vira dados e volta ao mundo (também depois de um reinício). Evita spam e que a saudação atrapalhe o trabalho | Decisão do usuário no teste (2026-12-12) |
| O jogador cumprimenta primeiro | Agachar e levantar 3 vezes em até 2 s, a até 8 blocos, olhando para o JNPC: o JNPC que ele olha **sempre responde** (sem chance, sem cooldown, fora do limite); só a bandeira o segura, e quem o atacou na sessão fica sem resposta (2026-12-29). Comendo ou fora do chão, ele guarda o cumprimento e responde em até 10 s, se o jogador ainda estiver perto e à vista; lutando, em perigo, com vida baixa, comemorando ou saindo para longe, ignora. A resposta também inicia o cooldown de 20 min da iniciativa para aquele jogador (decisão do usuário: evita que o jogador faça o JNPC sair e voltar ao mundo só para repetir o cumprimento) | `events.greeting_reply_crouches`, `_reply_window_seconds`, `_reply_wait_seconds` |
| Jogador agachado | Não é cumprimentado. Se o JNPC estiver no campo de visão dele (cone de ~60° do olhar, sem parede no meio), o JNPC o encara por 5 s e volta à atividade; no máximo 1 vez por minuto; não mexe na bandeira nem vai ao Diário | `events.greeting_stare_seconds`, `_stare_cooldown_minutes` |
| O gesto | ~3 s: para, olha para o jogador, faz de 2 a 6 agachos sorteados e 2 acenos no meio deles; com escudo numa das mãos, levanta e abaixa o escudo em momentos sorteados; no fim, a fala; volta à mesma tarefa, de onde parou; atacado, interrompe (sem a fala) | `events.greeting_pause_seconds`, `_min_crouches`, `_max_crouches` |
| Fala | `jnpc_messages`: `greeting` (primeira vez na sessão), `greeting_again` (já se encontraram nesta sessão) e `greeting_reply` (resposta), com `{player}`, no formato de chat de jogador, para os jogadores a até 16 blocos | `events.greeting_hear_distance` |
| Diário | Em forma de relato: um trecho por jogador encontrado (quem cumprimentou primeiro) e, se se encontraram de novo, "encontrei o Bob de novo..."; no resumo das sessões antigas, "Cumprimentei N jogadores pelo caminho" | `event.greeting.*`, `older.greeting` |
| Radar | Linha no log de ações a cada saudação | Ferramenta de debug |

Recompensas e loot tables

As recompensas dos eventos são loot tables em JSON que já usam o atributo de sorte e podem apontar para loot tables de outros mods.

| Campo | Valor | Notas |
| Formato | Loot table em JSON (datapack) | Editável sem recompilar |
| Sorte | Atributo de sorte do vanilla | Valor do jogador guardado no logout; efeitos de poção expiram offline |
| Loot de outros mods | Referência por identificador | Se o mod não estiver instalado, usa a tabela padrão |
| Tabela padrão | XP suficiente para subir 3 níveis do jogador que ajudou, 15 pães e 3 esmeraldas | Ex.: um pouco de XP, comida, ferro ou esmeraldas |
| Recompensa do Pedido de Socorro | Tabela aleatória com base no nível de sorte. Somente itens coletáveis naquela região, como madeira, itens de caça, minérios, drops de monstros etc. | Vai para o ajudante que não é o jogador |

Roadmap em fases

O desenvolvimento começa por um MVP simples (JNPC no logout e no login) e só depois ganha tarefas, simulação, risco e eventos.

| Fase | Objetivo | Entregas | Status |
| 1. MVP | JNPC aparece no logout e some no login | Skin, inventário e equipamento copiados; estado salvo em NBT | Concluída em Fabric 1.21.11 (2026-12-04) e em NeoForge 26.1.2 (2026-12-05); levada para a 1.21.1 em 2026-12-13 |
| 2. Livro | Configurar tarefas pelo To Do List | Entrega do livro, leitura do texto, patrulhar (com modo pacífico ou ativo) e seguir (com defesa do alvo e apoio com poções), fuga de pillagers | Concluída em Fabric 1.21.11 (2026-12-04) e em NeoForge 26.1.2 (2026-12-05); levada para a 1.21.1 em 2026-12-13 |
| 3. Coleta | JNPC trabalha de verdade | Minerar e coletar por tag, Baú de Expedição, consumo de fome, colheita, replantio e caça na patrulha ativa (com animais protegidos e prioridade com fome) | Concluída em Fabric 1.21.11 (2026-12-04) e em NeoForge 26.1.2 (2026-12-06), com a tarefa caçar, baús temporários e torre de blocos; levada para a 1.21.1 em 2026-12-13 |
| 4. Longe | Simulação preguiçosa | Cálculo por tempo decorrido, perigo da área, combate esperado, morte e punição, rendimento por valor esperado, viagem e baú longe, arco e besta | Concluída em NeoForge 26.1.2 (2026-12-06); levada para a 1.21.1 em 2026-12-13 |
| 5. Equilíbrio | Anti-farm e compatibilidade | Rendimento decrescente, eficiência, desgaste, 24 h, limite e fila de JNPCs, configuração completa por área, compatibilidade com o ATM11 (lápide, claims, armazenamentos, mochilas, Apotheosis, Ice and Fire), combate refinado, tarefa expedição, testes de monstros e de árvores de mods | Concluída em NeoForge 26.1.2 (2026-12-08); levada para a 1.21.1 em 2026-12-13 |
| 6. Eventos | Vida ao mundo | 10 eventos: Pedido de Socorro (com aviso por fogos e chifre), Diário de Expedição, Mapa do tesouro, Acampamento, Contratempos, Achado de exploração, Escavação, Ajuda do golem, Retorno triunfal e Saudação | Concluída (2026-12-12; os 10 eventos de 2026-12-10 a 2026-12-12 e o fechamento); levada para a 1.21.1 em 2026-12-13 |
| 7. Cliente | GUIs e materiais personalizados | Tela do To Do List, itens e blocos com visual próprio | Não iniciada |

Acompanhamento das fases: o que ficou para depois

Registro, fase por fase, do que foi adiado, do que não foi testado e do que espera outra fase. Atualizado no fechamento de cada fase; os detalhes de cada item estão no PROXIMOS_PASSOS.md (seção da fase) e no código (TODO(faseN)). Quando um item é resolvido, ele sai daqui e entra na regra da seção certa.

| Fase | Ficou para depois | Tipo | Para quando |
| 1. MVP | PlayerList.removeAll percorre a lista por índice e pode pular um JNPC no desligamento com jogador real online (sem perda: o saveAll já gravou) | Limitação a reconferir | Sem fase |
| 2. Livro | Testes com o usuário: âncora no Nether, entra-e-sai rápido com JNPC ativo (editar e craftar o livro, a animação de andar e pular, a skin e o TAB foram testados pelo usuário até 2026-12-10) | Teste visual | Fase de testes visuais |
| 3. Coleta | Blocos de fungo e verruga do Nether naturais; replantio das plantas extras | Funcionalidade | Atualizações futuras |
| 4. Longe | Não testados: Nether na busca do chão seguro; nenhum chão seguro em volta; alvo correndo em zigue-zague; crash entre a gravação do .dat e a da ficha; torre de crash no início do servidor | Teste | Fase de testes visuais |
| 4. Longe | Comportamento próprio perto do Warden | Funcionalidade | Atualizações futuras |
| 5. Equilíbrio | Lista de bloqueio configurável (blocos que o JNPC nunca quebra, por datapack ou config) | Entrega adiada | Atualizações futuras |
| 5. Equilíbrio | Baú duplo construído pelo JNPC (hoje os baús temporários cobrem o baú cheio) | Entrega adiada | Atualizações futuras |
| 5. Equilíbrio | Mais testes contra jogadores reais (as árvores do jogo base, as vinhas com tesoura e o perigo longe com morte e punição foram testados em 2026-12-29) | Teste | Fase de testes visuais |
| 5. Equilíbrio | Não testados no jogo: ME Chest do AE2 com célula; correção do livro ao editar a expedição; expedição em outra dimensão; tarefa de minerar inteira com o cinto do ToolBelt | Teste | Fase de testes visuais |
| 5. Equilíbrio | Analisar (anotação do usuário, 2026-12-10): jogador atacando o JNPC (revisto em 2026-12-29: espera longe, outras saídas, corrida pulando, salto da beira e empurrão) | Revisão | Atualizações futuras |
| 5. Equilíbrio | Novos testes visuais (pedido do usuário, 2026-12-10): piglins e ouro; árvores de mods, só com as que já foram comprovadas | Teste | Fase de testes visuais |
| 5. Equilíbrio | Decisões aceitas com observação: drops que se perdem longe sem baú; monstros do Apotheosis um pouco mais fracos longe | Revisão | Atualizações futuras |
| 6. Eventos | Diário de Expedição, teste não feito no fechamento do evento 2 (2026-12-10): árvore grande pela metade na volta do "longe" (a conta longe não reconheceu a árvore montada à mão e os abetos gigantes não couberam no terreno). O Pedido de Socorro vencido com os nomes dos ajudantes foi testado no evento 9 | Teste | Atualizações futuras |
| 6. Eventos | Pedido de Socorro, testes que faltam (atualizado em 2026-12-28): abandono no meio da luta; dois ajudantes (em observação); ajudante offline na entrega; só com fogos e sem chifre nem fogos; revelação com distância de simulação baixa; a chance menor de dia; a comemoração interrompida por um monstro | Teste | Atualizações futuras |
| 6. Eventos | Mapa do tesouro, testes não feitos no fechamento do evento 3 (2026-12-10): ruína do oceano (a do mundo de teste não tinha peças montadas); o mapa visto no cliente (desenho e X) e o trecho "achado" lido no livro (o do baú foi conferido); dois mapas na mesma sessão bloqueados pelo limite de 1 por sessão (o cooldown de 6 h foi visto bloqueando) | Teste | Atualizações futuras |
| 6. Eventos | Acampamento, testes não feitos no fechamento do evento 4 (2026-12-10): expedição no Nether ou no Fim (sem acampamento); ciclo do dia desligado. Testados no fechamento da Fase 6: a luta durante o acampamento (trecho "com ataque") e a previsão contra o fim de verdade. O acampamento forçado com o JNPC já longe não aparece no radar (a previsão não sabia dele) | Teste | Antes do release |
| 6. Eventos | Volta a pé para casa interrompida: corrigida em 2026-12-28 (o resto do caminho vira uma viagem). Falta testar com um Pedido de Socorro em curso, em que vale o comportamento de antes | Teste | Atualizações futuras |
| 6. Eventos | Achado de exploração, testes não feitos no fechamento do evento 6 (2026-12-11): estrutura de mod e baú do Lootr; mapa do tesouro saindo no achado; bolsa cheia sem Baú de Expedição; outras tarefas longe (coletar, caçar, patrulhar); linha no radar; trecho `.one` no livro | Teste | Atualizações futuras |
| 6. Eventos | Escavação, testes não feitos no fechamento do evento 7 (2026-12-11): pirâmide do deserto e ruínas do oceano; mundo sem o Lootr; corte do número de blocos pelo pincel com mais de 1 bloco pedido; bolsa cheia sem Baú de Expedição; outras tarefas longe; pincel de mod e pincel na mão secundária | Teste | Atualizações futuras |
| 6. Eventos | Ajuda do golem, testes não feitos no fechamento do evento 8 (2026-12-11): morte do JNPC na própria luta com o golem; teto de eventos já cheio; vila de mod pela tag; elite ou invasor do Apotheosis na luta; trecho `event.golem_help.helped` com corações (vistos: `helped_full` e `base`). Testada no fechamento da Fase 6: a previsão do fim numa sessão com acampamento, tempestade e golem | Teste | Atualizações futuras |
| 6. Eventos | Retorno triunfal: pendências fechadas em 2026-12-28. Fica fora do teto de eventos (decisão do usuário). Sem teste: aldeões de mods pela tag | Teste | Atualizações futuras |
| 6. Eventos | Saudação: pendências fechadas em 2026-12-29. Sem teste: escudo na mão principal; chance e cooldowns com os valores padrão; dois jogadores cumprimentando o mesmo JNPC ao mesmo tempo; o seguir (não cumprimenta quem segue, cumprimenta o outro). Quem atacou o JNPC é esquecido num reinício do servidor | Em observação | Depois do lançamento, em servidores de verdade (Atualizações futuras) |
| 6. Eventos | Trechos do Diário com o nome do monstro depois de "um" ou "o" saem com o gênero errado em português quando o nome é feminino ("um Aranha"), como os outros trechos com nomes do jogo | Revisão | Atualizações futuras |
| 6. Eventos | Fotos antigas com as tabelas de arqueologia na lista de baús (erro do Lootr corrigido no evento 7) só se corrigem com um desbloqueio novo; avaliar refazer também a lista de baús na visita | Revisão | Atualizações futuras |
| 6. Eventos | Fechamento da Fase 6 (2026-12-12), testes do grupo A que sobraram: trechos `lost_unknown` e `_home` do Diário; Achado e Escavação em outras tarefas longe, com a bolsa cheia sem Baú de Expedição e o trecho `.one`; limite de 1 mapa por sessão | Teste | Atualizações futuras |
| 6. Eventos | Testes com dois jogadores reais: dois ajudantes no mesmo Pedido de Socorro; o seguir na Saudação (não cumprimenta quem segue, cumprimenta o outro) | Em observação | Depois do lançamento, em servidores de verdade (Atualizações futuras) |
| 6. Eventos | Diário: estruturas e biomas aparecem pelo ID ("village_taiga"); "Foi rapidinho" numa sessão de 22 min (achados do fechamento) | Revisão | Atualizações futuras (ver "Nomes traduzidos de estruturas e biomas") |
| Port 1.21.1 | Achados dos testes do port (2026-12-13): a caminhada de depósito no baú é interrompida quando o JNPC vira dados (a bolsa chega no login, sem perda); o Acampamento forçado com `/ish debug event 4` durante a viagem se perde (só a ferramenta de teste); avisos de arquivo travado ao gravar o radar no Windows | Revisão | Atualizações futuras |
| Port 1.21.1 | Teste com os mods do ATM 10 (2026-12-13), observações: a primeira lápide da Alice sumiu com o Bob no criativo ao lado (não reproduzido); `/damage ... minecraft:generic` não machuca o JNPC com os mods (golpes de monstros sim); com o Baú de Expedição numa área protegida, o aviso diz "os 3 baús temporários estão cheios" em vez de "protegidos" | Teste / Revisão | Fase de testes visuais |
| Port 1.21.1 | Teste com o pacote ATM 10 inteiro (decisão 5 do port: a seleção foi testada; o pacote inteiro fica para um teste final) e o Mapa do tesouro forçado no jogo (`/ish debug event 3`, só funciona digitado por um jogador) | Teste | Antes do release na 1.21.1 |
| 7. Cliente | Telas (To Do List, aviso ao desconectar sem Baú de Expedição), pacotes de rede e visuais próprios | Espera a fase | Fase 7 (TODO(fase7)) |

Questões em aberto e ideias futuras

Estas decisões ainda precisam de resposta antes ou durante o desenvolvimento.

- [x] Loader (Fabric ou NeoForge): NeoForge, por causa do All The Mods (na 26.1.2 até 2026-12-12; na 1.21.1, a do ATM 10, desde o port de 2026-12-13)
- [x] Jogador falso ou entidade customizada
- [x] Efeito no jogador real quando o JNPC morre
- [x] Comportamento com baú destruído, em chunk descarregado ou em outra dimensão
- [x] Blocos minerados durante a simulação longe: valor esperado, nada é quebrado (Fase 4)
- [x] Tabela de mobs prováveis: regras de spawn do próprio jogo (Fase 4)
- [x] Vários JNPCs ao mesmo tempo: medido em 2026-12-29; 5 JNPCs somam cerca de 2 ms por tick, e cada um cerca de 35 ms na gravação do mundo
- [x] JNPCs não contam para o sono nem aparecem no /list (Fase 5)
- [x] Teto de horas offline e percentuais do anti-farm
- [x] Sem comida: patrulhar ou deslogar (fixo, configuração do servidor ou do livro)
- [x] Reposição do livro To Do List se for perdido
- [x] Seguir com defesa do alvo e apoio com poções; patrulha pacífica ou ativa; fuga de pillagers; configuração por área
- [x] Mochilas de outros mods: a mochila é um item e o JNPC come de dentro dela (Fase 5)
- [x] Modo pacífico do seguir: volta a existir; só ataca para proteger quem está sendo seguido (feito em 2026-12-29; no mesmo dia passou a se chamar defensivo)
- [x] Modo agressivo do seguir e da patrulha (feito em 2026-12-29)

Ideias futuras

| Ideia | Notas |
| NPCs genéricos | Complemento à parte, fora deste mod |
| Tela com botões para o To Do List | Possível porque o cliente é obrigatório |
| Estado de perigo com tempo no Pedido de Socorro | Permite ajuda mesmo com a simulação longe |
| Recompensas dinâmicas mais elaboradas | Aprofundar sorte e integração com loots de outros mods |
| Rendimento decrescente por repetição na mesma área | Mudar se o farm no mesmo ponto virar problema; por enquanto o rendimento por área segue o perigo da área |

Atualizações futuras

Mudanças já pedidas pelo autor, sem fase marcada.

| Atualização | Notas |
| Blocos de fungo e de verruga do Nether | Hoje "coletar" os ignora, porque o jogo não diz se foram gerados ou colocados. Criar uma forma de reconhecer os naturais (por exemplo, ligados a um caule do Nether natural) |
| Replantio das plantas extras | Cacau, frutas doces e brilhantes, flor-tocha e jarro são colhidos sem replantio |
| Comportamento com o Warden | Hoje o Warden está na tag jnpc_risk_ignored e não conta no perigo. Criar um comportamento próprio perto dele (silêncio, fuga, evitar a Cidade Ancestral) | Pedido na Fase 4 |
| Expedição longa | Pelo menos 45 min de trabalho (e depois enquanto houver comida); sempre a última tarefa do livro; esvazia a bolsa no Baú de Expedição antes de sair; bolsa cheia encerra a expedição; recusada sem Baú de Expedição ou sem comida para 50 min; contada no Diário em forma de aventura, a partir de um log gravado da última expedição (feito na Fase 6, evento 2) | Pedido na Fase 5 (a primeira versão da tarefa foi feita na Fase 5) |
| Esvaziar a bolsa antes de tarefas longas | Antes de uma tarefa que leva para longe ou tende a encher a bolsa, guardar a bolsa no Baú de Expedição | Pedido na Fase 5 |
| Safe Zones | Áreas marcadas pelo jogador em que o JNPC nunca quebra bloco | Pedido na Fase 5 |
| Tarefas cotidianas de base | Fornalha, animais, pets, estantes, leite com biscoitos; primeiro só visual | Pedido na Fase 5; também a tarefa padrão "Stand By" |
| O JNPC dormir sozinho | Deitar na cama à noite, perto da base | Pedido na Fase 5, a analisar |
| Tarefa para caçar monstros | Reaproveita a caça e o combate; precisa de freio anti-farm e de uma tag própria | Pedido na Fase 5, a analisar |
| Caçar outros jogadores | | Pedido na Fase 5 |
| Esconder-se do ghast | Construir paredes antes de revidar | Pedido na Fase 5 |
| XP da bolsa como bolinhas | Para o Remendo agir no login | Pedido na Fase 5, a analisar |
| Átrio de Expedição | Lugar onde o jogador deposita e edita o livro To Do List | Pedido na Fase 5; nome provisório |
| Átrio do jogador | Bloco diferente do Átrio de Expedição: abre um hub no jogo para controlar o JNPC (inventário, o que ele usa, o que evita e outras funções, sem comandos) e guarda os registros do JNPC sem precisar do Diário no inventário | Pedido na Fase 6 (evento 2, 2026-12-10) |
| Personalidade do JNPC | O jogador escolhe o tom em que o JNPC se comunica (cada tom = um conjunto próprio de trechos no datapack); hoje só o tom bem-humorado em primeira pessoa | Pedido na Fase 6 (evento 2, 2026-12-10) |
| Diário em vários idiomas | Hoje os trechos são em português (o dono do servidor pode trocar o datapack); traduzir por cliente junto com o resto do mod | Decidido na Fase 6 (evento 2) |
| ISH Core e API pública | Biblioteca com as partes reaproveitáveis e uma API para outros mods; fase própria depois da Fase 7 | Decidido na Fase 5; código novo já nasce em arquivos separados |
| Lista de bloqueio configurável | Blocos que o JNPC nunca quebra, por datapack ou config (por padrão, blocos com BlockEntity e blocos especiais) | Entrega da Fase 5 adiada; ver "Acompanhamento das fases" |
| Baú duplo construído pelo JNPC | O JNPC monta um baú duplo próprio quando o Baú de Expedição enche (madeira dos baús perto de uma bancada) | Entrega da Fase 5 adiada; hoje os baús temporários cobrem o caso |
| Testes adiados e casos não testados | Árvores do jogo base e vinhas da selva, perigo longe, jogadores reais e os casos listados por fase | Ver "Acompanhamento das fases"; entram na fase de testes visuais |
| Drops perdidos longe | Longe, sem poder guardar no Baú de Expedição, os drops das lutas que não cabem na bolsa se perdem; avaliar outra regra | Anotado pelo autor na Fase 5 |
| Monstros do Apotheosis longe | Longe, elites e invasores levam só os bônus de atributo; ficam de fora o equipamento com afixos, bioma e superfície, poções, montaria, encantamentos e o tiro dos arqueiros (ficam um pouco mais fracos que ao vivo) | Aceito na Fase 5, com observação para rever |
| Telemetria | Só eventos dos JNPCs, num repositório público, sem nomes nem dados pessoais; conferir regras das plataformas, LGPD e GDPR | Resolver antes do release final |
| Árvores de mods | Árvores de cogumelo (validação manual), recolher mudas caídas no chão, árvores sem folhas, árvores gigantes acima dos limites, troncos escondidos em copas densas | Achados dos testes da Fase 5 |
| Baús temporários | O limite de 3 conta os baús do jogador no mundo todo; contar só os perto do Baú de Expedição atual, ou avisar onde estão os antigos | Pedido na Fase 5, para depois |
| Escolher uma região para explorar | Tarefa com coordenadas | Ideia da Fase 5 |
| Radar no mapa | Marcadores no BlueMap ou Dynmap | Ideia da Fase 5 |
| Radar como funcionalidade | O radar fica fora do release por enquanto; talvez uma funcionalidade à parte, com privacidade própria | Decisão do usuário (2026-12-29) |
| Cortar o mangue inteiro | As raízes tapam o caminho e sobram troncos, ao vivo e longe. Ideia: tratar as raízes do mangue como blocos de acesso | Achado do teste de 2026-12-29 |
| Versão beta 0.2 | Falas na voz do JNPC; o JNPC chama o jogador pelo nome que ele escolher; blocos de interação; saída com Ender Pearl visual; ver a bolsa e o estado do JNPC; debug no nome | Pedidos da Fase 5, depois do primeiro grande release |
| Encontro entre JNPCs | Dois JNPCs se cruzam, conversam e dividem comida (troca sem duplicar; talvez só entre jogadores do mesmo time ou claim) | Tirado da Fase 6 em 2026-12-09; antes, uma análise de desempenho decide se é viável |
| Presença na base | O JNPC "vive" na base quando o livro acaba (anda, fica perto da cama, olha a plantação), só visual | Tirado da Fase 6 em 2026-12-09; por enquanto o JNPC fica como está; liga com o "Stand By" e as tarefas cotidianas |
| Recompensas variáveis do Pedido de Socorro | Hoje a recompensa do ajudante é a loot table `im_still_here:events/sos_reward` (pão e esmeraldas, com a sorte do ajudante) e XP; trocar por itens da região do pedido | Decidido no evento 1 (2026-12-10) |
| Presente de aldeão | Longe, perto de vila, um aldeão dá um presente (loot tables de presente do Herói da Vila, por profissão) | Ideia do brainstorming da Fase 6 (2026-12-09) |
| Tarde de pesca | Longe, perto de água e com vara, o JNPC pesca (loot table de pesca, com sorte e Sorte do Mar; a vara se gasta) | Ideia do brainstorming da Fase 6 (2026-12-09) |
| Lua cheia | Nas noites de lua cheia, longe, mais lutas e mais drops | Ideia do brainstorming da Fase 6 (2026-12-09) |
| Mercador ambulante | Longe, o JNPC troca esmeraldas da bolsa por um item das trocas reais do mercador (cópia que nunca entra no mundo) | Ideia do brainstorming da Fase 6 (2026-12-09) |
| Companheiro | Com ossos ou peixe na bolsa, o JNPC doma um lobo ou gato do bioma; na volta, o animal aparece na base, do jogador | Ideia do brainstorming da Fase 6 (2026-12-09) |
| Versões no mundo dos eventos longe | Na Fase 6, seis dos dez eventos acontecem só longe e ninguém os vê (só o Diário e os itens contam). Quando o JNPC estiver no mundo (alguém perto), alguns ganham uma versão visível: **tempestade** (corre para um abrigo de verdade), **escavação** (usa o pincel de verdade na areia ou no cascalho suspeitos do mundo), **ajuda do golem** (luta perto do golem de ferro da vila, que já ataca monstros sozinho) e **acampamento** (parado perto de uma fogueira à noite; a decidir se coloca o bloco, tirado da bolsa, ou se é só visual). Mapa do tesouro e Achado ficam só longe (abrir baú real esbarra no Lootr e no "nunca duplicar") | Pedido em 2026-12-10, para depois da Fase 6 |
| Acampamento em outras tarefas longe | Na Fase 6 o acampamento só acontece na expedição, no lugar; analisar se minerar, coletar, caçar e patrulhar longe também acampam | Pedido em 2026-12-10 (evento 4) |
| Encontro com o JNPC acampado | Um jogador que chega perto do JNPC acampado vê o acampamento ao vivo, com avisos parecidos com os do Pedido de Socorro | Pedido em 2026-12-10 (evento 4); liga com "Versões no mundo dos eventos longe" |
| Pincel em cintos e mochilas | A Escavação só acha o pincel no inventário principal e na mão secundária; procurar também dentro de cintos de ferramentas e mochilas (como as ferramentas e a comida já fazem) | Pedido na Fase 6 (evento 7, 2026-12-11) |
| Golem de verdade na foto da vila | A Ajuda do golem supõe que toda vila conhecida tem golem (mesmo destruída); a foto da vila poderia contar golems e aldeões no desbloqueio | Pedido na Fase 6 (evento 8, 2026-12-11) |
| Nomes traduzidos de estruturas e biomas | Nos registros (Diário, falas, radar, chat), estruturas e alguns biomas aparecem pelo ID ("village taiga", "shipwreck", "trail ruins"). Criar uma tabela de nomes por idioma (por exemplo, `shipwreck` → "Naufrágio"), por datapack ou arquivo de idioma, com o ID como reserva; estruturas de mods entram pelo mesmo arquivo. Hoje: `JournalBook.placeName` e `ExpeditionPlaces` (biomas já tentam a tradução do jogo; estruturas usam o ID) | Pedido na Fase 6 (evento 9, 2026-12-11) |
| Fotos pré-determinadas dos lugares | O jogador desbloqueia o lugar pisando nele, como hoje, mas a expedição usa uma foto pronta do lugar, com loot table baseada na original, em vez da foto tirada do mundo | Pedido na Fase 6 (evento 7, 2026-12-11) |
| Modo Desespero (nome a definir) | Em poucos casos (1 a cada 3 lutas entre um JNPC e um jogador real), o JNPC toma uma poção suspeita (só visual) e entra num modo de sobrevivência em que espera menos depois que a barra de ataque enche | Anotação do usuário na STORYLINE (2026-12-10) |
| Aceitar dano para sobreviver | **Em parte feito em 2026-12-29** (pular da beira quando compensa). Ideia original: Jogadores reais aceitam levar uma parte do dano se isso os faz sobreviver a uma luta perigosa; analisar o risco de sobrevivência do JNPC na fuga e na espera depois dela | Anotação do usuário na STORYLINE (2026-12-10) |
| Luta ou fuga: conta completa | Hoje a chance de vencer só é calculada quando um **jogador** bate no JNPC, pela arma na mão dele e um inimigo por vez. Doze cenários e as soluções propostas estão no `PROXIMOS_PASSOS.md` ("Cenários de luta ou fuga"). Ordem sugerida: 2, 4, 5 e 6; depois 8, 10 e 11; por último 3, 7 e 9 | Adiado pelo usuário em 2026-12-29 |
