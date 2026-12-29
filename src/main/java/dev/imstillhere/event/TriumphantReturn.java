/*
 * TriumphantReturn.java: o Retorno triunfal (Fase 6, evento 9): QUANDO ele acontece.
 *
 * A IDEIA (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, evento 9): ao vivo, o JNPC chega à base
 * depois de uma boa exploração e, com um jogador real por perto, comemora como um jogador feliz (saltos
 * agachando, chifre, foguetes e uma fala); os aldeões perto comemoram junto. Quem faz a comemoração é o
 * CelebrateBehavior (pacote ai); esta classe decide se ela começa.
 *
 * AS CONDIÇÕES, na ordem em que são conferidas (onArrivedHome):
 *  1. chegada à base AO VIVO depois de uma viagem para casa: o JNPC aparece na base no fim da viagem com um
 *     jogador perto (JnpcManager.checkArrivals avisa por expectArrival) ou termina a pé uma viagem
 *     encontrada no caminho (ReturnHomeBehavior avisa o cérebro). Viagem de depósito e ida da expedição
 *     ficam de fora (não são "para casa"); chegada só como dados também (ninguém viu);
 *  2. um jogador real a até events.triumphant_return_witness_distance blocos (64);
 *  3. boa exploração:
 *     - expedição (a chegada encerrou uma expedição, ExpeditionBehavior.finishReturn): trouxe
 *       events.triumphant_return_min_items itens ou mais (32), OU teve outro evento nela (mapa do tesouro,
 *       achado, escavação, Pedido de Socorro vencido), OU foi nas terras desconhecidas;
 *     - trabalho longe: na bolsa de expedição, UM mesmo item soma events.triumphant_return_min_stacks
 *       pilhas cheias ou mais (4; pilha cheia = o tamanho máximo daquele item, 64 para pedra, 16 para
 *       pérola do Fim);
 *  4. regras do evento: ligado, 1 por sessão e o cooldown (events.triumphant_return_cooldown_hours, 2 h).
 *     FORA DO TETO de eventos por sessão (decisão do usuário: o teto serviria de aviso a jogadores de que
 *     um JNPC voltou; EventRules.canStartOutsideCap);
 *  5. a chance (events.triumphant_return_chance, 50%).
 *
 * SÓ AO VIVO: nada aqui roda longe, então não há semente da sessão longe nem previsão do fim.
 *
 * MODO FORÇADO (/ish debug event 9 <jogador>): pula 3, 4 e 5 na próxima chegada ao vivo; ainda exige 1 e 2.
 * Fica só na memória (um reinício do servidor apaga), como o último resultado mostrado pelo comando.
 *
 * CONEXÕES: chamado pelo JnpcBrain.resumeAt (depois de escolher a tarefa); usa o EventRules (limites), o
 * ExpeditionLog (o que a expedição trouxe), a ExpeditionBag (as pilhas) e o CelebrateBehavior (a festa).
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.ai.CelebrateBehavior;
import dev.imstillhere.ai.JnpcBrain;
import dev.imstillhere.bag.ExpeditionBag;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.EventRecord;
import dev.imstillhere.data.ExpeditionLog;
import dev.imstillhere.data.JournalSession;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.JnpcSavedData;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import dev.imstillhere.journal.JournalBook;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * As regras do Retorno triunfal. Só métodos estáticos.
 */
public final class TriumphantReturn {

	/** Id do evento (contagem, cooldown e registro do Diário). */
	public static final String EVENT_ID = "triumphant_return";

	/**
	 * Os eventos que fazem uma expedição contar como boa (decisão do usuário, 2026-12-11): mapa do tesouro,
	 * achado, escavação e Pedido de Socorro (este só vencido, ver {@link #countsAsHighlight}).
	 */
	private static final Set<String> HIGHLIGHT_EVENTS = Set.of(TreasureMaps.EVENT_ID, ExplorationFind.EVENT_ID, ExcavationEvent.EVENT_ID,
			SosEvents.EVENT_ID);

	/** JNPCs que vão aparecer na base no fim de uma viagem para casa (aviso do JnpcManager.checkArrivals). */
	private static final Set<UUID> EXPECTED_ARRIVALS = new HashSet<>();

	/** JNPCs com o Retorno triunfal forçado pelo comando de teste (só na memória). */
	private static final Set<UUID> FORCED = new HashSet<>();

	/** O último resultado de cada JNPC, para o comando de teste mostrar (só na memória). */
	private static final Map<UUID, String> LAST_RESULT = new HashMap<>();

