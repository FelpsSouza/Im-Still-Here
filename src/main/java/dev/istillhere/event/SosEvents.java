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
 * A EMBOSCADA (startAmbush): os tipos saem do perigo do lugar no horário atual (DangerScanner, as mesmas
 * regras de spawn do jogo: bioma, estrutura, luz), filtrados pela tag i_still_here:jnpc_ambush_mobs; a
 * quantidade, da dificuldade do mundo (events.sos_mobs_*; o dobro do proposto, porque o ajudante é uma
 * "variável incalculável": um jogador habilidoso ou casual, decisão do usuário). De dia, os que queimam no
 * sol ganham capacete (tag i_still_here:jnpc_ambush_helmets) com 0% de chance de cair: o mod não cria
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
 * pelos eventos do NeoForge registrados em IStillHere. Dados em EventSavedData; regras comuns em EventRules.
 */
package dev.istillhere.event;

import dev.istillhere.IStillHere;
import dev.istillhere.config.IStillHereConfig;
import dev.istillhere.data.DangerProfile;
import dev.istillhere.data.EventSavedData;
import dev.istillhere.data.JnpcRecord;
import dev.istillhere.data.JnpcSavedData;
import dev.istillhere.jnpc.DangerScanner;
import dev.istillhere.jnpc.FarCombat;
import dev.istillhere.jnpc.FarSimulation;
import dev.istillhere.jnpc.JnpcPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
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

	/** O id do evento (tabela da Fase 6): usado nos contadores, no cooldown e nos registros do Diário. */
	public static final String EVENT_ID = "sos";

	/**
	 * Etiqueta de entidade dos monstros da emboscada. ETIQUETA DE ENTIDADE ("tag" do comando /tag): um
	 * texto preso à entidade e gravado no NBT dela. Não confundir com as tags de datapack (listas de tipos).
	 */
	public static final String AMBUSH_TAG = "i_still_here.ambush";

	/**
	 * Tag de datapack com os tipos de monstro que podem emboscar (só os que também aparecem no perigo do
	 * lugar). Padrão: mortos-vivos, aranhas, bruxa, esqueleto do Wither e blaze. O creeper fica de fora
	 * (explodiria construções perto do jogador) e os illagers também (o JNPC foge deles e não pode haver
	 * raid). Mods acrescentam os seus por datapack.
	 */
	public static final TagKey<EntityType<?>> AMBUSH_MOBS = TagKey.create(Registries.ENTITY_TYPE,
			Identifier.fromNamespaceAndPath(IStillHere.MOD_ID, "jnpc_ambush_mobs"));

	/** Tag de datapack com os capacetes dados de dia aos monstros que queimam no sol (um sorteado). */
	public static final TagKey<Item> AMBUSH_HELMETS = TagKey.create(Registries.ITEM,
			Identifier.fromNamespaceAndPath(IStillHere.MOD_ID, "jnpc_ambush_helmets"));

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
		ServerLevel level = jnpc.level();
		long now = server.overworld().getGameTime();
		if (level.getDifficulty() == Difficulty.PEACEFUL
				|| !EventRules.canStart(server, record, EVENT_ID, IStillHereConfig.EVENTS_SOS_ENABLED.get(), 1, now)
				|| level.getRandom().nextDouble() >= IStillHereConfig.EVENTS_SOS_MEET_CHANCE.get()) {
			return;
		}
		// Sem monstro possível ali agora (ex.: de dia a céu aberto), não há emboscada (decisão 12: de dia
		// os pedidos são mais raros). O encontro segue normal e o pedido não é gasto.
		if (ambushCandidates(level, jnpc.blockPosition()).isEmpty()) {
			IStillHere.LOGGER.info("SOS (meet) for the JNPC of {} skipped: no ambush mob can appear here now", record.name());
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
		long expiresAt = now + (long) (IStillHereConfig.EVENTS_SOS_EXPIRE_MINUTES.get() * EventRules.TICKS_PER_MINUTE);
		SosEvent event = SosEvent.waiting(record.uuid(), record.createdAtMillis(), situation, spot, target, expiresAt, restore, kit);
		EventSavedData.get(server).addSos(event);
		EventRules.markStarted(server, record, EVENT_ID, now + cooldownTicks(server.overworld().getRandom()));
		IStillHere.LOGGER.info("SOS event ({}) born for the JNPC of {} at {} in {}", situation, record.name(), spot.pos().toShortString(),
				spot.dimension().identifier());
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
		double min = IStillHereConfig.EVENTS_SOS_COOLDOWN_MIN_HOURS.get();
		double max = Math.max(min, IStillHereConfig.EVENTS_SOS_COOLDOWN_MAX_HOURS.get());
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
			if (nearestRealPlayer(jnpc.level(), jnpc.position(), revealDistance(server)) != null) {
				startAmbush(server, event, jnpc);
			}
		}
		// TODO(fase6, etapa 6): situação B (o JNPC aparece no ponto do pedido).
	}

	/**
	 * Emboscada em andamento: mantém os monstros atrás do JNPC e confere o fim.
	 *
	 * @param server o servidor
	 * @param event  o pedido (ACTIVE)
	 */
	private static void tickActive(MinecraftServer server, SosEvent event) {
		if (!(server.getPlayerList().getPlayer(event.jnpc) instanceof JnpcPlayer jnpc)) {
			// TODO(fase6, etapa 7): abandono (o JNPC foi para longe), morte e login do jogador do JNPC.
			removeMobs(server, event);
			end(server, event, Outcome.CANCELLED, "jnpc_left");
			return;
		}
		if (event.mobs.isEmpty()) {
			// TODO(fase6, etapa 7): recompensas dos ajudantes e bônus do JNPC.
			end(server, event, Outcome.SUCCESS, "");
			return;
		}
		// Monstro sem alvo (perdeu o JNPC de vista, ou o ajudante sumiu) volta a mirar no JNPC: é uma
		// emboscada contra ele. Quem já mira em alguém (no ajudante que o acertou) continua.
		ServerLevel level = jnpc.level();
		for (UUID id : event.mobs) {
			if (level.getEntity(id) instanceof Mob mob && mob.isAlive() && mob.getTarget() == null) {
				mob.setTarget(jnpc);
			}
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
		ServerLevel level = jnpc.level();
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
		boolean day = !FarCombat.isNightClock(level.getOverworldClockTime());
		DifficultyInstance local = level.getCurrentDifficultyAt(jnpc.blockPosition());
		for (int i = 0; i < count; i++) {
			EntityType<?> type = WeightedRandom.getRandomItem(random, candidates, Candidate::weight).map(Candidate::type).orElse(null);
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
			}
		}
		event.mobsTotal = event.mobs.size();
		EventSavedData.get(server).setDirty();
		if (event.mobs.isEmpty()) {
			end(server, event, Outcome.CANCELLED, "no_room");
			return;
		}
		IStillHere.LOGGER.info("SOS ambush started around the JNPC of {}: {} mobs ({} difficulty, bonus cap {})", jnpc.getPlainTextName(),
				event.mobsTotal, difficulty.getSerializedName(), event.bonusCap);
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
		Entity entity = type.create(level, EntitySpawnReason.EVENT);
		if (!(entity instanceof Mob mob)) {
			if (entity != null) {
				entity.discard();
			}
			return null;
		}
		mob.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
		// O caminho do NeoForge para "terminar o nascimento": equipamento do jogo (arco do esqueleto...) e o
		// FinalizeSpawnEvent, onde outros mods agem (ex.: elites do Apotheosis).
		EventHooks.finalizeMobSpawn(mob, level, local, EntitySpawnReason.EVENT, null);
		if (day && mob.is(EntityTypeTags.BURN_IN_DAYLIGHT) && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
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
		boolean night = FarCombat.isNightClock(level.getOverworldClockTime());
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
				min = IStillHereConfig.EVENTS_SOS_MOBS_EASY_MIN.get();
				max = IStillHereConfig.EVENTS_SOS_MOBS_EASY_MAX.get();
			}
			case HARD -> {
				min = IStillHereConfig.EVENTS_SOS_MOBS_HARD_MIN.get();
				max = IStillHereConfig.EVENTS_SOS_MOBS_HARD_MAX.get();
			}
			default -> {
				min = IStillHereConfig.EVENTS_SOS_MOBS_NORMAL_MIN.get();
				max = IStillHereConfig.EVENTS_SOS_MOBS_NORMAL_MAX.get();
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
			case EASY -> IStillHereConfig.EVENTS_SOS_BONUS_EASY.get();
			case HARD -> IStillHereConfig.EVENTS_SOS_BONUS_HARD.get();
			case PEACEFUL -> 0.0;
			default -> IStillHereConfig.EVENTS_SOS_BONUS_NORMAL.get();
		};
	}

	/**
	 * A distância de revelação em uso: events.sos_reveal_distance, mas nunca além da distância de simulação
	 * do servidor menos 1 chunk. Monstros num chunk fora da simulação ficam parados e a luta não acontece.
	 *
	 * @param server o servidor
	 * @return a distância em blocos
	 */
	static double revealDistance(MinecraftServer server) {
		int simulation = (server.getPlayerList().getSimulationDistance() - 1) * 16;
		return Math.max(8, Math.min(IStillHereConfig.EVENTS_SOS_REVEAL_DISTANCE.get(), simulation));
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
		ServerPlayer nearest = null;
		double best = distance * distance;
		for (ServerPlayer player : level.players()) {
			if (player instanceof JnpcPlayer || player.isSpectator()) {
				continue;
			}
			double d = player.distanceToSqr(point);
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
		if (mob.entityTags().contains(AMBUSH_TAG) && mob.level().getServer() != null && isActiveAmbushMob(mob.level().getServer(), mob)) {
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
		if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob) || !mob.entityTags().contains(AMBUSH_TAG)) {
			return;
		}
		MinecraftServer server = event.getLevel().getServer();
		if (server != null && !isActiveAmbushMob(server, mob)) {
			IStillHere.LOGGER.info("Removing a leftover SOS ambush mob ({}) with no active SOS event", mob.getType().getDescriptionId());
			event.setCanceled(true);
		}
	}

	/**
	 * Um monstro da emboscada morreu (por qualquer um): sai da lista e conta como morto.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onLivingDeath(LivingDeathEvent event) {
		if (!(event.getEntity() instanceof Mob mob) || !mob.entityTags().contains(AMBUSH_TAG) || mob.level().getServer() == null) {
			return;
		}
		EventSavedData data = EventSavedData.get(mob.level().getServer());
		for (SosEvent sos : data.sos()) {
			if (sos.mobs.remove(mob.getUUID())) {
				sos.mobsKilled++;
				data.setDirty();
				return;
			}
		}
	}

	/**
	 * Dano depois de calculado (LivingDamageEvent.Post): anota o dano que o JNPC tomou na emboscada (para
	 * o bônus) e quem acertou um monstro da emboscada (os ajudantes).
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
				sos.damageTaken += event.getHealthDamage();
				data.setDirty();
			});
			return;
		}
		if (!(event.getEntity() instanceof Mob mob) || !mob.entityTags().contains(AMBUSH_TAG)) {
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
					IStillHere.LOGGER.info("{} is helping the JNPC {} in its SOS ambush", player.getPlainTextName(), sos.jnpc);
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
		EventSavedData.get(server).sosOf(player.getUUID())
				.filter(sos -> sos.phase == SosEvent.Phase.WAITING)
				.ifPresent(sos -> end(server, sos, Outcome.CANCELLED, "owner_login"));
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
		IStillHere.LOGGER.info("SOS event of the JNPC {} ended: {} {}", event.jnpc, outcome.id, detail);
	}
}
