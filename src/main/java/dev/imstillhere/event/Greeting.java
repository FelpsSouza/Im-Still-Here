/*
 * Greeting.java: a Saudação (Fase 6, evento 10): QUANDO o JNPC cumprimenta, encara ou responde.
 *
 * A IDEIA (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, evento 10): ao vivo, um jogador real passa
 * perto do JNPC e ele para, olha, agacha, acena e diz uma fala, como um jogador faria. Quem faz o gesto é o
 * GreetBehavior (pacote ai); esta classe decide se ele começa e grava o que aconteceu.
 *
 * OS TRÊS CASOS:
 *  1. O JNPC CUMPRIMENTA (iniciativa dele): um jogador real ENTRA no raio events.greeting_distance (8
 *     blocos; quem já estava parado perto não conta de novo) e o JNPC o enxerga. Valem a chance (40%), o
 *     cooldown do par JNPC-jogador (20 min), o cooldown de QUALQUER JNPC para aquele jogador (1 min) e o
 *     limite de 10 por sessão. FORA do teto de eventos por sessão (EventRules.canStartOutsideCap).
 *     Também vale A BANDEIRA (abaixo): com ela levantada para esse jogador, o JNPC não o cumprimenta.
 *  2. ENCARAR: o jogador está AGACHADO (não é cumprimentado) e olha na direção do JNPC (o JNPC está num cone
 *     de 60° do olhar dele, sem parede no meio): o JNPC o encara por events.greeting_stare_seconds (5 s).
 *     Não gasta cooldown, limite nem vai ao Diário; no máximo 1 a cada greeting_stare_cooldown_minutes.
 *  3. O JOGADOR CUMPRIMENTA PRIMEIRO: agacha e levanta events.greeting_reply_crouches vezes (3) em até
 *     greeting_reply_window_seconds (2 s). O JNPC que ele está olhando (o mais alinhado com o olhar, a até 8
 *     blocos e enxergando-o) SEMPRE responde: sem chance, sem cooldown e fora do limite. Os freios são
 *     A BANDEIRA (abaixo) e ter atacado este JNPC na sessão (decisão do usuário, 2026-12-29).
 *     RESPOSTA ATRASADA: comendo ou fora do chão, o JNPC guarda o cumprimento e responde quando terminar, em
 *     até greeting_reply_wait_seconds (10 s), se o jogador ainda estiver perto e à vista (answerPending).
 *
 * A BANDEIRA (pedido do usuário no teste, 2026-12-12: "senão vira spam e atrapalha o JNPC"): cada JNPC tem,
 * por jogador, uma "bandeira de cumprimento". Quando ele entra no mundo, todas estão ABAIXADAS: ele pode
 * cumprimentar o jogador (caso 1) ou responder ao cumprimento dele (caso 3). Feita UMA das duas, a bandeira
 * daquele jogador LEVANTA e o JNPC não cumprimenta nem responde mais a esse jogador. Ela só ABAIXA quando o
 * JNPC vira dados e volta ao mundo (Memory.greeted, que nasce vazia com cada JnpcBrain: no logout, na
 * volta do estado de dados e depois de um reinício). A encarada (caso 2) não mexe na bandeira.
 *
 * QUEM NÃO É CUMPRIMENTADO PELO JNPC (caso 1): espectador, invisível, outro JNPC, quem atacou este JNPC na
 * sessão (markHostile, avisado pelo PlayerThreat) e o jogador que o JNPC está seguindo.
 *
 * QUANDO O JNPC NÃO FAZ NADA DISSO (canGestureNow): lutando ou caçando, fugindo, atacado há pouco, na
 * emboscada do Pedido de Socorro, comemorando (evento 9), com vida baixa, saindo para longe, comendo,
 * dormindo, fora do chão ou em cima da torre, da escada caracol ou da ponte.
 *
 * SÓ AO VIVO: nada aqui roda longe, então não há semente da sessão longe nem previsão do fim.
 *
 * O RELÓGIO: os cooldowns usam o relógio do mundo (getGameTime da Overworld), que só anda com o servidor
 * ligado, como os outros eventos. Os agachos do jogador usam o contador de ticks do servidor.
 *
 * MODO FORÇADO (/ish debug event 10 <jogador>): a próxima aproximação de um jogador a este JNPC pula a
 * chance, os cooldowns e o limite; ainda exige o raio, a visão e o JNPC livre. Só na memória.
 *
 * CONEXÕES: tick chamado pelo JnpcManager.onServerTick a cada tick; usa o EventRules (limite da sessão e
 * registros), o EventSavedData (cooldowns gravados) e o GreetBehavior (o gesto), iniciado por
 * JnpcBrain.startGreeting.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.ai.CelebrateBehavior;
import dev.imstillhere.ai.FollowBehavior;
import dev.imstillhere.ai.GreetBehavior;
import dev.imstillhere.ai.JnpcBehavior;
import dev.imstillhere.ai.JnpcBrain;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.EventRecord;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.data.JnpcEventState;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.JnpcSavedData;
import dev.imstillhere.jnpc.ActivityLog;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * As regras da Saudação. Só métodos estáticos (mais as pequenas classes de memória abaixo).
 */