	/**
	 * A expedição (startTick do log) que cada JNPC já teve avaliada numa chegada, para a mesma volta não
	 * ser avaliada duas vezes (por exemplo, recusada pela chance e avaliada de novo numa volta seguinte da
	 * mesma sessão). Só na memória: depois de um reinício, a pior coisa é uma segunda avaliação.
	 */
	private static final Map<UUID, Long> EVALUATED_EXPEDITIONS = new HashMap<>();

	/** Só métodos estáticos. */
	private TriumphantReturn() {
	}

	/**
	 * O que a chegada trouxe de bom: para a fala ({@code {place}}, {@code {count}}) e o Diário.
	 *
	 * @param expedition {@code true} = boa expedição; {@code false} = trabalho longe com muitas pilhas
	 * @param placeKind  "biome" ou "structure" (expedição), ou vazio (pilhas)
	 * @param place      o lugar da expedição (ID do bioma ou estrutura) ou o ID do item das pilhas
	 * @param count      itens trazidos pela expedição, ou a quantidade do item das pilhas
	 */
	public record Haul(boolean expedition, String placeKind, String place, int count) {
	}

	/**
	 * O nome do lugar da expedição (como no Diário) ou do item das pilhas (nome traduzível do jogo), para a
	 * lacuna {place} da fala.
	 *
	 * @param haul o que a chegada trouxe
	 * @return o nome
	 */
	public static Component placeName(Haul haul) {
		if (haul.expedition()) {
			return JournalBook.placeName(haul.placeKind(), haul.place());
		}
		ResourceLocation id = haul.place().isEmpty() ? null : ResourceLocation.tryParse(haul.place());
		Optional<Item> item = id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
		return item.map(found -> new ItemStack(found).getHoverName()).orElse(Component.literal("coisas"));
	}

	/**
	 * Comando de teste (/ish debug event 9 &lt;jogador&gt;): força o Retorno triunfal na próxima chegada ao vivo
	 * do JNPC (pula a chance, o cooldown e as condições de boa exploração; ainda exige alguém perto). Não conta
	 * para o limite da sessão nem para o cooldown. Só na memória.
	 *
	 * @param uuid o UUID do jogador do JNPC
	 * @return o último resultado (para o comando mostrar), se houver
	 */
	public static Optional<String> force(UUID uuid) {
		FORCED.add(uuid);
		return Optional.ofNullable(LAST_RESULT.get(uuid));
	}

	// ------------------------------------------------------------------------------------------
	// Avisos de chegada
	// ------------------------------------------------------------------------------------------

	/**
	 * O JnpcManager avisa que o JNPC vai aparecer na base no fim de uma viagem para casa (com um jogador
	 * perto). Chamado ANTES do spawn, porque o spawn já chama o JnpcBrain.resumeAt, que lê este aviso.
	 *
	 * @param uuid o UUID do JNPC
	 */
	public static void expectArrival(UUID uuid) {
		EXPECTED_ARRIVALS.add(uuid);
	}

	/**
	 * Lê e apaga o aviso de chegada de {@link #expectArrival}. Também chamado pelo JnpcManager depois do
	 * spawn, para um aviso não sobrar quando o JNPC nasceu sem tarefas (o resumeAt não roda).
	 *
	 * @param uuid o UUID do JNPC
	 * @return {@code true} se havia o aviso
	 */
	public static boolean consumeExpectedArrival(UUID uuid) {
		return EXPECTED_ARRIVALS.remove(uuid);
	}

	// ------------------------------------------------------------------------------------------
	// A decisão
	// ------------------------------------------------------------------------------------------

