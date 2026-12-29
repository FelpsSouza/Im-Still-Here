/*
 * SosEvents.java: o Pedido de Socorro (Fase 6, evento 1): nascimento, andamento e fim.
 *
 * A IDEIA (decisões do usuário, 2026-12-09; PROXIMOS_PASSOS.md, Fase 6, evento 1): o JNPC estava longe,
 * no meio da viagem ou do trabalho, e foi emboscado; um jogador por perto pode ajudar. O pedido nasce
 * como DADOS (SosEvent); só quando um jogador real chega perto o JNPC e os monstros aparecem.
 *
 * O CICLO DE UM PEDIDO:
 *   nasce (situação A no encontro, B no sorteio longe) → WAITING (dados; expira se ninguém chegar)
 *   → alguém chega à distância de revelação → ACTIVE (emboscada no mundo, luta real)
 *   → fim: sucesso, morte do JNPC, abandono, jogador do JNPC entrando, expirado ou cancelado.
 * Todo fim passa por end(): tira o pedido da lista e deixa o registro para o Diário de Expedição.
 *
 * SITUAÇÃO A (onMeet): um jogador real chega perto do JNPC longe (ou no caminho de casa) e o faz voltar
 * ao mundo (FarSimulation). Nessa hora há a chance events.sos_meet_chance (20% = 1 em cada 5 encontros)
 * de o JNPC estar sendo emboscado. O JNPC já está no mundo, no lugar dele; os monstros nascem quando um
 * jogador chega à distância de revelação.
 *
 * SITUAÇÃO B (startFar, revealFar): a cada events.sos_check_minutes de cada JNPC longe, a chance
 * events.sos_far_chance de ele pedir socorro perto de um jogador escolhido (mesma dimensão, fora do
 * espectador e do cooldown de ajudante; peso maior no mesmo bioma), num ponto a 128-224 blocos dele. O
 * JNPC continua em dados no lugar dele até alguém chegar ao ponto; então aparece ali, com a emboscada.
 * Depois, ao sair do mundo, ele volta a ser dados no LUGAR DE ANTES (posição, perigo e rendimento),
 * guardado em EventSavedData ("returning"): a FarSimulation usa esse lugar na saída, na volta e no login.
 *
 * A EMBOSCADA (startAmbush): os tipos saem do perigo do lugar no horário atual (DangerScanner, as mesmas
 * regras de spawn do jogo: bioma, estrutura, luz), filtrados pela tag im_still_here:jnpc_ambush_mobs; a
 * quantidade, da dificuldade do mundo (events.sos_mobs_*; o dobro do proposto, porque o ajudante é uma
 * "variável incalculável": um jogador habilidoso ou casual, decisão do usuário). De dia, os que queimam no
 * sol ganham capacete (tag im_still_here:jnpc_ambush_helmets) com 0% de chance de cair: o mod não cria
 * itens além das recompensas. Os monstros nascem pelo caminho do NeoForge (FinalizeSpawnEvent), para mods
 * como o Apotheosis agirem neles como em qualquer monstro.
 *
 * MONSTROS DA EMBOSCADA: marcados com a etiqueta de entidade AMBUSH_TAG (gravada no NBT do monstro) e
 * listados no pedido. Enquanto o pedido está ativo, eles não somem sozinhos (MobDespawnEvent); um monstro
 * com a etiqueta que aparece no mundo sem pedido ativo (ex.: depois de um reinício) é tirado do mundo.
 *
 * REINÍCIO DO SERVIDOR (decisão 14): o pedido fica gravado. Mas a luta não sobrevive a um reinício
 * (ninguém está online quando o servidor liga): pedidos ACTIVE e os da situação A (o JNPC estava no
 * mundo) são cancelados sem efeito; os da B ainda em dados continuam e expiram no prazo.
 *
 * CONEXÕES: chamado pelo JnpcManager (tick a cada 1 s, servidor ligado), pela FarSimulation (encontro) e
 * pelos eventos do NeoForge registrados em ImStillHere. Dados em EventSavedData; regras comuns em EventRules.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.ai.SosCelebration;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.DangerProfile;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.JnpcSavedData;
import dev.imstillhere.data.LegacyNameMigration;
import dev.imstillhere.jnpc.ActivityLog;
import dev.imstillhere.jnpc.DangerScanner;
import dev.imstillhere.jnpc.FarCombat;
import dev.imstillhere.jnpc.FarSimulation;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jetbrains.annotations.Nullable;

/**
 * O Pedido de Socorro. Só métodos estáticos.
 */
public final class SosEvents {

