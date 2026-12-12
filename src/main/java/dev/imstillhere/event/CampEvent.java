/*
 * CampEvent.java: o Acampamento (Fase 6, evento 4).
 *
 * A IDEIA (decisões do usuário, 2026-12-10; PROXIMOS_PASSOS.md, evento 4): longe, numa noite da expedição,
 * o JNPC acampa até o fim da noite. Enquanto acampa:
 *  - as lutas longe ficam mais raras (events.camp_fight_multiplier, padrão 0,25);
 *  - ele não trabalha: o tempo de trabalho da expedição fica parado e ela termina mais tarde;
 *  - ele descansa: a vida volta mais rápido (events.camp_heal_interval_ticks) e custa menos comida
 *    (events.camp_heal_cost_factor; 0,5 = a mesma comida cura o dobro de vida), mesmo com a fome abaixo de
 *    18 (ele come para pagar a cura) e com a regeneração natural desligada.
 * Pedido do usuário: o acampamento é um evento BOM, não um contratempo.
 *
 * QUANDO: só na tarefa expedição, trabalhando no lugar (fase GOING, fora da viagem); só em dimensões com dia
 * e noite (não no Nether nem no Fim); só com comida no inventário. Um sorteio por noite (events.camp_chance,
 * 20%), com a semente fixa da sessão longe; no máximo 1 por sessão do JNPC e um cooldown
 * (events.camp_cooldown_hours), pelas regras comuns (EventRules).
 *
 * COMO A CONTA FUNCIONA: o acampamento acontece DENTRO do relógio longe (FarClock.simulate), que pula de
 * acontecimento em acontecimento. Esta classe dá ao FarClock um "planejador" (Planner) que diz quando a noite
 * começa, se o sorteio daquela noite deu acampamento, até quando ele dura e se uma luta sorteada durante o
 * acampamento acontece mesmo (ver keepsFight). Como tudo sai da semente da sessão longe, a previsão do fim
 * (na saída para longe) e o cálculo de verdade (na volta) sorteiam o mesmo acampamento.
 *
 * A PERMISSÃO (CampGate): as regras comuns (teto, 1 por sessão, cooldown) são lidas uma vez, quando a sessão
 * longe começa, e gravadas no events.dat. Assim um Pedido de Socorro que nasça no meio não muda a conta.
 *
 * CONEXÕES: FarClock (simulate cria o Planner; predictEnd grava a janela prevista; catchUp chama onApplied),
 * EventRules (regras comuns e registro para o Diário), EventSavedData (CampGate), RadarExport (campo de
 * evento) e o comando de teste /ish debug event 4.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.CampGate;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.jnpc.ActivityLog;
import dev.imstillhere.jnpc.FarCombat;
import java.util.Optional;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * O Acampamento. Só métodos estáticos e o planejador usado pelo FarClock.
 */
public final class CampEvent {

	/** Id do evento (tabela da Fase 6 no PROXIMOS_PASSOS.md); chave do contador, do cooldown e do registro. */
	public static final String EVENT_ID = "camp";

	/** Ticks num dia do jogo (o relógio do dia volta a 0 a cada 24 000 ticks). */
	private static final long DAY_LENGTH = 24000L;

	/** Começo da noite no relógio do dia: o mesmo número do FarCombat (céu escuro, monstros na superfície). */
	private static final long NIGHT_START = 13000L;

	/** Fim da noite no relógio do dia (mesmo número do FarCombat). */
	private static final long NIGHT_END = 23000L;

	/**
	 * "Sal" da semente do acampamento: um número qualquer misturado à semente da sessão longe, para este
	 * sorteio não repetir o das lutas (FarCombat) nem o do mapa do tesouro, que partem da mesma semente.
	 */
	private static final long SEED_SALT = 0x43414D50L; // "CAMP" em ASCII

	/** Multiplicador que espalha o número da noite pela semente (constante de "hash" conhecida, 2^64 / phi). */
	private static final long NIGHT_MIX = 0x9E3779B97F4A7C15L;

	/** Só métodos estáticos: ninguém cria um CampEvent. */
	private CampEvent() {
	}

	// ------------------------------------------------------------------------------------------
	// Permissão da sessão longe
	// ------------------------------------------------------------------------------------------