public final class Greeting {

	/** Id do evento (contagem da sessão, registro do Diário e comando de teste). */
	public static final String EVENT_ID = "greeting";

	/**
	 * De quantos em quantos ticks a aproximação é conferida (20 = 1 vez por segundo). Mais rápido pesaria à
	 * toa: um jogador andando leva vários segundos para cruzar o raio de 8 blocos.
	 */
	private static final int CHECK_INTERVAL_TICKS = 20;

	/**
	 * Cosseno de metade do cone do olhar do jogador (30°, ou seja, um cone de 60°): o JNPC está "no campo de
	 * visão" do jogador quando o ângulo entre o olhar dele e a direção do JNPC é menor que 30°. O campo de
	 * visão inteiro da tela é bem maior (70° ou mais); 60° quer dizer "olhando mais ou menos para o JNPC".
	 */
	private static final double VIEW_CONE_COS = Math.cos(Math.toRadians(30.0));

	/** Motivo de ocupado: comendo ou dormindo (ver {@link #canWaitFor}). */
	private static final String BUSY_EATING = "eating or sleeping";

	/** Motivo de ocupado: no ar, ou em cima da torre, da escada caracol ou da ponte (ver {@link #canWaitFor}). */
	private static final String BUSY_OFF_GROUND = "not on the ground";

	/** Começo da chave do cooldown por jogador na ficha de eventos do JNPC (ver {@link #pairKey}). */
	private static final String PAIR_KEY_PREFIX = EVENT_ID + "@";

	/** Os agachos recentes de cada jogador real (só na memória), para achar o cumprimento do jogador. */
	private static final Map<UUID, CrouchTrack> CROUCHES = new HashMap<>();

	/** Quem atacou cada JNPC na sessão (só na memória; um reinício apaga, o que só deixa o JNPC mais simpático). */
	private static final Map<UUID, Hostiles> HOSTILES = new HashMap<>();

	/** JNPCs com a Saudação forçada pelo comando de teste (só na memória). */
	private static final Set<UUID> FORCED = new HashSet<>();

	/** O último resultado de cada JNPC, para o comando de teste mostrar (só na memória). */
	private static final Map<UUID, String> LAST_RESULT = new HashMap<>();

	/** Só métodos estáticos. */
	private Greeting() {
	}

	/**
	 * O tipo do gesto: o JNPC cumprimenta pela primeira vez na sessão, cumprimenta de novo, responde ao
	 * cumprimento do jogador ou só encara (jogador agachado).
	 */
	public enum Kind {
		/** Primeira saudação do JNPC a este jogador na sessão (fala {@code greeting}). */
		FIRST,
		/** O JNPC já cumprimentou este jogador nesta sessão (fala {@code greeting_again}). */
		AGAIN,
		/** Resposta ao cumprimento do jogador (fala {@code greeting_reply}). */
		REPLY,
		/** Só olha para o jogador agachado, sem aceno nem fala. */
		STARE
	}

	/**
	 * O que o JNPC lembra da Saudação durante UMA aparição no mundo. Fica dentro do JnpcBrain, que nasce com
	 * cada aparição: por isso "a bandeira abaixa quando o JNPC volta ao mundo" é só uma lista que começa vazia.
	 */
	public static final class Memory {

		/** Os jogadores reais que estavam no raio na última conferência (para notar quem ENTRA). */
		private Set<UUID> nearby = new HashSet<>();

		/**
		 * As bandeiras levantadas: os jogadores que o JNPC já cumprimentou OU a quem já respondeu nesta
		 * aparição (ver "A BANDEIRA" no cabeçalho).
		 */
		private final Set<UUID> greeted = new HashSet<>();

		/** Quando o JNPC pode encarar cada jogador agachado de novo (relógio do mundo). */
		private final Map<UUID, Long> stareReadyAt = new HashMap<>();

		/**
		 * Os cumprimentos guardados: quem cumprimentou o JNPC ocupado e até que tick do servidor ele ainda
		 * pode responder. LinkedHashMap guarda a ordem de chegada: o primeiro que cumprimentou é respondido
		 * primeiro.
		 */
		private final Map<UUID, Long> pendingReplies = new LinkedHashMap<>();
	}

	/**
	 * Os agachos recentes de um jogador.
	 */
	private static final class CrouchTrack {

