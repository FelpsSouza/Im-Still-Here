/*
 * JnpcEventState.java: a "ficha de eventos" de um JNPC (Fase 6).
 *
 * O QUE GUARDA:
 *  - quantos eventos já aconteceram na SESSÃO atual (do logout ao login), no total e por evento. É a
 *    regra de raridade comum: no máximo events.max_per_session eventos por sessão;
 *  - quando cada evento pode acontecer de novo (cooldown), no relógio do mundo. O cooldown atravessa
 *    sessões: o Pedido de Socorro, por exemplo, tem de 5 a 12 h de servidor ligado entre pedidos;
 *  - o bônus de "menos dano nas lutas longe" ganho na sessão (Pedido de Socorro com ajuda);
 *  - os registros para o Diário de Expedição (EventRecord).
 *
 * O QUE É "A SESSÃO": a ficha do JNPC (JnpcRecord) nasce no logout e é apagada no login; o campo
 * createdAtMillis dela muda a cada logout. Por isso ele serve de "número da sessão": quando a ficha de
 * eventos tem outro número, a parte da sessão (contadores, bônus, registros) é zerada e só os cooldowns
 * ficam (ver EventRules.state).
 *
 * POR QUE NO events.dat (dados do MUNDO) E NÃO NO .dat DO JOGADOR: os eventos longe (situação B do
 * Pedido de Socorro e os eventos 3 a 8) são decididos com o JNPC fora do mundo, quando não há entidade
 * para ler um attachment. Aqui não há itens: uma ficha de eventos que voltasse um pouco no tempo depois
 * de um crash não duplica nem perde nada (no máximo deixa um evento a mais acontecer).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ficha de eventos de um JNPC. Um record (não muda depois de criado): "mudar" é criar uma cópia.
 *
 * @param session            o número da sessão (createdAtMillis da ficha do JNPC) a que os contadores,
 *                           o bônus e os registros pertencem; 0 = nenhuma
 * @param eventsThisSession  quantos eventos aconteceram nesta sessão (todos os tipos)
 * @param countsThisSession  quantos de cada evento (id → número) nesta sessão
 * @param readyAt            quando cada evento (id) pode acontecer de novo, no relógio do mundo
 * @param farDamageReduction o bônus da sessão: fração do dano que o JNPC deixa de tomar nas lutas longe
 *                           (0.2 = 20% a menos). Pedido de Socorro, ver SosEvents
 * @param records            os fatos desta sessão para o Diário de Expedição, na ordem
 */