	/**
	 * O JNPC chegou à base ao vivo depois de uma viagem para casa: confere as condições e, se todas
	 * passam, começa a comemoração. Chamado pelo JnpcBrain.resumeAt, DEPOIS de ele escolher a tarefa
	 * seguinte (ou o depósito da expedição): a comemoração guarda esse comportamento e o devolve no fim.
	 *
	 * @param brain          o cérebro do JNPC
	 * @param expeditionHome {@code true} se esta chegada encerrou uma expedição
	 */
	public static void onArrivedHome(JnpcBrain brain, boolean expeditionHome) {
		JnpcPlayer jnpc = brain.jnpc();
		MinecraftServer server = jnpc.level().getServer();
		Optional<JnpcRecord> record = JnpcSavedData.get(server).get(jnpc.getUUID());
		if (record.isEmpty()) {
			return; // saindo do mundo (jogador entrou): nada a comemorar
		}
		boolean forced = FORCED.contains(jnpc.getUUID());
		ServerPlayer witness = nearestWitness(jnpc);
		if (witness == null) {
			// Ninguém viu: nada acontece, nada é gasto (o forçado espera a próxima chegada).
			result(jnpc, "none (nobody within " + ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_WITNESS_DISTANCE.get() + " blocks on arrival)");
			return;
		}
		// A expedição também vale quando o fim dela foi registrado ANTES desta chegada: um jogador encontrou o
		// JNPC no caminho de volta (o log fecha ali) e ele andou o resto até a base (achado nos testes de
		// 2026-12-11). Por isso a pergunta vai ao log: acabou em casa, nesta sessão, e ainda não foi avaliado.
		expeditionHome = expeditionHome || unevaluatedExpedition(jnpc);
		if (expeditionHome) {
			EVALUATED_EXPEDITIONS.put(jnpc.getUUID(), jnpc.getData(ModAttachments.JOURNAL_EXPEDITION.get()).startTick());
		}
		Haul haul = expeditionHome ? expeditionHaul(jnpc, server, record.get()) : stacksHaul(jnpc);
		if (!forced) {
			if (haul == null) {
				result(jnpc, "none (" + (expeditionHome ? "expedition" : "far work") + " was not good enough)");
				return;
			}
			long now = server.overworld().getGameTime();
			if (!EventRules.canStartOutsideCap(server, record.get(), EVENT_ID, ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_ENABLED.get(), 1, now)) {
				result(jnpc, "none (disabled, already this session or cooldown)");
				return;
			}
			if (jnpc.getRandom().nextDouble() >= ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_CHANCE.get()) {
				result(jnpc, "none (chance roll failed)");
				return;
			}
		}
		if (haul == null) {
			// Forçado sem boa exploração: a fala e o Diário ainda precisam de algo para contar.
			haul = expeditionHome ? new Haul(true, expeditionKind(jnpc), expeditionPlace(jnpc), 0) : new Haul(false, "", "", 0);
		}
		FORCED.remove(jnpc.getUUID());
		start(brain, record.get(), witness, haul, forced);
	}

