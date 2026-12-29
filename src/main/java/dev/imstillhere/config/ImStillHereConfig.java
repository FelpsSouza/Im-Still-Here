/*
 * ImStillHereConfig.java: as configurações do mod que o host do servidor pode mudar.
 *
 * Princípio do projeto: "tudo que for percentual ou limite deve ser configurável pelo host".
 * Cada número das regras de seguir, patrulha, poções e pillagers mora aqui, com um valor padrão
 * (o do DESIGN.md) e um comentário em português que vai parar dentro do arquivo de config.
 *
 * CONFIG DO NEOFORGE (ModConfigSpec): o NeoForge tem um sistema próprio de configuração. O mod
 * descreve as chaves (nome, padrão, faixa permitida, comentário) e o NeoForge cuida do resto:
 * cria o arquivo .toml comentado, lê, corrige valores inválidos (com aviso no log) e relê o
 * arquivo quando ele é editado com o servidor ligado.
 *
 * TOML: formato de texto simples para configurações: seções entre colchetes ([follow]) e linhas
 * "chave = valor". Linhas começando com # são comentários.
 *
 * TIPO "SERVER": a config deste mod é do tipo SERVER. Isso quer dizer:
 *  - o arquivo fica em config/im_still_here-server.toml (pasta do servidor);
 *  - um mundo pode ter valores próprios: basta copiar o arquivo para world/serverconfig/, e a cópia
 *    passa a valer só para aquele mundo;
 *  - editar o arquivo com o servidor ligado funciona: o NeoForge percebe e relê sozinho;
 *  - é lida pouco antes de o servidor ligar (ServerAboutToStartEvent), por isso os valores só
 *    existem com um mundo aberto;
 *  - o NeoForge a envia aos clientes (útil quando houver telas, na Fase 7).
 *
 * ÁREAS: cada seção do arquivo é uma "área" do comando /ish <área> <chave> [valor]
 * (ver ImStillHereCommand). As áreas follow, potions, patrol, raids e hunger vêm do DESIGN.md
 * ("Configuração pelo usuário"). As áreas hunger (fome real) e gather (minerar, coletar e bolsa de
 * expedição) entraram na Fase 3; gather foi decidida pelo usuário no início da Fase 3 em NeoForge.
 * Na Fase 4 (decisão do usuário, 2026-12-06) entram far (simulação longe: fronteira perto/longe e,
 * mais adiante, o teto de blocos aplicados por tick) e risk (risco, morte e punição). Na Fase 6 entra
 * events (eventos aleatórios: teto por sessão e as chaves de cada evento, com o prefixo do id dele, ex.:
 * sos_ para o Pedido de Socorro).
 *
 * CONEXÕES: registrada em ImStillHere (registerConfig). Lida por todo o código que precisa de um
 * número ajustável, sempre com .get() (ex.: ImStillHereConfig.FOLLOW_DEFEND_RANGE.get()).
 */
package dev.imstillhere.config;