		/** Se o jogador estava agachado no tick anterior. */
		private boolean wasDown;

		/** Os ticks do servidor em que ele levantou depois de agachar (cada um é um agacho completo). */
		private final Deque<Long> ups = new ArrayDeque<>();
	}

	/**
	 * Quem atacou um JNPC numa sessão dele.
	 *
	 * @param session o número da sessão (createdAtMillis da ficha)
	 * @param players os UUIDs dos jogadores que o atacaram
	 */
	private record Hostiles(long session, Set<UUID> players) {
	}

	// ------------------------------------------------------------------------------------------
	// O tick
	// ------------------------------------------------------------------------------------------

	/**
	 * Chamado pelo JnpcManager.onServerTick a cada tick do servidor: acompanha os agachos dos jogadores (precisa
	 * de todos os ticks, porque um agacho rápido dura poucos ticks) e, 1 vez por segundo, confere a
	 * aproximação dos jogadores a cada JNPC no mundo.
	 *
	 * @param server o servidor
	 */
	public static void tick(MinecraftServer server) {
		long tick = server.getTickCount();
		trackCrouches(server, tick);
		answerPending(server, tick);
		if (tick % CHECK_INTERVAL_TICKS != 0) {
			return;
		}
		// Limpa a memória de quem saiu do servidor (barato: poucos jogadores).
		CROUCHES.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
		if (!ImStillHereConfig.EVENTS_GREETING_ENABLED.get()) {
			return;
		}
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
			if (player instanceof JnpcPlayer jnpc && jnpc.brain() != null && jnpc.isAlive()) {
				scan(server, jnpc, jnpc.brain());
			}
		}
	}

	/**
	 * Acompanha, a cada tick, o agachar e levantar de cada jogador real. Quando ele completa
	 * events.greeting_reply_crouches agachos dentro de greeting_reply_window_seconds, é um cumprimento.
	 *
	 * @param server o servidor
	 * @param tick   o contador de ticks do servidor
	 */
	private static void trackCrouches(MinecraftServer server, long tick) {
		long window = Math.round(ImStillHereConfig.EVENTS_GREETING_REPLY_WINDOW_SECONDS.get() * 20.0);
		int needed = ImStillHereConfig.EVENTS_GREETING_REPLY_CROUCHES.get();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player instanceof JnpcPlayer || player.isSpectator()) {
				continue;
			}
			// isShiftKeyDown: a tecla de agachar do jogador, como o servidor a recebe do cliente.
			boolean down = player.isShiftKeyDown();
			CrouchTrack track = CROUCHES.computeIfAbsent(player.getUUID(), uuid -> new CrouchTrack());
			if (track.wasDown && !down) {
				track.ups.addLast(tick);
				while (!track.ups.isEmpty() && tick - track.ups.peekFirst() > window) {
					track.ups.removeFirst();
				}
				if (track.ups.size() >= needed) {
					track.ups.clear(); // o mesmo cumprimento não conta duas vezes
					onPlayerGreets(server, player);
				}
			}
			track.wasDown = down;
		}
	}

	/**
	 * Confere um JNPC (1 vez por segundo): quem entrou no raio, quem está agachado olhando para ele e, se o
	 * JNPC estiver livre, começa no máximo um gesto.
	 *
	 * @param server o servidor
	 * @param jnpc   o JNPC
	 * @param brain  o cérebro dele
	 */
	private static void scan(MinecraftServer server, JnpcPlayer jnpc, JnpcBrain brain) {
		Memory memory = brain.greetingMemory();
		double limit = ImStillHereConfig.EVENTS_GREETING_DISTANCE.get();
		Set<UUID> nowNearby = new HashSet<>();
		List<ServerPlayer> arrived = new ArrayList<>();
		List<ServerPlayer> crouched = new ArrayList<>();
		for (ServerPlayer player : jnpc.serverLevel().players()) {
			if (player instanceof JnpcPlayer || player.isSpectator() || player.distanceToSqr(jnpc) > limit * limit) {
				continue;
			}
			nowNearby.add(player.getUUID());
			if (player.isShiftKeyDown()) {
				crouched.add(player);
			} else if (!memory.nearby.contains(player.getUUID())) {
				arrived.add(player);
			}
		}
		// ORDEM: a lista de "perto" é trocada ANTES de qualquer saída abaixo. Assim quem chegou com o JNPC
		// ocupado (lutando, comendo...) não é cumprimentado depois, já parado ao lado dele: só conta quem ENTRA.
		memory.nearby = nowNearby;
		if (brain.isGreeting() || (arrived.isEmpty() && crouched.isEmpty())) {
			return;
		}
		String busy = busyReason(server, jnpc, brain);
		if (busy != null) {
			if (FORCED.contains(jnpc.getUUID()) && !arrived.isEmpty()) {
				result(jnpc, "skipped (" + busy + ")");
			}
			return;
		}
		long now = server.overworld().getGameTime();
		for (ServerPlayer player : arrived) {
			if (tryGreet(server, jnpc, brain, player, now)) {
				return;
			}
		}
		for (ServerPlayer player : crouched) {
			if (tryStare(jnpc, brain, memory, player, now)) {
				return;
			}
		}
	}

	/**
	 * O caso 1: o JNPC cumprimenta um jogador que acabou de entrar no raio, se as regras deixarem.
	 *
	 * @param server o servidor
	 * @param jnpc   o JNPC
	 * @param brain  o cérebro
	 * @param player o jogador que chegou
	 * @param now    o relógio do mundo
	 * @return {@code true} se a saudação começou
	 */
	private static boolean tryGreet(MinecraftServer server, JnpcPlayer jnpc, JnpcBrain brain, ServerPlayer player, long now) {
		boolean forced = FORCED.contains(jnpc.getUUID());
		// A bandeira: já cumprimentou ou respondeu a este jogador nesta aparição (o forçado passa por cima).
		if (!forced && brain.greetingMemory().greeted.contains(player.getUUID())) {
			return false;
		}
		String refused = refusedTarget(jnpc, brain, player);
		if (refused != null) {
			if (forced) {
				result(jnpc, "skipped " + player.getScoreboardName() + " (" + refused + ")");
			}
			return false;
		}
		Optional<JnpcRecord> record = JnpcSavedData.get(server).get(jnpc.getUUID());
		if (record.isEmpty()) {
			return false; // o JNPC está saindo (o jogador dele entrou): sem ficha, sem sessão
		}
		if (!forced) {
			JnpcEventState state = EventRules.state(server, record.get());
			boolean rules = EventRules.canStartOutsideCap(server, record.get(), EVENT_ID, true,
					ImStillHereConfig.EVENTS_GREETING_MAX_PER_SESSION.get(), now)
					&& now >= state.readyAt(pairKey(player.getUUID()))
					&& now >= EventSavedData.get(server).greetingReadyAt(player.getUUID());
			// A chance só é sorteada depois das regras: um sorteio perdido não "gasta" nada.
			if (!rules || jnpc.getRandom().nextDouble() >= ImStillHereConfig.EVENTS_GREETING_CHANCE.get()) {
				return false;
			}
		}
		FORCED.remove(jnpc.getUUID());
		brain.greetingMemory().greeted.add(player.getUUID()); // levanta a bandeira
		boolean again = metThisSession(server, record.get(), player.getUUID());
		// ORDEM: o limite da sessão e os cooldowns são marcados AGORA, no começo do gesto (como nos outros
		// eventos): se uma luta interromper o aceno, a saudação já contou e não recomeça no segundo seguinte.
		// O forçado (comando de teste) não conta para o limite nem para os cooldowns, como nos outros eventos.
		if (!forced) {
			EventRules.markStartedOutsideCap(server, record.get(), EVENT_ID, now);
			markCooldowns(server, record.get(), player.getUUID(), now);
		}
		start(server, jnpc, brain, player, again ? Kind.AGAIN : Kind.FIRST, record.get(), forced);
		return true;
	}

	/**
	 * O caso 2: o JNPC encara um jogador agachado que olha para ele.
	 *
	 * @param jnpc   o JNPC
	 * @param brain  o cérebro
	 * @param memory a memória da aparição
	 * @param player o jogador agachado
	 * @param now    o relógio do mundo
	 * @return {@code true} se a encarada começou
	 */
	private static boolean tryStare(JnpcPlayer jnpc, JnpcBrain brain, Memory memory, ServerPlayer player, long now) {
		if (ImStillHereConfig.EVENTS_GREETING_STARE_SECONDS.get() <= 0.0 || player.isInvisible()
				|| now < memory.stareReadyAt.getOrDefault(player.getUUID(), 0L)
				|| !jnpc.hasLineOfSight(player) || viewAlignment(player, jnpc) < VIEW_CONE_COS) {
			return false;
		}
		long cooldown = Math.round(ImStillHereConfig.EVENTS_GREETING_STARE_COOLDOWN_MINUTES.get() * EventRules.TICKS_PER_MINUTE);
		memory.stareReadyAt.put(player.getUUID(), now + cooldown);
		brain.startGreeting(new GreetBehavior(jnpc, Kind.STARE, player.getUUID(), null));
		ImStillHere.LOGGER.info("JNPC of {} is staring at crouching player {}", jnpc.getScoreboardName(), player.getScoreboardName());
		return true;
	}

	/**
	 * O caso 3: o jogador completou os agachos do cumprimento. Responde o JNPC que ele está olhando.
	 *
	 * @param server o servidor
	 * @param player o jogador que cumprimentou
	 */
	private static void onPlayerGreets(MinecraftServer server, ServerPlayer player) {
		if (!ImStillHereConfig.EVENTS_GREETING_ENABLED.get()) {
			return;
		}
		double limit = ImStillHereConfig.EVENTS_GREETING_DISTANCE.get();
		JnpcPlayer best = null;
		double bestAlignment = VIEW_CONE_COS;
		for (ServerPlayer other : player.serverLevel().players()) {
			if (other instanceof JnpcPlayer jnpc && jnpc.brain() != null && jnpc.isAlive() && jnpc.distanceToSqr(player) <= limit * limit) {
				double alignment = viewAlignment(player, jnpc);
				if (alignment >= bestAlignment && jnpc.hasLineOfSight(player)) {
					bestAlignment = alignment;
					best = jnpc;
				}
			}
		}
		if (best == null) {
			return; // agachou sem olhar para nenhum JNPC: não era com ele
		}
		// Quem o atacou não ganha resposta (decisão do usuário, 2026-12-29).
		if (isHostile(best, player.getUUID())) {
			result(best, "reply refused to " + player.getScoreboardName() + " (attacked this jnpc in this session)");
			return;
		}
		JnpcBrain brain = best.brain();
		if (brain.greetingMemory().greeted.contains(player.getUUID())) {
			result(best, "reply refused to " + player.getScoreboardName() + " (flag raised: already greeted in this appearance)");
			return;
		}
		// Uma encarada em andamento vira a resposta (o jogador agachado que encara e cumprimenta).
		if (brain.isGreeting() && !brain.isStaring()) {
			return;
		}
		String busy = busyReason(server, best, brain);
		if (busy != null) {
			long wait = Math.round(ImStillHereConfig.EVENTS_GREETING_REPLY_WAIT_SECONDS.get() * 20.0);
			if (wait > 0L && canWaitFor(busy)) {
				// Guarda sem levantar a bandeira: ela só levanta quando a resposta acontece.
				brain.greetingMemory().pendingReplies.put(player.getUUID(), server.getTickCount() + wait);
				result(best, "reply to " + player.getScoreboardName() + " waiting (" + busy + ")");
			} else {
				result(best, "reply skipped (" + busy + ")");
			}
			return;
		}
		reply(server, best, brain, player);
	}

	/**
	 * Diz se o motivo de o JNPC estar ocupado é curto e inofensivo: comendo ou fora do chão. Nos outros
	 * (luta, perigo, vida baixa, comemoração, saindo para longe) o cumprimento é ignorado.
	 *
	 * @param busy o motivo devolvido por {@link #busyReason}
	 * @return {@code true} se o cumprimento pode ser guardado
	 */
	private static boolean canWaitFor(String busy) {
		return busy.equals(BUSY_EATING) || busy.equals(BUSY_OFF_GROUND);
	}

	/**
	 * Responde aos cumprimentos guardados de cada JNPC que ficou livre (chamado a cada tick; quase sempre a
	 * lista está vazia e nada acontece). Um pedido é descartado quando: o tempo acabou, o jogador saiu do
	 * servidor, a bandeira levantou, o jogador atacou o JNPC, ou começou algo que não pode esperar (uma luta).
	 * Longe demais ou sem ser visto, o pedido continua guardado até o tempo acabar.
	 *
	 * @param server o servidor
	 * @param tick   o contador de ticks do servidor
	 */
	private static void answerPending(MinecraftServer server, long tick) {
		double limit = ImStillHereConfig.EVENTS_GREETING_DISTANCE.get();
		for (ServerPlayer other : List.copyOf(server.getPlayerList().getPlayers())) {
			if (!(other instanceof JnpcPlayer jnpc) || jnpc.brain() == null || jnpc.brain().greetingMemory().pendingReplies.isEmpty()) {
				continue;
			}
			JnpcBrain brain = jnpc.brain();
			Memory memory = brain.greetingMemory();
			String busy = busyReason(server, jnpc, brain);
			if (!jnpc.isAlive() || !ImStillHereConfig.EVENTS_GREETING_ENABLED.get() || (busy != null && !canWaitFor(busy))) {
				memory.pendingReplies.clear();
				result(jnpc, "waiting reply dropped (" + (busy == null ? "off" : busy) + ")");
				continue;
			}
			// Iterator: o jeito seguro de tirar itens de uma lista enquanto se anda por ela.
			Iterator<Map.Entry<UUID, Long>> pending = memory.pendingReplies.entrySet().iterator();
			while (pending.hasNext()) {
				Map.Entry<UUID, Long> entry = pending.next();
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				if (player == null || tick > entry.getValue() || memory.greeted.contains(entry.getKey()) || isHostile(jnpc, entry.getKey())) {
					pending.remove();
					result(jnpc, "waiting reply dropped (too late, already greeted, gone or attacked this jnpc)");
					continue;
				}
				if (busy == null && (!brain.isGreeting() || brain.isStaring()) && !player.isSpectator() && player.level() == jnpc.level()
						&& player.distanceToSqr(jnpc) <= limit * limit && jnpc.hasLineOfSight(player)) {
					pending.remove();
					reply(server, jnpc, brain, player);
					break; // um gesto de cada vez: o próximo espera este acabar
				}
			}
		}
	}

	/**
	 * Começa a resposta ao cumprimento de um jogador: levanta a bandeira, marca os cooldowns e faz o gesto.
	 *
	 * @param server o servidor
	 * @param best   o JNPC que responde
	 * @param brain  o cérebro dele
	 * @param player o jogador que cumprimentou
	 */
	private static void reply(MinecraftServer server, JnpcPlayer best, JnpcBrain brain, ServerPlayer player) {
		Optional<JnpcRecord> record = JnpcSavedData.get(server).get(best.getUUID());
		if (record.isEmpty()) {
			return;
		}
		brain.greetingMemory().greeted.add(player.getUUID()); // levanta a bandeira
		long now = server.overworld().getGameTime();
		// Decisão do Claude (a confirmar): a resposta também começa o cooldown da iniciativa para este
		// jogador, para o JNPC não cumprimentá-lo de novo logo depois de responder.
		markCooldowns(server, record.get(), player.getUUID(), now);
		start(server, best, brain, player, Kind.REPLY, record.get(), false);
	}

	// ------------------------------------------------------------------------------------------
	// Começo e registro
	// ------------------------------------------------------------------------------------------

	/**
	 * Começa o gesto e grava o registro do Diário e a linha do radar.
	 *
	 * @param server o servidor
	 * @param jnpc   o JNPC
	 * @param brain  o cérebro
	 * @param player o jogador saudado
	 * @param kind   o tipo (FIRST, AGAIN ou REPLY)
	 * @param record a ficha do JNPC
	 * @param forced {@code true} se veio do comando de teste
	 */
	private static void start(MinecraftServer server, JnpcPlayer jnpc, JnpcBrain brain, ServerPlayer player, Kind kind, JnpcRecord record,
			boolean forced) {
		String messageKey = switch (kind) {
			case FIRST -> JnpcMessages.GREETING;
			case AGAIN -> JnpcMessages.GREETING_AGAIN;
			default -> JnpcMessages.GREETING_REPLY;
		};
		brain.startGreeting(new GreetBehavior(jnpc, kind, player.getUUID(), messageKey));
		addRecord(server, record, player, kind);
		String name = player.getScoreboardName();
		String what = switch (kind) {
			case FIRST -> "cumprimentou " + name;
			case AGAIN -> "cumprimentou " + name + " de novo";
			default -> "respondeu ao cumprimento de " + name;
		};
		ActivityLog.add(jnpc.getUUID(), "greeting:" + player.getUUID(), "saudação: " + what);
		result(jnpc, "greeted " + name + " (" + kind.name().toLowerCase(java.util.Locale.ROOT) + (forced ? ", forced" : "") + ")");
		ImStillHere.LOGGER.info("JNPC of {} {} ({})", jnpc.getScoreboardName(), what, kind);
	}

	/**
	 * Grava o registro da Saudação para o Diário: UM registro por jogador por sessão, com as contagens no
	 * detalhe ("player=&lt;uuid&gt; name=&lt;nome&gt; greets=N replies=N"), trocado a cada nova saudação
	 * (JnpcEventState.withRecordMerged). O "outcome" diz quem cumprimentou primeiro: "greeting" (o JNPC) ou
	 * "reply" (o jogador).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @param player o jogador saudado
	 * @param kind   o tipo
	 */
	private static void addRecord(MinecraftServer server, JnpcRecord record, ServerPlayer player, Kind kind) {
		JnpcEventState state = EventRules.state(server, record);
		String prefix = "player=" + player.getUUID() + " ";
		int greets = 0;
		int replies = 0;
		String outcome = kind == Kind.REPLY ? "reply" : "greeting";
		for (EventRecord old : state.records()) {
			if (old.event().equals(EVENT_ID) && old.detail().startsWith(prefix)) {
				greets = detailInt(old.detail(), "greets");
				replies = detailInt(old.detail(), "replies");
				outcome = old.outcome(); // quem cumprimentou primeiro não muda
				break;
			}
		}
		if (kind == Kind.REPLY) {
			replies++;
		} else {
			greets++;
		}
		// Nomes de jogador não têm espaço (o detalhe é separado por espaços).
		String detail = prefix + "name=" + player.getScoreboardName() + " greets=" + greets + " replies=" + replies;
		long now = server.overworld().getGameTime();
		EventSavedData.get(server).putJnpc(record.uuid(), state.withRecordMerged(new EventRecord(EVENT_ID, outcome, now, detail), prefix));
	}

	/**
	 * Lê um número "chave=N" do detalhe de um registro.
	 *
	 * @param detail o detalhe
	 * @param key    a chave
	 * @return o número, ou 0 se não houver
	 */
	public static int detailInt(String detail, String key) {
		for (String part : detail.split(" ")) {
			if (part.startsWith(key + "=")) {
				try {
					return Integer.parseInt(part.substring(key.length() + 1));
				} catch (NumberFormatException ignored) {
					return 0;
				}
			}
		}
		return 0;
	}

	/**
	 * Diz se o JNPC já cumprimentou (ou respondeu a) este jogador nesta sessão, pelo registro do Diário.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @param player o UUID do jogador
	 * @return {@code true} se já se encontraram
	 */
	private static boolean metThisSession(MinecraftServer server, JnpcRecord record, UUID player) {
		String prefix = "player=" + player + " ";
		return EventRules.state(server, record).records().stream().anyMatch(r -> r.event().equals(EVENT_ID) && r.detail().startsWith(prefix));
	}

	/**
	 * Marca os dois cooldowns da iniciativa: o do par JNPC-jogador e o de qualquer JNPC para este jogador.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @param player o UUID do jogador
	 * @param now    o relógio do mundo
	 */
	private static void markCooldowns(MinecraftServer server, JnpcRecord record, UUID player, long now) {
		long pair = Math.round(ImStillHereConfig.EVENTS_GREETING_PLAYER_COOLDOWN_MINUTES.get() * EventRules.TICKS_PER_MINUTE);
		long any = Math.round(ImStillHereConfig.EVENTS_GREETING_ANY_JNPC_COOLDOWN_MINUTES.get() * EventRules.TICKS_PER_MINUTE);
		EventSavedData data = EventSavedData.get(server);
		data.putJnpc(record.uuid(), EventRules.state(server, record).withReadyAt(pairKey(player), now + pair));
		data.setGreetingReadyAt(player, now + any);
	}

	/**
	 * A chave do cooldown do par JNPC-jogador na ficha de eventos do JNPC.
	 *
	 * @param player o UUID do jogador
	 * @return "greeting@" + o UUID
	 */
	private static String pairKey(UUID player) {
		return PAIR_KEY_PREFIX + player;
	}

	// ------------------------------------------------------------------------------------------
	// Condições
	// ------------------------------------------------------------------------------------------

	/**
	 * Diz por que o JNPC não pode fazer um gesto agora (ou {@code null} se pode). Ver o cabeçalho.
	 *
	 * @param server o servidor
	 * @param jnpc   o JNPC
	 * @param brain  o cérebro
	 * @return o motivo, ou {@code null}
	 */
	private static @Nullable String busyReason(MinecraftServer server, JnpcPlayer jnpc, JnpcBrain brain) {
		if (brain.isInDanger() || brain.combat().isActive()) {
			return "fighting or in danger";
		}
		if (SosEvents.hasActiveAmbush(server, jnpc.getUUID())) {
			return "sos ambush";
		}
		if (brain.behavior() instanceof CelebrateBehavior || brain.isCelebratingSos()) {
			return "celebrating";
		}
		if (jnpc.getHealth() * 100.0F < jnpc.getMaxHealth() * ImStillHereConfig.FOLLOW_RETREAT_HEALTH.get()) {
			return "low health";
		}
		if (jnpc.isLeavingForFar()) {
			return "leaving for far";
		}
		if (jnpc.isUsingItem() || jnpc.isSleeping()) {
			return BUSY_EATING;
		}
		if (!jnpc.onGround() || brain.pillar().isActive() || brain.spiral().isActive() || brain.bridge().isActive()) {
			return BUSY_OFF_GROUND;
		}
		return null;
	}

	/**
	 * Diz por que este jogador não é cumprimentado pelo JNPC (caso 1), ou {@code null} se pode ser.
	 *
	 * @param jnpc   o JNPC
	 * @param brain  o cérebro
	 * @param player o jogador
	 * @return o motivo, ou {@code null}
	 */
	private static @Nullable String refusedTarget(JnpcPlayer jnpc, JnpcBrain brain, ServerPlayer player) {
		if (player.isInvisible()) {
			return "invisible";
		}
		if (isHostile(jnpc, player.getUUID())) {
			return "attacked this jnpc";
		}
		if (isFollowTarget(brain, player)) {
			return "follow target";
		}
		if (!jnpc.hasLineOfSight(player)) {
			return "not seen";
		}
		return null;
	}

	/**
	 * Diz se o JNPC está seguindo este jogador (o comportamento atual, ou o que ele vai retomar, é um
	 * FollowBehavior com este alvo).
	 *
	 * @param brain  o cérebro
	 * @param player o jogador
	 * @return {@code true} se é o alvo do seguir
	 */
	private static boolean isFollowTarget(JnpcBrain brain, ServerPlayer player) {
		JnpcBehavior current = brain.behavior();
		// O limite de passos só protege contra uma cadeia circular por engano (como em JnpcBrain.currentPatrol).
		for (int step = 0; current != null && step < 8; step++) {
			if (current instanceof FollowBehavior follow) {
				ServerPlayer target = follow.target(brain);
				return target != null && target.getUUID().equals(player.getUUID());
			}
			current = current.resumesTo();
		}
		return false;
	}

	/**
	 * O quanto o olhar do jogador aponta para o JNPC: 1 = bem no centro; o cosseno do ângulo entre o olhar e a
	 * direção dos olhos do jogador aos olhos do JNPC.
	 *
	 * @param player o jogador
	 * @param jnpc   o JNPC
	 * @return de -1 a 1
	 */
	private static double viewAlignment(ServerPlayer player, JnpcPlayer jnpc) {
		Vec3 toJnpc = jnpc.getEyePosition().subtract(player.getEyePosition());
		if (toJnpc.lengthSqr() < 1.0E-6) {
			return 1.0;
		}
		return player.getViewVector(1.0F).dot(toJnpc.normalize());
	}

	// ------------------------------------------------------------------------------------------
	// Quem atacou o JNPC
	// ------------------------------------------------------------------------------------------

	/**
	 * Anota que um jogador atacou este JNPC (chamado pelo PlayerThreat a cada golpe de jogador): o JNPC não
	 * cumprimenta mais esse jogador nem responde a ele nesta sessão.
	 *
	 * @param jnpc     o JNPC
	 * @param attacker o UUID do jogador
	 */
	public static void markHostile(JnpcPlayer jnpc, UUID attacker) {
		Optional<JnpcRecord> record = JnpcSavedData.get(jnpc.level().getServer()).get(jnpc.getUUID());
		if (record.isEmpty()) {
			return;
		}
		long session = record.get().createdAtMillis();
		Hostiles hostiles = HOSTILES.get(jnpc.getUUID());
		if (hostiles == null || hostiles.session() != session) {
			hostiles = new Hostiles(session, new HashSet<>());
			HOSTILES.put(jnpc.getUUID(), hostiles);
		}
		hostiles.players().add(attacker);
	}

	/**
	 * Diz se o jogador atacou este JNPC na sessão atual.
	 *
	 * @param jnpc   o JNPC
	 * @param player o UUID do jogador
	 * @return {@code true} se atacou
	 */
	private static boolean isHostile(JnpcPlayer jnpc, UUID player) {
		Hostiles hostiles = HOSTILES.get(jnpc.getUUID());
		if (hostiles == null) {
			return false;
		}
		Optional<JnpcRecord> record = JnpcSavedData.get(jnpc.level().getServer()).get(jnpc.getUUID());
		return record.isPresent() && record.get().createdAtMillis() == hostiles.session() && hostiles.players().contains(player);
	}

	// ------------------------------------------------------------------------------------------
	// Comando de teste
	// ------------------------------------------------------------------------------------------

	/**
	 * Liga o modo forçado para o JNPC de um jogador (/ish debug event 10) e devolve o último resultado anotado
	 * (o da vez anterior), para o comando mostrar.
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return o último resultado, se houver
	 */
	public static Optional<String> force(UUID jnpc) {
		FORCED.add(jnpc);
		return Optional.ofNullable(LAST_RESULT.get(jnpc));
	}

	/**
	 * Diz se o modo forçado ainda espera uma aproximação.
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return {@code true} se está forçado
	 */
	public static boolean isForced(UUID jnpc) {
		return FORCED.contains(jnpc);
	}

	/**
	 * O último resultado anotado para o JNPC (comando de teste).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return o texto, ou {@code null}
	 */
	public static @Nullable String lastResult(UUID jnpc) {
		return LAST_RESULT.get(jnpc);
	}

	/**
	 * Anota o último resultado (comando de teste) e o escreve no log do servidor.
	 *
	 * @param jnpc o JNPC
	 * @param text o resultado
	 */
	private static void result(JnpcPlayer jnpc, String text) {
		LAST_RESULT.put(jnpc.getUUID(), text);
		ImStillHere.LOGGER.info("Greeting of JNPC {}: {}", jnpc.getScoreboardName(), text);
	}
}
