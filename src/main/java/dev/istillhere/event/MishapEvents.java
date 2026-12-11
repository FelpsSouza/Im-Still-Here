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
package dev.istillhere.event;

import dev.istillhere.IStillHere;
import dev.istillhere.config.IStillHereConfig;
import dev.istillhere.data.EventSavedData;
import dev.istillhere.data.ExpeditionPlace;
import dev.istillhere.data.ExpeditionState;
import dev.istillhere.data.JnpcRecord;
import dev.istillhere.data.JnpcSavedData;
import dev.istillhere.data.StormGate;
import dev.istillhere.jnpc.ActivityLog;
import dev.istillhere.jnpc.ExpeditionPlaces;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.WeatherData;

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

	/** Ticks num minuto (o relógio do mundo anda 20 ticks por segundo). */
	private static final long TICKS_PER_MINUTE = 20L * 60L;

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
			if (!EventRules.canStart(server, record, LOST_ID, IStillHereConfig.EVENTS_MISHAP_LOST_ENABLED.get(), MAX_PER_SESSION, departureTick)) {
				return 0L;
			}
			double chance = IStillHereConfig.EVENTS_MISHAP_LOST_CHANCE.get()
					* (unknown ? IStillHereConfig.EVENTS_MISHAP_LOST_UNKNOWN_MULTIPLIER.get() : 1.0);
			if (random.nextDouble() >= Math.min(1.0, chance)) {
				return 0L;
			}
		}

		// Tempo a mais: uma fração sorteada da viagem, entre o piso e o teto em minutos. Se o host deixou o
		// máximo menor que o mínimo (na fração ou nos minutos), vale o mínimo.
		double extraMin = IStillHereConfig.EVENTS_MISHAP_LOST_EXTRA_MIN.get();
		double extraMax = Math.max(extraMin, IStillHereConfig.EVENTS_MISHAP_LOST_EXTRA_MAX.get());
		double fraction = extraMin + random.nextDouble() * (extraMax - extraMin);
		long minMillis = (long) (IStillHereConfig.EVENTS_MISHAP_LOST_MIN_MINUTES.get() * MILLIS_PER_MINUTE);
		long maxMillis = Math.max(minMillis, (long) (IStillHereConfig.EVENTS_MISHAP_LOST_MAX_MINUTES.get() * MILLIS_PER_MINUTE));
		long extra = Math.clamp((long) (millis * fraction), minMillis, maxMillis);

		if (!forced) {
			long cooldown = (long) (IStillHereConfig.EVENTS_MISHAP_LOST_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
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
		IStillHere.LOGGER.info("JNPC of {} got lost on the way ({}): +{} s of travel{}", record.name(), tripName, extra / 1000L,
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
	 * tempestade em deserto, savana e terras áridas). Fora disso, apaga a anotação.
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
		if (level == null || !level.canHaveWeather()) {
			data.removeStorm(record.uuid());
			return;
		}
		Biome.Precipitation precipitation = level.getBiome(place.get().pos().pos()).value()
				.getPrecipitationAt(place.get().pos().pos(), level.getSeaLevel());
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
	 * <p>O CLIMA DO SERVIDOR É UM SÓ (server.getWeatherData): todas as dimensões com clima chovem juntas.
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
		WeatherData weather = server.getWeatherData();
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
			long start = Math.max(now, gate.arrivalTick());
			long cap = (long) (IStillHereConfig.EVENTS_MISHAP_STORM_MAX_MINUTES.get() * TICKS_PER_MINUTE);
			long end = Math.min(stormEnd, start + cap);
			if (end <= start) {
				continue; // a trovoada acaba antes de o JNPC chegar ao lugar: não vale (e não é sorteada)
			}
			// Acampado (janela prevista do Acampamento, evento 4), o JNPC já está abrigado: a trovoada passa sem
			// virar contratempo (decisão do usuário: os dois nunca juntos).
			// A trovoada fica marcada como sorteada ANTES de tudo: dando ou não, não é sorteada de novo.
			data.putStorm(uuid, gate.withRolled(stormEnd));
			boolean camping = data.camp(uuid).filter(campGate -> campGate.farSince() == record.farSince())
					.filter(campGate -> campGate.campingAt(now)).isPresent();
			if (camping || gate.hasWindow() || !EventRules.canStart(server, record, STORM_ID, IStillHereConfig.EVENTS_MISHAP_STORM_ENABLED.get(),
					MAX_PER_SESSION, now)) {
				continue;
			}
			RandomSource random = RandomSource.create(uuid.getMostSignificantBits() ^ stormEnd ^ STORM_SEED_SALT);
			if (random.nextDouble() >= IStillHereConfig.EVENTS_MISHAP_STORM_CHANCE.get()) {
				IStillHere.LOGGER.info("Thunderstorm did not catch the JNPC of {}", record.name());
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
			long cooldown = (long) (IStillHereConfig.EVENTS_MISHAP_STORM_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, record, STORM_ID, start + cooldown);
		}
		if (record.farEndsAt() > start) {
			JnpcSavedData.get(server).put(record.withFarEndsAt(record.farEndsAt() + (end - start)));
		}
		long minutes = (end - start) / TICKS_PER_MINUTE;
		ActivityLog.add(record.uuid(), "storm:" + start, String.format(Locale.ROOT, "%s: abrigado por %d min",
				gate.snow() ? "nevasca" : "tempestade", minutes));
		IStillHere.LOGGER.info("Thunderstorm caught the JNPC of {}: sheltered from tick {} to {} ({} min){}", record.name(), start, end,
				minutes, forced ? " (forced)" : "");
	}
}
