/*
 * ExpeditionLog.java: o log gravado da ÚLTIMA expedição do JNPC, a matéria-prima da aventura do Diário de
 * Expedição (Fase 6, evento 2; pedido do usuário na Fase 5, "Expedição longa, com diário e log").
 *
 * SÓ A ÚLTIMA: cada expedição nova sobrescreve o log da anterior (decisão do usuário em 2026-12-07). O
 * Diário conta em forma de aventura só a expedição da sessão mais nova; nas sessões antigas, a expedição
 * vira uma linha do resumo (com o que o registro da sessão já guarda).
 *
 * O QUE GUARDA: para onde (tipo e id do lugar, terras desconhecidas, dimensão, distância da base), quando
 * começou e acabou, quanto tempo trabalhou no lugar, como terminou e os contadores SÓ da expedição (itens,
 * mobs, blocos, comida, XP, lutas longe, baús sorteados, depósitos). Os fatos são somados pelos mesmos
 * ganchos do registro da sessão (JournalRecorder), enquanto o log está "em andamento".
 *
 * COMO TERMINA (outcome): "going" enquanto em andamento; "home" (voltou para casa e seguiu o livro);
 * "died" (o JNPC morreu durante a expedição); "interrupted" (o jogador entrou antes de o JNPC voltar).
 *
 * ONDE FICA: attachment JOURNAL_EXPEDITION (ModAttachments), no .dat do jogador, com o inventário: depois
 * de um crash, o log e a bolsa voltam juntos.
 *
 * MUTÁVEL, como o JournalSession: recebe uma soma a cada fato.
 *
 * CONEXÕES: começado e encerrado pelo JournalRecorder (chamado pelo ExpeditionBehavior); lido pela
 * montagem do livro (etapa 6 do evento 2).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/**
 * O log da última expedição.
 */
public final class ExpeditionLog {

	/** Em andamento: o JNPC está indo, trabalhando no lugar ou voltando. */
	public static final String GOING = "going";
	/** Voltou para casa e seguiu o livro. */
	public static final String HOME = "home";
	/** O JNPC morreu durante a expedição. */
	public static final String DIED = "died";
	/** O jogador entrou no servidor antes de o JNPC voltar para casa. */
	public static final String INTERRUPTED = "interrupted";

