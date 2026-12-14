# Plano do port para Minecraft 1.21.1 (All The Mods 10)

Criado em 2026-12-13. **Status: concluído em 2026-12-13** (etapas 0 a 11). Aprovado pelo usuário em 2026-12-13, com as 6 sugestões da seção "Decisões para o usuário". Na decisão 5, foi testada a seleção de mods; o teste com o pacote ATM 10 inteiro ficou para antes do release (ver o "Acompanhamento das fases" do `DESIGN.md`).

## Objetivo

Levar o mod inteiro (Fases 1 a 6) da Minecraft 26.1.2 para a **1.21.1 com NeoForge**, a versão do modpack **All The Mods 10** (última versão conferida: ATM10 8.7, de 2026-12-08). Nada de funcionalidade nova durante o port: o mod precisa fazer na 1.21.1 exatamente o que faz hoje, com os mesmos critérios de aceite.

**Por quê:** a 26.1.2 está instável em vários computadores e com vários mods. O ATM 10 é estável, tem mais mods e mais jogadores, e o objetivo é jogar com amigos e ter o máximo de compatibilidade. A Fase 7 (cliente) e as pendências da Fase 6 ficam para depois do port, já na 1.21.1, porque o código de cliente é justamente o que mais mudou entre as versões.

## Nada se perde

- O ponto atual ganha uma **tag** (`v0.6.0-mc26.1.2`), como foi feito com o Fabric (`v0.3.0-mc1.21.11`).
- O port é feito num **branch novo**, `neoforge-1.21.1`, criado a partir do `neoforge-fase6.2`.
- Para ler o código da 26.1.2 lado a lado: `git worktree add ../I-Still-Here-26.1 v0.6.0-mc26.1.2`.
- No futuro, quando o ATM da 26.x estiver maduro, o caminho de volta é outro port do mesmo tipo.

## Versões de destino (conferidas no MDK oficial em 2026-12-13)

MDK: https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle

| Item | Hoje (26.1.2) | Na 1.21.1 |
|---|---|---|
| `minecraft_version` | 26.1.2 | 1.21.1 |
| `neo_version` | 26.1.2.130 | 21.1.268 no MDK; **usar a mesma do ATM10 8.7** (conferir no server pack) |
| Java | 25 | **21** (o `java` do PATH já é o 21) |
| ModDevGradle | (atual) | 2.0.150 |
| Gradle | (atual) | 9.2.1 |
| Mixins `compatibilityLevel` | `JAVA_25` | `JAVA_21` |

O MDK da 1.21.1 também traz o Parchment (nomes de parâmetros mais legíveis nos fontes). Ele não muda os nomes das classes e dos métodos, que continuam os oficiais da Mojang.

## O que muda no código (levantamento de 2026-12-13)

São 135 arquivos Java (cerca de 48 mil linhas) e 10 mixins. O mod não depende de outros mods na compilação: as integrações (Apotheosis, Curios, lápides) são detectadas em tempo de execução. Isso ajuda.