public record JnpcEventState(long session, int eventsThisSession, Map<String, Integer> countsThisSession, Map<String, Long> readyAt,
		double farDamageReduction, List<EventRecord> records) {

	/** Ficha vazia: nenhuma sessão, nenhum cooldown. */
	public static final JnpcEventState EMPTY = new JnpcEventState(0L, 0, Map.of(), Map.of(), 0.0, List.of());

	/**
	 * Limite de registros guardados por sessão. Uma sessão de 24 h com o teto padrão de 3 eventos gera
	 * poucos registros; o limite só protege o arquivo de crescer sem fim se o host tirar o teto.
	 */
	public static final int MAX_RECORDS = 64;

	/** Codec: como a ficha é gravada no events.dat. Campos opcionais para arquivos antigos abrirem sem erro. */
	public static final Codec<JnpcEventState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.optionalFieldOf("session", 0L).forGetter(JnpcEventState::session),
			Codec.INT.optionalFieldOf("events_this_session", 0).forGetter(JnpcEventState::eventsThisSession),
			// unboundedMap: um mapa "texto -> número" no arquivo (ex.: sos: 1).
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("counts", Map.of()).forGetter(JnpcEventState::countsThisSession),
			Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("ready_at", Map.of()).forGetter(JnpcEventState::readyAt),
			Codec.DOUBLE.optionalFieldOf("far_damage_reduction", 0.0).forGetter(JnpcEventState::farDamageReduction),
			EventRecord.CODEC.listOf().optionalFieldOf("records", List.of()).forGetter(JnpcEventState::records)
	).apply(instance, JnpcEventState::new));

	/**
	 * Cópia sem nenhum cooldown de evento (comando de teste /ish debug cooldowns clear). A contagem da sessão
	 * (o teto e o "1 por sessão") e os registros do Diário ficam.
	 *
	 * @return a cópia
	 */
	public JnpcEventState withoutCooldowns() {
		return new JnpcEventState(this.session, this.eventsThisSession, this.countsThisSession, Map.of(), this.farDamageReduction, this.records);
	}

	/**
	 * A ficha de uma sessão nova: os cooldowns continuam, o resto zera.
	 *
	 * @param newSession o número da sessão nova
	 * @return a cópia
	 */
	public JnpcEventState newSession(long newSession) {
		return new JnpcEventState(newSession, 0, Map.of(), this.readyAt, 0.0, List.of());
	}

	/**
	 * Quantas vezes um evento aconteceu nesta sessão.
	 *
	 * @param event o id do evento
	 * @return o número (0 se nunca)
	 */
	public int countThisSession(String event) {
		return this.countsThisSession.getOrDefault(event, 0);
	}

	/**
	 * Quando um evento pode acontecer de novo.
	 *
	 * @param event o id do evento
	 * @return o relógio do mundo (0 = já pode)
	 */
	public long readyAt(String event) {
		return this.readyAt.getOrDefault(event, 0L);
	}

	/**
	 * Cópia com mais um evento contado nesta sessão e o cooldown dele marcado.
	 *
	 * @param event   o id do evento
	 * @param readyAt quando ele pode acontecer de novo (relógio do mundo)
	 * @return a cópia
	 */
	public JnpcEventState withStarted(String event, long readyAt) {
		return this.withStarted(event, readyAt, true);
	}

	/**
	 * Cópia com o evento contado nesta sessão e o cooldown dele marcado, escolhendo se ele ocupa espaço no
	 * teto da sessão (events.max_per_session).
	 *
	 * <p>Por que existe: o Retorno triunfal (evento 9) é só cosmético e fica fora do teto (decisão do
	 * usuário, 2026-12-11): ele conta só para o próprio limite de 1 por sessão e o próprio cooldown.
	 *
	 * @param event      o id do evento
	 * @param readyAt    quando ele pode acontecer de novo (relógio do mundo)
	 * @param countsCap  {@code true} = também soma no total de eventos da sessão (o teto)
	 * @return a cópia
	 */
	public JnpcEventState withStarted(String event, long readyAt, boolean countsCap) {
		Map<String, Integer> counts = new HashMap<>(this.countsThisSession);
		counts.merge(event, 1, Integer::sum);
		Map<String, Long> ready = new HashMap<>(this.readyAt);
		ready.put(event, readyAt);
		return new JnpcEventState(this.session, this.eventsThisSession + (countsCap ? 1 : 0), Map.copyOf(counts), Map.copyOf(ready),
				this.farDamageReduction, this.records);
	}

	/**
	 * Cópia com só um cooldown trocado, sem contar nada na sessão. Usado pela Saudação (evento 10) para o
	 * cooldown por jogador: a chave é "greeting@" + o UUID do jogador saudado (ver Greeting.pairKey). Fica no
	 * mesmo mapa dos outros cooldowns, então o /ish debug cooldowns clear também o apaga.
	 *
	 * @param key     a chave do cooldown
	 * @param readyAt quando pode acontecer de novo (relógio do mundo)
	 * @return a cópia
	 */
	public JnpcEventState withReadyAt(String key, long readyAt) {
		Map<String, Long> ready = new HashMap<>(this.readyAt);
		ready.put(key, readyAt);
		return new JnpcEventState(this.session, this.eventsThisSession, this.countsThisSession, Map.copyOf(ready), this.farDamageReduction,
				this.records);
	}

	/**
	 * Cópia com outro bônus de lutas longe.
	 *
	 * @param reduction a fração nova (0 a 1)
	 * @return a cópia
	 */
	public JnpcEventState withFarDamageReduction(double reduction) {
		return new JnpcEventState(this.session, this.eventsThisSession, this.countsThisSession, this.readyAt, reduction, this.records);
	}

	/**
	 * Cópia com um registro trocado pelo novo: o primeiro registro antigo do mesmo evento cujo detalhe começa
	 * com {@code detailPrefix} sai, e o novo entra no lugar dele (na mesma posição, para a ordem do Diário
	 * continuar a do primeiro encontro). Sem registro antigo, é um {@link #withRecord} comum.
	 *
	 * <p>Por que existe: a Saudação (evento 10) guarda UM registro por jogador por sessão, com as contagens
	 * dentro do detalhe. Um registro por saudação encheria a lista ({@link #MAX_RECORDS}) e empurraria para
	 * fora os registros dos outros eventos.
	 *
	 * @param record       o registro novo
	 * @param detailPrefix o começo do detalhe que identifica o registro antigo (ex.: o UUID do jogador + "|")
	 * @return a cópia
	 */
	public JnpcEventState withRecordMerged(EventRecord record, String detailPrefix) {
		List<EventRecord> list = new ArrayList<>(this.records);
		for (int i = 0; i < list.size(); i++) {
			EventRecord old = list.get(i);
			if (old.event().equals(record.event()) && old.detail().startsWith(detailPrefix)) {
				list.set(i, record);
				return new JnpcEventState(this.session, this.eventsThisSession, this.countsThisSession, this.readyAt, this.farDamageReduction,
						List.copyOf(list));
			}
		}
		return this.withRecord(record);
	}

	/**
	 * Cópia com mais um registro para o Diário (o mais antigo sai se passar de {@link #MAX_RECORDS}).
	 *
	 * @param record o registro
	 * @return a cópia
	 */
	public JnpcEventState withRecord(EventRecord record) {
		List<EventRecord> list = new ArrayList<>(this.records);
		list.add(record);
		while (list.size() > MAX_RECORDS) {
			list.remove(0);
		}
		return new JnpcEventState(this.session, this.eventsThisSession, this.countsThisSession, this.readyAt, this.farDamageReduction,
				List.copyOf(list));
	}
}
