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
 *  - TEMPESTADE ("mishap_storm"): segue a trovoada real do mundo (feita nas etapas seguintes).
 *
 * CONEXÕES: chamado pelo JnpcManager.startTrip; usa as regras comuns (EventRules: teto, limite, cooldown e
 * registro para o Diário), o andamento da expedição (ExpeditionPlaces.state: terras desconhecidas e lugar) e
 * o log do radar (ActivityLog).
 */
package dev.istillhere.event;

import dev.istillhere.IStillHere;
import dev.istillhere.config.IStillHereConfig;
import dev.istillhere.data.ExpeditionState;
import dev.istillhere.data.JnpcRecord;
import dev.istillhere.jnpc.ActivityLog;
import dev.istillhere.jnpc.ExpeditionPlaces;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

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
}