	/** Codec: como o log é gravado no NBT. Campos opcionais, para arquivos antigos abrirem sem erro. */
	public static final Codec<ExpeditionLog> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.optionalFieldOf("session", 0L).forGetter(ExpeditionLog::sessionId),
			Codec.LONG.optionalFieldOf("start_tick", 0L).forGetter(ExpeditionLog::startTick),
			Codec.LONG.optionalFieldOf("end_tick", 0L).forGetter(ExpeditionLog::endTick),
			Codec.STRING.optionalFieldOf("place_kind", "").forGetter(ExpeditionLog::placeKind),
			Codec.STRING.optionalFieldOf("place", "").forGetter(ExpeditionLog::placeId),
			Codec.BOOL.optionalFieldOf("unknown", false).forGetter(ExpeditionLog::unknown),
			Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(ExpeditionLog::dimension),
			Codec.INT.optionalFieldOf("distance", 0).forGetter(ExpeditionLog::distance),
			Codec.STRING.optionalFieldOf("outcome", GOING).forGetter(ExpeditionLog::outcome),
			Codec.LONG.optionalFieldOf("worked", 0L).forGetter(ExpeditionLog::workedTicks),
			JournalSession.Totals.CODEC.optionalFieldOf("totals").forGetter(log -> Optional.of(log.totals)),
			KindCounter.CODEC.optionalFieldOf("items").forGetter(log -> Optional.of(log.items)),
			KindCounter.CODEC.optionalFieldOf("kills").forGetter(log -> Optional.of(log.kills)),
			Codec.INT.optionalFieldOf("chests", 0).forGetter(ExpeditionLog::chests)
	).apply(instance, (sessionId, startTick, endTick, placeKind, placeId, unknown, dimension, distance, outcome, worked, totals, items,
			kills, chests) -> new ExpeditionLog(sessionId, startTick, endTick, placeKind, placeId, unknown, dimension, distance, outcome,
			worked, totals.orElseGet(JournalSession.Totals::new), items.orElseGet(KindCounter::new), kills.orElseGet(KindCounter::new),
			chests)));

	/** A sessão do JNPC em que a expedição aconteceu (sessionId do JournalSession); 0 = nenhum log. */
	private final long sessionId;
	/** Relógio do mundo na partida. */
	private final long startTick;
	/** Relógio do mundo no fim (0 enquanto em andamento). */
	private long endTick;
	/** "biome", "structure" ou vazio (terras desconhecidas sem lugar conhecido no mundo). */
	private final String placeKind;
	/** O id do bioma ou da estrutura (ex.: "minecraft:desert_pyramid"), ou vazio. */
	private final String placeId;
	/** {@code true} numa expedição às terras desconhecidas. */
	private final boolean unknown;
	/** A dimensão do destino. */
	private final String dimension;
	/** Distância do destino até a base, em blocos (0 se não deu para medir, ex.: outra dimensão). */
	private final int distance;
	/** Como terminou (ver as constantes da classe). */
	private String outcome;
	/** Ticks de trabalho no lugar (o total do ExpeditionState quando o trabalho acabou). */
	private long workedTicks;
	/** Totais simples só da expedição (os mesmos campos da sessão). */
	private final JournalSession.Totals totals;
	/** Itens da expedição, por tipo. */
	private final KindCounter items;
	/** Mobs derrotados na expedição, por tipo. */
	private final KindCounter kills;
	/** Baús (e areias suspeitas) do lugar sorteados. */
	private int chests;

	/**
	 * Log com todos os valores (usado pelo codec e por {@link #start}).
	 *
	 * @param sessionId   a sessão do JNPC
	 * @param startTick   relógio do mundo na partida
	 * @param endTick     relógio do mundo no fim (0 = em andamento)
	 * @param placeKind   tipo do lugar
	 * @param placeId     id do lugar
	 * @param unknown     terras desconhecidas
	 * @param dimension   dimensão do destino
	 * @param distance    distância da base
	 * @param outcome     como terminou
	 * @param workedTicks ticks de trabalho no lugar
	 * @param totals      totais simples
	 * @param items       itens por tipo
	 * @param kills       mobs por tipo
	 * @param chests      baús sorteados
	 */
	public ExpeditionLog(long sessionId, long startTick, long endTick, String placeKind, String placeId, boolean unknown, String dimension,
			int distance, String outcome, long workedTicks, JournalSession.Totals totals, KindCounter items, KindCounter kills, int chests) {
		this.sessionId = sessionId;
		this.startTick = startTick;
		this.endTick = endTick;
		this.placeKind = placeKind;
		this.placeId = placeId;
		this.unknown = unknown;
		this.dimension = dimension;
		this.distance = distance;
		this.outcome = outcome;
		this.workedTicks = workedTicks;
		this.totals = totals;
		this.items = items;
		this.kills = kills;
		this.chests = chests;
	}

	/**
	 * "Nenhum log" (o valor padrão do attachment). Um objeto novo a cada vez, porque o log muda no lugar.
	 *
	 * @return um log vazio
	 */
	public static ExpeditionLog none() {
		return new ExpeditionLog(0L, 0L, 0L, "", "", false, "minecraft:overworld", 0, GOING, 0L, new JournalSession.Totals(),
				new KindCounter(), new KindCounter(), 0);
	}

	/**
	 * Um log novo, na partida de uma expedição.
	 *
	 * @param sessionId a sessão do JNPC
	 * @param startTick relógio do mundo agora
	 * @param placeKind tipo do lugar ("biome", "structure" ou vazio)
	 * @param placeId   id do lugar (ou vazio)
	 * @param unknown   terras desconhecidas
	 * @param dimension dimensão do destino
	 * @param distance  distância da base
	 * @return o log
	 */
	public static ExpeditionLog start(long sessionId, long startTick, String placeKind, String placeId, boolean unknown, String dimension,
			int distance) {
		return new ExpeditionLog(sessionId, startTick, 0L, placeKind, placeId, unknown, dimension, distance, GOING, 0L,
				new JournalSession.Totals(), new KindCounter(), new KindCounter(), 0);
	}

	/** @return {@code true} se há um log (de qualquer expedição, acabada ou não) */
	public boolean exists() {
		return this.sessionId != 0L;
	}

	/** @return {@code true} se a expedição ainda está em andamento (os fatos são somados aqui) */
	public boolean inProgress() {
		return exists() && GOING.equals(this.outcome);
	}

	/**
	 * Encerra o log.
	 *
	 * @param tick    relógio do mundo agora
	 * @param outcome como terminou (ver as constantes)
	 */
	public void end(long tick, String outcome) {
		this.endTick = Math.max(this.startTick, tick);
		this.outcome = outcome;
	}

	/**
	 * Grava o tempo de trabalho no lugar (quando o trabalho acaba).
	 *
	 * @param ticks o total de trabalho
	 */
	public void setWorked(long ticks) {
		this.workedTicks = Math.max(0L, ticks);
	}

	/**
	 * Soma baús sorteados.
	 *
	 * @param count quantos
	 */
	public void addChests(int count) {
		this.chests += Math.max(0, count);
	}

	/** @return a sessão do JNPC em que a expedição aconteceu */
	public long sessionId() {
		return this.sessionId;
	}

	/** @return relógio do mundo na partida */
	public long startTick() {
		return this.startTick;
	}

	/** @return relógio do mundo no fim (0 = em andamento) */
	public long endTick() {
		return this.endTick;
	}

	/** @return o tipo do lugar */
	public String placeKind() {
		return this.placeKind;
	}

	/** @return o id do lugar */
	public String placeId() {
		return this.placeId;
	}

	/** @return {@code true} nas terras desconhecidas */
	public boolean unknown() {
		return this.unknown;
	}

	/** @return a dimensão do destino */
	public String dimension() {
		return this.dimension;
	}

	/** @return a distância da base, em blocos */
	public int distance() {
		return this.distance;
	}

	/** @return como terminou */
	public String outcome() {
		return this.outcome;
	}

	/** @return ticks de trabalho no lugar */
	public long workedTicks() {
		return this.workedTicks;
	}

	/** @return os totais simples (muda no lugar) */
	public JournalSession.Totals totals() {
		return this.totals;
	}

	/** @return os itens por tipo (muda no lugar) */
	public KindCounter items() {
		return this.items;
	}

	/** @return os mobs por tipo (muda no lugar) */
	public KindCounter kills() {
		return this.kills;
	}

	/** @return os baús sorteados */
	public int chests() {
		return this.chests;
	}
}
