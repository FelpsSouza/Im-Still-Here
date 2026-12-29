/*
 * MishapEvents.java: os Contratempos (Fase 6, evento 5).
 *
 * Dois tipos, cada um com o seu id, o seu limite de 1 por sessão e o seu cooldown (decisão do usuário em
 * 2026-12-10, PROXIMOS_PASSOS.md, evento 5):
 *
 *  - SE PERDER ("mishap_lost"): na partida de uma viagem da expedição (ida ou volta) ou da volta para casa
 *    comum, o JNPC pode se perder. A viagem fica mais longa (events.mishap_lost_extra_*, com piso e teto em
 *    minutos). Como a duração da viagem fica gravada na ficha (TravelInfo.ticks), o FarClock já cobra a fome
 *    de andar do tempo a mais, sorteia as lutas da viagem nele e a previsão do fim já sai certa: este arquivo
 *    só decide o tempo a mais, na partida (JnpcManager.startTrip).
 *
 *  - TEMPESTADE ("mishap_storm"): só na expedição, com o JNPC trabalhando no lugar. Segue a trovoada REAL do
 *    mundo (decisão do usuário): na saída para longe, rememberStormPlace anota se o lugar pode ter tempestade
 *    (StormGate); a cada segundo, tick olha o clima e, numa trovoada, sorteia a chance UMA vez; se der, grava a
 *    janela, que fica definitiva no cálculo (dormir ou /weather clear não a encurtam: "Time Skip do jogador").
 *    Gravar a janela empurra o fim previsto da sessão longe (farEndsAt) pela parte da tempestade.
 *
 * CONEXÕES: chamado pelo JnpcManager.startTrip (se perder), pelo FarClock.predictEnd (lugar da tempestade) e
 * pelo JnpcManager uma vez por segundo (clima); usa as regras comuns (EventRules: teto, limite, cooldown e
 * registro para o Diário), o andamento da expedição (ExpeditionPlaces.state: terras desconhecidas e lugar) e
 * o log do radar (ActivityLog).
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.CampGate;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.JnpcSavedData;
import dev.imstillhere.data.StormGate;
import dev.imstillhere.jnpc.ActivityLog;
import dev.imstillhere.jnpc.ExpeditionPlaces;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ServerLevelData;
import org.jetbrains.annotations.Nullable;

/**
 * Os Contratempos. Só métodos estáticos.
 */
public final class MishapEvents {

	/** Id da tempestade: chave do contador, do cooldown e do registro do Diário. */
	public static final String STORM_ID = "mishap_storm";

	/** Id do "se perder": chave do contador, do cooldown e do registro do Diário. */
	public static final String LOST_ID = "mishap_lost";

	/** Cada tipo de contratempo acontece no máximo esta quantidade de vezes numa sessão (decisão do usuário). */
	private static final int MAX_PER_SESSION = 1;

	/** Milissegundos num minuto (a duração da viagem é contada em milissegundos no JnpcManager). */
	private static final long MILLIS_PER_MINUTE = 60_000L;

	/**
	 * "Sal" da semente do "se perder": um número fixo misturado à semente para que este sorteio não repita o
	 * de outro evento que use a mesma hora de partida. Qualquer número serve; mudar só muda quais viagens se
	 * perdem.
	 */
	private static final long LOST_SEED_SALT = 0x4C05_7A11_0E5DL;

	/** "Sal" da semente da tempestade (mesma ideia do LOST_SEED_SALT). */
	private static final long STORM_SEED_SALT = 0x5703_2A11_7E5DL;

	/**
	 * Folga, em ticks, depois do fim previsto de uma trovoada já sorteada, em que ela ainda conta como a mesma
	 * (o clima acaba de verdade um ou dois ticks depois da conta). Duas trovoadas naturais têm pelo menos 10 min
	 * (12 000 ticks) entre elas, então a folga nunca junta duas.
	 */
	private static final long SAME_STORM_SLACK_TICKS = 40L;