| Assunto | Na 26.1.2 | Na 1.21.1 | Arquivos |
|---|---|---|---|
| Identificadores | `Identifier` | `ResourceLocation` (o nome mudou na 1.21.11) | 52 |
| Salvamento de entidades | `ValueInput`/`ValueOutput`, `TagValueInput`, `ProblemReporter` | `CompoundTag` direto | FarCombat, JnpcManager, JnpcPlayer, StatusViewer |
| Inventários de blocos | Transfer API nova (`ResourceHandler`, `ItemResource`) | Capability `IItemHandler` (`Capabilities.ItemHandler.BLOCK`) | ContainerFood, ToolContainers, ExpeditionChest, ImStillHereCommand |
| Dano | `hurtServer` | `hurt` | CombatEvents, FarCombat |
| Gamerules | API refeita na 1.21.11 | `GameRules.RULE_...` antigo | FarCatchUp, ExpeditionBag, CampEvent, FarClock, FarCombat, FarWork, JnpcDeath |
| Componentes de item | `WEAPON`, `BLOCKS_ATTACKS`, `EQUIPPABLE` (não existem na 1.21.1) | outra forma de reconhecer arma, escudo e armadura (**decisão 3**) | CombatEquipment, GreetBehavior, JnpcHunger, FarCombat, FarEvents, FarWork |
| Perfil do jogador | `GameProfile` como record (`id()`, `name()`) | classe (`getId()`, `getName()`) | DeadJnpc, JnpcRecord, JnpcManager, JnpcPlayer |
| Attachments | API da 26.1 | `IAttachmentSerializer` da 1.21.1 | ModAttachments, ApothMobs |
| Loot tables | `LootParams` da 26.1 | conferir a API da 1.21.1 | 6 arquivos (eventos e trabalho longe) |
| Slots de equipamento | `EquipmentSlot` da 26.1 | conferir os valores | 6 arquivos |
| Rede | `CustomPacketPayload` | existe na 1.21.1 (conferir o registro) | ModNetwork |
| Access transformer | 3 campos (`authenticatedProfile`, `exhaustionLevel`, `tickTimer`) | conferir se os nomes existem | 1 |
| Codecs | 34 arquivos | quase tudo igual; conferir no compilador | 34 |

O resto (IA, tarefas, livro, comandos, config, eventos) usa API que quase não mudou. Os erros que restarem aparecem na compilação.

### Mixins (conferir cada alvo nos fontes da 1.21.1)

| Mixin | Alvo | Risco |
|---|---|---|
| BookEditMixin | `ServerGamePacketListenerImpl.updateBookContents` / `signBook` | baixo |
| ClientboundPlayerInfoUpdatePacketMixin | construtores do pacote | médio (assinatura) |
| ItemStackWearMixin | `ItemStack.processDurabilityChange(int, ServerLevel, LivingEntity)` | médio (assinatura mudou entre versões) |
| ListPlayersCommandMixin | `ListPlayersCommand.format` | baixo |
| MinecraftServerMixin | `MinecraftServer.buildPlayerStatus` | médio |
| PlayerAdvancementsMixin | `PlayerAdvancements.award` | baixo |
| PlayerListMixin | `PlayerList.canPlayerLogin` / `placeNewPlayer` | médio |
| PlayerTouchMixin | `Player.touch` | baixo |
| ServerGamePacketListenerImplMixin | `removePlayerFromWorld` | baixo |
| SleepStatusMixin | `SleepStatus.update` | baixo |

### Dados (datapack do mod)

- **Receita do livro** (`recipe/to_do_list.json`): na 1.21.1, os ingredientes são objetos (`{"item": ...}`, `{"tag": ...}`), não texto, e o `custom_name` é um texto JSON. Precisa ser reescrita.
- **Tags** (`block`, `item`, `entity_type`, `enchantment`, `potion`, `worldgen`): as pastas já têm o nome certo na 1.21.1. Conferir se cada ID citado existe na 1.21.1. Exemplo: blocos e mobs novos da 1.21.2 em diante não existem lá; uma tag que cita um ID inexistente falha ao carregar, a não ser que a entrada seja marcada como opcional.
- **Loot tables dos eventos:** conferir as funções e as condições usadas.
- **Dados próprios** (`jnpc_messages`, `jnpc_journal`, `jnpc_targets`, `jnpc_hunt_targets`, `jnpc_dragons`): o leitor é nosso, então só mudam os IDs de vanilla que não existirem.

## Etapas (um commit por etapa que compila)