import dev.imstillhere.config.ImStillHereConfig;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Definição de todas as chaves da config do mod.
 *
 * <p>Os campos {@code public static final} são as chaves. Para ler um valor, chame {@code .get()}
 * nele. O NeoForge guarda o valor lido em memória, então {@code .get()} é barato e pode ser chamado a
 * cada tick.
 *
 * <p>Para acrescentar uma chave: crie o campo, defina-o no bloco {@code static} abaixo (dentro da
 * seção certa, com {@code comment}) e passe-o por {@link #register}. O comando a enxerga sozinho.
 */
public final class ImStillHereConfig {

	/**
	 * Modo da patrulha: pacífica (só ataca para se defender) ou ativa (também ataca invasores; na
	 * Fase 3, também colhe, replanta e caça) ou agressiva (tudo o que a ativa faz, e ataca quase tudo).
	 *
	 * <p>No arquivo e no comando aparece em inglês ({@code PEACEFUL}, {@code ACTIVE}), como as outras
	 * chaves. O comando também aceita as palavras do livro: {@code pacifico}, {@code ativo} e {@code agressivo}.
	 */
	public enum PatrolMode {
		/** Só realiza ações hostis para se defender. */
		PEACEFUL,
		/** Também ataca mobs hostis que entram no raio da patrulha. */
		ACTIVE,
		/** Também ataca neutros, animais soltos, pillagers e jogadores desconhecidos (AggressiveMode). */
		AGGRESSIVE
	}

	/** Dimensões padrão para onde o JNPC segue alguém pelo portal: mundo normal e Nether (DESIGN.md). */
	private static final List<String> DEFAULT_FOLLOW_DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether");

	/**
	 * Todas as chaves, por área e por nome, na ordem em que foram definidas. É o "índice" que o
	 * comando usa para montar /ish <área> <chave>. Preenchido no bloco static.
	 */
	private static final Map<String, Map<String, ModConfigSpec.ConfigValue<?>>> ENTRIES = new LinkedHashMap<>();

	// ---------------------------------------------------------------------------------------------
	// follow: tarefa "seguir"
	// ---------------------------------------------------------------------------------------------

	/** Distância máxima (blocos) entre o JNPC e o alvo para o JNPC defendê-lo; mais longe, ele anda até o alvo. */
	public static final ModConfigSpec.IntValue FOLLOW_DEFEND_RANGE;
	/** Perseguindo um mob, o JNPC desiste se ficar mais longe que isto (blocos) do alvo. */
	public static final ModConfigSpec.IntValue FOLLOW_CHASE_LIMIT;
	/** Vida do JNPC (em % da vida máxima) abaixo da qual ele para de atacar e recua para trás do alvo. */
	public static final ModConfigSpec.IntValue FOLLOW_RETREAT_HEALTH;
	/** Se o JNPC também ataca o mob que o jogador seguido está atacando. */
	public static final ModConfigSpec.BooleanValue FOLLOW_ASSIST_ATTACK;
	/** "seguir" só começa com o alvo a até esta distância (blocos), na mesma dimensão. */
	public static final ModConfigSpec.IntValue FOLLOW_START_DISTANCE;
	/** Seguindo, se o alvo ficar mais longe que isto (blocos), o JNPC desiste. */
	public static final ModConfigSpec.IntValue FOLLOW_LOSE_DISTANCE;
	/** Prazo (segundos) para o JNPC chegar ao portal por onde o alvo passou. */
	public static final ModConfigSpec.IntValue FOLLOW_PORTAL_TIMEOUT;
	/** Dimensões para onde o JNPC segue alguém pelo portal (ids, ex.: minecraft:the_nether). */
	public static final ModConfigSpec.ConfigValue<List<? extends String>> FOLLOW_DIMENSIONS;

	// ---------------------------------------------------------------------------------------------
	// potions: apoio com poções no "seguir"
	// ---------------------------------------------------------------------------------------------

	/** Vida do alvo (em % da vida máxima) abaixo da qual o JNPC joga cura ou regeneração. */
	public static final ModConfigSpec.IntValue POTIONS_HEAL_BELOW;
	/** Tempo mínimo (segundos) entre dois arremessos de poção. */
	public static final ModConfigSpec.IntValue POTIONS_COOLDOWN;

	// ---------------------------------------------------------------------------------------------
	// patrol: tarefa "patrulhar" e a volta para a base
	// ---------------------------------------------------------------------------------------------

	/** Modo da patrulha quando a linha do livro não diz "pacifico" nem "ativo". */
	public static final ModConfigSpec.EnumValue<PatrolMode> PATROL_DEFAULT_MODE;
	/** Raio (blocos) de "patrulhar" sem número no livro. */
	public static final ModConfigSpec.IntValue PATROL_DEFAULT_RADIUS;
	/** Maior raio aceito no livro; um número maior é reduzido a este, com aviso. */
	public static final ModConfigSpec.IntValue PATROL_MAX_RADIUS;
	/** Base até esta distância (blocos): o JNPC vai a pé. Mais longe ou noutra dimensão: viagem para casa. */
	public static final ModConfigSpec.IntValue PATROL_HOME_WALK_DISTANCE;
	/** Um jogador real a até esta distância (blocos) conta como "por perto" na hora de sumir na viagem. */
	public static final ModConfigSpec.IntValue PATROL_NEARBY_PLAYER_DISTANCE;
	/** Se depois deste tempo (segundos) ainda houver alguém por perto, o JNPC some assim mesmo. */
	public static final ModConfigSpec.IntValue PATROL_VANISH_TIMEOUT;
	/** Velocidade da viagem para casa (blocos por segundo); 4.317 é a de um jogador andando. */
	public static final ModConfigSpec.DoubleValue PATROL_TRAVEL_SPEED;
	/**
	 * Bolsa cheia na patrulha sem conseguir guardar no Baú de Expedição (sem baú, baú cheio, recusado):
	 * minutos só patrulhando (sem colher nem cortar árvores) antes de sair do servidor de vez.
	 */
	public static final ModConfigSpec.DoubleValue PATROL_FULL_BAG_PATROL_TIME;
	/** Caça: nunca deixar uma espécie com menos que estes adultos no raio pen_radius (DESIGN.md: 2). */
	public static final ModConfigSpec.IntValue PATROL_MIN_ADULTS;
	/**
	 * Caça: raio (blocos) do teste de cercado (o animal precisa chegar a esta distância andando, senão
	 * está cercado) e da contagem de adultos da população mínima (DESIGN.md: 16).
	 */
	public static final ModConfigSpec.IntValue PATROL_PEN_RADIUS;
	/** Caça consciente (decisão do usuário na Fase 3): minutos entre um animal caçado e o próximo. */
	public static final ModConfigSpec.DoubleValue PATROL_HUNT_INTERVAL;

	// ---------------------------------------------------------------------------------------------
	// raids: pillagers
	// ---------------------------------------------------------------------------------------------

	/** Ao ver um pillager a até esta distância (blocos), o JNPC se afasta. */
	public static final ModConfigSpec.IntValue RAIDS_FLEE_DISTANCE;
	/** raids.chased_flee_distance (Fase 5): fuga continua até esta distância enquanto o mob persegue o JNPC. */
	public static final ModConfigSpec.IntValue RAIDS_CHASED_FLEE_DISTANCE;
	/** Depois de fugir, o JNPC evita aquela área por este tempo (minutos). */
	public static final ModConfigSpec.IntValue RAIDS_AVOID_TIME;

	// ---------------------------------------------------------------------------------------------
	// hunger: fome real do JNPC (Fase 3)
	// ---------------------------------------------------------------------------------------------

	/** Minutos para gastar 1 ponto de fome em atividade pesada (minerar, coletar, lutar, colher, caçar). */
	public static final ModConfigSpec.DoubleValue HUNGER_WORK_COST;
	/** Minutos para gastar 1 ponto de fome só andando (patrulhar, seguir, voltar para casa). */
	public static final ModConfigSpec.DoubleValue HUNGER_WALK_COST;
	/**
	 * Minutos para gastar 1 ponto de fome andando em volta da base à espera do intervalo da caça
	 * (tarefa "caçar"). Metade do custo de andar, por padrão.
	 */
	public static final ModConfigSpec.DoubleValue HUNGER_HUNT_WAIT_COST;
	/** Fome (0 a 20) do "sem comida": sem comida no inventário e fome até este valor. A fome nunca desce abaixo disto. */
	public static final ModConfigSpec.IntValue HUNGER_STARVING_LEVEL;
	/**
	 * hunger.danger_eat_health: em perigo (fugindo, lutando ou atacado há pouco), o JNPC só come com a
	 * vida abaixo disto (pontos; 2 = 1 coração), para a vida normal de 20; com mais vida, proporcional
	 * (JnpcHunger.dangerEatHealth). Ver JnpcHunger e JnpcBrain.isInDanger.
	 */
	public static final ModConfigSpec.DoubleValue HUNGER_DANGER_EAT_HEALTH;
	/** Sem comida: minutos patrulhando em volta da base. */
	public static final ModConfigSpec.DoubleValue HUNGER_STARVING_PATROL_TIME;
	/** Sem comida: minutos parado depois da patrulha, antes de sair do servidor de vez. */
	public static final ModConfigSpec.DoubleValue HUNGER_STARVING_IDLE_TIME;

	// ---------------------------------------------------------------------------------------------
	// gather: minerar, coletar e a bolsa de expedição (Fase 3)
	// ---------------------------------------------------------------------------------------------

	/** Espaços (pilhas) da bolsa de expedição. */
	public static final ModConfigSpec.IntValue GATHER_BAG_SLOTS;
	/** Raio (blocos) em volta do jogador onde o baú de sobra pode aparecer no login. */
	public static final ModConfigSpec.IntValue GATHER_OVERFLOW_CHEST_RADIUS;
	/** Ferramenta ou arma com esta durabilidade restante ou menos não é usada (para não quebrar a do jogador). */
	public static final ModConfigSpec.IntValue GATHER_MIN_TOOL_DURABILITY;
	/** Raio (blocos) de minerar/coletar quando o livro não diz o raio. */
	public static final ModConfigSpec.IntValue GATHER_DEFAULT_RADIUS;
	/** Maior raio (blocos) de minerar/coletar; raio maior no livro é reduzido para este, com aviso. */
	public static final ModConfigSpec.IntValue GATHER_MAX_RADIUS;
	/**
	 * Quantos blocos de acesso (pedra, terra, folhas naturais) o JNPC pode quebrar só para alcançar
	 * um bloco escondido de um veio já começado ou um tronco atrás de folhas. 0 = regra "sem túneis"
	 * pura.
	 */
	public static final ModConfigSpec.IntValue GATHER_ACCESS_BLOCKS;
	/**
	 * Distância máxima (blocos, em linha reta) do JNPC até o Baú de Expedição para ele ir guardar a
	 * bolsa a pé. Mais longe, na mesma dimensão: "viagem de depósito" (Fase 4, etapa 7c; ver
	 * DepositBehavior). Noutra dimensão, o depósito falha, o jogador recebe um aviso e a bolsa fica para o login.
	 */
	public static final ModConfigSpec.IntValue GATHER_CHEST_MAX_DISTANCE;
	/**
	 * Quantos baús temporários (criados pelo JNPC ao lado do Baú de Expedição quando não consegue
	 * guardar nele) um jogador pode ter ao mesmo tempo. 0 = nunca cria.
	 */
	public static final ModConfigSpec.IntValue GATHER_MAX_TEMPORARY_CHESTS;

	/**
	 * gather.max_pillar_height: altura máxima (blocos) da torre que o JNPC constrói embaixo de si para
	 * alcançar troncos, folhas e blocos altos (etapa 9e; ver PillarClimb). 0 = nunca constrói.
	 */
	public static final ModConfigSpec.IntValue GATHER_MAX_PILLAR_HEIGHT;

	/**
	 * gather.max_tree_pillar_height: altura máxima (blocos) da torre para alcançar TRONCOS (Fase 5).
	 * É a reserva da escada caracol (TrunkSpiral): árvores altas de tronco fino, ou 2x2 sem escada
	 * possível, são cortadas até o topo subindo a torre. 0 = sem torre para troncos.
	 */
	public static final ModConfigSpec.IntValue GATHER_MAX_TREE_PILLAR_HEIGHT;

	/** gather.max_bridge_length: maior ponte (blocos postos) que o JNPC constrói. Ver BridgeBuilder. */
	public static final ModConfigSpec.IntValue GATHER_MAX_BRIDGE_LENGTH;

	/**
	 * far.vanish_delay: segundos seguidos sem jogador real perto (na distância de simulação do
	 * servidor) antes de o JNPC sair do mundo e virar "só dados" (Fase 4, ver FarSimulation).
	 */
	public static final ModConfigSpec.IntValue FAR_VANISH_DELAY;

	/**
	 * far.work_time_multiplier: freio anti-farm do minerar/coletar longe (Fase 4, etapa 6; decisão do
	 * usuário, 2026-12-06). Longe é por valor esperado (os blocos reais ficam no mundo), então cada
	 * bloco custa este múltiplo do tempo normal (quebra + caminhada). Ver FarWork.
	 */
	public static final ModConfigSpec.DoubleValue FAR_WORK_TIME_MULTIPLIER;

	/**
	 * far.walk_seconds_per_block: segundos de caminhada contados por bloco no minerar/coletar longe
	 * (ir até o próximo bloco, mirar), somados ao tempo de quebra antes do multiplicador. Ver FarWork.
	 */
	public static final ModConfigSpec.DoubleValue FAR_WALK_SECONDS_PER_BLOCK;

	/**
	 * far.hunt_interval_multiplier: freio anti-farm da caça longe (Fase 4, etapa 6b; decisão do usuário,
	 * 2026-12-06). Longe a caça é por valor esperado (os animais reais continuam vivos), então o
	 * intervalo entre dois animais é patrol.hunt_interval vezes este número. Ver FarWork.
	 */
	public static final ModConfigSpec.DoubleValue FAR_HUNT_INTERVAL_MULTIPLIER;

	/**
	 * far.blocks_per_tick: quantos blocos o JNPC quebra (e planta) por tick ao aplicar, na volta ao
	 * mundo, a colheita e as árvores da patrulha longe (Fase 4, etapa 6c; proposta aceita pelo usuário
	 * em 2026-12-06). Teto para o chunk que acabou de carregar não pesar no servidor. Ver FarCatchUp.
	 * Desde a Fase 5 as árvores têm a fila própria (FAR_TREES_PER_TICK e FAR_BIG_TREE_BLOCKS).
	 */
	public static final ModConfigSpec.IntValue FAR_BLOCKS_PER_TICK;

	/**
	 * far.trees_per_tick: quantas árvores saem inteiras por tick na volta ao mundo (fila das árvores,
	 * decisão do usuário na Fase 5 para evitar lag: "de 2 em 2"). Ver FarCatchUp.
	 */
	public static final ModConfigSpec.IntValue FAR_TREES_PER_TICK;

	/**
	 * far.big_tree_blocks: a partir de quantos blocos (troncos + folhas) uma árvore é "grande" e some
	 * aos poucos, em vez de sair inteira de uma vez (Fase 5). Um carvalho comum tem uns 60 a 80 blocos;
	 * o carvalho escuro, uns 150; árvores gigantes de mods passam de 300.
	 */
	public static final ModConfigSpec.IntValue FAR_BIG_TREE_BLOCKS;

	/** far.big_tree_blocks_per_tick: quantos blocos de uma árvore grande saem por tick (Fase 5). */
	public static final ModConfigSpec.IntValue FAR_BIG_TREE_BLOCKS_PER_TICK;

	/**
	 * far.travel_safe_minutes: minutos da viagem para casa sem risco (Fase 4, etapa 7; decisão do
	 * usuário em 2026-12-06). Viagem mais longa: só o tempo que passar disso tem lutas esperadas, com o
	 * perigo da área da base (o caminho não é olhado). Ver FarClock.
	 */
	public static final ModConfigSpec.DoubleValue FAR_TRAVEL_SAFE_MINUTES;

	/**
	 * risk.encounters_per_hour: monstros enfrentados por hora (de servidor ligado) longe, numa área em
	 * que a soma das chances do perigo (DangerScanner) fosse 100%. A área real usa a fração dela: na
	 * planície à noite (~27%) o padrão 40 dá cerca de 11 lutas por hora. Ver FarCombat.
	 */
	public static final ModConfigSpec.DoubleValue RISK_ENCOUNTERS_PER_HOUR;

	/**
	 * risk.pacific_encounter_multiplier: na patrulha PACÍFICA longe, as lutas esperadas são multiplicadas
	 * por isto (o JNPC evita brigas, mas um encontro raro ainda acontece; decisão do usuário em
	 * 2026-12-07). Ver FarCombat.plan.
	 */
	public static final ModConfigSpec.DoubleValue RISK_PACIFIC_ENCOUNTER_MULTIPLIER;

	/** risk.aggressive_encounter_multiplier (2026-12-29): o mesmo, na patrulha agressiva, que procura brigas. */
	public static final ModConfigSpec.DoubleValue RISK_AGGRESSIVE_ENCOUNTER_MULTIPLIER;

	/**
	 * risk.dragon_encounters_per_hour: lutas contra dragão por hora longe numa área TODA de dragão
	 * (estruturas da tag jnpc_dragon_areas); a área real usa a fração dela (DangerProfile.dragonShare).
	 * Pedido do usuário em 2026-12-07. Ver FarCombat.
	 */
	public static final ModConfigSpec.DoubleValue RISK_DRAGON_ENCOUNTERS_PER_HOUR;

	/**
	 * risk.apotheosis_mobs (Fase 5, item A4): se o Apotheosis estiver instalado, as lutas longe também
	 * têm elites e invasores (chefes), com as chances e os bônus lidos dos dados dele e o nível de mundo
	 * do dono. false = só os monstros comuns. Sem o Apotheosis, não faz nada. Ver jnpc/ApothMobs.
	 */
	public static final ModConfigSpec.BooleanValue RISK_APOTHEOSIS_MOBS;

	/**
	 * risk.apotheosis_chance_multiplier: multiplica as chances de elite e de invasor longe (1 = as do
	 * Apotheosis; 0,5 = metade; 0 = nenhum). Os bônus de vida e dano não mudam.
	 */
	public static final ModConfigSpec.DoubleValue RISK_APOTHEOSIS_CHANCE_MULTIPLIER;

	/**
	 * risk.damage_variation: quanto o dano de cada luta varia em volta da média (0,25 = de 75% a 125%).
	 */
	public static final ModConfigSpec.DoubleValue RISK_DAMAGE_VARIATION;

	/**
	 * risk.unknown_danger_min e unknown_danger_max: "exploração em terras desconhecidas" (decisão do
	 * usuário, 2026-12-06): quando a área não pôde ser olhada, a chance de perigo à noite é sorteada
	 * entre estes dois valores na dificuldade Normal (Fácil x0,6, Difícil x1,3; de dia, 40% disso).
	 */
	public static final ModConfigSpec.DoubleValue RISK_UNKNOWN_DANGER_MIN;

	/** Ver {@link #RISK_UNKNOWN_DANGER_MIN}. */
	public static final ModConfigSpec.DoubleValue RISK_UNKNOWN_DANGER_MAX;

	/**
	 * risk.unknown_reward_multiplier: nas terras desconhecidas, quantas vezes a loot table de cada
	 * monstro derrotado é sorteada e quantas vezes o XP dele conta (recompensa maior pelo risco maior).
	 */
	public static final ModConfigSpec.IntValue RISK_UNKNOWN_REWARD_MULTIPLIER;

	/** risk.death_bag_loss_min e max: fração da bolsa (itens e XP) perdida na morte sem keepInventory (60% a 80%). */
	public static final ModConfigSpec.DoubleValue RISK_DEATH_BAG_LOSS_MIN;

	/** Ver {@link #RISK_DEATH_BAG_LOSS_MIN}. */
	public static final ModConfigSpec.DoubleValue RISK_DEATH_BAG_LOSS_MAX;

	/**
	 * risk.death_wear_min e max: fração da durabilidade que AINDA RESTA perdida na morte (75% a 90%),
	 * sem quebrar: todo o inventário com keepInventory/lápide, só os equipados sem.
	 */
	public static final ModConfigSpec.DoubleValue RISK_DEATH_WEAR_MIN;

	/** Ver {@link #RISK_DEATH_WEAR_MIN}. */
	public static final ModConfigSpec.DoubleValue RISK_DEATH_WEAR_MAX;

	/** risk.death_keep_xp_factor: com keepInventory/lápide, quanto do XP da bolsa sobra na morte (0,5 = metade). */
	public static final ModConfigSpec.DoubleValue RISK_DEATH_KEEP_XP_FACTOR;

	/**
	 * risk.grave_mods: IDs de mods de lápide. Com algum deles carregado, a morte do JNPC segue a regra do
	 * keepInventory (itens não se perdem). "epitaphs" é a lápide do All The Mods 11 (conferida na Fase 5,
	 * etapa 8); as outras três são lápides populares fora do pack.
	 */
	public static final ModConfigSpec.ConfigValue<List<? extends String>> RISK_GRAVE_MODS;

	/**
	 * balance.extra_wear (Fase 5, anti-farm): desgaste a mais dos itens do JNPC, em fração do desgaste
	 * normal (0,15 = 15% a mais). Vale para ferramentas, armas e armadura, ao vivo e longe. Frações são
	 * arredondadas para baixo: ao vivo, a sobra de cada item é guardada e só pontos inteiros são aplicados;
	 * longe, a conta já sai arredondada (29 pontos x 0,15 = 4,35 → 4 a mais). Ver ExtraWear.
	 */
	public static final ModConfigSpec.DoubleValue BALANCE_EXTRA_WEAR;

	/**
	 * balance.efficiency (Fase 5, etapa 4): a velocidade de trabalho do JNPC comparada à de um jogador
	 * (0.7 = 70%). Vale para quebrar blocos, ao vivo e longe; a ferramenta (nível, Eficiência) continua
	 * contando. Ver WorkPace.
	 */
	public static final ModConfigSpec.DoubleValue BALANCE_EFFICIENCY;

	/**
	 * balance.fatigue_step_hours (Fase 5, etapa 4): a cada quantas horas de JNPC funcionando (com o
	 * servidor ligado) o rendimento cai mais um degrau. Ver WorkPace.
	 */
	public static final ModConfigSpec.DoubleValue BALANCE_FATIGUE_STEP_HOURS;

	/**
	 * balance.fatigue_per_step (Fase 5, etapa 4): quanto tempo a mais cada bloco ou animal leva a cada
	 * degrau (0.15 = 15% a mais). Ver WorkPace.
	 */
	public static final ModConfigSpec.DoubleValue BALANCE_FATIGUE_PER_STEP;

	/**
	 * balance.min_performance (Fase 5, etapa 4): o piso do ritmo final (0.4 = somando a eficiência e o
	 * cansaço, nunca abaixo de 40% de um jogador, ou seja, no máximo 2,5x o tempo). Até 2026-12-13 valia
	 * só para o cansaço. Ver WorkPace.
	 */
	public static final ModConfigSpec.DoubleValue BALANCE_MIN_PERFORMANCE;

	/**
	 * balance.inactivity_hours (Fase 5, etapa 5): horas de JNPC funcionando (servidor ligado, sem o
	 * jogador entrar) depois das quais o JNPC vai embora de vez. 0 = nunca. Ver WorkPace.
	 */
	public static final ModConfigSpec.DoubleValue BALANCE_INACTIVITY_HOURS;

	/**
	 * balance.max_jnpcs (Fase 5, etapa 5): quantos JNPCs podem existir ao mesmo tempo (no mundo, longe
	 * ou viajando). Quem sai com o limite cheio entra na fila (JnpcSavedData). 0 = ninguém vira JNPC.
	 */
	public static final ModConfigSpec.IntValue BALANCE_MAX_JNPCS;

	// ---------------------------------------------------------------------------------------------
	// Fase 5, etapa 7: regras que eram constantes no código ("configuração completa")
	// ---------------------------------------------------------------------------------------------

	/** follow.keep_distance (Fase 5, etapa 7): Distância (blocos) em que o JNPC para de andar atrás do alvo do "seguir". */
	public static final ModConfigSpec.DoubleValue FOLLOW_KEEP_DISTANCE;
	/** follow.sprint_distance (Fase 5, etapa 7): Com o alvo mais longe que isto (blocos), o JNPC corre para alcançá-lo. */
	public static final ModConfigSpec.DoubleValue FOLLOW_SPRINT_DISTANCE;
	/** follow.aggressive_range (2026-12-29): no "seguir" agressivo, até que distância do jogador seguido (blocos) o JNPC ataca por iniciativa. */
	public static final ModConfigSpec.DoubleValue FOLLOW_AGGRESSIVE_RANGE;
	/** follow.companion_by_team (regra de companheiros do "seguir", 2026-12-29): Agredido enquanto segue alguém, o JNPC trata como companheiro quem está no mesmo time (do jogo ou do FTB Teams) do jogador seguido ou do dono do JNPC. */
	public static final ModConfigSpec.BooleanValue FOLLOW_COMPANION_BY_TEAM;
	/** follow.companion_by_time (regra de companheiros do "seguir", 2026-12-29): Também trata como companheiro quem já passou tempo suficiente perto do jogador seguido (companion_minutes). */
	public static final ModConfigSpec.BooleanValue FOLLOW_COMPANION_BY_TIME;
	/** follow.companion_minutes (regra de companheiros do "seguir", 2026-12-29): Minutos somados que dois jogadores precisam passar perto um do outro para virarem companheiros. O tempo conta sempre, mesmo sem JNPC no mundo. */
	public static final ModConfigSpec.DoubleValue FOLLOW_COMPANION_MINUTES;
	/** follow.companion_range (regra de companheiros do "seguir", 2026-12-29): Distância (blocos) que conta como "perto" para companion_minutes. */
	public static final ModConfigSpec.DoubleValue FOLLOW_COMPANION_RANGE;
	/** follow.companion_expire_days (regra de companheiros do "seguir", 2026-12-29): Dias (do calendário) sem os dois se encontrarem até o tempo somado se perder. */
	public static final ModConfigSpec.IntValue FOLLOW_COMPANION_EXPIRE_DAYS;
	/** follow.companion_forgive_hits (regra de companheiros do "seguir", 2026-12-29): Quantos golpes de um companheiro o JNPC perdoa dentro de companion_forgive_seconds. No golpe seguinte, o laço pelo tempo se quebra e o JNPC fica atrás do jogador seguido, sem revidar. */
	public static final ModConfigSpec.IntValue FOLLOW_COMPANION_FORGIVE_HITS;
	/** follow.companion_forgive_seconds (regra de companheiros do "seguir", 2026-12-29): Janela (segundos) em que os golpes de um companheiro são somados. */
	public static final ModConfigSpec.DoubleValue FOLLOW_COMPANION_FORGIVE_SECONDS;
	/** follow.stranger_warn_seconds (regra de companheiros do "seguir", 2026-12-29): O primeiro golpe de um estranho só rende um aviso. Outro golpe dentro deste tempo (segundos) conta como ataque: o JNPC luta ou foge (combat.player_min_win_chance). 0 = o estranho nunca passa do aviso. */
	public static final ModConfigSpec.DoubleValue FOLLOW_STRANGER_WARN_SECONDS;
	/** follow.step_back_seconds (regra de companheiros do "seguir", 2026-12-29): Por quanto tempo (segundos) o JNPC fica atrás do jogador seguido depois de um golpe de estranho ou do limite de um companheiro. */
	public static final ModConfigSpec.DoubleValue FOLLOW_STEP_BACK_SECONDS;
	/** follow.critical_hearts (regra de companheiros do "seguir", 2026-12-29): Seguindo alguém e com esta quantidade de corações ou menos, o JNPC se afasta de qualquer jogador que bata nele, até de quem segue, sem revidar. 0 = desliga. */
	public static final ModConfigSpec.DoubleValue FOLLOW_CRITICAL_HEARTS;
	/** potions.throw_max_distance (Fase 5, etapa 7): Distância máxima (blocos) para o JNPC jogar uma poção no alvo. */
	public static final ModConfigSpec.DoubleValue POTIONS_THROW_MAX_DISTANCE;
	/** potions.low_air_fraction (Fase 5, etapa 7): Fração do ar abaixo da qual o alvo debaixo d'água recebe respiração aquática (0.5 = metade das bolhas). */
	public static final ModConfigSpec.DoubleValue POTIONS_LOW_AIR_FRACTION;
	/** patrol.min_radius (Fase 5, etapa 7): Menor raio (blocos) aceito numa linha "patrulhar" do livro. */
	public static final ModConfigSpec.IntValue PATROL_MIN_RADIUS;
	/** patrol.pause_min_seconds (Fase 5, etapa 7): Pausa mínima (segundos) entre dois pontos da patrulha (e da espera da caça). */
	public static final ModConfigSpec.DoubleValue PATROL_PAUSE_MIN_SECONDS;
	/** patrol.pause_max_seconds (Fase 5, etapa 7): Pausa máxima (segundos) entre dois pontos da patrulha. Se for menor que a mínima, vale a mínima. */
	public static final ModConfigSpec.DoubleValue PATROL_PAUSE_MAX_SECONDS;
	/** patrol.harvest_scan_seconds (Fase 5, etapa 7): A cada quantos segundos a patrulha procura de novo plantações maduras e árvores. */
	public static final ModConfigSpec.DoubleValue PATROL_HARVEST_SCAN_SECONDS;
	/** patrol.harvest_retry_minutes (Fase 5, etapa 7): Uma planta ou árvore que deu errado (recusada, inalcançável) só é tentada de novo depois disto (minutos). */
	public static final ModConfigSpec.DoubleValue PATROL_HARVEST_RETRY_MINUTES;

	/** Patrulha pacífica: distância (blocos) em que um monstro que vê o JNPC o faz fugir. Ver RaiderAvoidance. */
	public static final ModConfigSpec.DoubleValue PATROL_PACIFIC_FLEE_DISTANCE;
	/** raids.flee_step (Fase 5, etapa 7): Quantos blocos o JNPC tenta se afastar a cada passo da fuga dos pillagers. */
	public static final ModConfigSpec.DoubleValue RAIDS_FLEE_STEP;
	/** raids.cornered_distance (Fase 5, etapa 7): Pillager a menos que isto (blocos), durante a fuga, conta para o JNPC estar encurralado. */
	public static final ModConfigSpec.DoubleValue RAIDS_CORNERED_DISTANCE;
	/** raids.cornered_after_seconds (Fase 5, etapa 7): Segundos seguidos com um pillager perto, fugindo, para o JNPC se considerar encurralado e se defender. */
	public static final ModConfigSpec.DoubleValue RAIDS_CORNERED_AFTER_SECONDS;
	/** raids.cornered_seconds (Fase 5, etapa 7): Por quantos segundos o JNPC encurralado luta antes de tentar fugir de novo. */
	public static final ModConfigSpec.DoubleValue RAIDS_CORNERED_SECONDS;
	/** raids.after_flee_wait_seconds (Fase 5, PRIORIDADES item 6, 2026-12-08): Depois de uma fuga, o JNPC espera parado, observando, este tempo antes de voltar à tarefa. */
	public static final ModConfigSpec.DoubleValue RAIDS_AFTER_FLEE_WAIT_SECONDS;
	/** raids.after_flee_max_wait_seconds (Fase 5, PRIORIDADES item 6, 2026-12-08): Teto da espera depois de uma fuga, mesmo com o perigo ainda à vista. */
	public static final ModConfigSpec.DoubleValue RAIDS_AFTER_FLEE_MAX_WAIT_SECONDS;
	/** raids.edge_drop_blocks (Fase 5, PRIORIDADES item 7, 2026-12-08): Beira alta = queda de pelo menos tantos blocos ao lado do JNPC; fugindo numa beira assim, ele se considera encurralado. */
	public static final ModConfigSpec.IntValue RAIDS_EDGE_DROP_BLOCKS;
	/** raids.edge_threat_distance: a que distância (blocos) o perigo precisa estar para a beira contar. */
	public static final ModConfigSpec.DoubleValue RAIDS_EDGE_THREAT_DISTANCE;
	/** raids.edge_jump_min_hearts (2026-12-29): vida mínima (corações) que precisa sobrar para o JNPC pular de uma beira alta. */
	public static final ModConfigSpec.DoubleValue RAIDS_EDGE_JUMP_MIN_HEARTS;
	/** raids.sprint_jump_health (2026-12-29): com esta vida ou menos (% da máxima), o JNPC foge correndo e pulando. */
	public static final ModConfigSpec.IntValue RAIDS_SPRINT_JUMP_HEALTH;
	/** raids.cornered_detour_seconds (2026-12-29): por quanto tempo tentar outras direções antes de se considerar encurralado. */
	public static final ModConfigSpec.DoubleValue RAIDS_CORNERED_DETOUR_SECONDS;
	/** combat.self_defense_range (Fase 5, etapa 7): Autodefesa: o JNPC revida um mob que o atacou só até esta distância (blocos). */
	public static final ModConfigSpec.DoubleValue COMBAT_SELF_DEFENSE_RANGE;
	/** combat.give_up_seconds (Fase 5, etapa 7): O JNPC desiste de um inimigo depois de tantos segundos sem conseguir acertá-lo (inalcançável, fugindo). */
	public static final ModConfigSpec.DoubleValue COMBAT_GIVE_UP_SECONDS;
	/** combat.creeper_safe_distance (Fase 5, etapa 7): Distância (blocos) que o JNPC mantém de um creeper; mais 2 blocos se ele estiver para explodir. */
	public static final ModConfigSpec.DoubleValue COMBAT_CREEPER_SAFE_DISTANCE;
	/** combat.ranged_min_distance (Fase 5, etapa 7): Com arco ou besta e munição, o JNPC só atira com o inimigo a mais que isto (blocos); mais perto, usa a espada. */
	public static final ModConfigSpec.DoubleValue COMBAT_RANGED_MIN_DISTANCE;
	/** combat.ranged_max_distance (Fase 5, etapa 7): Distância máxima (blocos) de um tiro de arco ou besta. */
	public static final ModConfigSpec.DoubleValue COMBAT_RANGED_MAX_DISTANCE;
	/** combat.shield_raise_distance (Fase 5, etapa 7): Com escudo, o JNPC o levanta quando o inimigo chega a menos que isto (blocos). */
	public static final ModConfigSpec.DoubleValue COMBAT_SHIELD_RAISE_DISTANCE;
	/** combat.melee_extra_delay_seconds (Fase 5, pedido do usuário em 2026-12-08): Espera a mais (segundos) depois que a barra de ataque do JNPC enche, antes do golpe corpo a corpo. Vale ao vivo e na conta longe. */
	public static final ModConfigSpec.DoubleValue COMBAT_MELEE_EXTRA_DELAY_SECONDS;
	/** combat.ranged_shot_cooldown_seconds (Fase 5, pedido do usuário em 2026-12-08): Espera (segundos) depois de cada flecha antes de começar a puxar o arco ou carregar a besta de novo. Vale ao vivo e na conta longe. */
	public static final ModConfigSpec.DoubleValue COMBAT_RANGED_SHOT_COOLDOWN_SECONDS;
	/** combat.fireball_deflect_chance (Fase 5, pedido do usuário em 2026-12-08): Chance (0 a 1) de o JNPC rebater de volta, com um golpe, cada bola de fogo de ghast que chega perto. */
	public static final ModConfigSpec.DoubleValue COMBAT_FIREBALL_DEFLECT_CHANCE;
	/** combat.enderman_leg_aim_chance (Fase 5, pedido do usuário em 2026-12-08): Lutando contra um homem do Fim, chance (0 a 1) de cada golpe ser mirado nas pernas dele em vez da cabeça. */
	public static final ModConfigSpec.DoubleValue COMBAT_ENDERMAN_LEG_AIM_CHANCE;
	/** combat.long_shot_max_distance (Fase 5, pedido do usuário em 2026-12-08): Já lutando e sem conseguir alcançar o inimigo (passou do limite da perseguição), o JNPC para e atira em parábola até esta distância (blocos); mais longe, desiste de vez. */
	public static final ModConfigSpec.DoubleValue COMBAT_LONG_SHOT_MAX_DISTANCE;
	/** combat.player_min_win_chance (Fase 5, pedido do usuário em 2026-12-08): Atacado por um jogador, o JNPC luta se a chance de vencer for ao menos esta (0 a 1); abaixo, foge. */
	public static final ModConfigSpec.DoubleValue COMBAT_PLAYER_MIN_WIN_CHANCE;
	/** combat.player_flee_seconds (Fase 5, pedido do usuário em 2026-12-08): Depois do último golpe de um jogador do qual fugiu, o JNPC continua fugindo dele por este tempo (segundos). */
	public static final ModConfigSpec.DoubleValue COMBAT_PLAYER_FLEE_SECONDS;
	/** combat.aggressive_attack_players (2026-12-29): no modo agressivo, atacar jogadores sem time nem laço. */
	public static final ModConfigSpec.BooleanValue COMBAT_AGGRESSIVE_ATTACK_PLAYERS;
	/** combat.aggressive_surprise_chance (2026-12-29): chance de atacar um jogador desconhecido sem avisar. */
	public static final ModConfigSpec.DoubleValue COMBAT_AGGRESSIVE_SURPRISE_CHANCE;
	/** combat.aggressive_warn_min_seconds (2026-12-29): menor tempo entre o aviso e o ataque. */
	public static final ModConfigSpec.DoubleValue COMBAT_AGGRESSIVE_WARN_MIN_SECONDS;
	/** combat.aggressive_warn_max_seconds (2026-12-29): maior tempo entre o aviso e o ataque. */
	public static final ModConfigSpec.DoubleValue COMBAT_AGGRESSIVE_WARN_MAX_SECONDS;
	/** combat.rush_distance (Fase 5, pedido do usuário em 2026-12-08): Mobs da tag jnpc_rush_targets que miram o JNPC até esta distância (blocos) são atacados de perto, correndo. */
	public static final ModConfigSpec.DoubleValue COMBAT_RUSH_DISTANCE;
	/** combat.long_sight_distance (Fase 5, pedido do usuário em 2026-12-08): Mobs da tag jnpc_long_sight_targets (ghast, blaze) são notados e atacados até esta distância (blocos). */
	public static final ModConfigSpec.DoubleValue COMBAT_LONG_SIGHT_DISTANCE;
	/** combat.enderman_min_win_chance (Fase 5, pedido do usuário em 2026-12-08): Com chance de vencer um homem do Fim abaixo disto (0 a 1), o JNPC evita provocá-lo: desvia o olhar para os pés dele. O mob ainda pode ficar bravo por outros motivos. */
	public static final ModConfigSpec.DoubleValue COMBAT_ENDERMAN_MIN_WIN_CHANCE;
	/** combat.invader_vertical_range (Fase 5, etapa 7): Patrulha ativa: até quantos blocos acima e abaixo da base o JNPC procura monstros invasores. */
	public static final ModConfigSpec.IntValue COMBAT_INVADER_VERTICAL_RANGE;
	/** hunt.max_escapes (Fase 5, etapa 7): Um animal que escapa tantas vezes é ignorado até a caça acabar. */
	public static final ModConfigSpec.IntValue HUNT_MAX_ESCAPES;
	/** hunt.escape_retry_seconds (Fase 5, etapa 7): Um animal que escapou (saiu do raio, ficou inalcançável) só é perseguido de novo depois disto (segundos). */
	public static final ModConfigSpec.DoubleValue HUNT_ESCAPE_RETRY_SECONDS;
	/** hunt.rejected_seconds (Fase 5, etapa 7): Um animal recusado pelas regras de caça (protegido, no cercado...) só é testado de novo depois disto (segundos). */
	public static final ModConfigSpec.DoubleValue HUNT_REJECTED_SECONDS;
	/** hunt.empty_scans_to_finish (Fase 5, etapa 7): Tarefa "caçar": quantas buscas seguidas (uma por segundo) sem nenhum animal do alvo para dar a tarefa por encerrada. */
	public static final ModConfigSpec.IntValue HUNT_EMPTY_SCANS_TO_FINISH;
	/** hunt.vertical_range (Fase 5, etapa 7): Até quantos blocos acima e abaixo da base o JNPC procura animais para caçar. */
	public static final ModConfigSpec.IntValue HUNT_VERTICAL_RANGE;
	/** hunt.far_min_interval_seconds (Fase 5, etapa 7): Longe: intervalo mínimo (segundos) entre duas caças, mesmo com patrol.hunt_interval = 0. */
	public static final ModConfigSpec.DoubleValue HUNT_FAR_MIN_INTERVAL_SECONDS;
	/** gather.min_radius (Fase 5, etapa 7): Menor raio (blocos) aceito numa linha "minerar", "coletar" ou "caçar" do livro. */
	public static final ModConfigSpec.IntValue GATHER_MIN_RADIUS;
	/** gather.max_pillars (Fase 5, etapa 7): Máximo de torres de blocos por tarefa (ou por árvore). 0 = o JNPC nunca monta torre. */
	public static final ModConfigSpec.IntValue GATHER_MAX_PILLARS;
	/** gather.max_spiral_attempts (Fase 5, etapa 7): Quantas vezes a escada caracol pode ser começada no mesmo tronco 2x2 (a primeira e as retomadas). 0 = nunca usa a escada. */
	public static final ModConfigSpec.IntValue GATHER_MAX_SPIRAL_ATTEMPTS;
	/** gather.spiral_min_height (Fase 5, etapa 7): Altura mínima (andares de tronco) de uma árvore 2x2 para o JNPC subir pela escada caracol. */
	public static final ModConfigSpec.IntValue GATHER_SPIRAL_MIN_HEIGHT;
	/** gather.spiral_branch_radius (Fase 5, etapa 7): De dentro do tronco 2x2, até quantos blocos para os lados o JNPC corta os galhos da mesma árvore. */
	public static final ModConfigSpec.IntValue GATHER_SPIRAL_BRANCH_RADIUS;
	/** gather.leaf_max_height (Fase 5, etapa 7): Replantio: até quantos blocos acima da base da árvore o JNPC procura folhas para ganhar mudas (mais a altura da torre). */
	public static final ModConfigSpec.IntValue GATHER_LEAF_MAX_HEIGHT;
	/** gather.leaf_spread (Fase 5, etapa 7): Replantio: até quantos blocos para os lados dos troncos o JNPC procura folhas. */
	public static final ModConfigSpec.IntValue GATHER_LEAF_SPREAD;
	/** gather.leaves_max_seconds (Fase 5, etapa 7): Replantio: tempo máximo (segundos) quebrando folhas de uma árvore. */
	public static final ModConfigSpec.DoubleValue GATHER_LEAVES_MAX_SECONDS;
	/** gather.max_pending_replants (Fase 5, etapa 7): Quantos replantios de árvore 2x2 podem ficar esperando mudas ao mesmo tempo (cada um prende até 4 mudas na bolsa). */
	public static final ModConfigSpec.IntValue GATHER_MAX_PENDING_REPLANTS;
	/** gather.deposit_timeout_seconds (Fase 5, etapa 7): Tempo máximo (segundos) para o JNPC chegar ao Baú de Expedição e guardar a bolsa; depois disso o depósito falha com aviso. */
	public static final ModConfigSpec.DoubleValue GATHER_DEPOSIT_TIMEOUT_SECONDS;
	/** gather.max_notices (Fase 5, etapa 7): Quantos avisos (baú cheio, recusado...) ficam guardados para o jogador ver ao entrar; acima disso o mais antigo sai. */
	public static final ModConfigSpec.IntValue GATHER_MAX_NOTICES;
	/** risk.danger_radius (Fase 5, etapa 7): Raio (blocos) em volta do JNPC olhado no cálculo do perigo quando a tarefa não tem área própria (ex.: seguir). */
	public static final ModConfigSpec.IntValue RISK_DANGER_RADIUS;
	/** risk.unknown_day_factor (Fase 5, etapa 7): Terras desconhecidas: o perigo de dia é esta fração do perigo à noite. */
	public static final ModConfigSpec.DoubleValue RISK_UNKNOWN_DAY_FACTOR;
	/** risk.unknown_easy_factor (Fase 5, etapa 7): Terras desconhecidas: multiplicador do perigo na dificuldade Fácil. */
	public static final ModConfigSpec.DoubleValue RISK_UNKNOWN_EASY_FACTOR;
	/** risk.unknown_hard_factor (Fase 5, etapa 7): Terras desconhecidas: multiplicador do perigo na dificuldade Difícil. */
	public static final ModConfigSpec.DoubleValue RISK_UNKNOWN_HARD_FACTOR;

	// ---------------------------------------------------------------------------------------------
	// radar: arquivo de dados para a página do radar (tools/radar/radar.html), fora do jogo
	// ---------------------------------------------------------------------------------------------

	/** expedition.work_minutes: minutos de trabalho no lugar da expedição (sem contar a viagem). */
	public static final ModConfigSpec.DoubleValue EXPEDITION_WORK_MINUTES;
	/** expedition.scan_radius: raio (blocos) olhado em volta do lugar na hora em que ele é desbloqueado. */
	public static final ModConfigSpec.IntValue EXPEDITION_SCAN_RADIUS;
	/** expedition.unknown_distance: terras desconhecidas sem nenhum lugar no catálogo do mundo: distância (blocos) da base até um ponto sorteado. */
	public static final ModConfigSpec.IntValue EXPEDITION_UNKNOWN_DISTANCE;
	/** expedition.places_per_region: quantos lugares diferentes do mesmo bioma ou estrutura são guardados. */
	public static final ModConfigSpec.IntValue EXPEDITION_PLACES_PER_REGION;
	/** expedition.min_place_distance: distância mínima (blocos) entre dois lugares guardados da mesma região. */
	public static final ModConfigSpec.IntValue EXPEDITION_MIN_PLACE_DISTANCE;
	/** expedition.max_places: limite total de lugares guardados por jogador. */
	public static final ModConfigSpec.IntValue EXPEDITION_MAX_PLACES;
	/** expedition.place_difficulty: multiplicador de dificuldade por bioma ou estrutura ("id=valor" ou "#tag=valor"). */
	public static final ModConfigSpec.ConfigValue<List<? extends String>> EXPEDITION_PLACE_DIFFICULTY;
	/** expedition.danger_reward_bonus: quanto o perigo calculado do lugar aumenta a recompensa. */
	public static final ModConfigSpec.DoubleValue EXPEDITION_DANGER_REWARD_BONUS;
	/** expedition.loot_cooldown_hours: horas (com o servidor ligado) até os baús da mesma estrutura renderem de novo. */
	public static final ModConfigSpec.DoubleValue EXPEDITION_LOOT_COOLDOWN_HOURS;
	/** expedition.check_seconds: de quantos em quantos segundos o lugar do jogador real é conferido. */
	public static final ModConfigSpec.DoubleValue EXPEDITION_CHECK_SECONDS;
	/** expedition.photo_refresh_minutes: intervalo mínimo entre duas contagens dos blocos suspeitos de uma estrutura conhecida (evento 7). */
	public static final ModConfigSpec.DoubleValue EXPEDITION_PHOTO_REFRESH_MINUTES;
	/** expedition.catalog_max_places: limite de lugares no catálogo do mundo (terras desconhecidas). */
	public static final ModConfigSpec.IntValue EXPEDITION_CATALOG_MAX_PLACES;
	/** expedition.unknown_difficulty_multiplier: quanto as terras desconhecidas multiplicam a dificuldade do lugar sorteado. */
	public static final ModConfigSpec.DoubleValue EXPEDITION_UNKNOWN_DIFFICULTY;
	/** expedition.unknown_reward_multiplier: quanto as terras desconhecidas multiplicam a recompensa do lugar sorteado. */
	public static final ModConfigSpec.DoubleValue EXPEDITION_UNKNOWN_REWARD;

	// ---------------------------------------------------------------------------------------------
	// events: eventos aleatórios (Fase 6). Regras comuns e Pedido de Socorro (evento 1, "sos").
	// Valores decididos pelo usuário em 2026-12-09 (PROXIMOS_PASSOS.md, Fase 6, evento 1).
	// ---------------------------------------------------------------------------------------------

	/** events.max_per_session: teto de eventos (todos os tipos) numa sessão do JNPC, além do cooldown de cada um. */
	public static final ModConfigSpec.IntValue EVENTS_MAX_PER_SESSION;
	/** events.journal_sessions: quantas sessões o Diário de Expedição guarda e conta (evento 2). */
	public static final ModConfigSpec.IntValue EVENTS_JOURNAL_SESSIONS;
	/** events.journal_min_minutes: sessão mais curta que isto (minutos de servidor ligado) não gera Diário novo. */
	public static final ModConfigSpec.DoubleValue EVENTS_JOURNAL_MIN_MINUTES;
	/** events.treasure_map_enabled: liga ou desliga o complemento do Mapa do tesouro (evento 3). */
	public static final ModConfigSpec.BooleanValue EVENTS_TREASURE_MAP_ENABLED;
	/** events.treasure_map_chance: chance do complemento por expedição a um naufrágio ou ruína (evento 3). */
	public static final ModConfigSpec.DoubleValue EVENTS_TREASURE_MAP_CHANCE;
	/** events.treasure_map_cooldown_hours: horas de servidor ligado entre dois mapas do complemento do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_TREASURE_MAP_COOLDOWN_HOURS;
	/** events.camp_enabled: liga ou desliga o Acampamento (evento 4). */
	public static final ModConfigSpec.BooleanValue EVENTS_CAMP_ENABLED;
	/** events.camp_chance: chance de acampar em cada noite de trabalho da expedição longe (evento 4). */
	public static final ModConfigSpec.DoubleValue EVENTS_CAMP_CHANCE;
	/** events.camp_cooldown_hours: horas de servidor ligado entre dois acampamentos do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_CAMP_COOLDOWN_HOURS;
	/** events.camp_fight_multiplier: multiplica a frequência das lutas longe durante o acampamento. */
	public static final ModConfigSpec.DoubleValue EVENTS_CAMP_FIGHT_MULTIPLIER;
	/** events.camp_heal_cost_factor: fração do cansaço do jogo que cada ponto de vida custa no acampamento. */
	public static final ModConfigSpec.DoubleValue EVENTS_CAMP_HEAL_COST_FACTOR;
	/** events.camp_heal_interval_ticks: de quantos em quantos ticks volta 1 ponto de vida no acampamento. */
	public static final ModConfigSpec.IntValue EVENTS_CAMP_HEAL_INTERVAL_TICKS;
	/** events.mishap_storm_enabled: liga ou desliga a tempestade dos Contratempos (evento 5). */
	public static final ModConfigSpec.BooleanValue EVENTS_MISHAP_STORM_ENABLED;
	/** events.mishap_storm_chance: chance de cada trovoada real pegar um JNPC trabalhando no lugar da expedição. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_STORM_CHANCE;
	/** events.mishap_storm_max_minutes: teto da duração da tempestade do JNPC (minutos de servidor ligado). */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_STORM_MAX_MINUTES;
	/** events.mishap_storm_cooldown_hours: horas de servidor ligado entre duas tempestades do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_STORM_COOLDOWN_HOURS;
	/** events.mishap_storm_fight_multiplier: multiplica a frequência das lutas longe durante a tempestade. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_STORM_FIGHT_MULTIPLIER;
	/** events.mishap_lost_enabled: liga ou desliga o "se perder" dos Contratempos (evento 5). */
	public static final ModConfigSpec.BooleanValue EVENTS_MISHAP_LOST_ENABLED;
	/** events.mishap_lost_chance: chance de se perder em cada viagem (expedição e volta para casa). */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_CHANCE;
	/** events.mishap_lost_unknown_multiplier: multiplica a chance de se perder nas terras desconhecidas. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_UNKNOWN_MULTIPLIER;
	/** events.mishap_lost_extra_min: menor fração a mais na duração da viagem de quem se perde. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_EXTRA_MIN;
	/** events.mishap_lost_extra_max: maior fração a mais na duração da viagem de quem se perde. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_EXTRA_MAX;
	/** events.mishap_lost_min_minutes: piso do tempo a mais de quem se perde, em minutos. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_MIN_MINUTES;
	/** events.mishap_lost_max_minutes: teto do tempo a mais de quem se perde, em minutos. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_MAX_MINUTES;
	/** events.mishap_lost_cooldown_hours: horas de servidor ligado entre duas vezes que o mesmo JNPC se perde. */
	public static final ModConfigSpec.DoubleValue EVENTS_MISHAP_LOST_COOLDOWN_HOURS;
	/** events.exploration_find_enabled: liga ou desliga o Achado de exploração (evento 6). */
	public static final ModConfigSpec.BooleanValue EVENTS_EXPLORATION_FIND_ENABLED;
	/** events.exploration_find_chance: chance do Achado de exploração por hora de trabalho longe (evento 6). */
	public static final ModConfigSpec.DoubleValue EVENTS_EXPLORATION_FIND_CHANCE;
	/** events.exploration_find_cooldown_hours: horas de servidor ligado entre dois achados do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_EXPLORATION_FIND_COOLDOWN_HOURS;
	/** events.exploration_find_radius: distância máxima, em blocos, entre o trabalho longe e a estrutura do achado. */
	public static final ModConfigSpec.IntValue EVENTS_EXPLORATION_FIND_RADIUS;
	/** events.excavation_enabled: liga ou desliga a Escavação (evento 7). */
	public static final ModConfigSpec.BooleanValue EVENTS_EXCAVATION_ENABLED;
	/** events.excavation_chance: chance da Escavação por hora de trabalho longe (evento 7). */
	public static final ModConfigSpec.DoubleValue EVENTS_EXCAVATION_CHANCE;
	/** events.excavation_cooldown_hours: horas de servidor ligado entre duas escavações do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_EXCAVATION_COOLDOWN_HOURS;
	/** events.excavation_radius: distância máxima, em blocos, entre o trabalho longe e a estrutura escavada. */
	public static final ModConfigSpec.IntValue EVENTS_EXCAVATION_RADIUS;
	/** events.excavation_max_blocks: máximo de blocos suspeitos escavados numa escavação. */
	public static final ModConfigSpec.IntValue EVENTS_EXCAVATION_MAX_BLOCKS;
	/** events.golem_help_enabled: liga ou desliga a Ajuda do golem (evento 8). */
	public static final ModConfigSpec.BooleanValue EVENTS_GOLEM_HELP_ENABLED;
	/** events.golem_help_chance: chance de um golem de ferro ajudar em cada luta longe perto de uma vila (evento 8). */
	public static final ModConfigSpec.DoubleValue EVENTS_GOLEM_HELP_CHANCE;
	/** events.golem_help_cooldown_hours: horas de servidor ligado entre duas ajudas do golem ao mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_GOLEM_HELP_COOLDOWN_HOURS;
	/** events.golem_help_radius: distância máxima, em blocos, entre o trabalho longe e a vila conhecida. */
	public static final ModConfigSpec.IntValue EVENTS_GOLEM_HELP_RADIUS;
	/** events.golem_help_damage_multiplier: multiplica o dano que o JNPC toma na luta em que o golem ajuda. */
	public static final ModConfigSpec.DoubleValue EVENTS_GOLEM_HELP_DAMAGE_MULTIPLIER;
	/** events.triumphant_return_enabled: liga ou desliga o Retorno triunfal (evento 9). */
	public static final ModConfigSpec.BooleanValue EVENTS_TRIUMPHANT_RETURN_ENABLED;
	/** events.triumphant_return_chance: chance do Retorno triunfal em cada chegada à base que cumpre as condições. */
	public static final ModConfigSpec.DoubleValue EVENTS_TRIUMPHANT_RETURN_CHANCE;
	/** events.triumphant_return_cooldown_hours: horas de servidor ligado entre dois Retornos triunfais do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_TRIUMPHANT_RETURN_COOLDOWN_HOURS;
	/** events.triumphant_return_min_items: itens mínimos trazidos por uma expedição para ela ser "boa". */
	public static final ModConfigSpec.IntValue EVENTS_TRIUMPHANT_RETURN_MIN_ITEMS;
	/** events.triumphant_return_min_stacks: pilhas cheias mínimas de um mesmo item na bolsa, na volta de um trabalho longe. */
	public static final ModConfigSpec.IntValue EVENTS_TRIUMPHANT_RETURN_MIN_STACKS;
	/** events.triumphant_return_max_rockets: máximo de foguetes do JNPC soltos na comemoração. */
	public static final ModConfigSpec.IntValue EVENTS_TRIUMPHANT_RETURN_MAX_ROCKETS;
	/** events.triumphant_return_pause_seconds: quanto dura a comemoração (segundos). */
	public static final ModConfigSpec.DoubleValue EVENTS_TRIUMPHANT_RETURN_PAUSE_SECONDS;
	/** events.triumphant_return_witness_distance: distância máxima (blocos) de um jogador real para a comemoração acontecer. */
	public static final ModConfigSpec.IntValue EVENTS_TRIUMPHANT_RETURN_WITNESS_DISTANCE;
	/** events.triumphant_return_villager_radius: raio (blocos) dos aldeões que comemoram junto. */
	public static final ModConfigSpec.IntValue EVENTS_TRIUMPHANT_RETURN_VILLAGER_RADIUS;
	/** events.greeting_enabled: liga ou desliga a Saudação (evento 10). */
	public static final ModConfigSpec.BooleanValue EVENTS_GREETING_ENABLED;
	/** events.greeting_chance: chance de o JNPC cumprimentar um jogador que chega perto. */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_CHANCE;
	/** events.greeting_distance: raio (blocos) em que o jogador que chega é notado. */
	public static final ModConfigSpec.IntValue EVENTS_GREETING_DISTANCE;
	/** events.greeting_player_cooldown_minutes: minutos entre duas saudações do mesmo JNPC ao mesmo jogador. */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_PLAYER_COOLDOWN_MINUTES;
	/** events.greeting_any_jnpc_cooldown_minutes: minutos entre saudações de qualquer JNPC ao mesmo jogador. */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_ANY_JNPC_COOLDOWN_MINUTES;
	/** events.greeting_max_per_session: máximo de saudações começadas pelo JNPC numa sessão. */
	public static final ModConfigSpec.IntValue EVENTS_GREETING_MAX_PER_SESSION;
	/** events.greeting_pause_seconds: quanto dura a saudação (segundos). */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_PAUSE_SECONDS;
	/** events.greeting_min_crouches: menor número de agachos da saudação. */
	public static final ModConfigSpec.IntValue EVENTS_GREETING_MIN_CROUCHES;
	/** events.greeting_max_crouches: maior número de agachos da saudação. */
	public static final ModConfigSpec.IntValue EVENTS_GREETING_MAX_CROUCHES;
	/** events.greeting_hear_distance: distância (blocos) dos jogadores que recebem a fala. */
	public static final ModConfigSpec.IntValue EVENTS_GREETING_HEAR_DISTANCE;
	/** events.greeting_stare_seconds: quanto dura a encarada no jogador agachado (segundos). */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_STARE_SECONDS;
	/** events.greeting_stare_cooldown_minutes: minutos entre duas encaradas no mesmo jogador. */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_STARE_COOLDOWN_MINUTES;
	/** events.greeting_reply_crouches: agachos rápidos do jogador que contam como cumprimento. */
	public static final ModConfigSpec.IntValue EVENTS_GREETING_REPLY_CROUCHES;
	/** events.greeting_reply_window_seconds: tempo (segundos) para o jogador fazer esses agachos. */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_REPLY_WINDOW_SECONDS;
	/** events.greeting_reply_wait_seconds: por quanto tempo (segundos) o JNPC ocupado guarda o cumprimento. */
	public static final ModConfigSpec.DoubleValue EVENTS_GREETING_REPLY_WAIT_SECONDS;
	/** events.sos_enabled: liga ou desliga o Pedido de Socorro. */
	public static final ModConfigSpec.BooleanValue EVENTS_SOS_ENABLED;
	/** events.sos_meet_chance: situação A, chance de emboscada quando um jogador real encontra o JNPC longe. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_MEET_CHANCE;
	/** events.sos_check_minutes: situação B, de quantos em quantos minutos longe o sorteio é feito. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_CHECK_MINUTES;
	/** events.sos_far_chance: situação B, chance em cada sorteio. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_FAR_CHANCE;
	/** events.sos_min_distance: situação B, menor distância (blocos) do pedido ao jogador escolhido. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MIN_DISTANCE;
	/** events.sos_max_distance: situação B, maior distância (blocos) do pedido ao jogador escolhido. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MAX_DISTANCE;
	/** events.sos_reveal_distance: a que distância (blocos) de um jogador o JNPC e os monstros aparecem. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_REVEAL_DISTANCE;
	/** events.sos_expire_minutes: em quantos minutos o pedido expira se ninguém chegar. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_EXPIRE_MINUTES;
	/** events.sos_mobs_easy_min: menor número de monstros da emboscada no fácil. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MOBS_EASY_MIN;
	/** events.sos_mobs_easy_max: maior número de monstros da emboscada no fácil. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MOBS_EASY_MAX;
	/** events.sos_mobs_normal_min: menor número de monstros no normal. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MOBS_NORMAL_MIN;
	/** events.sos_mobs_normal_max: maior número de monstros no normal. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MOBS_NORMAL_MAX;
	/** events.sos_mobs_hard_min: menor número de monstros no difícil. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MOBS_HARD_MIN;
	/** events.sos_mobs_hard_max: maior número de monstros no difícil. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_MOBS_HARD_MAX;
	/** events.sos_bonus_easy: teto do bônus (menos dano nas lutas longe) no fácil. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_BONUS_EASY;
	/** events.sos_bonus_normal: teto do bônus no normal. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_BONUS_NORMAL;
	/** events.sos_bonus_hard: teto do bônus no difícil. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_BONUS_HARD;
	/** events.sos_cooldown_min_hours: menor intervalo (horas de servidor ligado) entre pedidos do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_COOLDOWN_MIN_HOURS;
	/** events.sos_cooldown_max_hours: maior intervalo entre pedidos do mesmo JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_COOLDOWN_MAX_HOURS;
	/** events.sos_helper_cooldown_minutes: minutos (servidor ligado) até um ajudante poder ganhar outra recompensa. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_HELPER_COOLDOWN_MINUTES;
	/** events.sos_alert_burst: quantos avisos (chifre ou fogos) em cada rajada. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_ALERT_BURST;
	/** events.sos_alert_interval_seconds: segundos entre dois avisos da mesma rajada. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_ALERT_INTERVAL_SECONDS;
	/** events.sos_alert_pause_seconds: segundos de pausa entre uma rajada e a próxima. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_ALERT_PAUSE_SECONDS;
	/** events.sos_whisper_seconds: segundos entre dois sussurros com a direção do pedido. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_WHISPER_SECONDS;
	/** events.sos_reward_levels: níveis de XP que cada ajudante ganha, além da loot table. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_REWARD_LEVELS;
	/** events.sos_success_kill_fraction: jogador do JNPC entrando no meio: fração de monstros mortos que conta como sucesso. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_SUCCESS_KILL_FRACTION;
	/** events.sos_day_chance_multiplier: de dia, as chances das situações A e B são multiplicadas por isto. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_DAY_CHANCE_MULTIPLIER;
	/** events.sos_celebrate_seconds: quanto dura a comemoração depois de um Pedido de Socorro vencido; 0 = sem ela. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_CELEBRATE_SECONDS;
	/** events.sos_celebrate_wait_seconds: quanto o JNPC espera parado depois da comemoração, antes de seguir. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_CELEBRATE_WAIT_SECONDS;
	/** events.sos_celebrate_min_rockets: mínimo de foguetes sorteados na comemoração do socorro. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_CELEBRATE_MIN_ROCKETS;
	/** events.sos_celebrate_max_rockets: máximo de foguetes sorteados na comemoração do socorro. */
	public static final ModConfigSpec.IntValue EVENTS_SOS_CELEBRATE_MAX_ROCKETS;
	/** events.rocket_interval_seconds: segundos entre dois foguetes nas comemorações do JNPC (eventos 1 e 9). */
	public static final ModConfigSpec.DoubleValue EVENTS_ROCKET_INTERVAL_SECONDS;
	/** events.sos_same_place_weight: situação B, peso de quem está num bioma ou estrutura igual ao do JNPC. */
	public static final ModConfigSpec.DoubleValue EVENTS_SOS_SAME_PLACE_WEIGHT;

	/** radar.enabled: grava ou não o arquivo do radar (RadarExport). Desligado por padrão (privacidade). */
	public static final ModConfigSpec.BooleanValue RADAR_ENABLED;
	/** radar.interval_seconds: de quantos em quantos segundos o arquivo é regravado. */
	public static final ModConfigSpec.DoubleValue RADAR_INTERVAL_SECONDS;
	/** radar.hide_coordinates: desloca todas as posições por um valor sorteado, escondendo onde ficam as bases. */
	public static final ModConfigSpec.BooleanValue RADAR_HIDE_COORDINATES;
	/** radar.show_names: mostra os nomes dos jogadores; desligado, viram "JNPC 1", "Jogador 1"... */
	public static final ModConfigSpec.BooleanValue RADAR_SHOW_NAMES;
	/** radar.include_players: põe também os jogadores reais no radar. */
	public static final ModConfigSpec.BooleanValue RADAR_INCLUDE_PLAYERS;
	/** radar.history: guarda também um histórico (uma linha por gravação) para o replay da página. */
	public static final ModConfigSpec.BooleanValue RADAR_HISTORY;

	/** A "especificação" completa: o NeoForge a usa para criar, ler e corrigir o arquivo. */
	public static final ModConfigSpec SPEC;

	// Bloco static: roda uma vez, quando a classe é usada pela primeira vez (no construtor do mod).
	// ORDEM IMPORTA: comment(...) vale para a PRÓXIMA chave definida; push/pop abrem e fecham uma seção.
	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

		builder.comment("Tarefa \"seguir\" (follow <jogador>): o JNPC acompanha, defende e apoia o alvo.").push("follow");
		FOLLOW_DEFEND_RANGE = register(builder
				.comment("Distância máxima (blocos) até o alvo para o JNPC defendê-lo. Mais longe, ele primeiro anda até o alvo.")
				.defineInRange("defend_range", 16, 2, 64));
		FOLLOW_CHASE_LIMIT = register(builder
				.comment("Perseguindo um mob, o JNPC desiste se ficar mais longe que isto (blocos) do alvo.")
				.defineInRange("chase_limit", 24, 4, 128));
		FOLLOW_RETREAT_HEALTH = register(builder
				.comment("Vida do JNPC (% da vida máxima) abaixo da qual ele para de atacar e recua para trás do alvo.")
				.defineInRange("retreat_health", 30, 0, 100));
		FOLLOW_ASSIST_ATTACK = register(builder
				.comment("true: o JNPC também ataca o mob que o jogador seguido está atacando.")
				.define("assist_attack", true));
		FOLLOW_START_DISTANCE = register(builder
				.comment("\"seguir\" só começa com o alvo a até esta distância (blocos), na mesma dimensão.")
				.defineInRange("start_distance", 48, 2, 256));
		FOLLOW_LOSE_DISTANCE = register(builder
				.comment("Seguindo, se o alvo ficar mais longe que isto (blocos), o JNPC desiste e volta para casa.")
				.defineInRange("lose_distance", 64, 2, 256));
		FOLLOW_PORTAL_TIMEOUT = register(builder
				.comment("Prazo (segundos) para o JNPC chegar ao portal por onde o alvo passou.")
				.defineInRange("portal_timeout", 10, 1, 300));
		FOLLOW_DIMENSIONS = register(builder
				.comment("Dimensões para onde o JNPC segue alguém pelo portal. Nas outras (End, dimensões de mods), ele avisa \"Não posso ir para lá.\"")
				.defineListAllowEmpty("dimensions", DEFAULT_FOLLOW_DIMENSIONS, () -> "minecraft:overworld",
						ImStillHereConfig::isIdentifier));
		FOLLOW_KEEP_DISTANCE = register(builder
				.comment("Distância (blocos) em que o JNPC para de andar atrás do alvo do \"seguir\".")
				.defineInRange("keep_distance", 3.0, 1.0, 16.0));
		FOLLOW_SPRINT_DISTANCE = register(builder
				.comment("Com o alvo mais longe que isto (blocos), o JNPC corre para alcançá-lo.")
				.defineInRange("sprint_distance", 8.0, 2.0, 32.0));
		FOLLOW_AGGRESSIVE_RANGE = register(builder
				.comment("No \"seguir\" agressivo, o JNPC ataca por iniciativa o que estiver à vista a até esta distância (blocos) do jogador seguido.")
				.defineInRange("aggressive_range", 12.0, 1.0, 64.0));
		// Golpes de jogadores durante o "seguir" (FollowTolerance). Valores iniciais, à espera do retorno dos
		// testes em multiplayer (decisão do usuário, 2026-12-29).
		FOLLOW_COMPANION_BY_TEAM = register(builder
				.comment("Agredido enquanto segue alguém, o JNPC trata como companheiro quem está no mesmo time (do jogo ou do FTB Teams) do jogador seguido ou do dono do JNPC.")
				.define("companion_by_team", true));
		FOLLOW_COMPANION_BY_TIME = register(builder
				.comment("Também trata como companheiro quem já passou tempo suficiente perto do jogador seguido (companion_minutes).")
				.define("companion_by_time", true));
		FOLLOW_COMPANION_MINUTES = register(builder
				.comment("Minutos somados que dois jogadores precisam passar perto um do outro para virarem companheiros. O tempo conta sempre, mesmo sem JNPC no mundo.")
				.defineInRange("companion_minutes", 10.0, 0.0, 1440.0));
		FOLLOW_COMPANION_RANGE = register(builder
				.comment("Distância (blocos) que conta como \"perto\" para companion_minutes.")
				.defineInRange("companion_range", 16.0, 1.0, 128.0));
		FOLLOW_COMPANION_EXPIRE_DAYS = register(builder
				.comment("Dias (do calendário) sem os dois se encontrarem até o tempo somado se perder.")
				.defineInRange("companion_expire_days", 7, 1, 365));
		FOLLOW_COMPANION_FORGIVE_HITS = register(builder
				.comment("Quantos golpes de um companheiro o JNPC perdoa dentro de companion_forgive_seconds. No golpe seguinte, o laço pelo tempo se quebra e o JNPC fica atrás do jogador seguido, sem revidar.")
				.defineInRange("companion_forgive_hits", 3, 0, 100));
		FOLLOW_COMPANION_FORGIVE_SECONDS = register(builder
				.comment("Janela (segundos) em que os golpes de um companheiro são somados.")
				.defineInRange("companion_forgive_seconds", 30.0, 1.0, 600.0));
		FOLLOW_STRANGER_WARN_SECONDS = register(builder
				.comment("O primeiro golpe de um estranho só rende um aviso. Outro golpe dentro deste tempo (segundos) conta como ataque: o JNPC luta ou foge (combat.player_min_win_chance). 0 = o estranho nunca passa do aviso.")
				.defineInRange("stranger_warn_seconds", 10.0, 0.0, 600.0));
		FOLLOW_STEP_BACK_SECONDS = register(builder
				.comment("Por quanto tempo (segundos) o JNPC fica atrás do jogador seguido depois de um golpe de estranho ou do limite de um companheiro.")
				.defineInRange("step_back_seconds", 5.0, 0.0, 120.0));
		FOLLOW_CRITICAL_HEARTS = register(builder
				.comment("Seguindo alguém e com esta quantidade de corações ou menos, o JNPC se afasta de qualquer jogador que bata nele, até de quem segue, sem revidar. 0 = desliga.")
				.defineInRange("critical_hearts", 3.0, 0.0, 20.0));
		builder.pop();

		builder.comment("Apoio com poções de arremesso durante o \"seguir\". Só poções com efeitos benéficos.").push("potions");
		POTIONS_HEAL_BELOW = register(builder
				.comment("Vida do alvo (% da vida máxima) abaixo da qual o JNPC joga cura instantânea ou regeneração.")
				.defineInRange("heal_below", 40, 0, 100));
		POTIONS_COOLDOWN = register(builder
				.comment("Tempo mínimo (segundos) entre dois arremessos de poção.")
				.defineInRange("cooldown", 3, 0, 600));
		POTIONS_THROW_MAX_DISTANCE = register(builder
				.comment("Distância máxima (blocos) para o JNPC jogar uma poção no alvo.")
				.defineInRange("throw_max_distance", 6.0, 2.0, 16.0));
		POTIONS_LOW_AIR_FRACTION = register(builder
				.comment("Fração do ar abaixo da qual o alvo debaixo d'água recebe respiração aquática (0.5 = metade das bolhas).")
				.defineInRange("low_air_fraction", 0.5, 0.05, 1.0));
		builder.pop();

		builder.comment("Tarefa \"patrulhar\" (patrol [raio] [peaceful|active]) e a volta para a base.").push("patrol");
		PATROL_DEFAULT_MODE = register(builder
				.comment("Modo da patrulha quando o livro não diz o modo. PEACEFUL: só se defende. ACTIVE: também ataca invasores. AGGRESSIVE: ataca tudo à vista, menos fazenda, times e amigos.")
				.defineEnum("default_mode", PatrolMode.ACTIVE));
		PATROL_MAX_RADIUS = register(builder
				.comment("Maior raio de patrulha aceito no livro (blocos). Um número maior é reduzido a este, com aviso.")
				.defineInRange("max_radius", 64, 2, 256));
		PATROL_DEFAULT_RADIUS = register(builder
				.comment("Raio (blocos) de \"patrulhar\" sem número no livro. Se passar de max_radius, vale max_radius.")
				.defineInRange("default_radius", 16, 2, 256));
		PATROL_HOME_WALK_DISTANCE = register(builder
				.comment("Base até esta distância (blocos): o JNPC vai a pé. Mais longe ou noutra dimensão: viagem para casa.")
				.defineInRange("home_walk_distance", 64, 8, 1024));
		PATROL_NEARBY_PLAYER_DISTANCE = register(builder
				.comment("Na viagem para casa, um jogador real a até esta distância (blocos) conta como \"por perto\": o JNPC espera ele sair para sumir.")
				.defineInRange("nearby_player_distance", 48, 0, 256));
		PATROL_VANISH_TIMEOUT = register(builder
				.comment("Se depois deste tempo (segundos) ainda houver alguém por perto, o JNPC some assim mesmo.")
				.defineInRange("vanish_timeout", 60, 0, 3600));
		PATROL_TRAVEL_SPEED = register(builder
				.comment("Velocidade da viagem para casa (blocos por segundo). 4.317 = jogador andando.")
				.defineInRange("travel_speed", 4.317, 0.1, 100.0));
		PATROL_FULL_BAG_PATROL_TIME = register(builder
				.comment("Bolsa cheia na patrulha sem conseguir guardar no Baú de Expedição (sem baú, baú cheio ou recusado): minutos só patrulhando, sem colher, antes de sair do servidor de vez.")
				.defineInRange("full_bag_patrol_time", 15.0, 0.0, 1440.0));
		PATROL_MIN_ADULTS = register(builder
				.comment("Caça: nunca deixar uma espécie com menos que estes adultos no raio pen_radius em volta do animal.")
				.defineInRange("min_adults", 2, 0, 64));
		PATROL_PEN_RADIUS = register(builder
				.comment("Caça: raio (blocos) do teste de cercado (sem caminho andando até esta distância = cercado, nunca caçado) e da contagem de adultos.")
				.defineInRange("pen_radius", 16, 4, 64));
		PATROL_HUNT_INTERVAL = register(builder
				.comment("Caça consciente: minutos entre um animal caçado e o próximo (vale na patrulha ativa e na tarefa \"caçar\"). 0 = sem intervalo.")
				.defineInRange("hunt_interval", 2.0, 0.0, 1440.0));
		PATROL_MIN_RADIUS = register(builder
				.comment("Menor raio (blocos) aceito numa linha \"patrulhar\" do livro.")
				.defineInRange("min_radius", 2, 1, 16));
		PATROL_PAUSE_MIN_SECONDS = register(builder
				.comment("Pausa mínima (segundos) entre dois pontos da patrulha (e da espera da caça).")
				.defineInRange("pause_min_seconds", 2.0, 0.0, 60.0));
		PATROL_PAUSE_MAX_SECONDS = register(builder
				.comment("Pausa máxima (segundos) entre dois pontos da patrulha. Se for menor que a mínima, vale a mínima.")
				.defineInRange("pause_max_seconds", 6.0, 0.0, 120.0));
		PATROL_HARVEST_SCAN_SECONDS = register(builder
				.comment("A cada quantos segundos a patrulha procura de novo plantações maduras e árvores.")
				.defineInRange("harvest_scan_seconds", 30.0, 1.0, 600.0));
		PATROL_HARVEST_RETRY_MINUTES = register(builder
				.comment("Uma planta ou árvore que deu errado (recusada, inalcançável) só é tentada de novo depois disto (minutos).")
				.defineInRange("harvest_retry_minutes", 5.0, 0.1, 60.0));
		PATROL_PACIFIC_FLEE_DISTANCE = register(builder
				.comment("Patrulha pacífica: um monstro hostil a esta distância (blocos) que vê o JNPC, ou qualquer monstro que o",
						"tenha como alvo, o faz fugir. Quem o atacar primeiro é enfrentado (o atirador, só com arco ou besta).")
				.defineInRange("pacific_flee_distance", 10.0, 2.0, 32.0));
		builder.pop();

		builder.comment("Pillagers e raids: o JNPC foge deles e só se defende se encurralado.").push("raids");
		RAIDS_FLEE_DISTANCE = register(builder
				.comment("Ao ver um pillager a até esta distância (blocos), o JNPC se afasta em direção à base ou ao alvo seguido.")
				.defineInRange("flee_distance", 24, 4, 128));
		RAIDS_CHASED_FLEE_DISTANCE = register(builder
				.comment("Se o mob do qual o JNPC foge está perseguindo o JNPC (tem o JNPC como alvo), a fuga continua até esta",
						"distância (blocos), mesmo sem vê-lo. Sem isso, o JNPC parava a fuga em flee_distance, voltava para a",
						"patrulha perto da base e caía de novo nas mãos do mob (visto com o ciclope do Ice and Fire).")
				.defineInRange("chased_flee_distance", 64, 4, 128));
		RAIDS_AVOID_TIME = register(builder
				.comment("Depois de fugir, o JNPC evita aquela área por este tempo (minutos).")
				.defineInRange("avoid_time", 5, 0, 120));
		RAIDS_FLEE_STEP = register(builder
				.comment("Quantos blocos o JNPC tenta se afastar a cada passo da fuga dos pillagers.")
				.defineInRange("flee_step", 16.0, 4.0, 64.0));
		RAIDS_CORNERED_DISTANCE = register(builder
				.comment("Pillager a menos que isto (blocos), durante a fuga, conta para o JNPC estar encurralado.")
				.defineInRange("cornered_distance", 6.0, 1.0, 16.0));
		RAIDS_CORNERED_AFTER_SECONDS = register(builder
				.comment("Segundos seguidos com um pillager perto, fugindo, para o JNPC se considerar encurralado e se defender.")
				.defineInRange("cornered_after_seconds", 2.0, 0.0, 30.0));
		RAIDS_EDGE_JUMP_MIN_HEARTS = register(builder
				.comment("Encurralado numa beira alta, sem outra saída e com poucas chances de vencer (abaixo de combat.player_min_win_chance), o JNPC pula se o dano da queda deixar pelo menos esta vida (em corações) e o chão embaixo for seguro. Um valor maior que a vida dele desliga o pulo.")
				.defineInRange("edge_jump_min_hearts", 1.5, 0.5, 1024.0));
		RAIDS_SPRINT_JUMP_HEALTH = register(builder
				.comment("Com esta vida ou menos (% da vida máxima), o JNPC foge e recua correndo e pulando, para ganhar velocidade; acima disso, só corre. Vale para qualquer perigo, jogadores inclusive. Dos mobs da tag jnpc_sprint_jump_from ele sempre foge pulando. 0 = só desses mobs.")
				.defineInRange("sprint_jump_health", 60, 0, 100));
		RAIDS_CORNERED_DETOUR_SECONDS = register(builder
				.comment("Passado o cornered_after_seconds com o perigo ainda perto, o JNPC tenta fugir em outras direções por mais estes segundos antes de se considerar encurralado. Sem nenhuma saída, ele não espera este tempo. 0 = não tenta.")
				.defineInRange("cornered_detour_seconds", 4.0, 0.0, 60.0));
		RAIDS_CORNERED_SECONDS = register(builder
				.comment("Por quantos segundos o JNPC encurralado luta antes de tentar fugir de novo.")
				.defineInRange("cornered_seconds", 10.0, 1.0, 120.0));
		RAIDS_AFTER_FLEE_WAIT_SECONDS = register(builder
				.comment("Depois de uma fuga, o JNPC espera parado, olhando para onde estava o perigo, este tempo (segundos) antes de voltar à tarefa. Se o perigo aparecer de novo, volta a fugir. Evita voltar ao trabalho e fugir de novo logo em seguida. 0 = volta na hora.")
				.defineInRange("after_flee_wait_seconds", 5.0, 0.0, 120.0));
		RAIDS_AFTER_FLEE_MAX_WAIT_SECONDS = register(builder
				.comment("Enquanto o perigo do qual o JNPC fugiu continua vivo e à vista (a até raids.chased_flee_distance), a espera depois da fuga se renova; este é o teto dela (segundos). Passado o teto, ele volta à tarefa (a fuga recomeça se o perigo vier atrás dele).")
				.defineInRange("after_flee_max_wait_seconds", 60.0, 0.0, 600.0));
		RAIDS_EDGE_DROP_BLOCKS = register(builder
				.comment("Fugindo, se ao lado do JNPC há uma queda de pelo menos tantos blocos (uma beira alta), ele se considera encurralado e se defende ali, em vez de arriscar cair (um golpe ou uma flecha o empurraria). 0 = desligado.")
				.defineInRange("edge_drop_blocks", 4, 0, 64));
		RAIDS_EDGE_THREAT_DISTANCE = register(builder
				.comment("Beira alta na fuga: só conta como encurralado com o perigo a até estes blocos (16 cobre o alcance do arco dos esqueletos e da besta dos pillagers).")
				.defineInRange("edge_threat_distance", 16.0, 0.0, 128.0));
		builder.pop();

		builder.comment("Combate do JNPC (autodefesa, patrulha ativa e defesa no seguir): distâncias de luta, creeper, arco e escudo.").push("combat");
		COMBAT_SELF_DEFENSE_RANGE = register(builder
				.comment("Autodefesa: o JNPC revida um mob que o atacou só até esta distância (blocos).")
				.defineInRange("self_defense_range", 16.0, 4.0, 64.0));
		COMBAT_GIVE_UP_SECONDS = register(builder
				.comment("O JNPC desiste de um inimigo depois de tantos segundos sem conseguir acertá-lo (inalcançável, fugindo).")
				.defineInRange("give_up_seconds", 10.0, 1.0, 120.0));
		COMBAT_CREEPER_SAFE_DISTANCE = register(builder
				.comment("Distância (blocos) que o JNPC mantém de um creeper; mais 2 blocos se ele estiver para explodir.")
				.defineInRange("creeper_safe_distance", 7.0, 3.0, 16.0));
		COMBAT_RANGED_MIN_DISTANCE = register(builder
				.comment("Com arco ou besta e munição, o JNPC só atira com o inimigo a mais que isto (blocos); mais perto, usa a espada.")
				.defineInRange("ranged_min_distance", 5.0, 0.0, 16.0));
		COMBAT_RANGED_MAX_DISTANCE = register(builder
				.comment("Distância máxima (blocos) de um tiro de arco ou besta.")
				.defineInRange("ranged_max_distance", 20.0, 5.0, 64.0));
		COMBAT_SHIELD_RAISE_DISTANCE = register(builder
				.comment("Com escudo, o JNPC o levanta quando o inimigo chega a menos que isto (blocos).")
				.defineInRange("shield_raise_distance", 5.0, 0.0, 16.0));
		COMBAT_MELEE_EXTRA_DELAY_SECONDS = register(builder
				.comment("Espera a mais (segundos) depois que a barra de ataque do JNPC enche, antes do golpe corpo a corpo. Vale ao vivo e na conta longe. 0 = bate assim que a barra enche, como um jogador.")
				.defineInRange("melee_extra_delay_seconds", 0.75, 0.0, 10.0));
		COMBAT_RANGED_SHOT_COOLDOWN_SECONDS = register(builder
				.comment("Espera (segundos) depois de cada flecha antes de começar a puxar o arco ou carregar a besta de novo. Vale ao vivo e na conta longe. 0 = atira assim que puder, como um jogador.")
				.defineInRange("ranged_shot_cooldown_seconds", 2.0, 0.0, 10.0));
		COMBAT_FIREBALL_DEFLECT_CHANCE = register(builder
				.comment("Chance (0 a 1) de o JNPC rebater de volta, com um golpe, cada bola de fogo de ghast que chega perto. Sorteada uma vez por bola de fogo.")
				.defineInRange("fireball_deflect_chance", 0.5, 0.0, 1.0));
		COMBAT_ENDERMAN_LEG_AIM_CHANCE = register(builder
				.comment("Lutando contra um homem do Fim, chance (0 a 1) de cada golpe ser mirado nas pernas dele em vez da cabeça. É só para onde o JNPC olha: o dano é o mesmo.")
				.defineInRange("enderman_leg_aim_chance", 0.75, 0.0, 1.0));
		// Faixas da luta (pedido do usuário em 2026-12-08): o JNPC persegue até o limite de sempre (raio da
		// patrulha + folga para invasores, combat.self_defense_range na autodefesa); passou do limite e o
		// inimigo está a até long_shot_max_distance, para e atira em parábola; mais longe, desiste de vez.
		COMBAT_LONG_SHOT_MAX_DISTANCE = register(builder
				.comment("Já lutando, quando percebe que não vai alcançar o inimigo (passou do limite da perseguição, não há caminho, ou o inimigo se afasta mais rápido), o JNPC para, mira e atira em parábola com arco ou besta (compensando a queda da flecha) até esta distância (blocos). Mais longe que isso e fora do limite da perseguição, desiste do inimigo de vez. Acerta menos que o tiro normal.")
				.defineInRange("long_shot_max_distance", 59.0, 5.0, 100.0));
		COMBAT_PLAYER_MIN_WIN_CHANCE = register(builder
				.comment("Atacado por um jogador (com a gamerule pvp ligada), o JNPC faz a conta da chance de vencer (a arma e a armadura reais dos dois, a mesma conta das lutas longe) e luta se ela for ao menos esta (0 a 1). Abaixo, foge do jogador. 0 = sempre luta; 1 = quase sempre foge.")
				.defineInRange("player_min_win_chance", 0.55, 0.0, 1.0));
		COMBAT_PLAYER_FLEE_SECONDS = register(builder
				.comment("Depois do último golpe de um jogador do qual fugiu, o JNPC continua fugindo dele (enquanto o jogador estiver a até raids.flee_distance) por este tempo (segundos).")
				.defineInRange("player_flee_seconds", 30.0, 1.0, 600.0));
		COMBAT_AGGRESSIVE_ATTACK_PLAYERS = register(builder
				.comment("true: no modo agressivo (seguir e patrulha), o JNPC também ataca jogadores desconhecidos (sem time nem laço de amizade), se o PvP estiver ligado e a chance de vencer bastar (player_min_win_chance).")
				.define("aggressive_attack_players", true));
		COMBAT_AGGRESSIVE_SURPRISE_CHANCE = register(builder
				.comment("Chance (0 a 1) de o JNPC agressivo atacar um jogador desconhecido sem avisar. Nas outras vezes ele avisa e espera.")
				.defineInRange("aggressive_surprise_chance", 0.25, 0.0, 1.0));
		COMBAT_AGGRESSIVE_WARN_MIN_SECONDS = register(builder
				.comment("Menor tempo (segundos) entre o aviso e o ataque; o tempo é sorteado até aggressive_warn_max_seconds.")
				.defineInRange("aggressive_warn_min_seconds", 3.0, 0.0, 600.0));
		COMBAT_AGGRESSIVE_WARN_MAX_SECONDS = register(builder
				.comment("Maior tempo (segundos) entre o aviso e o ataque.")
				.defineInRange("aggressive_warn_max_seconds", 10.0, 0.0, 600.0));
		COMBAT_RUSH_DISTANCE = register(builder
				.comment("Mobs da tag jnpc_rush_targets (padrão: a cocatriz do Ice and Fire, cujo olhar fere de longe e para de perto) que têm o JNPC como alvo, a até esta distância (blocos) e à vista, viram alvo da autodefesa: o JNPC corre até eles e luta de espada, nunca de arco.")
				.defineInRange("rush_distance", 48.0, 4.0, 128.0));
		COMBAT_LONG_SIGHT_DISTANCE = register(builder
				.comment("Mobs da tag jnpc_long_sight_targets (ghast e blaze, que veem e atacam o jogador de muito longe): o JNPC os nota até esta distância (blocos) e ataca primeiro, mesmo sem ser provocado. Ele tenta chegar perto para atirar com mais precisão; se não consegue, atira em parábola.")
				.defineInRange("long_sight_distance", 59.0, 4.0, 128.0));
		COMBAT_ENDERMAN_MIN_WIN_CHANCE = register(builder
				.comment("Com chance de vencer um homem do Fim abaixo disto (0 a 1), o JNPC evita provocá-lo: desvia o olhar para os pés dele (o mob ainda pode ficar bravo por outros motivos, como um golpe). A chance vem da mesma conta das lutas longe (dano tomado na luta, com a variação risk.damage_variation, contra a vida atual). 0 = nunca desvia o olhar.")
				.defineInRange("enderman_min_win_chance", 0.55, 0.0, 1.0));
		COMBAT_INVADER_VERTICAL_RANGE = register(builder
				.comment("Patrulha ativa: até quantos blocos acima e abaixo da base o JNPC procura monstros invasores.")
				.defineInRange("invader_vertical_range", 8, 1, 64));
		builder.pop();

		builder.comment("Caça (tarefa caçar e patrulha ativa): fugas, recusas, fim da tarefa e alcance.").push("hunt");
		HUNT_MAX_ESCAPES = register(builder
				.comment("Um animal que escapa tantas vezes é ignorado até a caça acabar.")
				.defineInRange("max_escapes", 3, 1, 20));
		HUNT_ESCAPE_RETRY_SECONDS = register(builder
				.comment("Um animal que escapou (saiu do raio, ficou inalcançável) só é perseguido de novo depois disto (segundos).")
				.defineInRange("escape_retry_seconds", 60.0, 1.0, 3600.0));
		HUNT_REJECTED_SECONDS = register(builder
				.comment("Um animal recusado pelas regras de caça (protegido, no cercado...) só é testado de novo depois disto (segundos).")
				.defineInRange("rejected_seconds", 30.0, 1.0, 3600.0));
		HUNT_EMPTY_SCANS_TO_FINISH = register(builder
				.comment("Tarefa \"caçar\": quantas buscas seguidas (uma por segundo) sem nenhum animal do alvo para dar a tarefa por encerrada.")
				.defineInRange("empty_scans_to_finish", 3, 1, 60));
		HUNT_VERTICAL_RANGE = register(builder
				.comment("Até quantos blocos acima e abaixo da base o JNPC procura animais para caçar.")
				.defineInRange("vertical_range", 8, 1, 64));
		HUNT_FAR_MIN_INTERVAL_SECONDS = register(builder
				.comment("Longe: intervalo mínimo (segundos) entre duas caças, mesmo com patrol.hunt_interval = 0.")
				.defineInRange("far_min_interval_seconds", 30.0, 1.0, 3600.0));
		builder.pop();

		builder.comment("Fome real do JNPC: custo por atividade e o \"sem comida\". Além disto valem os gastos normais do jogo (lutar, pular, regenerar vida).").push("hunger");
		HUNGER_WORK_COST = register(builder
				.comment("Minutos para gastar 1 ponto de fome em atividade pesada: minerar, coletar, lutar, colher, caçar.")
				.defineInRange("work_cost", 1.5, 0.1, 1440.0));
		HUNGER_WALK_COST = register(builder
				.comment("Minutos para gastar 1 ponto de fome só andando: patrulhar, seguir, voltar para casa. Parado não gasta.")
				.defineInRange("walk_cost", 4.0, 0.1, 1440.0));
		HUNGER_HUNT_WAIT_COST = register(builder
				.comment("Minutos para gastar 1 ponto de fome andando em volta da base à espera do intervalo da caça (tarefa \"caçar\"). Gasto reduzido: o JNPC só passeia, sem colher.")
				.defineInRange("hunt_wait_cost", 8.0, 0.1, 1440.0));
		HUNGER_DANGER_EAT_HEALTH = register(builder
				.comment("Em perigo (fugindo, lutando ou atacado nos últimos segundos), o JNPC só come se a vida estiver abaixo disto",
						"(pontos de vida; 2 = 1 coração; padrão 12 = 6 corações): aí come para a regeneração do jogo voltar e ele sobreviver.",
						"O valor é para a vida normal (20); com corações extras de mods, cresce na mesma proporção (vida 40 = 24).",
						"Fora de perigo, come normalmente.")
				.defineInRange("danger_eat_health", 12.0, 0.0, 20.0));
		HUNGER_STARVING_LEVEL = register(builder
				.comment("\"Sem comida\" = nenhuma comida no inventário e fome (0 a 20) até este valor. A fome do JNPC nunca desce abaixo disto.")
				.defineInRange("starving_level", 6, 0, 20));
		HUNGER_STARVING_PATROL_TIME = register(builder
				.comment("Sem comida: minutos patrulhando em volta da base.")
				.defineInRange("starving_patrol_time", 10.0, 0.0, 1440.0));
		HUNGER_STARVING_IDLE_TIME = register(builder
				.comment("Sem comida: minutos parado depois da patrulha, antes de sair do servidor de vez.")
				.defineInRange("starving_idle_time", 2.0, 0.0, 1440.0));
		builder.pop();

		builder.comment("Minerar, coletar e a bolsa de expedição (o que o JNPC junta fica separado do inventário do jogador).").push("gather");
		GATHER_BAG_SLOTS = register(builder
				.comment("Espaços (pilhas) da bolsa de expedição. Bolsa cheia: o JNPC leva tudo ao Baú de Expedição.")
				.defineInRange("bag_slots", 27, 1, 1000));
		GATHER_OVERFLOW_CHEST_RADIUS = register(builder
				.comment("No login, o que não cabe no inventário do jogador vai para um baú de sobra a até esta distância (blocos) dele. Sem lugar, cai aos pés dele.")
				.defineInRange("overflow_chest_radius", 5, 1, 16));
		GATHER_MIN_TOOL_DURABILITY = register(builder
				.comment("Ferramenta ou arma com esta durabilidade restante ou menos não é usada, para o JNPC não quebrar a do jogador.")
				.defineInRange("min_tool_durability", 10, 0, 10000));
		GATHER_DEFAULT_RADIUS = register(builder
				.comment("Raio (blocos) em volta da base para minerar/coletar quando o livro não diz o raio.")
				.defineInRange("default_radius", 16, 2, 128));
		GATHER_MAX_RADIUS = register(builder
				.comment("Maior raio (blocos) de minerar/coletar. Raio maior escrito no livro é reduzido para este. Raio grande = busca mais pesada para o servidor.")
				.defineInRange("max_radius", 32, 2, 128));
		GATHER_ACCESS_BLOCKS = register(builder
				.comment("Blocos de acesso (tag im_still_here:jnpc_diggable ou folhas naturais) que o JNPC pode quebrar para alcançar cada bloco escondido de um veio já começado ou um tronco atrás de folhas. 0 = nunca quebra um bloco só para chegar a outro.")
				.defineInRange("access_blocks", 2, 0, 8));
		GATHER_CHEST_MAX_DISTANCE = register(builder
				.comment("Distância máxima (blocos, em linha reta) do JNPC até o Baú de Expedição para ir guardar a bolsa a pé. Mais longe, na mesma dimensão, ele some, guarda e volta depois do tempo de ida e volta. Noutra dimensão, o que coletou fica na bolsa.")
				.defineInRange("chest_max_distance", 64, 4, 256));
		GATHER_MAX_TEMPORARY_CHESTS = register(builder
				.comment("Baú de Expedição cheio, quebrado ou recusado: o JNPC cria um baú temporário ao lado dele e guarda ali. Máximo de baús temporários por jogador (somem quando ficam vazios). 0 = nunca cria.")
				.defineInRange("max_temporary_chests", 3, 0, 16));
		GATHER_MAX_PILLAR_HEIGHT = register(builder
				.comment("Altura máxima (blocos) da torre que o JNPC constrói embaixo de si para alcançar troncos, folhas e blocos altos (patrulha e coletar). Os blocos saem da bolsa de expedição (tag de item im_still_here:jnpc_pillar_blocks) e voltam para ela quando a torre é desmontada. 0 = nunca constrói.")
				.defineInRange("max_pillar_height", 8, 0, 32));
		GATHER_MAX_TREE_PILLAR_HEIGHT = register(builder
				.comment("Altura máxima (blocos) da torre para alcançar troncos de árvore. Reserva da escada caracol: árvores 2x2 altas são cortadas subindo uma escada dentro do tronco; quando a escada não serve (tronco fino alto, 2x2 sem entrada), o JNPC sobe a torre até o topo. 0 = sem torre para troncos.")
				.defineInRange("max_tree_pillar_height", 24, 0, 64));
		GATHER_MAX_BRIDGE_LENGTH = register(builder
				.comment("Maior ponte (em blocos postos) que o JNPC constrói, agachado na beira como um jogador, para chegar a um",
						"bloco do outro lado de um buraco ou da água. Ponte feita para troncos é desmontada depois; as outras ficam",
						"no mundo (os blocos são gastos). Usa os blocos da torre (tag jnpc_pillar_blocks). 0 = sem pontes.")
				.defineInRange("max_bridge_length", 12, 0, 32));
		GATHER_MIN_RADIUS = register(builder
				.comment("Menor raio (blocos) aceito numa linha \"minerar\", \"coletar\" ou \"caçar\" do livro.")
				.defineInRange("min_radius", 2, 1, 16));
		GATHER_MAX_PILLARS = register(builder
				.comment("Máximo de torres de blocos por tarefa (ou por árvore). 0 = o JNPC nunca monta torre.")
				.defineInRange("max_pillars", 8, 0, 64));
		GATHER_MAX_SPIRAL_ATTEMPTS = register(builder
				.comment("Quantas vezes a escada caracol pode ser começada no mesmo tronco 2x2 (a primeira e as retomadas). 0 = nunca usa a escada.")
				.defineInRange("max_spiral_attempts", 3, 0, 10));
		GATHER_SPIRAL_MIN_HEIGHT = register(builder
				.comment("Altura mínima (andares de tronco) de uma árvore 2x2 para o JNPC subir pela escada caracol.")
				.defineInRange("spiral_min_height", 8, 4, 64));
		GATHER_SPIRAL_BRANCH_RADIUS = register(builder
				.comment("De dentro do tronco 2x2, até quantos blocos para os lados o JNPC corta os galhos da mesma árvore.")
				.defineInRange("spiral_branch_radius", 4, 0, 8));
		GATHER_LEAF_MAX_HEIGHT = register(builder
				.comment("Replantio: até quantos blocos acima da base da árvore o JNPC procura folhas para ganhar mudas (mais a altura da torre).")
				.defineInRange("leaf_max_height", 6, 0, 32));
		GATHER_LEAF_SPREAD = register(builder
				.comment("Replantio: até quantos blocos para os lados dos troncos o JNPC procura folhas.")
				.defineInRange("leaf_spread", 3, 0, 8));
		GATHER_LEAVES_MAX_SECONDS = register(builder
				.comment("Replantio: tempo máximo (segundos) quebrando folhas de uma árvore.")
				.defineInRange("leaves_max_seconds", 60.0, 5.0, 600.0));
		GATHER_MAX_PENDING_REPLANTS = register(builder
				.comment("Quantos replantios de árvore 2x2 podem ficar esperando mudas ao mesmo tempo (cada um prende até 4 mudas na bolsa).")
				.defineInRange("max_pending_replants", 4, 0, 32));
		GATHER_DEPOSIT_TIMEOUT_SECONDS = register(builder
				.comment("Tempo máximo (segundos) para o JNPC chegar ao Baú de Expedição e guardar a bolsa; depois disso o depósito falha com aviso.")
				.defineInRange("deposit_timeout_seconds", 60.0, 10.0, 600.0));
		GATHER_MAX_NOTICES = register(builder
				.comment("Quantos avisos (baú cheio, recusado...) ficam guardados para o jogador ver ao entrar; acima disso o mais antigo sai.")
				.defineInRange("max_notices", 10, 1, 100));
		builder.pop();

		builder.comment("Simulação longe (Fase 4): sem jogador real na distância de simulação do servidor, o JNPC sai do mundo e vira só dados; volta quando um jogador chega perto.").push("far");
		FAR_VANISH_DELAY = register(builder
				.comment("Segundos seguidos sem jogador real perto antes de o JNPC sair do mundo e virar só dados. Evita que ele saia e volte quando alguém passa na beira da distância de simulação.")
				.defineInRange("vanish_delay", 5, 1, 600));
		FAR_WORK_TIME_MULTIPLIER = register(builder
				.comment("Minerar/coletar longe é por valor esperado (os blocos reais ficam no mundo). Freio anti-farm: cada bloco longe custa este múltiplo do tempo normal (quebra com a ferramenta + caminhada).")
				.defineInRange("work_time_multiplier", 3.0, 1.0, 100.0));
		FAR_WALK_SECONDS_PER_BLOCK = register(builder
				.comment("Minerar/coletar longe: segundos de caminhada por bloco (ir até ele e mirar), somados ao tempo de quebra antes do multiplicador.")
				.defineInRange("walk_seconds_per_block", 3.0, 0.0, 60.0));
		FAR_HUNT_INTERVAL_MULTIPLIER = register(builder
				.comment("Caça longe é por valor esperado (os animais reais continuam vivos). Freio anti-farm: o intervalo entre dois animais longe é patrol.hunt_interval vezes este número.")
				.defineInRange("hunt_interval_multiplier", 3.0, 1.0, 100.0));
		FAR_BLOCKS_PER_TICK = register(builder
				.comment("Na volta ao mundo, a colheita e as árvores da patrulha longe são feitas de verdade, em ritmo acelerado: no máximo este número de plantas colhidas por tick (as árvores têm a fila própria: trees_per_tick).")
				.defineInRange("blocks_per_tick", 4, 1, 64));
		FAR_TREES_PER_TICK = register(builder
				.comment("Fila das árvores na volta ao mundo: no máximo este número de árvores sai inteira por tick (evita lag).")
				.defineInRange("trees_per_tick", 2, 1, 16));
		FAR_BIG_TREE_BLOCKS = register(builder
				.comment("Árvore com mais blocos que isto (troncos + folhas) é grande: some aos poucos, big_tree_blocks_per_tick blocos por tick, sozinha.")
				.defineInRange("big_tree_blocks", 128, 16, 4096));
		FAR_BIG_TREE_BLOCKS_PER_TICK = register(builder
				.comment("Quantos blocos de uma árvore grande saem por tick na volta ao mundo.")
				.defineInRange("big_tree_blocks_per_tick", 32, 1, 512));
		FAR_TRAVEL_SAFE_MINUTES = register(builder
				.comment("A viagem para casa gasta fome (hunger.walk_cost). Os primeiros minutos dela são seguros; numa viagem mais longa, o tempo além deste tem lutas esperadas (perigo da área da base).")
				.defineInRange("travel_safe_minutes", 3.0, 0.0, 1440.0));
		builder.pop();

		builder.comment("Risco (Fase 4): lutas esperadas enquanto o JNPC está longe, morte e punição.").push("risk");
		RISK_ENCOUNTERS_PER_HOUR = register(builder
				.comment("Monstros enfrentados por hora longe numa área com 100% de perigo (soma das chances do /ish debug risk). A área real usa a fração dela. 0 = sem lutas longe.")
				.defineInRange("encounters_per_hour", 40.0, 0.0, 1000.0));
		RISK_PACIFIC_ENCOUNTER_MULTIPLIER = register(builder
				.comment("Na patrulha pacífica longe, as lutas esperadas são multiplicadas por isto: ele foge das brigas, mas um encontro",
						"raro ainda acontece (0.25 = um quarto das lutas). 0 = nenhuma luta; 1 = como as outras tarefas.")
				.defineInRange("pacific_encounter_multiplier", 0.25, 0.0, 1.0));
		RISK_AGGRESSIVE_ENCOUNTER_MULTIPLIER = register(builder
				.comment("Na patrulha agressiva longe, as lutas esperadas são multiplicadas por isto (ele procura briga). 1 = como a ativa.")
				.defineInRange("aggressive_encounter_multiplier", 1.5, 0.0, 10.0));
		RISK_DRAGON_ENCOUNTERS_PER_HOUR = register(builder
				.comment("Lutas contra dragão por hora longe numa área toda de dragão (estruturas da tag im_still_here:jnpc_dragon_areas,",
						"ex.: ninhos e cavernas do Ice and Fire). A área real usa a fração dela. 0 = nenhuma. A luta usa a mesma conta",
						"dos outros monstros (dragão, idade e despojos em data/<namespace>/jnpc_dragons/).")
				.defineInRange("dragon_encounters_per_hour", 2.0, 0.0, 100.0));
		RISK_APOTHEOSIS_MOBS = register(builder
				.comment("Com o Apotheosis instalado: as lutas longe também têm elites e invasores (chefes), pelas chances e bônus dos",
						"dados dele e pelo nível de mundo do dono (Haven = sem invasores). false = só monstros comuns.")
				.define("apotheosis_mobs", true));
		RISK_APOTHEOSIS_CHANCE_MULTIPLIER = register(builder
				.comment("Multiplica as chances de elite e de invasor longe (1 = as do Apotheosis; 0 = nenhum).")
				.defineInRange("apotheosis_chance_multiplier", 1.0, 0.0, 10.0));
		RISK_DAMAGE_VARIATION = register(builder
				.comment("Variação do dano de cada luta em volta da média (0.25 = de 75% a 125%).")
				.defineInRange("damage_variation", 0.25, 0.0, 1.0));
		RISK_UNKNOWN_DANGER_MIN = register(builder
				.comment("Terras desconhecidas (área que não pôde ser olhada): menor chance de perigo à noite, na dificuldade Normal (Fácil x0.6, Difícil x1.3; de dia 40% disso).")
				.defineInRange("unknown_danger_min", 0.30, 0.0, 1.0));
		RISK_UNKNOWN_DANGER_MAX = register(builder
				.comment("Terras desconhecidas: maior chance de perigo à noite, na dificuldade Normal.")
				.defineInRange("unknown_danger_max", 0.50, 0.0, 1.0));
		RISK_UNKNOWN_REWARD_MULTIPLIER = register(builder
				.comment("Terras desconhecidas: quantas vezes os drops (loot table) e o XP de cada monstro derrotado contam.")
				.defineInRange("unknown_reward_multiplier", 2, 1, 10));
		RISK_DEATH_BAG_LOSS_MIN = register(builder
				.comment("Morte do JNPC sem keepInventory e sem mod de lápide: menor fração da bolsa de expedição (itens e XP) perdida.")
				.defineInRange("death_bag_loss_min", 0.6, 0.0, 1.0));
		RISK_DEATH_BAG_LOSS_MAX = register(builder
				.comment("Morte sem keepInventory e sem lápide: maior fração da bolsa perdida.")
				.defineInRange("death_bag_loss_max", 0.8, 0.0, 1.0));
		RISK_DEATH_WEAR_MIN = register(builder
				.comment("Morte do JNPC: menor fração da durabilidade que ainda resta perdida (sem quebrar). Todo o inventário com keepInventory ou lápide; só os itens equipados sem.")
				.defineInRange("death_wear_min", 0.75, 0.0, 1.0));
		RISK_DEATH_WEAR_MAX = register(builder
				.comment("Morte do JNPC: maior fração da durabilidade restante perdida.")
				.defineInRange("death_wear_max", 0.9, 0.0, 1.0));
		RISK_DEATH_KEEP_XP_FACTOR = register(builder
				.comment("Morte com keepInventory ou lápide: quanto do XP da bolsa sobra (0.5 = metade).")
				.defineInRange("death_keep_xp_factor", 0.5, 0.0, 1.0));
		RISK_GRAVE_MODS = register(builder
				.comment("IDs de mods de lápide. Com algum deles instalado, a morte do JNPC segue a regra do keepInventory (itens não se perdem).")
				.defineListAllowEmpty("grave_mods", List.of("epitaphs", "gravestone", "tombstone", "yigd"), () -> "", value -> value instanceof String));
		RISK_DANGER_RADIUS = register(builder
				.comment("Raio (blocos) em volta do JNPC olhado no cálculo do perigo quando a tarefa não tem área própria (ex.: seguir).")
				.defineInRange("danger_radius", 32, 8, 128));
		RISK_UNKNOWN_DAY_FACTOR = register(builder
				.comment("Terras desconhecidas: o perigo de dia é esta fração do perigo à noite.")
				.defineInRange("unknown_day_factor", 0.4, 0.0, 1.0));
		RISK_UNKNOWN_EASY_FACTOR = register(builder
				.comment("Terras desconhecidas: multiplicador do perigo na dificuldade Fácil.")
				.defineInRange("unknown_easy_factor", 0.6, 0.0, 2.0));
		RISK_UNKNOWN_HARD_FACTOR = register(builder
				.comment("Terras desconhecidas: multiplicador do perigo na dificuldade Difícil.")
				.defineInRange("unknown_hard_factor", 1.3, 0.0, 3.0));
		builder.pop();

		builder.comment("Equilíbrio (Fase 5, anti-farm): o JNPC rende menos e gasta mais que o jogador, para não valer a pena deixar o personagem trabalhando sozinho.").push("balance");
		BALANCE_EXTRA_WEAR = register(builder
				.comment("Desgaste a mais dos itens do JNPC (ferramentas, armas, armadura), ao vivo e longe. 0.15 = 15% a mais; frações arredondadas para baixo. 0 = desgaste normal.")
				.defineInRange("extra_wear", 0.15, 0.0, 5.0));
		BALANCE_EFFICIENCY = register(builder
				.comment("Velocidade de trabalho do JNPC comparada à de um jogador, ao quebrar blocos (ao vivo e longe). 0.7 = 70%: cada bloco leva 1/0,7 = 1,43x o tempo. A ferramenta (nível, Eficiência) continua contando. 1 = como um jogador.")
				.defineInRange("efficiency", 0.7, 0.05, 1.0));
		BALANCE_FATIGUE_STEP_HOURS = register(builder
				.comment("Rendimento decrescente: a cada quantas horas de JNPC funcionando (só com o servidor ligado, desde que o jogador saiu) cada bloco ou animal passa a levar mais tempo.")
				.defineInRange("fatigue_step_hours", 3.0, 0.1, 48.0));
		BALANCE_FATIGUE_PER_STEP = register(builder
				.comment("Rendimento decrescente: tempo a mais por degrau. 0.15 = depois de 3 h, cada bloco ou animal leva 15% a mais; depois de 6 h, 30% a mais. 0 = sem rendimento decrescente.")
				.defineInRange("fatigue_per_step", 0.15, 0.0, 2.0));
		BALANCE_MIN_PERFORMANCE = register(builder
				.comment("Piso do ritmo final: somando a eficiência e o rendimento decrescente, o JNPC nunca trabalha abaixo desta fração da velocidade de um jogador. 0.4 = 40%, no máximo 2,5x o tempo por bloco ou animal. Se a eficiência for menor que o piso, vale a eficiência.")
				.defineInRange("min_performance", 0.4, 0.05, 1.0));
		BALANCE_INACTIVITY_HOURS = register(builder
				.comment("Horas de JNPC funcionando (só com o servidor ligado) sem o jogador entrar. Passado esse tempo, o JNPC diz uma fala (motivo \"inactivity\" das falas) e vai embora de vez; a bolsa fica para o jogador. O tempo na fila não conta. 0 = nunca.")
				.defineInRange("inactivity_hours", 24.0, 0.0, 720.0));
		BALANCE_MAX_JNPCS = register(builder
				.comment("Quantos JNPCs podem existir ao mesmo tempo (no mundo, longe ou viajando). Quem sai do servidor com o limite cheio entra numa fila: o personagem não come nem trabalha. Quando abre uma vaga, o primeiro da fila vira JNPC. Entrar no servidor tira o jogador da fila. 0 = ninguém vira JNPC.")
				.defineInRange("max_jnpcs", 5, 0, 1000));
		builder.pop();

		builder.comment("Expedição (tarefa \"expedição <bioma|estrutura|desconhecida>\"): o JNPC viaja pela conta até um lugar que o jogador já pisou, trabalha lá e volta para a base.").push("expedition");
		EXPEDITION_WORK_MINUTES = register(builder
				.comment("Minutos de trabalho no lugar (sem contar a viagem de ida e volta). Depois disso o JNPC volta para a base e segue para a próxima linha do livro.")
				.defineInRange("work_minutes", 60.0, 1.0, 1440.0));
		EXPEDITION_SCAN_RADIUS = register(builder
				.comment("Raio (blocos) olhado em volta do lugar quando o jogador real o desbloqueia: blocos da tag im_still_here:jnpc_expedition_blocks, animais caçáveis e perigo.")
				.defineInRange("scan_radius", 24, 8, 64));
		EXPEDITION_UNKNOWN_DISTANCE = register(builder
				.comment("Terras desconhecidas quando o catálogo do mundo ainda está vazio (nenhum jogador desbloqueou lugar algum): distância (blocos) da base até um ponto sorteado.",
						"Lá o perigo é sorteado e só os despojos das lutas rendem, em dobro (risk.unknown_reward_multiplier). Com o catálogo cheio, vale o lugar sorteado dele.")
				.defineInRange("unknown_distance", 1000, 64, 100000));
		EXPEDITION_PLACES_PER_REGION = register(builder
				.comment("Quantos lugares diferentes do mesmo bioma ou estrutura ficam guardados por jogador. A expedição vai ao mais perto da base.")
				.defineInRange("places_per_region", 3, 1, 20));
		EXPEDITION_MIN_PLACE_DISTANCE = register(builder
				.comment("Distância mínima (blocos) entre dois lugares guardados da mesma região (perto disso, conta como o mesmo lugar).")
				.defineInRange("min_place_distance", 256, 16, 100000));
		EXPEDITION_MAX_PLACES = register(builder
				.comment("Limite total de lugares guardados por jogador (ao passar, o mais antigo sai).")
				.defineInRange("max_places", 300, 10, 5000));
		EXPEDITION_PLACE_DIFFICULTY = register(builder
				.comment("Dificuldade própria de cada lugar, somada ao perigo calculado: multiplica as lutas e as recompensas.",
						"Formato \"id=valor\" (bioma ou estrutura) ou \"#tag=valor\" (tag de bioma ou de estrutura). Sem entrada, vale 1.",
						"Ex.: \"minecraft:deep_dark=3\", \"#minecraft:is_nether=1.5\", \"minecraft:ancient_city=3\".")
				.defineListAllowEmpty("place_difficulty", List.of("minecraft:deep_dark=3.0", "minecraft:ancient_city=3.0", "minecraft:stronghold=2.0",
						"minecraft:mansion=2.5", "minecraft:fortress=2.0", "minecraft:bastion_remnant=2.5", "minecraft:end_city=2.5",
						"#minecraft:is_nether=1.5", "#minecraft:is_end=1.5"), () -> "", value -> value instanceof String));
		EXPEDITION_DANGER_REWARD_BONUS = register(builder
				.comment("Quanto o perigo calculado aumenta a recompensa: recompensa = dificuldade do lugar x (1 + isto x perigo à noite).",
						"Ex.: perigo à noite de 12,5% e 4.0 = recompensa x1,5.")
				.defineInRange("danger_reward_bonus", 4.0, 0.0, 100.0));
		EXPEDITION_LOOT_COOLDOWN_HOURS = register(builder
				.comment("Baús de estrutura: horas (com o servidor ligado) até os baús do mesmo lugar renderem de novo numa expedição (o freio anti-farm: os baús de verdade continuam no mundo).")
				.defineInRange("loot_cooldown_hours", 24.0, 0.0, 10000.0));
		EXPEDITION_CHECK_SECONDS = register(builder
				.comment("De quantos em quantos segundos o lugar de cada jogador real é conferido para desbloquear biomas e estruturas.")
				.defineInRange("check_seconds", 2.0, 0.5, 60.0));
		EXPEDITION_PHOTO_REFRESH_MINUTES = register(builder
				.comment("Foto das estruturas: a parte dos blocos suspeitos (areia e cascalho de arqueologia, usados pela Escavação, evento 7) é contada de novo quando um jogador real pisa numa estrutura já conhecida, no máximo uma vez a cada tantos minutos (com o servidor ligado) por lugar. O resto da foto não muda.")
				.defineInRange("photo_refresh_minutes", 30.0, 1.0, 100000.0));
		EXPEDITION_CATALOG_MAX_PLACES = register(builder
				.comment("Terras desconhecidas: limite de lugares no catálogo do mundo (todos os lugares desbloqueados por qualquer jogador).",
						"\"expedição desconhecida\" sorteia um lugar deste catálogo, mesmo que o dono do JNPC nunca tenha pisado nele. Ao passar do limite, o mais antigo sai.")
				.defineInRange("catalog_max_places", 2000, 10, 20000));
		EXPEDITION_UNKNOWN_DIFFICULTY = register(builder
				.comment("Terras desconhecidas: multiplica a dificuldade do lugar sorteado (mais lutas). O JNPC não conhece o lugar.")
				.defineInRange("unknown_difficulty_multiplier", 1.5, 1.0, 10.0));
		EXPEDITION_UNKNOWN_REWARD = register(builder
				.comment("Terras desconhecidas: multiplica a recompensa do lugar sorteado (blocos, caça e baús, pela foto do lugar real).")
				.defineInRange("unknown_reward_multiplier", 2.0, 1.0, 10.0));
		builder.pop();

		builder.comment("Eventos (Fase 6): raros, com cooldown, para mostrar que o mundo não está vazio. Regras comuns, Pedido de Socorro (sos), Diário de Expedição (journal), Mapa do tesouro (treasure_map) e Acampamento (camp).").push("events");
		EVENTS_MAX_PER_SESSION = register(builder
				.comment("Teto de eventos (todos os tipos somados) numa sessão do JNPC (do logout ao login), além do cooldown de cada evento. 0 = nenhum evento.")
				.defineInRange("max_per_session", 3, 0, 100));
		EVENTS_JOURNAL_SESSIONS = register(builder
				.comment("Diário de Expedição: quantas sessões do JNPC o livro guarda (a mais nova completa, as anteriores com uma página de resumo cada).",
						"O livro do jogo aceita no máximo 100 páginas; com valores altos, as sessões antigas que não couberem ficam de fora do livro.")
				.defineInRange("journal_sessions", 5, 1, 20));
		EVENTS_JOURNAL_MIN_MINUTES = register(builder
				.comment("Diário de Expedição: sessão mais curta que isto (minutos com o servidor ligado, do logout ao login) não gera um Diário novo; o livro anterior fica como está.")
				.defineInRange("journal_min_minutes", 1.0, 0.0, 1440.0));
		EVENTS_SOS_ENABLED = register(builder
				.comment("Pedido de Socorro: o JNPC longe é emboscado e um jogador por perto pode ajudar.")
				.define("sos_enabled", true));
		EVENTS_SOS_MEET_CHANCE = register(builder
				.comment("Situação A: chance de emboscada quando um jogador real chega perto do JNPC longe e o faz voltar ao mundo. 0.2 = 1 em cada 5 encontros.")
				.defineInRange("sos_meet_chance", 0.2, 0.0, 1.0));
		EVENTS_SOS_CHECK_MINUTES = register(builder
				.comment("Situação B: de quantos em quantos minutos (com o servidor ligado) cada JNPC longe faz o sorteio do pedido.")
				.defineInRange("sos_check_minutes", 10.0, 0.5, 1440.0));
		EVENTS_SOS_FAR_CHANCE = register(builder
				.comment("Situação B: chance em cada sorteio. Com 10 min e 0.05, em média um pedido a cada ~3 h longe (sempre limitado a 1 por sessão e ao cooldown).")
				.defineInRange("sos_far_chance", 0.05, 0.0, 1.0));
		EVENTS_SOS_MIN_DISTANCE = register(builder
				.comment("Situação B: menor distância (blocos) entre o jogador escolhido e o lugar do pedido. Longe o bastante para não ver o JNPC de imediato.")
				.defineInRange("sos_min_distance", 128, 16, 256));
		EVENTS_SOS_MAX_DISTANCE = register(builder
				.comment("Situação B: maior distância (blocos). Perto o bastante para ouvir o chifre (o jogo o toca até 256 blocos). Menor que sos_min_distance vale sos_min_distance.")
				.defineInRange("sos_max_distance", 224, 16, 256));
		EVENTS_SOS_REVEAL_DISTANCE = register(builder
				.comment("A que distância (blocos) de um jogador real o JNPC e os monstros aparecem no mundo. O mod nunca usa mais que a distância de simulação do servidor menos 1 chunk: monstros num chunk que não roda ficariam parados.")
				.defineInRange("sos_reveal_distance", 48, 8, 256));
		EVENTS_SOS_EXPIRE_MINUTES = register(builder
				.comment("Minutos até o pedido expirar se ninguém chegar. Expirado, nada muda para o JNPC (o pedido conta para o limite e o cooldown começa).")
				.defineInRange("sos_expire_minutes", 10.0, 1.0, 1440.0));
		EVENTS_SOS_MOBS_EASY_MIN = register(builder
				.comment("Monstros da emboscada no fácil (mínimo). A quantidade não tenta medir o ajudante, que pode ser habilidoso ou casual.")
				.defineInRange("sos_mobs_easy_min", 4, 1, 64));
		EVENTS_SOS_MOBS_EASY_MAX = register(builder
				.comment("Monstros da emboscada no fácil (máximo).")
				.defineInRange("sos_mobs_easy_max", 6, 1, 64));
		EVENTS_SOS_MOBS_NORMAL_MIN = register(builder
				.comment("Monstros da emboscada no normal (mínimo).")
				.defineInRange("sos_mobs_normal_min", 6, 1, 64));
		EVENTS_SOS_MOBS_NORMAL_MAX = register(builder
				.comment("Monstros da emboscada no normal (máximo).")
				.defineInRange("sos_mobs_normal_max", 8, 1, 64));
		EVENTS_SOS_MOBS_HARD_MIN = register(builder
				.comment("Monstros da emboscada no difícil (mínimo).")
				.defineInRange("sos_mobs_hard_min", 8, 1, 64));
		EVENTS_SOS_MOBS_HARD_MAX = register(builder
				.comment("Monstros da emboscada no difícil (máximo).")
				.defineInRange("sos_mobs_hard_max", 12, 1, 64));
		EVENTS_SOS_BONUS_EASY = register(builder
				.comment("Teto do bônus no fácil: fração do dano que o JNPC ajudado deixa de tomar nas lutas longe até o fim da sessão.",
						"O bônus real = teto x (1 - vida perdida na emboscada / vida máxima). Ajudantes a mais não somam.")
				.defineInRange("sos_bonus_easy", 0.10, 0.0, 0.9));
		EVENTS_SOS_BONUS_NORMAL = register(builder
				.comment("Teto do bônus no normal.")
				.defineInRange("sos_bonus_normal", 0.15, 0.0, 0.9));
		EVENTS_SOS_BONUS_HARD = register(builder
				.comment("Teto do bônus no difícil (decisão do usuário: no máximo 20%, para a ajuda nunca garantir a vitória).")
				.defineInRange("sos_bonus_hard", 0.20, 0.0, 0.9));
		EVENTS_SOS_COOLDOWN_MIN_HOURS = register(builder
				.comment("Menor intervalo (horas com o servidor ligado) entre dois pedidos do mesmo JNPC; o intervalo é sorteado a cada pedido entre o mínimo e o máximo. Além disso, no máximo 1 pedido por sessão.")
				.defineInRange("sos_cooldown_min_hours", 5.0, 0.0, 1000.0));
		EVENTS_SOS_COOLDOWN_MAX_HOURS = register(builder
				.comment("Maior intervalo entre dois pedidos do mesmo JNPC. Menor que o mínimo vale o mínimo.")
				.defineInRange("sos_cooldown_max_hours", 12.0, 0.0, 1000.0));
		EVENTS_SOS_HELPER_COOLDOWN_MINUTES = register(builder
				.comment("Minutos (com o servidor ligado) até um ajudante poder ganhar outra recompensa. Evita farm entre amigos ou contas.")
				.defineInRange("sos_helper_cooldown_minutes", 360.0, 0.0, 100000.0));
		EVENTS_SOS_ALERT_BURST = register(builder
				.comment("Avisos (chifre de bode ou fogos de artifício do JNPC) em cada rajada.")
				.defineInRange("sos_alert_burst", 3, 1, 20));
		EVENTS_SOS_ALERT_INTERVAL_SECONDS = register(builder
				.comment("Segundos entre dois avisos da mesma rajada.")
				.defineInRange("sos_alert_interval_seconds", 2.0, 0.5, 60.0));
		EVENTS_SOS_ALERT_PAUSE_SECONDS = register(builder
				.comment("Segundos de pausa entre uma rajada e a próxima.")
				.defineInRange("sos_alert_pause_seconds", 15.0, 1.0, 600.0));
		EVENTS_SOS_WHISPER_SECONDS = register(builder
				.comment("Segundos entre dois sussurros no chat com a direção do pedido (só para o jogador escolhido).")
				.defineInRange("sos_whisper_seconds", 60.0, 5.0, 3600.0));
		EVENTS_SOS_REWARD_LEVELS = register(builder
				.comment("Níveis de XP que cada ajudante ganha (contados a partir do nível dele), além da loot table im_still_here:events/sos_reward.")
				.defineInRange("sos_reward_levels", 3, 0, 100));
		EVENTS_SOS_SUCCESS_KILL_FRACTION = register(builder
				.comment("O jogador do JNPC entrou no meio da emboscada: com esta fração (ou mais) dos monstros mortos, o pedido conta como sucesso; com menos, é cancelado.")
				.defineInRange("sos_success_kill_fraction", 0.5, 0.0, 1.0));
		EVENTS_SOS_SAME_PLACE_WEIGHT = register(builder
				.comment("Situação B: peso, no sorteio do jogador, de quem está num bioma ou estrutura igual ao do lugar do JNPC (os outros pesam 1).")
				.defineInRange("sos_same_place_weight", 3.0, 1.0, 100.0));
		EVENTS_SOS_DAY_CHANCE_MULTIPLIER = register(builder
				.comment("De dia (relógio do mundo), as chances das situações A e B são multiplicadas por este valor, em qualquer lugar. 0.5 = metade da noite; 1 = igual à noite; 0 = nunca de dia.")
				.defineInRange("sos_day_chance_multiplier", 0.5, 0.0, 1.0));
		EVENTS_SOS_CELEBRATE_SECONDS = register(builder
				.comment("Pedido de Socorro vencido com um ajudante a até 64 blocos: quanto dura a comemoração do JNPC, em segundos (saltos, chifre, foguetes e o agradecimento). 0 = sem comemoração.")
				.defineInRange("sos_celebrate_seconds", 4.0, 0.0, 30.0));
		EVENTS_SOS_CELEBRATE_WAIT_SECONDS = register(builder
				.comment("Depois da comemoração do socorro: segundos que o JNPC fica parado antes de voltar à tarefa ou ir embora.")
				.defineInRange("sos_celebrate_wait_seconds", 3.0, 0.0, 60.0));
		EVENTS_SOS_CELEBRATE_MIN_ROCKETS = register(builder
				.comment("Comemoração do socorro: mínimo de foguetes (sorteado entre o mínimo e o máximo; solta menos se tiver menos; os foguetes são gastos).")
				.defineInRange("sos_celebrate_min_rockets", 1, 0, 64));
		EVENTS_SOS_CELEBRATE_MAX_ROCKETS = register(builder
				.comment("Comemoração do socorro: máximo de foguetes. Com 0 no mínimo e no máximo, só o chifre.")
				.defineInRange("sos_celebrate_max_rockets", 3, 0, 64));
		EVENTS_ROCKET_INTERVAL_SECONDS = register(builder
				.comment("Comemorações do JNPC (Retorno triunfal e Pedido de Socorro): segundos entre um foguete e o seguinte. 0.25 imita o atraso de um jogador humano. O jogo anda em passos de 0.05 s.")
				.defineInRange("rocket_interval_seconds", 0.25, 0.05, 5.0));
		// Mapa do tesouro (evento 3): valores decididos pelo usuário em 2026-12-10 (PROXIMOS_PASSOS.md, evento 3).
		// O raio da busca do tesouro fica na loot table im_still_here:events/treasure_map (search_radius), não aqui.
		EVENTS_TREASURE_MAP_ENABLED = register(builder
				.comment("Mapa do tesouro: na expedição a um naufrágio ou ruína do oceano (tag im_still_here:jnpc_treasure_map_places), se os baús não deram um mapa novo, o JNPC ainda pode achar um.",
						"Os mapas que os baús do jogo dão não dependem desta chave (são regra do jogo).")
				.define("treasure_map_enabled", true));
		EVENTS_TREASURE_MAP_CHANCE = register(builder
				.comment("Mapa do tesouro: chance por expedição (sorteada uma vez, com a semente da sessão longe). 0.15 = 15%.")
				.defineInRange("treasure_map_chance", 0.15, 0.0, 1.0));
		EVENTS_TREASURE_MAP_COOLDOWN_HOURS = register(builder
				.comment("Mapa do tesouro: horas (com o servidor ligado) entre dois mapas do mesmo JNPC achados por este evento. Busca sem tesouro ou tesouro repetido não gasta o cooldown.")
				.defineInRange("treasure_map_cooldown_hours", 6.0, 0.0, 10000.0));
		// Acampamento (evento 4): valores decididos pelo usuário em 2026-12-10 (PROXIMOS_PASSOS.md, evento 4).
		EVENTS_CAMP_ENABLED = register(builder
				.comment("Acampamento: longe, numa noite de trabalho da expedição, o JNPC acampa até o fim da noite: luta menos e recupera vida gastando pouca comida (o trabalho fica parado e a expedição termina mais tarde).")
				.define("camp_enabled", true));
		EVENTS_CAMP_CHANCE = register(builder
				.comment("Acampamento: chance em cada noite de trabalho da expedição (sorteada com a semente da sessão longe). 0.2 = 20%. No máximo 1 por sessão.")
				.defineInRange("camp_chance", 0.2, 0.0, 1.0));
		EVENTS_CAMP_COOLDOWN_HOURS = register(builder
				.comment("Acampamento: horas (com o servidor ligado) entre dois acampamentos do mesmo JNPC.")
				.defineInRange("camp_cooldown_hours", 6.0, 0.0, 10000.0));
		EVENTS_CAMP_FIGHT_MULTIPLIER = register(builder
				.comment("Acampamento: a frequência das lutas longe é multiplicada por este valor enquanto o JNPC acampa. 0.25 = um quarto das lutas; 0 = nenhuma luta; 1 = como fora do acampamento.")
				.defineInRange("camp_fight_multiplier", 0.25, 0.0, 1.0));
		EVENTS_CAMP_HEAL_COST_FACTOR = register(builder
				.comment("Acampamento: quanto do cansaço da regra do jogo cada ponto de vida recuperado custa. 0.5 = metade (a mesma comida cura o dobro de vida); 1 = como no jogo.")
				.defineInRange("camp_heal_cost_factor", 0.5, 0.0, 1.0));
		EVENTS_CAMP_HEAL_INTERVAL_TICKS = register(builder
				.comment("Acampamento: de quantos em quantos ticks volta 1 ponto de vida (20 ticks = 1 s; no jogo, a regeneração lenta é a cada 80). Com a fome cheia e saturação, vale a regeneração rápida do jogo (a cada 10).")
				.defineInRange("camp_heal_interval_ticks", 40, 10, 1200));
		// Contratempos (evento 5): valores decididos pelo usuário em 2026-12-10 (PROXIMOS_PASSOS.md, evento 5).
		// Cada tipo (tempestade e se perder) tem o seu limite de 1 por sessão e o seu cooldown.
		EVENTS_MISHAP_STORM_ENABLED = register(builder
				.comment("Tempestade: quando uma trovoada de verdade começa no mundo, o JNPC trabalhando no lugar da expedição pode se abrigar e parar de trabalhar enquanto ela durar (a expedição termina mais tarde).",
						"Dormir ou /weather clear não encurtam a tempestade do JNPC: uma vez começada, ela fica no cálculo.")
				.define("mishap_storm_enabled", true));
		EVENTS_MISHAP_STORM_CHANCE = register(builder
				.comment("Tempestade: chance de cada trovoada real pegar o JNPC. 0.3 = 30%. No máximo 1 tempestade por sessão.")
				.defineInRange("mishap_storm_chance", 0.3, 0.0, 1.0));
		EVENTS_MISHAP_STORM_MAX_MINUTES = register(builder
				.comment("Tempestade: teto da duração, em minutos (a trovoada natural do jogo dura de 3 a 13 min). Corta trovoadas criadas por comando com tempo enorme.")
				.defineInRange("mishap_storm_max_minutes", 13.0, 0.5, 120.0));
		EVENTS_MISHAP_STORM_COOLDOWN_HOURS = register(builder
				.comment("Tempestade: horas (com o servidor ligado) entre duas tempestades do mesmo JNPC.")
				.defineInRange("mishap_storm_cooldown_hours", 4.0, 0.0, 10000.0));
		EVENTS_MISHAP_STORM_FIGHT_MULTIPLIER = register(builder
				.comment("Tempestade: a frequência das lutas longe é multiplicada por este valor enquanto o JNPC está abrigado. 0.5 = metade; 0 = nenhuma; 1 = como fora da tempestade.")
				.defineInRange("mishap_storm_fight_multiplier", 0.5, 0.0, 1.0));
		EVENTS_MISHAP_LOST_ENABLED = register(builder
				.comment("Se perder: nas viagens da expedição (ida e volta) e na volta para casa, o JNPC pode se perder e a viagem demora mais (mais fome de andar e mais chance de luta). A viagem de depósito fica de fora.")
				.define("mishap_lost_enabled", true));
		EVENTS_MISHAP_LOST_CHANCE = register(builder
				.comment("Se perder: chance em cada viagem (sorteada na partida). 0.05 = 5%. No máximo 1 por sessão.")
				.defineInRange("mishap_lost_chance", 0.05, 0.0, 1.0));
		EVENTS_MISHAP_LOST_UNKNOWN_MULTIPLIER = register(builder
				.comment("Se perder: a chance é multiplicada por este valor nas viagens de ida e volta das terras desconhecidas. 3 = o triplo.")
				.defineInRange("mishap_lost_unknown_multiplier", 3.0, 1.0, 100.0));
		EVENTS_MISHAP_LOST_EXTRA_MIN = register(builder
				.comment("Se perder: a viagem fica de mishap_lost_extra_min a mishap_lost_extra_max mais longa (sorteado). 0.25 = 25% a mais.")
				.defineInRange("mishap_lost_extra_min", 0.25, 0.0, 10.0));
		EVENTS_MISHAP_LOST_EXTRA_MAX = register(builder
				.comment("Se perder: maior fração a mais na viagem (ver mishap_lost_extra_min). Se ficar menor que o mínimo, vale o mínimo.")
				.defineInRange("mishap_lost_extra_max", 0.75, 0.0, 10.0));
		EVENTS_MISHAP_LOST_MIN_MINUTES = register(builder
				.comment("Se perder: o tempo a mais nunca é menor que isto, em minutos (uma viagem curta também atrasa de verdade).")
				.defineInRange("mishap_lost_min_minutes", 2.0, 0.0, 600.0));
		EVENTS_MISHAP_LOST_MAX_MINUTES = register(builder
				.comment("Se perder: o tempo a mais nunca passa disto, em minutos. Se ficar menor que o piso, vale o piso.")
				.defineInRange("mishap_lost_max_minutes", 30.0, 0.0, 600.0));
		EVENTS_MISHAP_LOST_COOLDOWN_HOURS = register(builder
				.comment("Se perder: horas (com o servidor ligado) entre duas vezes que o mesmo JNPC se perde.")
				.defineInRange("mishap_lost_cooldown_hours", 4.0, 0.0, 10000.0));
		EVENTS_EXPLORATION_FIND_ENABLED = register(builder
				.comment("Achado de exploração (evento 6): longe, trabalhando perto de uma estrutura já desbloqueada por algum jogador, o JNPC acha uma pilha de itens sorteada da loot table real de um baú dela (nenhum baú do mundo é tocado).")
				.define("exploration_find_enabled", true));
		EVENTS_EXPLORATION_FIND_CHANCE = register(builder
				.comment("Achado de exploração: chance por hora de trabalho longe. Numa sessão longe com H horas de trabalho, a chance é 1 - (1 - chance)^H (ex.: 0.06 → 6% em 1 h, ~27% em 5 h).")
				.defineInRange("exploration_find_chance", 0.06, 0.0, 1.0));
		EVENTS_EXPLORATION_FIND_COOLDOWN_HOURS = register(builder
				.comment("Achado de exploração: horas (com o servidor ligado) entre dois achados do mesmo JNPC.")
				.defineInRange("exploration_find_cooldown_hours", 6.0, 0.0, 10000.0));
		EVENTS_EXPLORATION_FIND_RADIUS = register(builder
				.comment("Achado de exploração: distância máxima, em blocos, entre o ponto de trabalho longe e a estrutura (mesma dimensão).")
				.defineInRange("exploration_find_radius", 128, 16, 1024));
		EVENTS_EXCAVATION_ENABLED = register(builder
				.comment("Escavação (evento 7): longe, com um pincel no inventário (tag im_still_here:jnpc_brushes) e perto de uma estrutura conhecida com blocos suspeitos (areia ou cascalho), o JNPC escava alguns deles: cada bloco é um sorteio da loot table de arqueologia real gravada na foto da estrutura. Nenhum bloco do mundo é tocado; o pincel se gasta de verdade.")
				.define("excavation_enabled", true));
		EVENTS_EXCAVATION_CHANCE = register(builder
				.comment("Escavação: chance por hora de trabalho longe. Numa sessão longe com H horas de trabalho, a chance é 1 - (1 - chance)^H (ex.: 0.10 → 10% em 1 h, ~41% em 5 h).")
				.defineInRange("excavation_chance", 0.10, 0.0, 1.0));
		EVENTS_EXCAVATION_COOLDOWN_HOURS = register(builder
				.comment("Escavação: horas (com o servidor ligado) entre duas escavações do mesmo JNPC.")
				.defineInRange("excavation_cooldown_hours", 6.0, 0.0, 10000.0));
		EVENTS_EXCAVATION_RADIUS = register(builder
				.comment("Escavação: distância máxima, em blocos, entre o ponto de trabalho longe e a estrutura (mesma dimensão). A estrutura da própria expedição também vale.")
				.defineInRange("excavation_radius", 128, 16, 1024));
		EVENTS_EXCAVATION_MAX_BLOCKS = register(builder
				.comment("Escavação: máximo de blocos escavados de uma vez (o número é sorteado de 1 até este valor, sem passar dos blocos da foto nem do que o pincel aguenta; 1 ponto de durabilidade por bloco, como no jogo).")
				.defineInRange("excavation_max_blocks", 3, 1, 64));
		EVENTS_GOLEM_HELP_ENABLED = register(builder
				.comment("Ajuda do golem (evento 8): longe, trabalhando perto de uma vila (estrutura conhecida da tag im_still_here:jnpc_golem_villages ou, nas tarefas na base, uma vila de verdade com camas, sino ou locais de trabalho), um golem de ferro pode entrar numa luta do JNPC, que toma menos dano nela. Nenhum golem do mundo é usado: o mod supõe que a vila tem um.")
				.define("golem_help_enabled", true));
		EVENTS_GOLEM_HELP_CHANCE = register(builder
				.comment("Ajuda do golem: chance em cada luta longe perto de uma vila (nunca na viagem nem contra dragões). O golem ajuda em uma luta por sessão.")
				.defineInRange("golem_help_chance", 0.10, 0.0, 1.0));
		EVENTS_GOLEM_HELP_COOLDOWN_HOURS = register(builder
				.comment("Ajuda do golem: horas (com o servidor ligado) entre duas ajudas ao mesmo JNPC.")
				.defineInRange("golem_help_cooldown_hours", 4.0, 0.0, 10000.0));
		EVENTS_GOLEM_HELP_RADIUS = register(builder
				.comment("Ajuda do golem: distância máxima, em blocos, entre o ponto de trabalho longe e a vila conhecida (mesma dimensão). A vila da própria expedição também vale.")
				.defineInRange("golem_help_radius", 96, 16, 1024));
		EVENTS_GOLEM_HELP_DAMAGE_MULTIPLIER = register(builder
				.comment("Ajuda do golem: o dano que o JNPC toma na luta com o golem é multiplicado por isto (0.5 = metade; soma com o bônus do Pedido de Socorro).")
				.defineInRange("golem_help_damage_multiplier", 0.5, 0.0, 1.0));
		EVENTS_TRIUMPHANT_RETURN_ENABLED = register(builder
				.comment("Retorno triunfal (evento 9): ao vivo, o JNPC chega à base depois de uma boa exploração e, com um jogador real por perto, comemora (saltos agachando, chifre, foguetes e uma fala); os aldeões perto comemoram junto. Não conta para o teto de eventos por sessão (max_per_session).")
				.define("triumphant_return_enabled", true));
		EVENTS_TRIUMPHANT_RETURN_CHANCE = register(builder
				.comment("Retorno triunfal: chance em cada chegada ao vivo à base que cumpre as condições de boa exploração. No máximo 1 por sessão.")
				.defineInRange("triumphant_return_chance", 0.5, 0.0, 1.0));
		EVENTS_TRIUMPHANT_RETURN_COOLDOWN_HOURS = register(builder
				.comment("Retorno triunfal: horas (com o servidor ligado) entre dois Retornos triunfais do mesmo JNPC.")
				.defineInRange("triumphant_return_cooldown_hours", 2.0, 0.0, 10000.0));
		EVENTS_TRIUMPHANT_RETURN_MIN_ITEMS = register(builder
				.comment("Retorno triunfal: itens mínimos trazidos por uma expedição para ela contar como boa (também conta se teve outro evento ou foi nas terras desconhecidas).")
				.defineInRange("triumphant_return_min_items", 32, 1, 100000));
		EVENTS_TRIUMPHANT_RETURN_MIN_STACKS = register(builder
				.comment("Retorno triunfal: na volta para casa de um trabalho longe (minerar, coletar, caçar...), pilhas cheias mínimas de UM mesmo item na bolsa de expedição (pilha cheia = o tamanho máximo daquele item). Viagem de depósito não conta.")
				.defineInRange("triumphant_return_min_stacks", 4, 1, 1000));
		EVENTS_TRIUMPHANT_RETURN_MAX_ROCKETS = register(builder
				.comment("Retorno triunfal: máximo de foguetes do JNPC soltos em sequência na comemoração (os foguetes são gastos; sem foguetes, só o chifre).")
				.defineInRange("triumphant_return_max_rockets", 6, 0, 64));
		EVENTS_TRIUMPHANT_RETURN_PAUSE_SECONDS = register(builder
				.comment("Retorno triunfal: quanto dura a comemoração, em segundos (os saltos, o chifre, os foguetes e a fala cabem nela).")
				.defineInRange("triumphant_return_pause_seconds", 4.0, 2.0, 30.0));
		EVENTS_TRIUMPHANT_RETURN_WITNESS_DISTANCE = register(builder
				.comment("Retorno triunfal: só acontece com um jogador real a até esta distância (blocos) do JNPC na chegada; a fala vai para os jogadores nessa distância. 64 = a distância em que o foguete chega ao cliente.")
				.defineInRange("triumphant_return_witness_distance", 64, 8, 256));
		EVENTS_TRIUMPHANT_RETURN_VILLAGER_RADIUS = register(builder
				.comment("Retorno triunfal: os aldeões (tag im_still_here:jnpc_celebrating_villagers) a até esta distância (blocos) comemoram junto; 0 = nenhum.")
				.defineInRange("triumphant_return_villager_radius", 16, 0, 64));
		EVENTS_GREETING_ENABLED = register(builder
				.comment("Saudação (evento 10): ao vivo, um jogador real chega perto do JNPC e ele para, olha, agacha, acena e diz uma fala (falas greeting, greeting_again e greeting_reply do jnpc_messages). Não conta para o teto de eventos por sessão (max_per_session).")
				.define("greeting_enabled", true));
		EVENTS_GREETING_CHANCE = register(builder
				.comment("Saudação: chance de o JNPC cumprimentar um jogador que entra no raio (greeting_distance). Quando é o jogador que cumprimenta primeiro (agachando), o JNPC sempre responde.")
				.defineInRange("greeting_chance", 0.4, 0.0, 1.0));
		EVENTS_GREETING_DISTANCE = register(builder
				.comment("Saudação: raio, em blocos, em que o JNPC nota o jogador que chega (também vale para a encarada e para o cumprimento do jogador).")
				.defineInRange("greeting_distance", 8, 2, 32));
		EVENTS_GREETING_PLAYER_COOLDOWN_MINUTES = register(builder
				.comment("Saudação: minutos (com o servidor ligado) entre duas saudações do mesmo JNPC ao mesmo jogador.")
				.defineInRange("greeting_player_cooldown_minutes", 20.0, 0.0, 100000.0));
		EVENTS_GREETING_ANY_JNPC_COOLDOWN_MINUTES = register(builder
				.comment("Saudação: minutos entre saudações de QUALQUER JNPC ao mesmo jogador (para vários JNPCs numa base não cumprimentarem ao mesmo tempo).")
				.defineInRange("greeting_any_jnpc_cooldown_minutes", 1.0, 0.0, 100000.0));
		EVENTS_GREETING_MAX_PER_SESSION = register(builder
				.comment("Saudação: máximo de saudações começadas pelo JNPC numa sessão (as respostas ao cumprimento do jogador ficam fora).")
				.defineInRange("greeting_max_per_session", 10, 0, 1000));
		EVENTS_GREETING_PAUSE_SECONDS = register(builder
				.comment("Saudação: quanto dura a saudação, em segundos (os agachos, os acenos, o escudo e a fala cabem nela).")
				.defineInRange("greeting_pause_seconds", 3.0, 1.0, 30.0));
		EVENTS_GREETING_MIN_CROUCHES = register(builder
				.comment("Saudação: menor número de agachos (sorteado entre min e max a cada saudação).")
				.defineInRange("greeting_min_crouches", 2, 0, 20));
		EVENTS_GREETING_MAX_CROUCHES = register(builder
				.comment("Saudação: maior número de agachos (se menor que o mínimo, vale o mínimo).")
				.defineInRange("greeting_max_crouches", 6, 0, 20));
		EVENTS_GREETING_HEAR_DISTANCE = register(builder
				.comment("Saudação: a fala vai, no formato de chat de jogador, para os jogadores reais a até esta distância (blocos).")
				.defineInRange("greeting_hear_distance", 16, 2, 256));
		EVENTS_GREETING_STARE_SECONDS = register(builder
				.comment("Saudação: um jogador agachado não é cumprimentado; se o JNPC estiver no campo de visão dele, o JNPC o encara por estes segundos e volta à atividade.")
				.defineInRange("greeting_stare_seconds", 5.0, 0.0, 60.0));
		EVENTS_GREETING_STARE_COOLDOWN_MINUTES = register(builder
				.comment("Saudação: minutos entre duas encaradas do mesmo JNPC no mesmo jogador agachado.")
				.defineInRange("greeting_stare_cooldown_minutes", 1.0, 0.0, 100000.0));
		EVENTS_GREETING_REPLY_CROUCHES = register(builder
				.comment("Saudação: quantas vezes o jogador agacha e levanta, rápido, para o JNPC entender como um cumprimento e responder (1 resposta por jogador cada vez que o JNPC entra no mundo).")
				.defineInRange("greeting_reply_crouches", 3, 1, 20));
		EVENTS_GREETING_REPLY_WINDOW_SECONDS = register(builder
				.comment("Saudação: em quantos segundos os agachos do jogador precisam acontecer para contar como cumprimento.")
				.defineInRange("greeting_reply_window_seconds", 2.0, 0.5, 10.0));
		EVENTS_GREETING_REPLY_WAIT_SECONDS = register(builder
				.comment("Saudação: se o JNPC está comendo ou fora do chão quando o jogador o cumprimenta, por quantos segundos ele guarda o cumprimento para responder quando terminar (0 = não guarda).")
				.defineInRange("greeting_reply_wait_seconds", 10.0, 0.0, 60.0));
		builder.pop();

		builder.comment("Radar (FERRAMENTA DE DEBUG, fora do release): para ver o que os JNPCs longe dos jogadores estão fazendo. O servidor grava um arquivo com a posição e o estado dos JNPCs, lido pela página tools/radar/radar.html do repositório, fora do jogo. Arquivo: <mundo>/im_still_here/radar/radar.json.").push("radar");
		RADAR_ENABLED = register(builder
				.comment("Grava o arquivo do radar. Desligado por padrão: o arquivo mostra onde estão os JNPCs e as bases.")
				.define("enabled", false));
		RADAR_INTERVAL_SECONDS = register(builder
				.comment("De quantos em quantos segundos o arquivo do radar é regravado.")
				.defineInRange("interval_seconds", 2.0, 1.0, 60.0));
		RADAR_HIDE_COORDINATES = register(builder
				.comment("Privacidade: desloca todas as posições (X e Z) por um valor sorteado a cada início do servidor. As distâncias entre as coisas continuam certas, mas as coordenadas reais das bases ficam escondidas.")
				.define("hide_coordinates", true));
		RADAR_SHOW_NAMES = register(builder
				.comment("Privacidade: mostra os nomes dos jogadores. Desligado, eles viram \"JNPC 1\", \"Jogador 1\"...")
				.define("show_names", true));
		RADAR_INCLUDE_PLAYERS = register(builder
				.comment("Mostra também os jogadores reais (online) no radar.")
				.define("include_players", true));
		RADAR_HISTORY = register(builder
				.comment("Guarda também um histórico (history.jsonl, uma linha por gravação) para o replay da página. Cresce cerca de 1 KB por gravação: ligue só para gravar material.")
				.define("history", false));
		builder.pop();

		SPEC = builder.build();
	}

	/** Construtor privado: a classe só tem campos e métodos estáticos. */
	private ImStillHereConfig() {
	}

	/**
	 * Anota uma chave recém-definida no índice usado pelo comando.
	 *
	 * <p>A área e o nome vêm do "caminho" da chave dentro do arquivo: ["follow", "defend_range"].
	 *
	 * @param value a chave criada pelo builder
	 * @param <T> o tipo da chave (IntValue, BooleanValue...)
	 * @return a mesma chave, para poder ser guardada no campo numa linha só
	 */
	private static <T extends ModConfigSpec.ConfigValue<?>> T register(T value) {
		List<String> path = value.getPath();
		// Caminho sempre com 2 partes (seção.chave), porque toda chave é definida dentro de um push.
		String area = path.get(0);
		String key = path.get(path.size() - 1);
		ENTRIES.computeIfAbsent(area, unused -> new LinkedHashMap<>()).put(key, value);
		return value;
	}

	/**
	 * Índice das chaves por área, para o comando /ish.
	 *
	 * @return mapa somente leitura: área → (nome da chave → chave)
	 */
	public static Map<String, Map<String, ModConfigSpec.ConfigValue<?>>> entries() {
		return Collections.unmodifiableMap(ENTRIES);
	}

	/**
	 * Converte uma chave em segundos para ticks do jogo (20 ticks = 1 segundo), arredondando. Usado pelas
	 * chaves da etapa 7 que eram constantes em ticks no código (ex.: combat.give_up_seconds).
	 *
	 * @param seconds a chave em segundos
	 * @return o valor atual em ticks (nunca negativo)
	 */
	public static int ticks(ModConfigSpec.DoubleValue seconds) {
		return (int) Math.max(0L, Math.round(seconds.get() * 20.0));
	}

	/**
	 * Raio padrão da patrulha já limitado pelo raio máximo (o host pode ter posto um padrão maior
	 * que o máximo; nesse caso vale o máximo).
	 *
	 * @return raio em blocos
	 */
	public static int patrolDefaultRadius() {
		return Math.min(PATROL_DEFAULT_RADIUS.get(), PATROL_MAX_RADIUS.get());
	}

	/**
	 * Raio padrão de minerar/coletar já limitado pelo raio máximo (como em patrolDefaultRadius).
	 *
	 * @return raio em blocos
	 */
	public static int gatherDefaultRadius() {
		return Math.min(GATHER_DEFAULT_RADIUS.get(), GATHER_MAX_RADIUS.get());
	}

	/**
	 * Validador dos itens da lista de dimensões: precisa ser um texto no formato de id
	 * ("namespace:caminho"). Itens inválidos são descartados pelo NeoForge, com aviso no log.
	 *
	 * @param value o item lido do arquivo
	 * @return true se for um id válido
	 */
	private static boolean isIdentifier(Object value) {
		return value instanceof String text && ResourceLocation.tryParse(text) != null;
	}
}