	/**
	 * A permissão do acampamento para a sessão longe da ficha. Se já está gravada (mesmo farSince), devolve a
	 * gravada; senão, decide agora pelas regras comuns, com o relógio do COMEÇO da sessão longe (farSince),
	 * para o cooldown dar a mesma resposta em qualquer hora em que for lido. Não grava nada (quem grava é
	 * {@link #rememberPrediction}).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC (com farSince)
	 * @return a permissão
	 */
	public static CampGate gate(MinecraftServer server, JnpcRecord record) {
		Optional<CampGate> stored = EventSavedData.get(server).camp(record.uuid());
		if (stored.isPresent() && stored.get().farSince() == record.farSince()) {
			return stored.get();
		}
		// "Forçado" pelo comando de teste antes de a sessão longe começar: vale para esta.
		boolean forced = stored.isPresent() && stored.get().farSince() == CampGate.PENDING && stored.get().forced();
		boolean allowed = EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_CAMP_ENABLED.get(), 1, record.farSince());
		return new CampGate(record.farSince(), allowed, forced, 0L, 0L);
	}

	/**
	 * Grava a permissão da sessão longe e a janela prevista do acampamento (chamado pelo FarClock.predictEnd,
	 * logo depois da previsão). A janela serve ao radar ("acampando" com o JNPC em dados).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC (com farSince)
	 * @param start  relógio do mundo em que a sessão longe começa (o "t = 0" da conta)
	 * @param camp   o acampamento previsto, ou {@code null} se nenhum
	 */
	public static void rememberPrediction(MinecraftServer server, JnpcRecord record, long start, @Nullable Camp camp) {
		CampGate gate = gate(server, record);
		EventSavedData.get(server).putCamp(record.uuid(), camp == null ? gate.withWindow(0L, 0L) : gate.withWindow(start + camp.start(), start + camp.end()));
	}

	/**
	 * Comando de teste ({@code /ish debug event 4}): força o acampamento na próxima noite da conta longe,
	 * pulando a chance, o cooldown e o teto. Com o JNPC já longe, vale para a sessão longe atual (a previsão
	 * do fim, feita antes, não sabia: é só um teste); no mundo, vale para a próxima saída para longe.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 */
	public static void force(MinecraftServer server, JnpcRecord record) {
		EventSavedData data = EventSavedData.get(server);
		if (record.farPos().isPresent()) {
			CampGate gate = gate(server, record);
			data.putCamp(record.uuid(), new CampGate(record.farSince(), gate.allowed(), true, gate.windowStart(), gate.windowEnd()));
		} else {
			data.putCamp(record.uuid(), new CampGate(CampGate.PENDING, false, true, 0L, 0L));
		}
	}

	/**
	 * Diz se o JNPC está acampando agora pela previsão gravada (para o radar, com o JNPC em dados).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @param now    o relógio do mundo agora
	 * @return {@code true} se a janela prevista da sessão longe atual cobre {@code now}
	 */
	public static boolean campingNow(MinecraftServer server, JnpcRecord record, long now) {
		return EventSavedData.get(server).camp(record.uuid())
				.filter(gate -> gate.farSince() == record.farSince())
				.map(gate -> gate.campingAt(now))
				.orElse(false);
	}

	/**
	 * A conta longe foi aplicada de verdade (FarClock.catchUp): se o JNPC acampou, conta o evento (teto e
	 * cooldown), deixa o registro para o Diário e uma linha no log do radar. Em todo caso, apaga a permissão
	 * desta sessão longe (a próxima saída para longe decide de novo).
	 *
	 * <p>ORDEM: chamada depois do cálculo e antes de o login apagar a ficha do JNPC (o registro usa o número
	 * da sessão, createdAtMillis da ficha).
	 *
	 * <p>O acampamento forçado pelo comando de teste não conta para o teto nem para o cooldown (como o mapa
	 * forçado do evento 3), mas deixa o registro, para o Diário poder ser conferido.
	 *
	 * @param player    quem recebeu a conta (o JNPC que voltou ou o jogador que entrou): dá o lugar da expedição
	 * @param farRecord a ficha da sessão longe aplicada
	 * @param camp      o acampamento calculado, ou {@code null}
	 */
	public static void onApplied(ServerPlayer player, JnpcRecord farRecord, @Nullable Camp camp) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		EventSavedData data = EventSavedData.get(server);
		// Só a permissão DESTA sessão longe: um "forçado" esperando a próxima (PENDING) fica.
		if (data.camp(farRecord.uuid()).filter(gate -> gate.farSince() == farRecord.farSince()).isPresent()) {
			data.removeCamp(farRecord.uuid());
		}
		if (camp == null) {
			return;
		}
		long startedAt = farRecord.farSince() + camp.start();
		if (!camp.forced()) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_CAMP_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, farRecord, EVENT_ID, startedAt + cooldown);
		}
		// Corações (2 de vida = 1 coração), arredondados para baixo: o Diário fala em corações.
		int hearts = (int) Math.floor(camp.healed() / 2.0F);
		Optional<ExpeditionPlace> place = player.getData(ModAttachments.EXPEDITION_STATE).place();
		String detail = "minutes=" + camp.minutes() + " hearts=" + hearts + " food=" + camp.eaten() + " fights=" + camp.fights()
				// Sem lugar gravado (não deveria acontecer na expedição), o Diário cai no trecho genérico do lugar.
				+ place.map(known -> " place_kind=" + known.kind() + " place_id=" + known.id()).orElse("");
		String outcome = camp.fights() > 0 ? "attacked" : "rested";
		EventRules.addRecord(server, farRecord.uuid(), farRecord.createdAtMillis(), EVENT_ID, outcome, detail);
		// Log do radar: uma linha (a chave leva a sessão longe, para não juntar com outra).
		ActivityLog.add(farRecord.uuid(), "camp:" + farRecord.farSince(), String.format(java.util.Locale.ROOT,
				"acampou por %d min: +%d coração(ões), comeu %d, %d luta(s)", camp.minutes(), hearts, camp.eaten(), camp.fights()));
		ImStillHere.LOGGER.info("Camp of the JNPC of {}: {} min, healed {}, ate {}, {} fight(s){}", farRecord.name(), camp.minutes(),
				String.format(java.util.Locale.ROOT, "%.1f", camp.healed()), camp.eaten(), camp.fights(), camp.forced() ? " (forced)" : "");
	}

	// ------------------------------------------------------------------------------------------
	// O planejador usado pelo FarClock
	// ------------------------------------------------------------------------------------------

	/**
	 * Cria o planejador do acampamento para uma conta longe, ou {@code null} se nesta sessão longe não pode
	 * haver acampamento (sem permissão, fora da expedição no lugar ou numa dimensão sem dia e noite).
	 *
	 * @param player         o jogador da conta (o JNPC, ou o jogador no login): dá a expedição em curso
	 * @param record         a ficha do JNPC (sessão longe, lugar)
	 * @param clockAtStart   relógio do dia do Overworld no começo da sessão longe (o mesmo do FarCombat)
	 * @param expeditionLine {@code true} se a linha do livro que roda longe é uma expedição
	 * @param slots          as vagas do teto de eventos desta conta, divididas com a Ajuda do golem (ver EventSlots)
	 * @return o planejador, ou {@code null}
	 */
	public static @Nullable Planner planner(ServerPlayer player, JnpcRecord record, long clockAtStart, boolean expeditionLine,
			EventSlots slots) {
		MinecraftServer server = player.level().getServer();
		if (server == null || !expeditionLine) {
			return null;
		}
		ExpeditionState state = player.getData(ModAttachments.EXPEDITION_STATE);
		// Só indo ou trabalhando no lugar (GOING). DONE e RETURNING são a volta para casa: sem acampamento.
		if (!state.active() || state.phase() != ExpeditionState.Phase.GOING) {
			return null;
		}
		CampGate gate = gate(server, record);
		if (!gate.allowed() && !gate.forced()) {
			return null;
		}
		// O lugar da expedição (o destino gravado; sem ele, o lugar da ficha longe). Nether e Fim têm a hora
		// parada (has_fixed_time no tipo da dimensão): lá não existe noite para acampar.
		Optional<GlobalPos> place = state.destination().or(record::farPos);
		if (place.isEmpty()) {
			return null;
		}
		ServerLevel level = server.getLevel(place.get().dimension());
		if (level == null || level.dimensionType().hasFixedTime()) {
			return null;
		}
		boolean advanceTime = player.level().getGameRules().get(GameRules.ADVANCE_TIME);
		long seed = record.farSince() ^ record.uuid().getMostSignificantBits() ^ SEED_SALT;
		return new Planner(seed, clockAtStart, advanceTime, gate.forced(), slots);
	}

	/**
	 * O resumo de um acampamento calculado (previsto ou de verdade).
	 *
	 * @param start  quando começou, em ticks desde o começo da sessão longe
	 * @param end    quando acabou (ou quando a conta parou, se foi antes do fim da noite), no mesmo relógio
	 * @param healed quanta vida voltou durante o acampamento
	 * @param eaten  quantas unidades de comida o JNPC comeu durante o acampamento
	 * @param fights quantas lutas aconteceram durante o acampamento
	 * @param forced {@code true} se veio do comando de teste
	 */
	public record Camp(long start, long end, float healed, int eaten, int fights, boolean forced) {

		/** @return quantos minutos o JNPC ficou acampado */
		public long minutes() {
			return Math.max(0L, this.end - this.start) / EventRules.TICKS_PER_MINUTE;
		}
	}

	/**
	 * O planejador do acampamento de UMA conta longe: sorteia cada noite, guarda a janela do acampamento e
	 * conta o que aconteceu nele. Criado por {@link #planner}; usado só dentro do FarClock.simulate.
	 *
	 * <p>ORDEM DE USO no laço do FarClock: {@link #tryStart} no começo do trecho de trabalho (sorteia a noite
	 * se ela começou), {@link #camping} para saber se o trecho é de descanso, {@link #untilChange} para não
	 * pular por cima do anoitecer nem do fim do acampamento, e {@link #keepsFight} a cada luta sorteada.
	 */
	public static final class Planner {

		/** Semente desta sessão longe (com o sal do acampamento). */
		private final long seed;
		/** Relógio do dia no começo da sessão longe. */
		private final long clockAtStart;
		/** Se o dia anda (gamerule; com ela desligada, a hora fica parada). */
		private final boolean advanceTime;
		/** Se o comando de teste forçou (pula a chance). */
		private final boolean forced;
		/** Sorteio das lutas durante o acampamento (quais das sorteadas acontecem mesmo). */
		private final RandomSource fightFilter;
		/** A última noite sorteada (número da noite), para sortear cada noite uma vez só. */
		private long rolledNight = Long.MIN_VALUE;
		/** Começo do acampamento em ticks da sessão longe (-1 = ainda não acampou). */
		private long start = -1L;
		/** Fim do acampamento (o fim da noite), no mesmo relógio. */
		private long end = -1L;
		/** Vida recuperada durante o acampamento. */
		private float healed;
		/** Comida comida durante o acampamento. */
		private int eaten;
		/** Lutas durante o acampamento. */
		private int fights;
		/** As vagas do teto de eventos desta conta (divididas com a Ajuda do golem). */
		private final EventSlots slots;

		/**
		 * @param seed         semente da sessão longe com o sal do acampamento
		 * @param clockAtStart relógio do dia no começo da sessão longe
		 * @param advanceTime  se o dia anda
		 * @param forced       se o comando de teste forçou
		 * @param slots        as vagas do teto de eventos desta conta
		 */
		Planner(long seed, long clockAtStart, boolean advanceTime, boolean forced, EventSlots slots) {
			this.slots = slots;
			this.seed = seed;
			this.clockAtStart = clockAtStart;
			this.advanceTime = advanceTime;
			this.forced = forced;
			this.fightFilter = RandomSource.create(seed ^ NIGHT_MIX);
		}

		/**
		 * Relógio do dia (0 a 23 999) num instante da conta.
		 *
		 * @param t ticks desde o começo da sessão longe
		 * @return o relógio do dia
		 */
		private long dayClock(long t) {
			return Math.floorMod(this.clockAtStart + (this.advanceTime ? t : 0L), DAY_LENGTH);
		}

		/**
		 * Número da noite de um instante (muda a cada anoitecer; com o dia parado, é sempre 0).
		 *
		 * @param t ticks desde o começo da sessão longe
		 * @return o número da noite
		 */
		private long nightIndex(long t) {
			return this.advanceTime ? Math.floorDiv(this.clockAtStart + t - NIGHT_START, DAY_LENGTH) : 0L;
		}

		/**
		 * Se começou uma noite que ainda não foi sorteada, sorteia: com sucesso, o acampamento vai de agora até
		 * o fim da noite. Só um acampamento por conta (e por sessão: a permissão já conta o "1 por sessão").
		 *
		 * @param t       ticks desde o começo da sessão longe
		 * @param hasFood se há comida no inventário (sem comida não acampa; a noite conta como sorteada)
		 */
		public void tryStart(long t, boolean hasFood) {
			if (this.start >= 0L || !FarCombat.isNightClock(this.dayClock(t))) {
				return;
			}
			long night = this.nightIndex(t);
			if (night == this.rolledNight) {
				return;
			}
			this.rolledNight = night;
			if (!hasFood) {
				return;
			}
			// Um sorteio por noite, sempre o mesmo para a mesma noite da mesma sessão longe.
			double roll = RandomSource.create(this.seed ^ (night * NIGHT_MIX)).nextDouble();
			if (!this.forced && roll >= ImStillHereConfig.EVENTS_CAMP_CHANCE.get()) {
				return;
			}
			// O teto de eventos: a Ajuda do golem desta mesma conta pode ter pegado a última vaga (ver EventSlots).
			// Sem vaga, esta noite não tem acampamento; a próxima noite sorteia de novo. O forçado não usa vaga.
			if (!this.forced && !this.slots.take()) {
				return;
			}
			this.start = t;
			// Até o fim da noite; com o dia parado (a noite não acaba), uma noite inteira.
			this.end = t + (this.advanceTime ? NIGHT_END - this.dayClock(t) : NIGHT_END - NIGHT_START);
		}

		/**
		 * @param t ticks desde o começo da sessão longe
		 * @return {@code true} se o JNPC está acampado nesse instante
		 */
		public boolean camping(long t) {
			return this.start >= 0L && t >= this.start && t < this.end;
		}

		/**
		 * Quanto falta até a próxima mudança do acampamento: o fim dele, ou o próximo anoitecer (para o
		 * FarClock não pular por cima do sorteio da noite).
		 *
		 * @param t ticks desde o começo da sessão longe
		 * @return ticks até a mudança (no mínimo 1), ou Long.MAX_VALUE se nada mais muda
		 */
		public long untilChange(long t) {
			if (this.camping(t)) {
				return this.end - t;
			}
			if (this.start >= 0L || !this.advanceTime) {
				return Long.MAX_VALUE; // já acampou, ou a hora está parada (a única noite já foi sorteada)
			}
			long clock = this.dayClock(t);
			long until = Math.floorMod(NIGHT_START - clock, DAY_LENGTH);
			// Já é noite: se ela ainda não foi sorteada, a mudança é agora (o próximo laço sorteia).
			if (until == 0L || FarCombat.isNightClock(clock)) {
				return this.nightIndex(t) == this.rolledNight ? DAY_LENGTH - clock + NIGHT_START : 1L;
			}
			return until;
		}

		/**
		 * Uma luta foi sorteada durante o acampamento: ela acontece mesmo? Com events.camp_fight_multiplier
		 * de 0,25, uma em cada quatro (em média). Tirar lutas ao acaso de um sorteio de lutas é o mesmo que
		 * sorteá-las com a frequência multiplicada (o "afinamento" de um processo de Poisson).
		 *
		 * @return {@code true} se a luta acontece
		 */
		public boolean keepsFight() {
			boolean kept = this.fightFilter.nextDouble() < ImStillHereConfig.EVENTS_CAMP_FIGHT_MULTIPLIER.get();
			if (kept) {
				this.fights++;
			}
			return kept;
		}

		/**
		 * Conta vida recuperada no acampamento.
		 *
		 * @param amount a vida
		 */
		public void addHealed(float amount) {
			this.healed += amount;
		}

		/** Conta uma unidade de comida comida no acampamento. */
		public void addEaten() {
			this.eaten++;
		}

		/**
		 * O resumo do acampamento, se houve um.
		 *
		 * @param simulated até onde a conta foi (o acampamento pode ter sido cortado pela volta do JNPC)
		 * @return o resumo, ou {@code null} se não acampou
		 */
		public @Nullable Camp summary(long simulated) {
			if (this.start < 0L || this.start > simulated) {
				return null;
			}
			return new Camp(this.start, Math.min(this.end, simulated), this.healed, this.eaten, this.fights, this.forced);
		}
	}
}