	/**
	 * Começa a comemoração: marca o evento (1 por sessão e o cooldown, fora do teto; não no forçado) e põe o
	 * CelebrateBehavior no lugar do comportamento escolhido na chegada, que volta no fim.
	 *
	 * <p>ORDEM: a marca vem ANTES da comemoração, para uma segunda chegada no meio (não deveria haver) não
	 * começar outra.
	 *
	 * @param brain   o cérebro
	 * @param record  a ficha do JNPC
	 * @param witness o jogador real mais perto
	 * @param haul    o que a chegada trouxe
	 * @param forced  {@code true} = pelo comando de teste
	 */
	private static void start(JnpcBrain brain, JnpcRecord record, ServerPlayer witness, Haul haul, boolean forced) {
		MinecraftServer server = brain.jnpc().level().getServer();
		if (!forced) {
			long now = server.overworld().getGameTime();
			long cooldown = (long) (ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStartedOutsideCap(server, record, EVENT_ID, now + cooldown);
		}
		result(brain.jnpc(), String.format(java.util.Locale.ROOT, "celebrating (%s %s x%d, seen by %s%s)", haul.expedition() ? "expedition" : "stacks",
				haul.place(), haul.count(), witness.getScoreboardName(), forced ? ", forced" : ""));
		brain.celebrate(new CelebrateBehavior(brain.behavior(), witness, haul, forced));
	}

	/**
	 * A comemoração acabou (CelebrateBehavior.finish): grava o registro para o Diário e a linha do radar.
	 *
	 * <p>O REGISTRO (EventRules.addRecord): desfecho "expedition" ou "stacks" e o detalhe, ex.:
	 * "place_kind=structure place_id=minecraft:desert_pyramid count=48 signal=horn_rockets rockets=4
	 * villagers=3 witnesses=Alice,Bob" (expedição) ou "item=minecraft:cobblestone count=320 ..." (pilhas).
	 * O JournalBook monta o trecho com essas lacunas. Sem aviso no chat do jogador do JNPC: ele lê no Diário.
	 *
	 * @param jnpc           o JNPC
	 * @param haul           o que a chegada trouxe
	 * @param horn           {@code true} se o chifre tocou
	 * @param rockets        foguetes do JNPC soltos (gastos)
	 * @param villagers      aldeões que comemoraram junto
	 * @param villagerRockets foguetes soltos pelos aldeões
	 * @param witnesses      nomes dos jogadores reais perto no fim
	 * @param forced         {@code true} = pelo comando de teste
	 */
	public static void onCelebrated(JnpcPlayer jnpc, Haul haul, boolean horn, int rockets, int villagers, int villagerRockets,
			List<String> witnesses, boolean forced) {
		result(jnpc, String.format(java.util.Locale.ROOT, "celebrated (horn=%s rockets=%d villagers=%d villager_rockets=%d witnesses=%s%s)", horn,
				rockets, villagers, villagerRockets, String.join(",", witnesses), forced ? ", forced" : ""));
		MinecraftServer server = jnpc.level().getServer();
		Optional<JnpcRecord> record = JnpcSavedData.get(server).get(jnpc.getUUID());
		if (record.isEmpty()) {
			return; // o JNPC está saindo (jogador entrou no meio): sem ficha, sem sessão para registrar
		}
		String signal = horn && rockets > 0 ? "horn_rockets" : horn ? "horn" : rockets > 0 ? "rockets" : "none";
		StringBuilder detail = new StringBuilder();
		if (haul.expedition()) {
			detail.append("place_kind=").append(haul.placeKind().isEmpty() ? "none" : haul.placeKind())
					.append(" place_id=").append(haul.place().isEmpty() ? "none" : haul.place());
		} else if (!haul.place().isEmpty()) {
			detail.append("item=").append(haul.place());
		}
		detail.append(detail.isEmpty() ? "" : " ").append("count=").append(haul.count()).append(" signal=").append(signal).append(" rockets=")
				.append(rockets).append(" villagers=").append(villagers);
		if (!witnesses.isEmpty()) {
			// Nomes de jogador não têm espaço (o detalhe é separado por espaços).
			detail.append(" witnesses=").append(String.join(",", witnesses));
		}
		if (forced) {
			detail.append(" forced=true");
		}
		EventRules.addRecord(server, jnpc.getUUID(), record.get().createdAtMillis(), EVENT_ID, haul.expedition() ? "expedition" : "stacks",
				detail.toString());
		// Log do radar (ActivityLog): uma linha por sessão (a chave leva a sessão).
		dev.imstillhere.jnpc.ActivityLog.add(jnpc.getUUID(), "triumph:" + record.get().createdAtMillis(), String.format(java.util.Locale.ROOT,
				"retorno triunfal (%s): chifre %s, %d foguete(s), %d aldeão(ões) comemorando, visto por %s", haul.expedition()
						? "expedição " + haul.place() : haul.count() + " x " + haul.place(), horn ? "sim" : "não", rockets, villagers,
				witnesses.isEmpty() ? "ninguém" : String.join(", ", witnesses)));
	}

	/**
	 * O jogador real (fora do espectador) mais perto do JNPC, a até a distância da config.
	 *
	 * @param jnpc o JNPC
	 * @return o jogador, ou {@code null}
	 */
	public static @Nullable ServerPlayer nearestWitness(JnpcPlayer jnpc) {
		double limit = ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_WITNESS_DISTANCE.get();
		ServerPlayer nearest = null;
		double best = limit * limit;
		for (ServerPlayer player : jnpc.serverLevel().players()) {
			if (player instanceof JnpcPlayer || player.isSpectator()) {
				continue;
			}
			double distance = player.distanceToSqr(jnpc);
			if (distance <= best) {
				best = distance;
				nearest = player;
			}
		}
		return nearest;
	}

	/**
	 * Se a última expedição do JNPC terminou em casa nesta sessão e ainda não foi avaliada numa chegada.
	 *
	 * @param jnpc o JNPC
	 * @return {@code true} se esta chegada é a volta dessa expedição
	 */
	private static boolean unevaluatedExpedition(JnpcPlayer jnpc) {
		ExpeditionLog log = jnpc.getData(ModAttachments.JOURNAL_EXPEDITION.get());
		JournalSession session = jnpc.getData(ModAttachments.JOURNAL_SESSION.get());
		return log.exists() && ExpeditionLog.HOME.equals(log.outcome()) && session.active()
				&& log.sessionId() == session.sessionId()
				&& !Long.valueOf(log.startTick()).equals(EVALUATED_EXPEDITIONS.get(jnpc.getUUID()));
	}

	/**
	 * A expedição que acabou de terminar foi boa? Lê o log da expedição (ExpeditionLog, já encerrado como
	 * "voltou para casa" pelo finishReturn, nesta chegada ou no encontro no caminho).
	 *
	 * @param jnpc   o JNPC
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @return o que ela trouxe, ou {@code null} se não foi boa
	 */
	private static @Nullable Haul expeditionHaul(JnpcPlayer jnpc, MinecraftServer server, JnpcRecord record) {
		ExpeditionLog log = jnpc.getData(ModAttachments.JOURNAL_EXPEDITION.get());
		if (!log.exists() || !ExpeditionLog.HOME.equals(log.outcome())) {
			return null; // morte ou interrupção não são "boa exploração"
		}
		int items = log.items().total();
		boolean highlight = false;
		for (EventRecord event : EventRules.state(server, record).records()) {
			// Só os eventos da janela da expedição (da partida até agora).
			if (event.tick() >= log.startTick() && event.tick() <= log.endTick() && countsAsHighlight(event)) {
				highlight = true;
				break;
			}
		}
		boolean good = items >= ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_MIN_ITEMS.get() || highlight || log.unknown();
		return good ? new Haul(true, log.placeKind(), log.placeId(), items) : null;
	}

	/**
	 * O tipo do lugar da última expedição ("biome" ou "structure"; para o modo forçado sem boa exploração).
	 *
	 * @param jnpc o JNPC
	 * @return o tipo, ou "" sem log
	 */
	private static String expeditionKind(JnpcPlayer jnpc) {
		ExpeditionLog log = jnpc.getData(ModAttachments.JOURNAL_EXPEDITION.get());
		return log.exists() ? log.placeKind() : "";
	}

	/**
	 * O lugar da última expedição (para o modo forçado sem boa exploração).
	 *
	 * @param jnpc o JNPC
	 * @return o ID do lugar, ou "" sem log
	 */
	private static String expeditionPlace(JnpcPlayer jnpc) {
		ExpeditionLog log = jnpc.getData(ModAttachments.JOURNAL_EXPEDITION.get());
		return log.exists() ? log.placeId() : "";
	}

	/**
	 * Um registro de evento faz a expedição contar como boa? O Pedido de Socorro só se foi vencido.
	 *
	 * @param event o registro
	 * @return {@code true} se conta
	 */
	private static boolean countsAsHighlight(EventRecord event) {
		if (!HIGHLIGHT_EVENTS.contains(event.event())) {
			return false;
		}
		return !SosEvents.EVENT_ID.equals(event.event()) || SosEvents.Outcome.SUCCESS.id.equals(event.outcome());
	}

	/**
	 * Na volta de um trabalho longe: o item da bolsa com mais pilhas cheias, se passar do mínimo da config.
	 * As pilhas de um mesmo item são somadas (a bolsa pode ter várias pilhas pela metade do mesmo item);
	 * "mesmo item" = o mesmo tipo (ex.: pedra), sem olhar encantamentos ou nomes.
	 *
	 * @param jnpc o JNPC
	 * @return o item e a quantidade, ou {@code null} se nenhum item passa do mínimo
	 */
	private static @Nullable Haul stacksHaul(JnpcPlayer jnpc) {
		Map<Item, Integer> totals = new HashMap<>();
		for (ItemStack stack : ExpeditionBag.of(jnpc).items()) {
			totals.merge(stack.getItem(), stack.getCount(), Integer::sum);
		}
		int minStacks = ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_MIN_STACKS.get();
		Item best = null;
		double bestStacks = 0.0;
		for (Map.Entry<Item, Integer> entry : totals.entrySet()) {
			// getDefaultMaxStackSize: o tamanho da pilha cheia do item (64, 16 ou 1).
			double stacks = entry.getValue() / (double) Math.max(1, entry.getKey().getDefaultMaxStackSize());
			if (stacks > bestStacks) {
				bestStacks = stacks;
				best = entry.getKey();
			}
		}
		if (best == null || bestStacks < minStacks) {
			return null;
		}
		return new Haul(false, "", BuiltInRegistries.ITEM.getKey(best).toString(), totals.get(best));
	}

	/**
	 * Grava (na memória e no log do servidor) o resultado da última tentativa, para o comando de teste.
	 *
	 * @param jnpc   o JNPC
	 * @param result o texto (em inglês, como o resto do log)
	 */
	static void result(JnpcPlayer jnpc, String result) {
		LAST_RESULT.put(jnpc.getUUID(), result);
		ImStillHere.LOGGER.info("Triumphant return of {}: {}", jnpc.getScoreboardName(), result);
	}
}