	/**
	 * Estruturas subterrâneas onde a tempestade não pega o JNPC (decisão do usuário, 2026-12-10): embaixo da
	 * terra a chuva não incomoda. TAG (lembrete): uma lista de ids num arquivo JSON do datapack
	 * (data/im_still_here/tags/worldgen/structure/jnpc_storm_sheltered.json), que o dono do servidor pode editar
	 * sem recompilar o mod. Padrão: minas abandonadas, cidades ancestrais, fortalezas e câmaras de desafio.
	 */
	public static final TagKey<Structure> STORM_SHELTERED = TagKey.create(Registries.STRUCTURE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_storm_sheltered"));

	/**
	 * Duração da tempestade forçada pelo comando de teste quando não há trovoada de verdade no mundo, em minutos.
	 * Só para testes; mudar aqui não muda o jogo normal.
	 */
	public static final long FORCED_STORM_MINUTES = 5L;

	/** Ticks num minuto (o relógio do mundo anda 20 ticks por segundo). */
	private static final long TICKS_PER_MINUTE = 20L * 60L;

	/**
	 * Menor sobra (ticks) de uma trovoada depois do acampamento que ainda vira tempestade: 1 minuto, porque o
	 * Diário conta em minutos inteiros (decisão do usuário, 2026-12-28).
	 */
	private static final long MIN_AFTER_CAMP_TICKS = TICKS_PER_MINUTE;

	/**
	 * JNPCs com o "se perder" forçado pelo comando de teste (/ish debug event 5 &lt;jogador&gt; perder), esperando a
	 * próxima viagem. Fica só na memória: é uma ferramenta de teste e some num reinício do servidor.
	 */
	private static final Set<UUID> FORCED_LOST = ConcurrentHashMap.newKeySet();

	/** Só métodos estáticos: ninguém cria um MishapEvents. */
	private MishapEvents() {
	}

	/** O tipo de viagem que pode ter o "se perder" (a viagem de depósito fica de fora). */
	public enum Trip {
		/** A ida da expedição até o lugar. */
		EXPEDITION_GOING,
		/** A volta para casa (comum, ou a volta da expedição: decidido em {@link #rollLost}). */
		HOME
	}

	/**
	 * Marca o "se perder" forçado para a próxima viagem do JNPC (comando de teste). Pula a chance, o teto e o
	 * cooldown, mas deixa o registro do Diário (como o mapa e o acampamento forçados dos eventos 3 e 4).
	 *
	 * @param uuid o UUID do jogador do JNPC
	 */
	public static void forceLost(UUID uuid) {
		FORCED_LOST.add(uuid);
	}

	/**
	 * Sorteia o "se perder" na partida de uma viagem e devolve quanto tempo a mais ela leva.
	 *
	 * <p>ORDEM: chamado pelo JnpcManager.startTrip ANTES de gravar a viagem na ficha, para a duração gravada
	 * (e a previsão do fim feita logo depois) já incluir o tempo a mais. Se der contratempo, o teto da sessão e
	 * o cooldown são gravados aqui mesmo, na partida (o evento "nasce" agora).
	 *
	 * <p>Nas terras desconhecidas (ida até lá ou volta de lá) a chance é multiplicada por
	 * events.mishap_lost_unknown_multiplier: o JNPC não conhece o caminho.
	 *
	 * @param server        o servidor
	 * @param jnpc          o JNPC que está partindo (dá o andamento da expedição)
	 * @param record        a ficha dele (sessão e UUID)
	 * @param trip          o tipo de viagem
	 * @param millis        a duração normal da viagem, em milissegundos
	 * @param departureTick o relógio do mundo na partida (semente do sorteio e começo do cooldown)
	 * @return os milissegundos a mais (0 = não se perdeu)
	 */
	public static long rollLost(MinecraftServer server, ServerPlayer jnpc, JnpcRecord record, Trip trip, long millis, long departureTick) {
		Optional<ExpeditionState> expedition = ExpeditionPlaces.state(jnpc);
		boolean unknown = expedition.map(ExpeditionState::unknown).orElse(false);
		// A volta de uma expedição é uma viagem para casa com o andamento em DONE ou RETURNING.
		String tripName = trip == Trip.EXPEDITION_GOING ? "expedition_going"
				: expedition.filter(state -> state.phase() != ExpeditionState.Phase.GOING).isPresent() ? "expedition_return" : "home";
		// Volta para casa comum: as terras desconhecidas não contam (o andamento pode ser de uma expedição antiga).
		if (tripName.equals("home")) {
			unknown = false;
		}

		boolean forced = FORCED_LOST.remove(record.uuid());
		RandomSource random = RandomSource.create(record.uuid().getMostSignificantBits() ^ departureTick ^ LOST_SEED_SALT);
		if (!forced) {
			if (!EventRules.canStart(server, record, LOST_ID, ImStillHereConfig.EVENTS_MISHAP_LOST_ENABLED.get(), MAX_PER_SESSION, departureTick)) {
				return 0L;
			}
			double chance = ImStillHereConfig.EVENTS_MISHAP_LOST_CHANCE.get()
					* (unknown ? ImStillHereConfig.EVENTS_MISHAP_LOST_UNKNOWN_MULTIPLIER.get() : 1.0);
			if (random.nextDouble() >= Math.min(1.0, chance)) {
				return 0L;
			}
		}

		// Tempo a mais: uma fração sorteada da viagem, entre o piso e o teto em minutos. Se o host deixou o
		// máximo menor que o mínimo (na fração ou nos minutos), vale o mínimo.
		double extraMin = ImStillHereConfig.EVENTS_MISHAP_LOST_EXTRA_MIN.get();
		double extraMax = Math.max(extraMin, ImStillHereConfig.EVENTS_MISHAP_LOST_EXTRA_MAX.get());
		double fraction = extraMin + random.nextDouble() * (extraMax - extraMin);
		long minMillis = (long) (ImStillHereConfig.EVENTS_MISHAP_LOST_MIN_MINUTES.get() * MILLIS_PER_MINUTE);
		long maxMillis = Math.max(minMillis, (long) (ImStillHereConfig.EVENTS_MISHAP_LOST_MAX_MINUTES.get() * MILLIS_PER_MINUTE));
		long extra = Math.clamp((long) (millis * fraction), minMillis, maxMillis);

		if (!forced) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_MISHAP_LOST_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, record, LOST_ID, departureTick + cooldown);
		}
		long minutes = extra / MILLIS_PER_MINUTE;
		// Registro para o Diário: minutos a mais (arredondados para baixo), o tipo de viagem e o lugar da expedição.
		String detail = "minutes=" + minutes + " trip=" + tripName + " unknown=" + unknown
				+ (tripName.equals("home") ? "" : expedition.flatMap(ExpeditionState::place)
						.map(place -> " place_kind=" + place.kind() + " place_id=" + place.id()).orElse(""));
		EventRules.addRecord(server, record.uuid(), record.createdAtMillis(), LOST_ID, "lost", detail);
		ActivityLog.add(record.uuid(), "lost:" + departureTick, String.format(Locale.ROOT,
				"se perdeu no caminho: +%d min de viagem", minutes));
		ImStillHere.LOGGER.info("JNPC of {} got lost on the way ({}): +{} s of travel{}", record.name(), tripName, extra / 1000L,
				forced ? " (forced)" : "");
		return extra;
	}

	// ------------------------------------------------------------------------------------------
	// Tempestade: o lugar (na saída para longe) e o clima (a cada segundo)
	// ------------------------------------------------------------------------------------------

	/**
	 * Anota, na saída para longe, se esta sessão longe pode ter tempestade (StormGate no events.dat).
	 *
	 * <p>Só na expedição em andamento (fase GOING, com lugar), com a sessão longe no lugar ou a caminho dele;
	 * só se a dimensão do lugar tem clima (não no Nether nem no Fim) e o bioma do lugar tem chuva ou neve (sem
	 * tempestade em deserto, savana e terras áridas) e se o lugar não é uma estrutura subterrânea da tag
	 * jnpc_storm_sheltered. Fora disso, apaga a anotação.
	 *
	 * <p>CONTINUIDADE: se a mesma sessão do JNPC já tinha uma anotação (ex.: um jogador passou perto do lugar no
	 * meio da tempestade e o JNPC voltou a ser dados), a trovoada já sorteada e o resto da janela continuam: uma
	 * vez começada, a tempestade fica no cálculo.
	 *
	 * <p>O BIOMA: {@code level.getBiome} num chunk descarregado lê o bioma do gerador do mundo sem carregar o
	 * chunk (o mesmo usado pelo Pedido de Socorro).
	 *
	 * @param server o servidor
	 * @param player o JNPC que está saindo (dá o andamento da expedição)
	 * @param record a ficha da sessão longe (lugar, viagem)
	 * @param start  o começo da sessão longe (relógio do mundo; o farSince)
	 */
	public static void rememberStormPlace(MinecraftServer server, ServerPlayer player, JnpcRecord record, long start) {
		EventSavedData data = EventSavedData.get(server);
		Optional<StormGate> previous = data.storm(record.uuid()).filter(gate -> gate.session() == record.createdAtMillis());
		Optional<ExpeditionState> expedition = ExpeditionPlaces.state(player).filter(state -> state.phase() == ExpeditionState.Phase.GOING);
		Optional<ExpeditionPlace> place = expedition.flatMap(ExpeditionState::place);
		GlobalPos farPos = record.farPos().orElse(null);
		if (place.isEmpty() || farPos == null || !farPos.dimension().equals(place.get().pos().dimension())) {
			data.removeStorm(record.uuid());
			return;
		}
		ServerLevel level = server.getLevel(place.get().pos().dimension());
		// "Pode ter clima": com céu e sem teto, fora do Fim (a mesma regra do Level.canHaveWeather da 26.1.2,
		// que não existe na 1.21.1).
		if (level == null || !level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling()
				|| level.dimension() == net.minecraft.world.level.Level.END) {
			data.removeStorm(record.uuid());
			return;
		}
		// Lugar subterrâneo (estrutura da tag jnpc_storm_sheltered): a tempestade não pega o JNPC.
		if (place.get().isStructure() && level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(place.get().id())
				.map(holder -> holder.is(STORM_SHELTERED)).orElse(false)) {
			data.removeStorm(record.uuid());
			return;
		}
		Biome.Precipitation precipitation = level.getBiome(place.get().pos().pos()).value()
				.getPrecipitationAt(place.get().pos().pos());
		if (precipitation == Biome.Precipitation.NONE) {
			data.removeStorm(record.uuid());
			return;
		}
		// A viagem de ida: os primeiros travel.ticks da sessão longe (FarClock usa a mesma conta).
		long arrival = start + Math.max(0L, record.travel().ticks());
		StormGate gate = new StormGate(record.createdAtMillis(), start, arrival, precipitation == Biome.Precipitation.SNOW,
				previous.map(StormGate::rolledUntil).orElse(0L), 0L, 0L, false, false);
		if (previous.isPresent() && previous.get().hasWindow() && previous.get().windowEnd() > start) {
			// O resto da tempestade da sessão longe anterior continua nesta (já contada e com o cooldown gravado).
			StormGate old = previous.get();
			gate = gate.withWindow(Math.max(old.windowStart(), start), old.windowEnd(), old.forced());
			if (old.recorded()) {
				gate = gate.asRecorded();
			}
		}
		data.putStorm(record.uuid(), gate);
	}

	/**
	 * Confere o clima, uma vez por segundo (chamado pelo JnpcManager). Para cada JNPC longe com o lugar anotado
	 * (StormGate), se há uma trovoada de verdade (chuva e trovão ao mesmo tempo, como o jogo mostra), sorteia a
	 * chance uma vez por trovoada e, se der, grava a janela da tempestade.
	 *
	 * <p>A DURAÇÃO: o jogo guarda quanto falta para a chuva e o trovão acabarem (WeatherData); a trovoada que se
	 * vê acaba no primeiro dos dois. O começo é agora (ou a chegada ao lugar, se o JNPC ainda está na viagem de
	 * ida); o fim é o fim da trovoada, com teto de events.mishap_storm_max_minutes desde o começo.
	 *
	 * <p>NO ACAMPAMENTO: se a trovoada começa com o JNPC acampado, só vale a parte depois do fim do acampamento
	 * (sorteada uma vez, com a mesma chance), e só se sobrar pelo menos MIN_AFTER_CAMP_TICKS.
	 *
	 * <p>O CLIMA DO SERVIDOR É UM SÓ (o da dimensão principal): todas as dimensões com clima chovem juntas.
	 *
	 * @param server o servidor
	 */
	public static void tick(MinecraftServer server) {
		EventSavedData data = EventSavedData.get(server);
		Map<UUID, StormGate> storms = data.storms();
		if (storms.isEmpty()) {
			return;
		}
		long now = server.overworld().getGameTime();
		// 1.21.1: o clima fica nos dados da dimensão principal (a 26.1.2 tinha um WeatherData separado). Os
		// nomes dos métodos (isThundering, getRainTime...) são os mesmos.
		ServerLevelData weather = server.getWorldData().overworldData();
		boolean thunderstorm = weather.isThundering() && weather.isRaining();
		JnpcSavedData jnpcs = JnpcSavedData.get(server);
		for (Map.Entry<UUID, StormGate> entry : storms.entrySet()) {
			UUID uuid = entry.getKey();
			StormGate gate = entry.getValue();
			Optional<JnpcRecord> found = jnpcs.get(uuid);
			if (found.isEmpty() || found.get().createdAtMillis() != gate.session()) {
				data.removeStorm(uuid); // a sessão acabou (o jogador entrou) ou é de outra sessão
				continue;
			}
			JnpcRecord record = found.get();
			// No mundo (um jogador perto) ou numa sessão longe que ainda não foi anotada: espera. A próxima saída
			// para longe anota de novo (rememberStormPlace), levando o resto da janela.
			if (record.farPos().isEmpty() || record.farSince() != gate.farSince() || !thunderstorm) {
				continue;
			}
			// Quanto falta para a trovoada acabar. 0 = o jogo está trocando o clima neste tick (sorteia no próximo).
			long remaining = Math.min(weather.getThunderTime(), weather.getRainTime());
			if (remaining <= 0L) {
				continue;
			}
			long stormEnd = now + remaining;
			// Esta trovoada já foi sorteada? Enquanto o relógio não passou do fim previsto da trovoada sorteada, é
			// a mesma (duas trovoadas naturais têm pelo menos 10 min entre elas). Vale também com o clima parado
			// pela regra advance_weather, em que o "fim" anda junto com o relógio.
			if (gate.rolledUntil() > 0L && now < gate.rolledUntil() + SAME_STORM_SLACK_TICKS) {
				continue;
			}
			// Acampado (janela prevista do Acampamento, evento 4), o JNPC já está abrigado e os dois nunca acontecem
			// juntos (decisão do usuário). Desde 2026-12-28, a parte da trovoada que sobra DEPOIS do acampamento
			// vale: a tempestade começa quando ele acaba. campEnd = 0: não está acampado agora.
			long campEnd = data.camp(uuid).filter(campGate -> campGate.farSince() == record.farSince())
					.filter(campGate -> campGate.campingAt(now)).map(CampGate::windowEnd).orElse(0L);
			long start = Math.max(Math.max(now, gate.arrivalTick()), campEnd);
			long cap = (long) (ImStillHereConfig.EVENTS_MISHAP_STORM_MAX_MINUTES.get() * TICKS_PER_MINUTE);
			long end = Math.min(stormEnd, start + cap);
			if (end <= start) {
				continue; // a trovoada acaba antes de o JNPC chegar ao lugar: não vale (e não é sorteada)
			}
			// A trovoada fica marcada como sorteada ANTES de tudo: dando ou não, não é sorteada de novo.
			data.putStorm(uuid, gate.withRolled(stormEnd));
			// Sobra curta demais, ou a sessão longe acaba antes de o acampamento acabar: não vira contratempo
			// (contaria no teto e no cooldown sem ter efeito nenhum).
			if (campEnd > 0L && (end - start < MIN_AFTER_CAMP_TICKS || record.farEndsAt() > now && start >= record.farEndsAt())) {
				ImStillHere.LOGGER.info("Thunderstorm passed while the JNPC of {} was camping", record.name());
				continue;
			}
			if (gate.hasWindow() || !EventRules.canStart(server, record, STORM_ID, ImStillHereConfig.EVENTS_MISHAP_STORM_ENABLED.get(),
					MAX_PER_SESSION, now)) {
				continue;
			}
			RandomSource random = RandomSource.create(uuid.getMostSignificantBits() ^ stormEnd ^ STORM_SEED_SALT);
			if (random.nextDouble() >= ImStillHereConfig.EVENTS_MISHAP_STORM_CHANCE.get()) {
				ImStillHere.LOGGER.info("Thunderstorm did not catch the JNPC of {}", record.name());
				continue;
			}
			startStorm(server, record, gate.withRolled(stormEnd), start, end, false);
		}
	}

	/**
	 * Grava a janela da tempestade, conta o evento (teto e cooldown, fora do modo forçado) e empurra o fim
	 * previsto da sessão longe.
	 *
	 * <p>O FIM PREVISTO: o JNPC longe não tem entidade, então a previsão não pode ser refeita pelo FarClock
	 * inteiro. Ela é empurrada pela parte da tempestade que cai antes do fim previsto (o trabalho fica parado
	 * esse tempo). Se a conta de verdade der outro fim (as lutas também mudaram), nada se perde: na hora
	 * prevista o JNPC volta por um instante, a conta de verdade é aplicada e, sem ninguém perto, ele volta a ser
	 * dados com uma previsão nova (FarSimulation).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC longe
	 * @param gate   a anotação da sessão longe
	 * @param start  começo da tempestade (relógio do mundo)
	 * @param end    fim da tempestade (relógio do mundo)
	 * @param forced {@code true} = comando de teste (não conta para o teto nem para o cooldown)
	 */
	static void startStorm(MinecraftServer server, JnpcRecord record, StormGate gate, long start, long end, boolean forced) {
		EventSavedData.get(server).putStorm(record.uuid(), gate.withWindow(start, end, forced));
		if (!forced) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_MISHAP_STORM_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, record, STORM_ID, start + cooldown);
		}
		if (record.farEndsAt() > start) {
			JnpcSavedData.get(server).put(record.withFarEndsAt(record.farEndsAt() + (end - start)));
		}
		long minutes = (end - start) / TICKS_PER_MINUTE;
		ActivityLog.add(record.uuid(), "storm:" + start, String.format(Locale.ROOT, "%s: abrigado por %d min",
				gate.snow() ? "nevasca" : "tempestade", minutes));
		ImStillHere.LOGGER.info("Thunderstorm caught the JNPC of {}: sheltered from tick {} to {} ({} min){}", record.name(), start, end,
				minutes, forced ? " (forced)" : "");
	}

	// ------------------------------------------------------------------------------------------
	// Tempestade: o planejador usado pelo FarClock e a aplicação na volta
	// ------------------------------------------------------------------------------------------

	/**
	 * Cria o planejador da tempestade para uma conta longe, ou {@code null} se esta sessão longe não tem
	 * tempestade gravada.
	 *
	 * @param server o servidor
	 * @param record a ficha da sessão longe
	 * @return o planejador, ou {@code null}
	 */
	public static @Nullable StormPlan stormPlan(MinecraftServer server, JnpcRecord record) {
		Optional<StormGate> gate = EventSavedData.get(server).storm(record.uuid())
				.filter(found -> found.session() == record.createdAtMillis() && found.farSince() == record.farSince())
				.filter(StormGate::hasWindow);
		if (gate.isEmpty()) {
			return null;
		}
		// A janela gravada está no relógio do mundo; a conta usa ticks desde o começo da sessão longe.
		long start = Math.max(0L, gate.get().windowStart() - record.farSince());
		long end = gate.get().windowEnd() - record.farSince();
		if (end <= start) {
			return null;
		}
		return new StormPlan(start, end, record.uuid().getLeastSignificantBits() ^ record.farSince() ^ STORM_SEED_SALT,
				gate.get().snow(), gate.get().forced());
	}

	/**
	 * O que a tempestade fez numa conta longe.
	 *
	 * @param start  começo, em ticks desde o começo da sessão longe
	 * @param end    fim no mesmo relógio (cortado onde a conta parou)
	 * @param fights lutas que aconteceram durante a tempestade
	 * @param snow   {@code true} se foi uma nevasca
	 * @param forced {@code true} se veio do comando de teste
	 */
	public record Storm(long start, long end, int fights, boolean snow, boolean forced) {

		/** @return minutos abrigado (arredondados para baixo) */
		public long minutes() {
			return Math.max(0L, this.end - this.start) / TICKS_PER_MINUTE;
		}
	}

	/**
	 * O planejador da tempestade dentro do FarClock.simulate: diz se um instante da conta é de tempestade, até
	 * quando, e se uma luta sorteada durante a tempestade acontece mesmo.
	 *
	 * <p>DIFERENTE DO ACAMPAMENTO, nada é sorteado aqui: a janela já foi gravada (MishapEvents.tick). O filtro das
	 * lutas usa uma semente fixa por instante da luta, para a previsão e o cálculo de verdade tirarem as mesmas.
	 */
	public static final class StormPlan {

		/** Começo da tempestade em ticks da sessão longe. */
		private final long start;
		/** Fim da tempestade no mesmo relógio. */
		private final long end;
		/** Semente do filtro das lutas. */
		private final long seed;
		/** Se é nevasca. */
		private final boolean snow;
		/** Se veio do comando de teste. */
		private final boolean forced;
		/** Lutas que aconteceram durante a tempestade. */
		private int fights;
		/** Último instante em que o JNPC esteve abrigado (para o resumo; -1 = nunca). */
		private long lastSheltered = -1L;
		/** Primeiro instante em que o JNPC esteve abrigado (-1 = nunca). */
		private long firstSheltered = -1L;

		/**
		 * @param start  começo em ticks da sessão longe
		 * @param end    fim em ticks da sessão longe
		 * @param seed   semente do filtro das lutas
		 * @param snow   se é nevasca
		 * @param forced se veio do comando de teste
		 */
		StormPlan(long start, long end, long seed, boolean snow, boolean forced) {
			this.start = start;
			this.end = end;
			this.seed = seed;
			this.snow = snow;
			this.forced = forced;
		}

		/**
		 * @param t ticks desde o começo da sessão longe
		 * @return {@code true} se a tempestade está acontecendo nesse instante
		 */
		public boolean inWindow(long t) {
			return t >= this.start && t < this.end;
		}

		/**
		 * Anota que o JNPC passou um trecho abrigado (de t até t + dt), para o resumo.
		 *
		 * @param t  começo do trecho
		 * @param dt tamanho do trecho
		 */
		public void sheltered(long t, long dt) {
			if (this.firstSheltered < 0L) {
				this.firstSheltered = t;
			}
			this.lastSheltered = Math.max(this.lastSheltered, t + dt);
		}

		/**
		 * Quanto falta até a próxima mudança: o começo ou o fim da tempestade.
		 *
		 * @param t ticks desde o começo da sessão longe
		 * @return ticks até a mudança (no mínimo 1), ou Long.MAX_VALUE se a tempestade já passou
		 */
		public long untilChange(long t) {
			if (t < this.start) {
				return this.start - t;
			}
			return t < this.end ? this.end - t : Long.MAX_VALUE;
		}

		/**
		 * Uma luta foi sorteada durante a tempestade: ela acontece mesmo? Com
		 * events.mishap_storm_fight_multiplier de 0,5, metade (em média): tirar lutas ao acaso de um sorteio é o
		 * mesmo que sorteá-las com a frequência multiplicada (como no Acampamento).
		 *
		 * @param t o instante da luta (dá a semente: a mesma luta tem sempre o mesmo resultado)
		 * @return {@code true} se a luta acontece
		 */
		public boolean keepsFight(long t) {
			boolean kept = RandomSource.create(this.seed ^ (t * 0x9E37_79B9_7F4A_7C15L)).nextDouble()
					< ImStillHereConfig.EVENTS_MISHAP_STORM_FIGHT_MULTIPLIER.get();
			if (kept) {
				this.fights++;
			}
			return kept;
		}

		/**
		 * O resumo da tempestade nesta conta, se o JNPC chegou a ficar abrigado.
		 *
		 * @return o resumo, ou {@code null}
		 */
		public @Nullable Storm summary() {
			if (this.firstSheltered < 0L) {
				return null;
			}
			return new Storm(this.firstSheltered, this.lastSheltered, this.fights, this.snow, this.forced);
		}
	}

	/**
	 * Depois da conta longe aplicada (FarClock.catchUp): o registro do Diário (uma vez por tempestade, mesmo se
	 * ela caiu em duas sessões longe) e a linha do radar. O teto e o cooldown já foram gravados quando a
	 * tempestade começou (startStorm).
	 *
	 * @param player    quem recebeu a conta (o JNPC que voltou ou o jogador que entrou): dá o lugar da expedição
	 * @param farRecord a ficha da sessão longe aplicada
	 * @param storm     a tempestade da conta, ou {@code null}
	 */
	public static void onStormApplied(ServerPlayer player, JnpcRecord farRecord, @Nullable Storm storm) {
		MinecraftServer server = player.level().getServer();
		if (server == null || storm == null) {
			return;
		}
		EventSavedData data = EventSavedData.get(server);
		Optional<StormGate> gate = data.storm(farRecord.uuid()).filter(found -> found.session() == farRecord.createdAtMillis());
		ActivityLog.add(farRecord.uuid(), "storm-applied:" + farRecord.farSince(), String.format(Locale.ROOT,
				"%s: %d min abrigado, %d luta(s)", storm.snow() ? "nevasca" : "tempestade", storm.minutes(), storm.fights()));
		ImStillHere.LOGGER.info("Storm of the JNPC of {}: {} min sheltered, {} fight(s){}", farRecord.name(), storm.minutes(), storm.fights(),
				storm.forced() ? " (forced)" : "");
		if (gate.isPresent() && gate.get().recorded()) {
			return; // a mesma tempestade, numa segunda sessão longe: o Diário já a conta
		}
		gate.ifPresent(found -> data.putStorm(farRecord.uuid(), found.asRecorded()));
		// Minutos da tempestade inteira (a janela gravada), não só da parte desta conta.
		long minutes = gate.map(found -> (found.windowEnd() - Math.max(found.windowStart(), found.arrivalTick())) / TICKS_PER_MINUTE)
				.orElse(storm.minutes());
		// Como no Acampamento: o andamento lido direto (no login ele pode já ter mudado de fase).
		Optional<ExpeditionPlace> place = player.getData(dev.imstillhere.data.ModAttachments.EXPEDITION_STATE).place();
		String detail = "minutes=" + minutes + " fights=" + storm.fights() + " snow=" + storm.snow()
				+ place.map(known -> " place_kind=" + known.kind() + " place_id=" + known.id()).orElse("");
		EventRules.addRecord(server, farRecord.uuid(), farRecord.createdAtMillis(), STORM_ID, storm.fights() > 0 ? "attacked" : "sheltered", detail);
	}

	/**
	 * O contratempo em andamento de um JNPC longe, para o campo de evento do radar (ferramenta de debug).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC (longe)
	 * @param now    o relógio do mundo agora
	 * @return "tempestade", "nevasca", "perdido no caminho" ou {@code null} (nenhum)
	 */
	public static @Nullable String radarState(MinecraftServer server, JnpcRecord record, long now) {
		Optional<StormGate> storm = EventSavedData.get(server).storm(record.uuid())
				.filter(gate -> gate.session() == record.createdAtMillis() && gate.farSince() == record.farSince());
		if (storm.isPresent() && storm.get().stormAt(now) && now >= storm.get().arrivalTick()) {
			return storm.get().snow() ? "nevasca" : "tempestade";
		}
		// Se perder: o registro foi gravado na partida, que é o começo da sessão longe da viagem (farSince).
		if (record.isTraveling() && EventRules.state(server, record).records().stream()
				.anyMatch(found -> LOST_ID.equals(found.event()) && found.tick() == record.farSince())) {
			return "perdido no caminho";
		}
		return null;
	}

	/**
	 * Comando de teste (/ish debug event 5 &lt;jogador&gt; tempestade): começa a tempestade agora (ou na chegada ao
	 * lugar), sem chance, teto nem cooldown. A duração é a da trovoada real, se houver; senão
	 * {@link #FORCED_STORM_MINUTES} min. Sempre com o teto events.mishap_storm_max_minutes.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @return {@code null} se deu certo, ou o motivo da recusa (em português, para o chat)
	 */
	public static @Nullable String forceStorm(MinecraftServer server, JnpcRecord record) {
		if (record.farPos().isEmpty()) {
			return "o JNPC precisa estar longe (só dados), numa expedição";
		}
		Optional<StormGate> gate = EventSavedData.get(server).storm(record.uuid())
				.filter(found -> found.session() == record.createdAtMillis() && found.farSince() == record.farSince());
		if (gate.isEmpty()) {
			return "esta sessão longe não pode ter tempestade (fora da expedição, Nether ou Fim, bioma sem chuva ou lugar da tag jnpc_storm_sheltered)";
		}
		long now = server.overworld().getGameTime();
		// 1.21.1: o clima fica nos dados da dimensão principal (a 26.1.2 tinha um WeatherData separado). Os
		// nomes dos métodos (isThundering, getRainTime...) são os mesmos.
		ServerLevelData weather = server.getWorldData().overworldData();
		long remaining = weather.isThundering() && weather.isRaining() ? Math.min(weather.getThunderTime(), weather.getRainTime()) : 0L;
		long duration = remaining > 0L ? remaining : FORCED_STORM_MINUTES * TICKS_PER_MINUTE;
		long start = Math.max(now, gate.get().arrivalTick());
		long cap = (long) (ImStillHereConfig.EVENTS_MISHAP_STORM_MAX_MINUTES.get() * TICKS_PER_MINUTE);
		startStorm(server, record, gate.get(), start, start + Math.min(duration, cap), true);
		return null;
	}
}