0. **Preparação.** Resolver o `PRIORIDADES.md` modificado, criar a tag `v0.6.0-mc26.1.2` e o branch `neoforge-1.21.1`.
1. **Build.** `gradle.properties`, `build.gradle`, wrapper do Gradle e Java 21 conforme o MDK da 1.21.1; `neoforge.mods.toml` comparado com o template do MDK; `compatibilityLevel` dos mixins. Meta: o Gradle baixa tudo e gera os fontes da 1.21.1 (a compilação do mod ainda falha nesta etapa).
2. **Nomes.** `Identifier` → `ResourceLocation` e outras trocas mecânicas que o compilador apontar.
3. **Salvamento e attachments.** `ValueInput`/`ValueOutput` → `CompoundTag`; attachments para a API da 1.21.1. É o ponto do "nunca perder dados", então revisão linha por linha.
4. **Inventário.** Transfer API → `IItemHandler`. Ponto mais delicado contra duplicação e perda de itens: cada inserção e cada retirada é conferida (simular primeiro, depois executar).
5. **Combate, itens e gamerules.** `hurt`, reconhecimento de arma, escudo e armadura (decisão 3), `EquipmentSlot`, `GameRules`, `GameProfile`, loot tables.
6. **Mixins e access transformer.** Cada alvo conferido nos fontes da 1.21.1. Meta: `./gradlew build` passa.
7. **Dados.** Receita, tags e loot tables. Meta: o servidor sobe sem erros de datapack no log.
8. **Cliente e rede.** `ImStillHereClient`, config de cliente e `ModNetwork`. Meta: o cliente entra no servidor.
9. **Testes de aceite, Fases 1 a 6** (critérios do `PROXIMOS_PASSOS.md`), em mundos novos: os mundos da 26.1.2 não abrem na 1.21.1. Testes automáticos com `runServer`/`runClient` e dois clientes; os visuais ficam com o usuário.
10. **Teste com os mods do ATM 10** (decisão 5): mods de lápide, claims, Curios, mochilas e Apotheosis nas versões que o ATM 10 usa.
11. **Documentos.** `CLAUDE.md` (stack, Java, versões), `DESIGN.md` (versão alvo e acompanhamento), `GUIA_DO_CODIGO.md`, `PROXIMOS_PASSOS.md`, `HISTORICO.md`, `FUNCIONALIDADES.md` e `README.md`. O `HISTORICO.md` e o `FUNCIONALIDADES.md` são atualizados em cada commit, como de costume.

Todo código alterado continua com os comentários em português. Onde a API da 1.21.1 for diferente, o comentário explica a forma da 1.21.1.

## Decisões para o usuário

1. **Nomes da tag e do branch:** `v0.6.0-mc26.1.2` e `neoforge-1.21.1`. Pode trocar.
2. **Versão do NeoForge:** a mesma do ATM10 8.7 (recomendado; preciso ler o manifesto do server pack) ou a 21.1.268 do MDK.
3. **Arma, escudo e armadura sem os componentes novos:** na 1.21.1 não existem `WEAPON`, `BLOCKS_ATTACKS` e `EQUIPPABLE`. Proposta: reconhecer por **tags** (`minecraft:swords`, `c:tools/...`, `c:armors`...) e por atributos do item (dano de ataque), com uma tag própria do mod para o host completar. Isso segue o princípio "orientado a dados" e cobre os itens de outros mods que usam as tags comuns do NeoForge.
4. **O branch da 26.1.2 fica congelado** (só a tag). As correções novas vão só para a 1.21.1, até o ATM da 26.x amadurecer.
5. **Teste com o ATM 10:** com o pack inteiro na pasta `run/` (mais real, mas pesado e lento para subir) ou com uma seleção dos mods que importam para o mod (lápide, claims, Curios, mochila, Apotheosis). Recomendo a seleção nos testes do dia a dia e o pack inteiro num teste final.
6. **Pendências da Fase 6 e Fase 7:** depois do port, já na 1.21.1.

## Riscos

- **Algo que só existe depois da 1.21.1.** Se aparecer, vira um item na lista "decisões do port" deste arquivo, com uma proposta de substituto, para o usuário decidir.
- **Duplicação ou perda de itens** na troca da API de inventário e de salvamento: por isso as etapas 3 e 4 são separadas e testadas com logins rápidos e com reinício do servidor.
- **Mods do ATM 10 em versões diferentes** das que foram estudadas (por exemplo, o Apotheosis da 1.21.1): os nomes de classe usados na detecção são conferidos na etapa 10.