	/** A loot table da recompensa do ajudante (data/im_still_here/loot_table/events/sos_reward.json). */
	static final ResourceKey<LootTable> REWARD_TABLE = ResourceKey.create(Registries.LOOT_TABLE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "events/sos_reward"));

	/** Nome usado nos avisos quando o nome do JNPC não é mais conhecido (recompensa entregue depois). */
	private static final String DEFAULT_JNPC_NAME = "um explorador";

	/** O id do evento (tabela da Fase 6): usado nos contadores, no cooldown e nos registros do Diário. */
	public static final String EVENT_ID = "sos";

	/**
	 * Etiqueta de entidade dos monstros da emboscada. ETIQUETA DE ENTIDADE ("tag" do comando /tag): um
	 * texto preso à entidade e gravado no NBT dela. Não confundir com as tags de datapack (listas de tipos).
	 */
	public static final String AMBUSH_TAG = "im_still_here.ambush";

	/**
	 * Diz se o monstro é da emboscada: tem a etiqueta {@link #AMBUSH_TAG} ou a do nome antigo do mod
	 * (monstros gravados num mundo do 0.6.0-alpha, quando o mod se chamava I Still Here).
	 *
	 * @param mob o monstro
	 * @return {@code true} se tiver uma das duas etiquetas
	 */
	private static boolean isAmbushMob(Mob mob) {
		return LegacyNameMigration.hasTag(mob, AMBUSH_TAG, LegacyNameMigration.LEGACY_AMBUSH_TAG);
	}

	/**
	 * Tag de datapack com os tipos de monstro que podem emboscar (só os que também aparecem no perigo do
	 * lugar). Padrão: mortos-vivos, aranhas, bruxa, esqueleto do Wither e blaze. O creeper fica de fora
	 * (explodiria construções perto do jogador) e os illagers também (o JNPC foge deles e não pode haver
	 * raid). Mods acrescentam os seus por datapack.
	 */
	public static final TagKey<EntityType<?>> AMBUSH_MOBS = TagKey.create(Registries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_ambush_mobs"));

	/** Tag de datapack com os capacetes dados de dia aos monstros que queimam no sol (um sorteado). */
	public static final TagKey<Item> AMBUSH_HELMETS = TagKey.create(Registries.ITEM,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_ambush_helmets"));

	/**
	 * Monstros que pegam fogo ao sol (recebem um capacete de dia, ver AMBUSH_HELMETS). Port para a 1.21.1: a
	 * 26.1.2 tinha a tag do jogo minecraft:burn_in_daylight, que não existe na 1.21.1. Esta tag do mod tem os
	 * mesmos monstros da tag da 26.1.2 que existem na 1.21.1; o host pode completá-la por datapack.
	 */
	public static final TagKey<EntityType<?>> BURN_IN_DAYLIGHT = TagKey.create(Registries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_burn_in_daylight"));

	/** Raio (blocos) olhado em volta do JNPC para saber que monstros podem aparecer ali (como na expedição). */
	private static final int AMBUSH_SCAN_RADIUS = 24;

	/** Menor e maior distância (blocos) do JNPC em que os monstros da emboscada nascem. */
	private static final int AMBUSH_MIN_RADIUS = 5;
	/** Ver {@link #AMBUSH_MIN_RADIUS}. */
	private static final int AMBUSH_MAX_RADIUS = 10;

	/** Tentativas de achar chão para cada monstro antes de desistir dele. */
	private static final int AMBUSH_SPOT_TRIES = 10;

	/** Até quantos blocos acima e abaixo do JNPC procurar o chão de um monstro (caverna, morro). */
	private static final int AMBUSH_SPOT_VERTICAL = 6;

	/**
	 * Escala para virar as chances do perigo (frações pequenas, ex.: 0,0032) em pesos inteiros do sorteio.
	 * Só a proporção entre os monstros importa.
	 */
	private static final double WEIGHT_SCALE = 1_000_000.0;

	/** Como um pedido termina; vira o "outcome" do registro do Diário (EventRecord). */
	public enum Outcome {
		/** Todos os monstros morreram e o JNPC sobreviveu. */
		SUCCESS("success"),
		/** O JNPC morreu na luta ao vivo. */
		DIED("died"),
		/** O jogador se afastou no meio da luta; o resto virou conta longe. */
		ABANDONED("abandoned"),
		/** Ninguém chegou a tempo; nada muda para o JNPC. */
		EXPIRED("expired"),
		/** Cancelado (reinício, jogador do JNPC entrou com poucos monstros mortos, sessão acabou). */
		CANCELLED("cancelled");

		/** O texto gravado no registro. */
		final String id;

		/**
		 * @param id o texto gravado no registro
		 */
		Outcome(String id) {
			this.id = id;
		}
	}

	/**
	 * Um tipo de monstro que pode emboscar, com o peso dele no sorteio.
	 *
	 * @param type   o tipo
	 * @param weight o peso (a chance do perigo no horário atual, em escala inteira)
	 */
	private record Candidate(EntityType<?> type, int weight) {
	}

	/**
	 * Sorteia um candidato, com chance proporcional ao peso (quem tem peso 2 sai o dobro de vezes de quem
	 * tem peso 1). Port para a 1.21.1: a 26.1.2 tinha WeightedRandom.getRandomItem com uma função de peso;
	 * a da 1.21.1 só aceita itens do tipo WeightedEntry, por isso a conta é feita aqui.
	 *
	 * @param random    o sorteador do mundo
	 * @param candidates os candidatos
	 * @return o tipo sorteado, ou {@code null} se não há candidato com peso
	 */
	private static @Nullable EntityType<?> pickCandidate(RandomSource random, List<Candidate> candidates) {
		int total = 0;
		for (Candidate candidate : candidates) {
			total += Math.max(0, candidate.weight());
		}
		if (total <= 0) {
			return null;
		}
		int roll = random.nextInt(total);
		for (Candidate candidate : candidates) {
			roll -= Math.max(0, candidate.weight());
			if (roll < 0) {
				return candidate.type();
			}
		}
		return null;
	}

	/** Só métodos estáticos: ninguém cria um SosEvents. */
	private SosEvents() {
	}

	// ---------------------------------------------------------------------------------------------
	// Nascimento
	// ---------------------------------------------------------------------------------------------

	/**
	 * Situação A: um jogador real acabou de fazer o JNPC longe voltar ao mundo. Sorteia se ele estava
	 * sendo emboscado. Chamado pela FarSimulation logo depois de o JNPC voltar.
	 *
	 * <p>ORDEM: as regras comuns (teto da sessão, 1 por sessão, cooldown) vêm ANTES do sorteio da chance,
	 * para um JNPC que já teve o pedido dele não gastar sorteios.
	 *
	 * @param server    o servidor
	 * @param farRecord a ficha da sessão longe que acabou (só o UUID é usado)
	 */
	public static void onMeet(MinecraftServer server, JnpcRecord farRecord) {
		if (!(server.getPlayerList().getPlayer(farRecord.uuid()) instanceof JnpcPlayer jnpc)) {
			return;
		}
		JnpcRecord record = JnpcSavedData.get(server).get(jnpc.getUUID()).orElse(null);
		if (record == null || EventSavedData.get(server).sosOf(jnpc.getUUID()).isPresent()) {
			return;
		}
		ServerLevel level = jnpc.serverLevel();
		long now = server.overworld().getGameTime();
		if (level.getDifficulty() == Difficulty.PEACEFUL
				|| !EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_SOS_ENABLED.get(), 1, now)
				|| level.getRandom().nextDouble() >= ImStillHereConfig.EVENTS_SOS_MEET_CHANCE.get() * dayFactor(level)) {
			return;
		}
		// Sem monstro possível ali agora, nem com os pesos da noite, não há emboscada. O encontro segue normal e o pedido não é gasto.
		if (ambushCandidates(level, jnpc.blockPosition()).isEmpty()) {
			ImStillHere.LOGGER.info("SOS (meet) for the JNPC of {} skipped: no ambush mob can appear here now", record.name());
			return;
		}
		ServerPlayer finder = nearestRealPlayer(level, jnpc.position(), Double.MAX_VALUE);
		create(server, record, SosEvent.Situation.MEET, GlobalPos.of(level.dimension(), jnpc.blockPosition()),
				Optional.ofNullable(finder).map(ServerPlayer::getUUID), Optional.empty(), SosEvent.Kit.NONE, now);
	}

	/**
	 * Cria um pedido em dados e marca as regras comuns (conta na sessão, cooldown sorteado).
	 *
	 * @param server    o servidor
	 * @param record    a ficha do JNPC
	 * @param situation a situação
	 * @param spot      o ponto do pedido
	 * @param target    o jogador escolhido (B) ou quem encontrou (A)
	 * @param restore   o lugar de antes (B) ou vazio (A)
	 * @param kit       o kit de aviso anotado (B) ou {@link SosEvent.Kit#NONE} (A: os avisos olham o inventário)
	 * @param now       o relógio do mundo agora
	 * @return o pedido criado
	 */
	static SosEvent create(MinecraftServer server, JnpcRecord record, SosEvent.Situation situation, GlobalPos spot, Optional<UUID> target,
			Optional<SosEvent.Restore> restore, SosEvent.Kit kit, long now) {
		long expiresAt = now + (long) (ImStillHereConfig.EVENTS_SOS_EXPIRE_MINUTES.get() * EventRules.TICKS_PER_MINUTE);
		SosEvent event = SosEvent.waiting(record.uuid(), record.createdAtMillis(), situation, spot, target, expiresAt, restore, kit);
		EventSavedData.get(server).addSos(event);
		EventRules.markStarted(server, record, EVENT_ID, now + cooldownTicks(server.overworld().getRandom()));
		ImStillHere.LOGGER.info("SOS event ({}) born for the JNPC of {} at {} in {}", situation, record.name(), spot.pos().toShortString(),
				spot.dimension().location());
		return event;
	}

	/**
	 * Sorteia o intervalo até o próximo pedido do mesmo JNPC: de events.sos_cooldown_min_hours a
	 * _max_hours, em horas de servidor ligado (decisão do usuário: sorteado a cada pedido).
	 *
	 * @param random o sorteio
	 * @return o intervalo em ticks
	 */
	private static long cooldownTicks(RandomSource random) {
		double min = ImStillHereConfig.EVENTS_SOS_COOLDOWN_MIN_HOURS.get();
		double max = Math.max(min, ImStillHereConfig.EVENTS_SOS_COOLDOWN_MAX_HOURS.get());
		return (long) ((min + random.nextDouble() * (max - min)) * EventRules.TICKS_PER_HOUR);
	}

	// ---------------------------------------------------------------------------------------------
	// Andamento
	// ---------------------------------------------------------------------------------------------

	/**
	 * Confere os pedidos em andamento. Chamado pelo JnpcManager uma vez por segundo.
	 *
	 * @param server o servidor
	 */
	public static void tick(MinecraftServer server) {
		EventSavedData data = EventSavedData.get(server);
		long now = server.overworld().getGameTime();
		// Cópia: end() mexe na lista.
		for (SosEvent event : List.copyOf(data.sos())) {
			if (event.phase == SosEvent.Phase.WAITING) {
				if (now >= event.expiresAt) {
					// Decisão do usuário (item 8): ninguém chegou, nada muda para o JNPC.
					end(server, event, Outcome.EXPIRED, "");
				} else {
					SosAlerts.tick(server, event);
					tryReveal(server, event);
				}
			} else {
				SosAlerts.tick(server, event);
				tickActive(server, event);
			}
		}
		SosAlerts.forgetEnded(data);
		tickFarChecks(server, now);
	}

	/**
	 * O JNPC está saindo do mundo para virar dados (FarSimulation.goFar): anota o kit de aviso dele
	 * (chifre e foguetes), para um pedido da situação B saber o que ele tem enquanto é só dados.
	 *
	 * @param jnpc o JNPC (ainda no mundo)
	 */
	public static void onGoFar(JnpcPlayer jnpc) {
		EventSavedData.get(jnpc.level().getServer()).putAlertKit(jnpc.getUUID(), SosEvent.Kit.of(jnpc));
	}

	/**
	 * Pedido em dados: revela a emboscada se um jogador real chegou à distância de revelação.
	 *
	 * @param server o servidor
	 * @param event  o pedido (WAITING)
	 */
	private static void tryReveal(MinecraftServer server, SosEvent event) {
		if (event.situation == SosEvent.Situation.MEET) {
			// A: o JNPC já está no mundo. Se ele saiu (todos se afastaram, ele foi para longe de novo),
			// o pedido não tem mais onde acontecer.
			if (!(server.getPlayerList().getPlayer(event.jnpc) instanceof JnpcPlayer jnpc)) {
				end(server, event, Outcome.CANCELLED, "jnpc_left");
				return;
			}
			if (nearestRealPlayer(jnpc.serverLevel(), jnpc.position(), revealDistance(server)) != null) {
				startAmbush(server, event, jnpc);
			}
		}
		if (event.situation == SosEvent.Situation.FAR) {
			revealFar(server, event);
		}
	}

	/**
	 * Situação B: se um jogador real chegou à distância de revelação do ponto do pedido, o JNPC (em dados no
	 * lugar dele) aparece ali, já cercado pela emboscada. A única exceção à regra "nunca puxar o JNPC para
	 * perto de um jogador" (decisão do usuário).
	 *
	 * <p>ORDEM: (1) confere que o JNPC continua em dados (se alguém o encontrou no lugar dele, ou a sessão
	 * longe acabou, o pedido é cancelado); (2) acha o chão no ponto, só com o jogador perto (chunks
	 * carregados); (3) confere de novo a distância em 3D (o jogador pode estar numa caverna embaixo);
	 * (4) grava o lugar de antes e só então traz o JNPC (o tempo longe é aplicado até agora); (5) tira os
	 * foguetes gastos nos avisos; (6) cria a emboscada.
	 *
	 * @param server o servidor
	 * @param event  o pedido (WAITING, situação B)
	 */
	private static void revealFar(MinecraftServer server, SosEvent event) {
		JnpcRecord record = JnpcSavedData.get(server).get(event.jnpc).orElse(null);
		if (record == null || !record.isFar() || server.getPlayerList().getPlayer(event.jnpc) != null) {
			end(server, event, Outcome.CANCELLED, "jnpc_moved");
			return;
		}
		ServerLevel level = server.getLevel(event.spot.dimension());
		if (level == null) {
			end(server, event, Outcome.CANCELLED, "no_level");
			return;
		}
		double reveal = revealDistance(server);
		// Primeiro um teste barato, só na horizontal: a altura do ponto ainda é um palpite.
		if (nearestRealPlayer(level, Vec3.atBottomCenterOf(event.spot.pos()), reveal, true) == null) {
			return;
		}
		BlockPos ground = FarSimulation.safeGround(level, event.spot.pos());
		if (ground == null) {
			return; // nenhum chão seguro em volta (água, lava): tenta de novo no próximo segundo, até expirar
		}
		Vec3 at = Vec3.atBottomCenterOf(ground);
		if (nearestRealPlayer(level, at, reveal) == null) {
			return;
		}
		event.spot = GlobalPos.of(level.dimension(), ground);
		EventSavedData data = EventSavedData.get(server);
		event.restore.ifPresent(restore -> data.putReturning(event.jnpc, restore));
		if (!FarSimulation.bringBackAt(server, record, at)
				|| !(server.getPlayerList().getPlayer(event.jnpc) instanceof JnpcPlayer jnpc)) {
			data.removeReturning(event.jnpc);
			end(server, event, Outcome.CANCELLED, "spawn_failed");
			return;
		}
		SosAlerts.consumeRockets(jnpc, event.kit.used());
		event.kit = SosEvent.Kit.NONE; // daqui em diante os avisos olham o inventário dele
		data.setDirty();
		ImStillHere.LOGGER.info("SOS (far): the JNPC of {} appears at {} with a player nearby", record.name(), ground.toShortString());
		startAmbush(server, event, jnpc);
	}

	// ---------------------------------------------------------------------------------------------
	// Situação B: o sorteio longe
	// ---------------------------------------------------------------------------------------------

	/**
	 * Quanto a chance de emboscada muda pelo horário: de dia, events.sos_day_chance_multiplier (0.5 = metade);
	 * de noite, 1. Vale nas duas situações e em QUALQUER lugar, também em cavernas (decisão do usuário,
	 * 2026-12-28): na situação B o ponto do pedido nem existe na hora do sorteio, e uma regra só pelo relógio é
	 * fácil de prever. O Nether e o Fim usam o relógio do mundo principal, como no resto do mod.
	 *
	 * @param level a dimensão do JNPC, ou {@code null} se ela não existe mais (vale 1; o pedido é recusado depois)
	 * @return o multiplicador da chance
	 */
	private static double dayFactor(@Nullable ServerLevel level) {
		return level == null || FarCombat.isNightClock(level.getDayTime()) ? 1.0 : ImStillHereConfig.EVENTS_SOS_DAY_CHANCE_MULTIPLIER.get();
	}

	/** Próximo sorteio da situação B de cada JNPC longe (relógio do mundo), só na memória. */
	private static final java.util.Map<UUID, Long> NEXT_FAR_CHECK = new java.util.HashMap<>();

	/**
	 * Os sorteios da situação B: a cada events.sos_check_minutes de cada JNPC longe, a chance
	 * events.sos_far_chance. Chamado pelo tick (1 vez por segundo).
	 *
	 * @param server o servidor
	 * @param now    o relógio do mundo
	 */
	private static void tickFarChecks(MinecraftServer server, long now) {
		long interval = Math.max(1L, (long) (ImStillHereConfig.EVENTS_SOS_CHECK_MINUTES.get() * EventRules.TICKS_PER_MINUTE));
		java.util.Set<UUID> far = new java.util.HashSet<>();
		for (JnpcRecord record : List.copyOf(JnpcSavedData.get(server).all())) {
			if (!record.isFar()) {
				continue;
			}
			far.add(record.uuid());
			// O primeiro sorteio é um intervalo inteiro depois de o JNPC ser visto longe.
			long next = NEXT_FAR_CHECK.computeIfAbsent(record.uuid(), unused -> now + interval);
			if (now < next) {
				continue;
			}
			NEXT_FAR_CHECK.put(record.uuid(), now + interval);
			ServerLevel level = record.farPos().map(pos -> server.getLevel(pos.dimension())).orElse(null);
			if (server.overworld().getRandom().nextDouble() < ImStillHereConfig.EVENTS_SOS_FAR_CHANCE.get() * dayFactor(level)) {
				String why = startFar(server, record, null, false);
				if (why != null) {
					ImStillHere.LOGGER.debug("SOS (far) roll for the JNPC of {} won but no event: {}", record.name(), why);
				}
			}
		}
		NEXT_FAR_CHECK.keySet().retainAll(far); // esquece quem não está mais longe
	}

	/**
	 * Faz nascer um pedido da situação B para um JNPC longe: escolhe o jogador e o ponto.
	 *
	 * <p>REGRAS (decisões do usuário): só jogadores reais na MESMA DIMENSÃO do JNPC, fora do espectador e
	 * fora do cooldown de ajudante (eles não ganhariam nada); quem está num bioma igual ao do lugar do JNPC
	 * pesa events.sos_same_place_weight (3) no sorteio. O ponto fica a events.sos_min_distance a
	 * _max_distance blocos do jogador (128 a 224): longe o bastante para não ver o JNPC de imediato, perto o
	 * bastante para ouvir o chifre (256). Só o bioma é comparado (não a estrutura): o bioma do lugar do JNPC
	 * sai do gerador do mundo sem carregar o chunk; saber a estrutura exigiria carregá-lo.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC (longe)
	 * @param forced o jogador escolhido à mão (comando de teste), ou {@code null} para sortear
	 * @param force  {@code true} = comando de teste: ignora o teto da sessão, o 1 por sessão e o cooldown
	 * @return {@code null} se o pedido nasceu; senão, o motivo (para o log e o comando)
	 */
	public static @Nullable String startFar(MinecraftServer server, JnpcRecord record, @Nullable ServerPlayer forced, boolean force) {
		if (!record.isFar()) {
			return "o JNPC não está longe (só dados)";
		}
		EventSavedData data = EventSavedData.get(server);
		if (data.sosOf(record.uuid()).isPresent()) {
			return "o JNPC já tem um pedido em andamento";
		}
		if (server.getPlayerList().getPlayer(record.uuid()) != null || dev.imstillhere.jnpc.JnpcManager.isLoggingIn(server, record.uuid())) {
			return "o jogador do JNPC está entrando";
		}
		GlobalPos farPos = record.farPos().orElseThrow();
		ServerLevel level = server.getLevel(farPos.dimension());
		long now = server.overworld().getGameTime();
		if (level == null || level.getDifficulty() == Difficulty.PEACEFUL) {
			return "dimensão inexistente ou modo pacífico";
		}
		if (!force && !EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_SOS_ENABLED.get(), 1, now)) {
			return "regras comuns (teto da sessão, 1 por sessão ou cooldown)";
		}
		// Precisa haver monstro de emboscada possível no lugar do JNPC (o perigo anotado na saída), no horário
		// atual. Na revelação, o perigo de verdade do ponto do pedido é olhado de novo.
		if (!force && !hasAmbushDanger(record.danger(), FarCombat.isNightClock(level.getDayTime()))) {
			return "nenhum monstro de emboscada possível no lugar do JNPC agora";
		}
		ServerPlayer target = forced != null ? forced : chooseTarget(server, level, farPos, now);
		if (target == null) {
			return "nenhum jogador que possa receber o pedido nesta dimensão";
		}
		if (!target.level().dimension().equals(farPos.dimension())) {
			return "o jogador está em outra dimensão";
		}
		SosEvent.Restore restore = restoreOf(server, record).orElse(null);
		if (restore == null) {
			return "não foi possível ler o lugar do JNPC no .dat";
		}
		RandomSource random = level.getRandom();
		int min = ImStillHereConfig.EVENTS_SOS_MIN_DISTANCE.get();
		int max = Math.max(min, ImStillHereConfig.EVENTS_SOS_MAX_DISTANCE.get());
		double angle = random.nextDouble() * Math.PI * 2.0;
		double distance = min + random.nextDouble() * (max - min);
		BlockPos spot = BlockPos.containing(target.getX() + Math.cos(angle) * distance, target.getY(), target.getZ() + Math.sin(angle) * distance);
		create(server, record, SosEvent.Situation.FAR, GlobalPos.of(level.dimension(), spot), Optional.of(target.getUUID()), Optional.of(restore),
				data.alertKit(record.uuid()), now);
		ImStillHere.LOGGER.info("SOS (far): the JNPC of {} calls for help near {} ({} blocks away, at {})", record.name(), target.getScoreboardName(),
				(int) distance, spot.toShortString());
		return null;
	}

	/**
	 * Diz se o perigo anotado tem algum monstro de emboscada no horário.
	 *
	 * @param danger o perigo do lugar do JNPC
	 * @param night  {@code true} de noite
	 * @return {@code true} se há
	 */
	private static boolean hasAmbushDanger(DangerProfile danger, boolean night) {
		for (DangerProfile.Entry entry : danger.entries()) {
			EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(entry.mob()).orElse(null);
			// De dia valem também os monstros da noite (mesma regra de ambushCandidates).
			if (type != null && type.builtInRegistryHolder().is(AMBUSH_MOBS) && (entry.night() > 0.0F || (!night && entry.day() > 0.0F))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Escolhe o jogador que recebe o pedido da situação B (regras em {@link #startFar}).
	 *
	 * @param server o servidor
	 * @param level  a dimensão do JNPC
	 * @param farPos o lugar do JNPC
	 * @param now    o relógio do mundo
	 * @return o jogador, ou {@code null} se ninguém pode
	 */
	private static @Nullable ServerPlayer chooseTarget(MinecraftServer server, ServerLevel level, GlobalPos farPos, long now) {
		EventSavedData data = EventSavedData.get(server);
		// getNoiseBiome NÃO carrega o chunk: lê do chunk se ele estiver carregado, senão do gerador do mundo.
		var jnpcBiome = level.getNoiseBiome(QuartPos.fromBlock(farPos.pos().getX()), QuartPos.fromBlock(farPos.pos().getY()),
				QuartPos.fromBlock(farPos.pos().getZ())).unwrapKey();
		List<ServerPlayer> players = new ArrayList<>();
		List<Integer> weights = new ArrayList<>();
		int samePlaceWeight = (int) Math.round(ImStillHereConfig.EVENTS_SOS_SAME_PLACE_WEIGHT.get());
		for (ServerPlayer player : level.players()) {
			if (player instanceof JnpcPlayer || player.isSpectator() || data.helperReadyAt(player.getUUID()) > now) {
				continue;
			}
			boolean samePlace = jnpcBiome.isPresent() && jnpcBiome.equals(level.getBiome(player.blockPosition()).unwrapKey());
			players.add(player);
			weights.add(samePlace ? samePlaceWeight : 1);
		}
		if (players.isEmpty()) {
			return null;
		}
		int total = weights.stream().mapToInt(Integer::intValue).sum();
		int roll = level.getRandom().nextInt(total);
		for (int i = 0; i < players.size(); i++) {
			roll -= weights.get(i);
			if (roll < 0) {
				return players.get(i);
			}
		}
		return players.getLast();
	}

	/**
	 * O lugar de antes de um JNPC em dados: o lugar da ficha, a posição do .dat e o perigo e o rendimento
	 * anotados na saída.
	 *
	 * @param server o servidor
	 * @param record a ficha (longe)
	 * @return o lugar, ou vazio se o .dat não pôde ser lido
	 */
	private static Optional<SosEvent.Restore> restoreOf(MinecraftServer server, JnpcRecord record) {
		return dev.imstillhere.jnpc.JnpcManager.savedPosition(server, record)
				.filter(saved -> saved.position().isPresent())
				.map(saved -> new SosEvent.Restore(record.farPos().orElseThrow(), saved.position().get(),
						saved.rotation().map(rotation -> rotation.x).orElse(0.0F), saved.rotation().map(rotation -> rotation.y).orElse(0.0F),
						record.danger(), record.work()));
	}

	/**
	 * O lugar de antes de um JNPC que apareceu num pedido da situação B, se houver (sem esquecê-lo). Chamado
	 * pela FarSimulation.goFar: ele volta a ser dados ali.
	 *
	 * @param server o servidor
	 * @param jnpc   o UUID do jogador do JNPC
	 * @return o lugar, ou vazio
	 */
	public static Optional<SosEvent.Restore> restoreFor(MinecraftServer server, UUID jnpc) {
		return EventSavedData.get(server).returning(jnpc);
	}

	/**
	 * Pega e esquece o lugar de antes (o JNPC está voltando ao mundo ali). Chamado pela FarSimulation.comeBack.
	 *
	 * @param server o servidor
	 * @param jnpc   o UUID do jogador do JNPC
	 * @return o lugar, ou vazio
	 */
	public static Optional<SosEvent.Restore> takeReturn(MinecraftServer server, UUID jnpc) {
		return EventSavedData.get(server).removeReturning(jnpc);
	}

	/**
	 * Esquece o lugar de antes (o JNPC foi para casa pela viagem, ou morreu).
	 *
	 * @param server o servidor
	 * @param jnpc   o UUID do jogador do JNPC
	 */
	public static void forgetReturn(MinecraftServer server, UUID jnpc) {
		EventSavedData.get(server).removeReturning(jnpc);
	}

	/**
	 * O jogador entrou: se o JNPC dele voltou a ser dados no lugar de antes (situação B), o .dat ainda diz
	 * "no ponto do pedido"; o jogador vai para o lugar de antes. Chamado pela FarSimulation.onPlayerLoggedIn,
	 * antes do cálculo longe. Com o JNPC ainda no mundo (andando para longe), o jogador fica onde o JNPC
	 * estava, como em qualquer login, e o lugar de antes é esquecido.
	 *
	 * @param player o jogador que entrou
	 */
	public static void relocateOwnerOnLogin(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		boolean far = JnpcSavedData.get(server).get(player.getUUID()).map(JnpcRecord::isFar).orElse(false);
		Optional<SosEvent.Restore> restore = EventSavedData.get(server).removeReturning(player.getUUID());
		if (!far || restore.isEmpty()) {
			return;
		}
		ServerLevel level = server.getLevel(restore.get().farPos().dimension());
		if (level == null) {
			return;
		}
		Vec3 position = restore.get().position();
		player.teleportTo(level, position.x, position.y, position.z, java.util.Set.<net.minecraft.world.entity.RelativeMovement>of(),
				restore.get().yRot(), restore.get().xRot());
		ImStillHere.LOGGER.info("{} logged in with their JNPC back at its place after an SOS: placed at {}", player.getScoreboardName(),
				BlockPos.containing(position).toShortString());
	}

	/**
	 * Comando de teste: faz nascer um pedido da situação A num JNPC no mundo, sem a chance e sem as regras
	 * comuns (o teto e o cooldown são marcados assim mesmo).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @return {@code null} se nasceu; senão, o motivo
	 */
	public static @Nullable String forceMeet(MinecraftServer server, JnpcRecord record) {
		if (!(server.getPlayerList().getPlayer(record.uuid()) instanceof JnpcPlayer jnpc)) {
			return "o JNPC não está no mundo";
		}
		if (EventSavedData.get(server).sosOf(record.uuid()).isPresent()) {
			return "o JNPC já tem um pedido em andamento";
		}
		if (jnpc.level().getDifficulty() == Difficulty.PEACEFUL) {
			return "modo pacífico";
		}
		ServerPlayer finder = nearestRealPlayer(jnpc.serverLevel(), jnpc.position(), Double.MAX_VALUE);
		create(server, record, SosEvent.Situation.MEET, GlobalPos.of(jnpc.level().dimension(), jnpc.blockPosition()),
				Optional.ofNullable(finder).map(ServerPlayer::getUUID), Optional.empty(), SosEvent.Kit.NONE, server.overworld().getGameTime());
		return null;
	}

	/**
	 * Emboscada em andamento: mantém os monstros atrás do JNPC e confere o fim.
	 *
	 * @param server o servidor
	 * @param event  o pedido (ACTIVE)
	 */
	private static void tickActive(MinecraftServer server, SosEvent event) {
		if (!(server.getPlayerList().getPlayer(event.jnpc) instanceof JnpcPlayer jnpc)) {
			// ARMADILHA (achada no teste de 2026-12-28): quando o jogador do JNPC entra, o JNPC sai do mundo no
			// começo do login, até ~1 s ANTES do PlayerLoggedInEvent. Um tick deste método nesse intervalo
			// cancelava o pedido, e a regra dos 50% (onPlayerLoggedIn) nunca era olhada. Com o login em andamento,
			// espera: o onPlayerLoggedIn decide. Se o login falhar, o próximo tick cai no cancelamento abaixo.
			if (dev.imstillhere.jnpc.JnpcManager.isLoggingIn(server, event.jnpc)) {
				return;
			}
			// Rede de segurança: a saída para longe, a viagem, a morte e o login do jogador já acabam o pedido
			// pelos ganchos (onJnpcLeaving, onJnpcDeath, onPlayerLoggedIn). Chegar aqui = o JNPC saiu por outro
			// caminho (ex.: /ish clear): o pedido é cancelado, sem recompensas.
			removeMobs(server, event);
			end(server, event, Outcome.CANCELLED, "jnpc_left");
			return;
		}
		// Fechamento da Fase 6 (achado na investigação): um monstro da emboscada que sai do mundo SEM morrer (outro
		// mod o apagou, ele foi para um chunk descarregado ou para outra dimensão) não dispara o LivingDeathEvent e
		// ficaria na lista para sempre: a emboscada nunca acabaria. Ele sai da lista e do total (não conta como
		// morto nem como vivo para a regra dos 50% no login).
		dropVanishedMobs(server, event, jnpc);
		if (event.mobs.isEmpty()) {
			succeed(server, event, jnpc, "");
			return;
		}
		// Monstro sem alvo (perdeu o JNPC de vista, ou o ajudante sumiu) volta a mirar no JNPC: é uma
		// emboscada contra ele. Quem já mira em alguém (no ajudante que o acertou) continua.
		ServerLevel level = jnpc.serverLevel();
		for (UUID id : event.mobs) {
			if (level.getEntity(id) instanceof Mob mob && mob.isAlive() && mob.getTarget() == null) {
				mob.setTarget(jnpc);
			}
		}
	}

	/**
	 * Tira da lista os monstros da emboscada que não estão mais no mundo do JNPC e não morreram (os mortos já
	 * saíram pelo {@link #onLivingDeath}). Chamado a cada tick da emboscada, ANTES do teste de "todos mortos".
	 *
	 * <p>Um monstro morto continua no mundo por um instante (a animação de morte), mas já saiu da lista no
	 * LivingDeathEvent: por isso "não está no mundo" aqui quer dizer "sumiu sem morrer".
	 *
	 * @param server o servidor
	 * @param event  o pedido (ACTIVE)
	 * @param jnpc   o JNPC (dá o mundo da emboscada)
	 */
	private static void dropVanishedMobs(MinecraftServer server, SosEvent event, JnpcPlayer jnpc) {
		ServerLevel level = jnpc.serverLevel();
		boolean changed = false;
		java.util.Iterator<UUID> it = event.mobs.iterator();
		while (it.hasNext()) {
			UUID id = it.next();
			Entity mob = level.getEntity(id);
			if (mob != null && !mob.isRemoved()) {
				continue;
			}
			it.remove();
			event.mobsTotal = Math.max(0, event.mobsTotal - 1);
			changed = true;
			ImStillHere.LOGGER.info("SOS ambush mob {} of the JNPC of {} left the world without dying ({}); {} mob(s) left",
					id, jnpc.getScoreboardName(), mob == null ? "not loaded" : mob.getRemovalReason(), event.mobs.size());
		}
		if (changed) {
			EventSavedData.get(server).setDirty();
		}
	}

	/**
	 * Revela a emboscada: cria os monstros em volta do JNPC e passa o pedido para ACTIVE.
	 *
	 * <p>ORDEM: a fase vira ACTIVE ANTES de os monstros entrarem no mundo, para o MobDespawnEvent e o
	 * EntityJoinLevelEvent já os reconhecerem como monstros de um pedido ativo.
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @param jnpc   o JNPC (já no mundo)
	 */
	static void startAmbush(MinecraftServer server, SosEvent event, JnpcPlayer jnpc) {
		ServerLevel level = jnpc.serverLevel();
		Difficulty difficulty = level.getDifficulty();
		List<Candidate> candidates = ambushCandidates(level, jnpc.blockPosition());
		if (difficulty == Difficulty.PEACEFUL || candidates.isEmpty()) {
			end(server, event, Outcome.CANCELLED, "no_mobs");
			return;
		}
		RandomSource random = level.getRandom();
		int count = mobCount(difficulty, random);
		event.phase = SosEvent.Phase.ACTIVE;
		event.bonusCap = bonusCap(difficulty);
		event.maxHealth = jnpc.getMaxHealth();
		event.damageTaken = 0.0;
		event.spot = GlobalPos.of(level.dimension(), jnpc.blockPosition());
		boolean day = !FarCombat.isNightClock(level.getDayTime());
		DifficultyInstance local = level.getCurrentDifficultyAt(jnpc.blockPosition());
		for (int i = 0; i < count; i++) {
			EntityType<?> type = pickCandidate(random, candidates);
			BlockPos at = type == null ? null : ambushSpot(level, jnpc.blockPosition(), random);
			if (at == null) {
				continue;
			}
			Mob mob = createMob(level, type, at, random, local, day);
			if (mob == null) {
				continue;
			}
			mob.setTarget(jnpc);
			// addFreshEntity devolve false se o mundo recusar (ex.: um mod cancelou o spawn no FinalizeSpawnEvent).
			if (level.addFreshEntity(mob)) {
				event.mobs.add(mob.getUUID());
				logAmbushMob(mob);
			}
		}
		event.mobsTotal = event.mobs.size();
		EventSavedData.get(server).setDirty();
		if (event.mobs.isEmpty()) {
			end(server, event, Outcome.CANCELLED, "no_room");
			return;
		}
		ImStillHere.LOGGER.info("SOS ambush started around the JNPC of {}: {} mobs ({} difficulty, bonus cap {})", jnpc.getScoreboardName(),
				event.mobsTotal, difficulty.getSerializedName(), event.bonusCap);
	}

	/**
	 * Anota no log como um monstro da emboscada nasceu: vida, nome próprio e equipamento. Serve para ver o que
	 * os outros mods fizeram com ele (ex.: um elite do Apotheosis vem com nome, mais vida e itens melhores).
	 *
	 * <p>ORDEM: chamado DEPOIS de o monstro entrar no mundo, porque o Apotheosis só o transforma em elite no
	 * EntityJoinLevelEvent (conferido no jar 8.7.0).
	 *
	 * @param mob o monstro (já no mundo)
	 */
	private static void logAmbushMob(Mob mob) {
		StringBuilder gear = new StringBuilder();
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack stack = mob.getItemBySlot(slot);
			if (!stack.isEmpty()) {
				gear.append(gear.isEmpty() ? "" : ", ").append(BuiltInRegistries.ITEM.getKey(stack.getItem())).append(stack.isEnchanted() ? "*" : "");
			}
		}
		// "*" = item encantado.
		ImStillHere.LOGGER.info("SOS ambush mob {}: health {}, name {}, gear [{}]", mob.getType().toShortString(), mob.getMaxHealth(),
				mob.hasCustomName() ? "\"" + mob.getCustomName().getString() + "\"" : "none", gear);
	}

	/**
	 * Cria um monstro da emboscada (ainda fora do mundo).
	 *
	 * @param level  a dimensão
	 * @param type   o tipo
	 * @param at     os pés dele
	 * @param random o sorteio
	 * @param local  a dificuldade local (o jogo usa para o equipamento do monstro)
	 * @param day    {@code true} de dia (capacete para quem queima no sol)
	 * @return o monstro, ou {@code null} se o tipo não for um monstro ou o spawn for cancelado
	 */
	private static @Nullable Mob createMob(ServerLevel level, EntityType<?> type, BlockPos at, RandomSource random, DifficultyInstance local,
			boolean day) {
		Entity entity = type.create(level);
		if (!(entity instanceof Mob mob)) {
			if (entity != null) {
				entity.discard();
			}
			return null;
		}
		mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
		// O caminho do NeoForge para "terminar o nascimento": equipamento do jogo (arco do esqueleto...) e o
		// FinalizeSpawnEvent, onde outros mods agem (ex.: elites do Apotheosis).
		EventHooks.finalizeMobSpawn(mob, level, local, MobSpawnType.EVENT, null);
		if (day && mob.getType().is(BURN_IN_DAYLIGHT) && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
			BuiltInRegistries.ITEM.getRandomElementOf(AMBUSH_HELMETS, random).ifPresent(helmet -> {
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(helmet));
				// 0% de chance de cair ao morrer (decisão 12): o capacete não vira item no mundo.
				mob.setDropChance(EquipmentSlot.HEAD, 0.0F);
			});
		}
		mob.addTag(AMBUSH_TAG);
		return mob;
	}

	/**
	 * Os tipos de monstro que podem emboscar num lugar agora: o perigo do lugar (DangerScanner, com as
	 * regras de spawn do jogo) no horário atual, só os da tag jnpc_ambush_mobs.
	 *
	 * @param level  a dimensão (chunks em volta carregados)
	 * @param center o centro (o JNPC)
	 * @return os candidatos com peso (vazio = nenhum monstro pode aparecer ali agora)
	 */
	static List<Candidate> ambushCandidates(ServerLevel level, BlockPos center) {
		DangerProfile danger = DangerScanner.scan(new DangerScanner.Area(level, center, AMBUSH_SCAN_RADIUS, level.canSeeSky(center), "sos"),
				level.getRandom().nextLong());
		boolean night = FarCombat.isNightClock(level.getDayTime());
		List<Candidate> candidates = candidatesOf(danger, night);
		if (candidates.isEmpty() && !night) {
			// De dia, num lugar aberto, quase nenhum monstro nasce (luz): os pesos do dia saem zerados. A regra
			// do usuário (item 12) diz que a emboscada de dia pode acontecer, com capacete nos que queimam no
			// sol: então valem os monstros da noite do mesmo lugar.
			candidates = candidatesOf(danger, true);
		}
		return candidates;
	}

	/**
	 * Os monstros de emboscada de um perigo, com os pesos de um horário.
	 *
	 * @param danger o perigo do lugar
	 * @param night  {@code true} = pesos da noite
	 * @return os candidatos (vazio = nenhum)
	 */
	private static List<Candidate> candidatesOf(DangerProfile danger, boolean night) {
		List<Candidate> candidates = new ArrayList<>();
		for (DangerProfile.Entry entry : danger.entries()) {
			EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(entry.mob()).orElse(null);
			int weight = (int) Math.round((night ? entry.night() : entry.day()) * WEIGHT_SCALE);
			if (type != null && type.builtInRegistryHolder().is(AMBUSH_MOBS) && weight > 0) {
				candidates.add(new Candidate(type, weight));
			}
		}
		return candidates;
	}

	/**
	 * Um lugar para um monstro nascer: a 5 a 10 blocos do JNPC, num chão seguro perto da altura dele
	 * (vale em caverna e em morro; o heightmap daria a superfície).
	 *
	 * @param level  a dimensão
	 * @param center os pés do JNPC
	 * @param random o sorteio
	 * @return os pés do monstro, ou {@code null} se não achou
	 */
	private static @Nullable BlockPos ambushSpot(ServerLevel level, BlockPos center, RandomSource random) {
		for (int i = 0; i < AMBUSH_SPOT_TRIES; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double distance = AMBUSH_MIN_RADIUS + random.nextDouble() * (AMBUSH_MAX_RADIUS - AMBUSH_MIN_RADIUS);
			int x = center.getX() + (int) Math.round(Math.cos(angle) * distance);
			int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance);
			if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
				continue; // chunk não carregado: não carrega aqui
			}
			for (int dy = 0; dy <= AMBUSH_SPOT_VERTICAL; dy++) {
				BlockPos down = new BlockPos(x, center.getY() - dy, z);
				if (FarSimulation.isSafeFeet(level, down)) {
					return down;
				}
				BlockPos up = new BlockPos(x, center.getY() + dy, z);
				if (dy > 0 && FarSimulation.isSafeFeet(level, up)) {
					return up;
				}
			}
		}
		return null;
	}

	/**
	 * Quantos monstros: sorteado entre o mínimo e o máximo da dificuldade (events.sos_mobs_*).
	 *
	 * @param difficulty a dificuldade do mundo (não pacífico)
	 * @param random     o sorteio
	 * @return a quantidade
	 */
	private static int mobCount(Difficulty difficulty, RandomSource random) {
		int min;
		int max;
		switch (difficulty) {
			case EASY -> {
				min = ImStillHereConfig.EVENTS_SOS_MOBS_EASY_MIN.get();
				max = ImStillHereConfig.EVENTS_SOS_MOBS_EASY_MAX.get();
			}
			case HARD -> {
				min = ImStillHereConfig.EVENTS_SOS_MOBS_HARD_MIN.get();
				max = ImStillHereConfig.EVENTS_SOS_MOBS_HARD_MAX.get();
			}
			default -> {
				min = ImStillHereConfig.EVENTS_SOS_MOBS_NORMAL_MIN.get();
				max = ImStillHereConfig.EVENTS_SOS_MOBS_NORMAL_MAX.get();
			}
		}
		// O host pode ter posto o mínimo acima do máximo: vale o menor como mínimo.
		return random.nextIntBetweenInclusive(Math.min(min, max), Math.max(min, max));
	}

	/**
	 * O teto do bônus pela dificuldade (events.sos_bonus_*; decisão do usuário: maior no difícil).
	 *
	 * @param difficulty a dificuldade do mundo
	 * @return a fração (ex.: 0.2)
	 */
	static double bonusCap(Difficulty difficulty) {
		return switch (difficulty) {
			case EASY -> ImStillHereConfig.EVENTS_SOS_BONUS_EASY.get();
			case HARD -> ImStillHereConfig.EVENTS_SOS_BONUS_HARD.get();
			case PEACEFUL -> 0.0;
			default -> ImStillHereConfig.EVENTS_SOS_BONUS_NORMAL.get();
		};
	}

	/**
	 * A distância de revelação em uso: events.sos_reveal_distance, mas nunca além da distância de simulação
	 * do servidor menos 1 chunk. Monstros num chunk fora da simulação ficam parados e a luta não acontece.
	 *
	 * @param server o servidor
	 * @return a distância em blocos
	 */
	public static double revealDistanceFor(MinecraftServer server) {
		return revealDistance(server);
	}

	/**
	 * Ver {@link #revealDistanceFor}.
	 *
	 * @param server o servidor
	 * @return a distância em blocos
	 */
	static double revealDistance(MinecraftServer server) {
		int simulation = (server.getPlayerList().getSimulationDistance() - 1) * 16;
		return Math.max(8, Math.min(ImStillHereConfig.EVENTS_SOS_REVEAL_DISTANCE.get(), simulation));
	}

	/**
	 * O jogador real (não JNPC, não espectador) mais perto de um ponto, até uma distância.
	 *
	 * @param level    a dimensão
	 * @param point    o ponto
	 * @param distance a distância máxima (blocos, em 3D)
	 * @return o jogador, ou {@code null}
	 */
	static @Nullable ServerPlayer nearestRealPlayer(ServerLevel level, Vec3 point, double distance) {
		return nearestRealPlayer(level, point, distance, false);
	}

	/**
	 * Igual a {@link #nearestRealPlayer(ServerLevel, Vec3, double)}, podendo ignorar a altura (quando a
	 * altura do ponto é só um palpite).
	 *
	 * @param level          a dimensão
	 * @param point          o ponto
	 * @param distance       a distância máxima (blocos)
	 * @param horizontalOnly {@code true} = mede só na horizontal
	 * @return o jogador, ou {@code null}
	 */
	static @Nullable ServerPlayer nearestRealPlayer(ServerLevel level, Vec3 point, double distance, boolean horizontalOnly) {
		ServerPlayer nearest = null;
		double best = distance * distance;
		for (ServerPlayer player : level.players()) {
			if (player instanceof JnpcPlayer || player.isSpectator()) {
				continue;
			}
			double dx = player.getX() - point.x;
			double dy = horizontalOnly ? 0.0 : player.getY() - point.y;
			double dz = player.getZ() - point.z;
			double d = dx * dx + dy * dy + dz * dz;
			if (d <= best) {
				best = d;
				nearest = player;
			}
		}
		return nearest;
	}

	/**
	 * Tira do mundo os monstros que sobraram de um pedido (sem soltar nada), com uma nuvem de fumaça.
	 * Os que estão em chunks descarregados saem quando forem lidos de novo (onEntityJoinLevel).
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 */
	static void removeMobs(MinecraftServer server, SosEvent event) {
		ServerLevel level = server.getLevel(event.spot.dimension());
		if (level != null) {
			for (UUID id : event.mobs) {
				if (level.getEntity(id) instanceof Mob mob) {
					level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, mob.getX(), mob.getY() + 0.5, mob.getZ(), 8, 0.3, 0.5,
							0.3, 0.02);
					mob.discard();
				}
			}
		}
		event.mobs.clear();
		EventSavedData.get(server).setDirty();
	}

	// ---------------------------------------------------------------------------------------------
	// Eventos do NeoForge
	// ---------------------------------------------------------------------------------------------

	/**
	 * Servidor ligou: cancela as lutas que não sobrevivem a um reinício (ver o cabeçalho).
	 *
	 * @param event evento do NeoForge
	 */
	public static void onServerStarted(ServerStartedEvent event) {
		MinecraftServer server = event.getServer();
		for (SosEvent sos : List.copyOf(EventSavedData.get(server).sos())) {
			if (sos.phase == SosEvent.Phase.ACTIVE || sos.situation == SosEvent.Situation.MEET) {
				sos.mobs.clear(); // os monstros que estavam no mundo saem quando forem lidos (onEntityJoinLevel)
				end(server, sos, Outcome.CANCELLED, "restart");
			}
		}
	}

	/**
	 * Monstro tentando sumir (MobDespawnEvent, uma vez por tick por monstro que pode sumir): os da emboscada
	 * de um pedido ativo não somem. Monstros longe de jogadores somem sozinhos no jogo normal; sem isto,
	 * a emboscada poderia sumir com o ajudante a 48 blocos.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onMobDespawn(MobDespawnEvent event) {
		Mob mob = event.getEntity();
		if (isAmbushMob(mob) && mob.level().getServer() != null && isActiveAmbushMob(mob.level().getServer(), mob)) {
			event.setResult(MobDespawnEvent.Result.DENY);
		}
	}

	/**
	 * Entidade entrando no mundo: um monstro da emboscada lido do disco sem pedido ativo é tirado do mundo
	 * (decisão 14: sem monstro "eterno" depois de um reinício ou de um fim que não pôde tirá-lo).
	 *
	 * @param event evento do NeoForge (cancelar = a entidade não entra)
	 */
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob) || !isAmbushMob(mob)) {
			return;
		}
		MinecraftServer server = event.getLevel().getServer();
		if (server != null && !isActiveAmbushMob(server, mob)) {
			ImStillHere.LOGGER.info("Removing a leftover SOS ambush mob ({}) with no active SOS event", mob.getType().getDescriptionId());
			event.setCanceled(true);
		}
	}

	/**
	 * Um monstro da emboscada morreu (por qualquer um): sai da lista e conta como morto.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onLivingDeath(LivingDeathEvent event) {
		if (!(event.getEntity() instanceof Mob mob) || !isAmbushMob(mob) || mob.level().getServer() == null) {
			return;
		}
		EventSavedData data = EventSavedData.get(mob.level().getServer());
		for (SosEvent sos : data.sos()) {
			if (sos.mobs.remove(mob.getUUID())) {
				sos.mobsKilled++;
				data.setDirty();
				// Fechamento da Fase 6: a causa de cada morte no log (o teste viu monstros sumindo nos primeiros
				// segundos sem saber por quê). Ex.: "player" (golpe do JNPC ou de um ajudante), "explosion",
				// "inFire", "fall", "genericKill" (/kill).
				Entity killer = event.getSource().getEntity();
				ImStillHere.LOGGER.info("SOS ambush mob {} died: cause {}{}; {} of {} killed, {} left", mob.getType().toShortString(),
						event.getSource().getMsgId(), killer == null ? "" : " by " + killer.getName().getString(), sos.mobsKilled,
						sos.mobsTotal, sos.mobs.size());
				return;
			}
		}
	}

	/**
	 * Dano depois de calculado (LivingDamageEvent.Post): anota o dano que o JNPC tomou na emboscada (para
	 * o bônus, com a parte segurada pela absorção) e quem acertou um monstro da emboscada (os ajudantes).
	 *
	 * @param event evento do NeoForge
	 */
	public static void onLivingDamagePost(LivingDamageEvent.Post event) {
		if (event.getEntity().level().getServer() == null) {
			return;
		}
		MinecraftServer server = event.getEntity().level().getServer();
		EventSavedData data = EventSavedData.get(server);
		if (event.getEntity() instanceof JnpcPlayer jnpc) {
			data.sosOf(jnpc.getUUID()).filter(sos -> sos.phase == SosEvent.Phase.ACTIVE).ifPresent(sos -> {
				// getNewDamage() é só o que saiu da vida: a parte segurada pelos corações de absorção (maçã
				// dourada, poção) já foi descontada antes deste evento (LivingEntity.actuallyHurt, 1.21.1) e vem
				// separada em getReduction(ABSORPTION). As duas contam (decisão do usuário, 2026-12-28): senão a
				// absorção "enganaria" o bônus. A cura não precisa de nada: a soma nunca diminui.
				sos.damageTaken += event.getNewDamage() + event.getReduction(DamageContainer.Reduction.ABSORPTION);
				data.setDirty();
			});
			return;
		}
		if (!(event.getEntity() instanceof Mob mob) || !isAmbushMob(mob)) {
			return;
		}
		// getEntity() é quem causou o dano: o próprio jogador num golpe, o dono da flecha num tiro.
		if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player instanceof JnpcPlayer) {
			return;
		}
		for (SosEvent sos : data.sos()) {
			if (sos.mobs.contains(mob.getUUID())) {
				if (!sos.helpers.contains(player.getUUID())) {
					sos.helpers.add(player.getUUID());
					data.setDirty();
					ImStillHere.LOGGER.info("{} is helping the JNPC {} in its SOS ambush", player.getScoreboardName(), sos.jnpc);
				}
				return;
			}
		}
	}

	/**
	 * Jogador entrou. Se é o jogador de um JNPC com pedido ainda em dados (WAITING), o pedido é cancelado:
	 * a sessão do JNPC acabou.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof JnpcPlayer) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		EventSavedData data = EventSavedData.get(server);
		data.sosOf(player.getUUID()).ifPresent(sos -> {
			if (sos.phase == SosEvent.Phase.WAITING) {
				end(server, sos, Outcome.CANCELLED, "owner_login");
				return;
			}
			// O jogador do JNPC entrou no meio da luta (decisão do usuário, item 8b): sucesso se pelo menos
			// events.sos_success_kill_fraction (metade) dos monstros morreu; senão, cancelado. Os que sobraram
			// somem. O bônus não importa mais (a sessão acabou), mas as recompensas dos ajudantes valem.
			removeMobs(server, sos);
			double killed = sos.mobsTotal <= 0 ? 0.0 : (double) sos.mobsKilled / sos.mobsTotal;
			if (killed >= ImStillHereConfig.EVENTS_SOS_SUCCESS_KILL_FRACTION.get()) {
				succeed(server, sos, null, "owner_login");
			} else {
				end(server, sos, Outcome.CANCELLED, "owner_login");
			}
		});
		// Recompensas que esperavam este jogador (ele ajudou e estava offline quando o pedido acabou).
		int pending = data.takePendingRewards(player.getUUID());
		for (int i = 0; i < pending; i++) {
			giveReward(player, null);
		}
	}

	// ---------------------------------------------------------------------------------------------
	// Fim do pedido: sucesso, abandono e morte
	// ---------------------------------------------------------------------------------------------

	/**
	 * O pedido acabou bem (todos os monstros morreram, ou o jogador do JNPC entrou com metade ou mais
	 * derrotada): bônus para o JNPC, recompensas para os ajudantes, a comemoração e o agradecimento.
	 *
	 * <p>BÔNUS (decisão do usuário, item 3): teto da dificuldade x (1 - vida perdida / vida máxima). Quanto
	 * mais o JNPC apanhou, menor o bônus; pode chegar a zero. Vale nas lutas longe pelo resto da sessão.
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @param jnpc   o JNPC, se ainda está no mundo (para a comemoração e o agradecimento)
	 * @param detail detalhe para o diário
	 */
	private static void succeed(MinecraftServer server, SosEvent event, @Nullable JnpcPlayer jnpc, String detail) {
		double bonus = bonusOf(event);
		EventRules.setFarDamageReduction(server, event.jnpc, event.session, bonus);
		String name = jnpcName(server, event);
		int rewarded = rewardHelpers(server, event, name);
		if (jnpc != null && !event.helpers.isEmpty()) {
			// Com um ajudante perto, o JNPC comemora e agradece no fim da comemoração; sem ninguém perto (o
			// ajudante morreu ou foi embora), agradece na hora e segue. Ver SosCelebration.
			if (jnpc.brain() != null && SosCelebration.canCelebrate(jnpc, event.helpers)) {
				jnpc.brain().celebrateSos(new SosCelebration(jnpc, event.helpers));
			} else {
				thank(jnpc, event.helpers);
			}
		}
		ActivityLog.add(event.jnpc, "sos", String.format(java.util.Locale.ROOT, "Pedido de Socorro vencido: bônus de %.0f%% (%d ajudante(s))",
				bonus * 100.0, rewarded));
		end(server, event, Outcome.SUCCESS, (detail.isEmpty() ? "" : detail + " ") + String.format(java.util.Locale.ROOT, "bonus=%.3f damage=%.1f/%.0f",
				bonus, event.damageTaken, event.maxHealth)
				+ helperNamesDetail(server, event));
	}

	/**
	 * Os nomes dos ajudantes online, para o registro do Diário de Expedição (evento 2: "Fulano me ajudou").
	 * Vai no detalhe do registro como " helper_names=Alice,Bob" (nomes do jogo não têm espaço nem vírgula).
	 * Ajudantes offline ficam de fora (o nome deles não está à mão sem carregar o perfil).
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @return o trecho do detalhe, ou vazio se nenhum ajudante está online
	 */
	private static String helperNamesDetail(MinecraftServer server, SosEvent event) {
		List<String> names = new ArrayList<>();
		for (UUID helper : event.helpers) {
			ServerPlayer player = server.getPlayerList().getPlayer(helper);
			if (player != null && !(player instanceof JnpcPlayer) && !helper.equals(event.jnpc)) {
				names.add(player.getScoreboardName());
			}
		}
		return names.isEmpty() ? "" : " helper_names=" + String.join(",", names);
	}

	/**
	 * O bônus de um pedido: teto x (1 - vida perdida / vida máxima), entre 0 e o teto.
	 *
	 * @param event o pedido
	 * @return a fração de menos dano (0 a 1)
	 */
	private static double bonusOf(SosEvent event) {
		double lost = event.maxHealth <= 0.0 ? 1.0 : event.damageTaken / event.maxHealth;
		return Math.clamp(event.bonusCap * (1.0 - lost), 0.0, event.bonusCap);
	}

	/**
	 * O JNPC está saindo do mundo (para longe ou na viagem para casa) com uma emboscada em andamento: o
	 * ajudante abandonou a luta (decisão do usuário, item 8a). Os monstros que sobraram viram lutas pela
	 * conta (o dano esperado de cada um, como nas lutas longe), mas o JNPC é "salvo pelos dados": nunca
	 * morre delas (fica com pelo menos 1 de vida). O bônus cai pela mesma fórmula (o dano conta), os
	 * ajudantes que acertaram algum monstro ganham a recompensa, e o abandono vai para o diário.
	 *
	 * <p>Chamado pela FarSimulation.goFar e pelo JnpcManager.startTrip, ANTES de a ficha ser gravada (a
	 * vida nova vai para o .dat). Pedido ainda esperando (ninguém chegou): cancelado, nada muda.
	 *
	 * @param jnpc o JNPC (ainda no mundo)
	 */
	public static void onJnpcLeaving(JnpcPlayer jnpc) {
		MinecraftServer server = jnpc.level().getServer();
		SosEvent event = EventSavedData.get(server).sosOf(jnpc.getUUID()).orElse(null);
		if (event == null) {
			return;
		}
		if (event.phase == SosEvent.Phase.WAITING) {
			end(server, event, Outcome.CANCELLED, "jnpc_left");
			return;
		}
		ServerLevel level = jnpc.serverLevel();
		double damage = 0.0;
		int left = 0;
		for (UUID id : event.mobs) {
			if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) {
				damage += FarCombat.expectedDamage(jnpc, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()));
				left++;
			}
		}
		removeMobs(server, event);
		float before = jnpc.getHealth();
		// "Salvo pelos dados": a vida nunca vai abaixo de 1 por causa do abandono.
		float after = (float) Math.max(1.0, before - damage);
		jnpc.setHealth(after);
		event.damageTaken += before - after;
		double bonus = bonusOf(event);
		EventRules.setFarDamageReduction(server, event.jnpc, event.session, bonus);
		int rewarded = rewardHelpers(server, event, jnpcName(server, event));
		ActivityLog.add(event.jnpc, "sos", String.format(java.util.Locale.ROOT,
				"Pedido de Socorro abandonado: %d monstro(s) pela conta, -%.1f de vida, bônus de %.0f%%", left, before - after, bonus * 100.0));
		end(server, event, Outcome.ABANDONED, String.format(java.util.Locale.ROOT, "left=%d damage=%.1f bonus=%.3f helpers=%d", left,
				before - after, bonus, rewarded) + helperNamesDetail(server, event));
	}

	/**
	 * O JNPC morreu (JnpcManager.processDeaths): o pedido acaba como "morreu", sem recompensas e sem bônus;
	 * os monstros somem e o lugar de antes (situação B) é esquecido (o jogador entra na base).
	 *
	 * @param server o servidor
	 * @param jnpc   o UUID do jogador do JNPC
	 */
	public static void onJnpcDeath(MinecraftServer server, UUID jnpc) {
		forgetReturn(server, jnpc);
		EventSavedData.get(server).sosOf(jnpc).ifPresent(event -> {
			removeMobs(server, event);
			ActivityLog.add(jnpc, "sos", "Morreu no Pedido de Socorro");
			end(server, event, Outcome.DIED, "");
		});
	}

	/**
	 * Entrega as recompensas aos ajudantes (só se o JNPC sobreviveu; quem chama garante). Taxa fixa,
	 * qualquer que seja o número de ajudantes (decisão do usuário, item 10). Quem está no cooldown de
	 * ajudante (events.sos_helper_cooldown_minutes, 360) não ganha de novo. Ajudante offline: a recompensa
	 * espera o login (EventSavedData.pendingRewards).
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @param name   o nome do JNPC (para o aviso)
	 * @return quantos ajudantes ganharam
	 */
	private static int rewardHelpers(MinecraftServer server, SosEvent event, String name) {
		EventSavedData data = EventSavedData.get(server);
		long now = server.overworld().getGameTime();
		long cooldown = (long) (ImStillHereConfig.EVENTS_SOS_HELPER_COOLDOWN_MINUTES.get() * EventRules.TICKS_PER_MINUTE);
		int rewarded = 0;
		for (UUID helper : List.copyOf(event.helpers)) {
			if (helper.equals(event.jnpc) || data.helperReadyAt(helper) > now) {
				continue;
			}
			data.setHelperReadyAt(helper, now + cooldown);
			rewarded++;
			ServerPlayer player = server.getPlayerList().getPlayer(helper);
			if (player != null && !(player instanceof JnpcPlayer)) {
				giveReward(player, name);
			} else {
				data.addPendingReward(helper);
			}
		}
		return rewarded;
	}

	/**
	 * Uma recompensa: o sorteio da loot table {@link #REWARD_TABLE} (com a sorte do ajudante) e
	 * events.sos_reward_levels níveis de XP. O que não cabe no inventário cai aos pés dele. São as únicas
	 * coisas criadas pelo mod para um jogador real (decisão do design).
	 *
	 * @param player o ajudante
	 * @param name   o nome do JNPC ajudado, ou {@code null} se não se sabe mais (recompensa pendente)
	 */
	private static void giveReward(ServerPlayer player, @Nullable String name) {
		ServerLevel level = player.serverLevel();
		LootTable table = level.getServer().reloadableRegistries().getLootTable(REWARD_TABLE);
		// Os parâmetros de um presente do jogo ("gift", como o do Herói da Vila): de onde e para quem.
		LootParams params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, player.position())
				.withParameter(LootContextParams.THIS_ENTITY, player)
				.withLuck(player.getLuck())
				.create(LootContextParamSets.GIFT);
		for (ItemStack stack : table.getRandomItems(params)) {
			// add() põe o que couber e deixa na pilha o resto; o resto cai aos pés (drop sem jogar longe).
			if (!player.getInventory().add(stack) && !stack.isEmpty()) {
				player.drop(stack, false, false);
			}
		}
		player.giveExperienceLevels(ImStillHereConfig.EVENTS_SOS_REWARD_LEVELS.get());
		String text = JnpcMessages.pick(JnpcMessages.SOS_REWARD, player.getRandom(), player.getScoreboardName());
		if (text != null) {
			text = text.replace(JnpcMessages.JNPC_PLACEHOLDER, name != null ? name : DEFAULT_JNPC_NAME);
			player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GREEN));
		}
	}

	/**
	 * O JNPC agradece no chat aos ajudantes que estão online (só a eles, no formato de chat de jogador).
	 * Chamado no fim da comemoração (SosCelebration) ou, sem ela, assim que a emboscada acaba.
	 *
	 * @param jnpc    o JNPC
	 * @param helpers os ajudantes
	 */
	public static void thank(JnpcPlayer jnpc, List<UUID> helpers) {
		MinecraftServer server = jnpc.level().getServer();
		String text = JnpcMessages.pick(JnpcMessages.SOS_THANKS, jnpc.getRandom(), jnpc.getScoreboardName());
		if (text == null) {
			return;
		}
		Component line = Component.literal("<" + jnpc.getScoreboardName() + "> " + text);
		for (UUID helper : helpers) {
			ServerPlayer player = server.getPlayerList().getPlayer(helper);
			if (player != null && !(player instanceof JnpcPlayer)) {
				player.sendSystemMessage(line);
			}
		}
	}

	/**
	 * O nome do JNPC de um pedido (da ficha), para os avisos.
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @return o nome, ou {@link #DEFAULT_JNPC_NAME}
	 */
	private static String jnpcName(MinecraftServer server, SosEvent event) {
		return JnpcSavedData.get(server).get(event.jnpc).map(JnpcRecord::name).orElse(DEFAULT_JNPC_NAME);
	}

	/**
	 * Diz se o JNPC de um jogador está no meio de uma emboscada (pedido ACTIVE). Usado pelo JnpcManager para
	 * segurar a viagem enquanto ele luta.
	 *
	 * @param server o servidor
	 * @param jnpc   o UUID do jogador do JNPC
	 * @return {@code true} se há emboscada em andamento
	 */
	public static boolean hasActiveAmbush(MinecraftServer server, UUID jnpc) {
		return EventSavedData.get(server).sosOf(jnpc).map(event -> event.phase == SosEvent.Phase.ACTIVE).orElse(false);
	}

	/**
	 * Os monstros vivos da emboscada do JNPC (pedido ACTIVE), na dimensão dele. Usado pelo JnpcCombat, que
	 * luta contra eles até o fim.
	 *
	 * @param jnpc o JNPC
	 * @return os monstros (vazio sem emboscada)
	 */
	public static List<Mob> ambushMobs(JnpcPlayer jnpc) {
		SosEvent event = EventSavedData.get(jnpc.level().getServer()).sosOf(jnpc.getUUID()).orElse(null);
		if (event == null || event.phase != SosEvent.Phase.ACTIVE) {
			return List.of();
		}
		List<Mob> mobs = new ArrayList<>();
		for (UUID id : event.mobs) {
			if (jnpc.serverLevel().getEntity(id) instanceof Mob mob && mob.isAlive()) {
				mobs.add(mob);
			}
		}
		return mobs;
	}

	/**
	 * Diz se um monstro está na lista de um pedido ativo.
	 *
	 * @param server o servidor
	 * @param mob    o monstro
	 * @return {@code true} se ele é de uma emboscada em andamento
	 */
	static boolean isActiveAmbushMob(MinecraftServer server, Mob mob) {
		for (SosEvent event : EventSavedData.get(server).sos()) {
			if (event.phase == SosEvent.Phase.ACTIVE && event.mobs.contains(mob.getUUID())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Fim de um pedido: sai da lista e deixa o registro para o Diário de Expedição. As consequências de
	 * cada fim (recompensas, bônus, monstros que sobraram) ficam com quem chama, antes deste método.
	 *
	 * @param server  o servidor
	 * @param event   o pedido
	 * @param outcome como terminou
	 * @param detail  um detalhe para o Diário e o log (pode ser vazio)
	 */
	static void end(MinecraftServer server, SosEvent event, Outcome outcome, String detail) {
		EventSavedData.get(server).removeSos(event);
		EventRules.addRecord(server, event.jnpc, event.session, EVENT_ID, outcome.id, detail);
		ImStillHere.LOGGER.info("SOS event of the JNPC {} ended: {} {}", event.jnpc, outcome.id, detail);
	}
}
