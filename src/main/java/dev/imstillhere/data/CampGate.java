/*
 * CampGate.java: a "permissão do acampamento" de uma sessão longe (Fase 6, evento 4).
 *
 * POR QUE EXISTE: o acampamento muda o tempo longe (menos lutas, trabalho parado, vida e comida), então ele
 * entra na previsão do fim, feita quando o JNPC sai do mundo (FarClock.predictEnd). O cálculo de verdade é
 * feito depois, quando ele volta (FarClock.catchUp), e precisa dar o mesmo resultado. Mas as regras comuns
 * dos eventos (teto por sessão, 1 por sessão, cooldown; EventRules.canStart) podem mudar no meio: um Pedido
 * de Socorro, por exemplo, pode nascer com o JNPC longe e encher o teto. Por isso a resposta "pode acampar
 * nesta sessão longe?" é decidida UMA vez, na saída para longe, e fica gravada aqui até a volta.
 *
 * Também guarda a JANELA PREVISTA do acampamento (começo e fim no relógio do mundo), que o radar usa para
 * dizer "acampando" com o JNPC em dados.
 *
 * Gravado no events.dat (EventSavedData), por UUID do jogador do JNPC. Usado pela CampEvent.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Permissão e janela prevista do acampamento numa sessão longe. Um record (não muda depois de criado).
 *
 * @param farSince    a sessão longe a que vale (JnpcRecord.farSince); {@link #PENDING} = ainda não há sessão
 *                    longe: só guarda o "forçado" do comando de teste para a próxima
 * @param allowed     {@code true} se as regras comuns deixaram o acampamento acontecer nesta sessão longe
 * @param forced      {@code true} se o comando de teste forçou o acampamento (pula a chance, o cooldown e o teto)
 * @param windowStart começo previsto do acampamento no relógio do mundo (0 = nenhum previsto)
 * @param windowEnd   fim previsto do acampamento no relógio do mundo (0 = nenhum previsto). Uma janela gravada (e
 *                    não forçada) é também a "reserva" de uma vaga do teto de eventos (EventRules.reservedSlots;
 *                    ver EventSlots)
 */
public record CampGate(long farSince, boolean allowed, boolean forced, long windowStart, long windowEnd) {

	/** Valor de farSince do "forçado" esperando a próxima sessão longe (o relógio do mundo nunca é negativo). */
	public static final long PENDING = -1L;

	/** Codec: como a permissão é gravada no events.dat. */
	public static final Codec<CampGate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("far_since").forGetter(CampGate::farSince),
			Codec.BOOL.optionalFieldOf("allowed", false).forGetter(CampGate::allowed),
			Codec.BOOL.optionalFieldOf("forced", false).forGetter(CampGate::forced),
			Codec.LONG.optionalFieldOf("window_start", 0L).forGetter(CampGate::windowStart),
			Codec.LONG.optionalFieldOf("window_end", 0L).forGetter(CampGate::windowEnd)
	).apply(instance, CampGate::new));

	/**
	 * Cópia com a janela prevista.
	 *
	 * @param start começo no relógio do mundo (0 = nenhum)
	 * @param end   fim no relógio do mundo (0 = nenhum)
	 * @return a cópia
	 */
	public CampGate withWindow(long start, long end) {
		return new CampGate(this.farSince, this.allowed, this.forced, start, end);
	}

	/**
	 * Diz se o acampamento previsto está acontecendo agora (para o radar).
	 *
	 * @param now o relógio do mundo agora
	 * @return {@code true} se {@code now} cai dentro da janela prevista
	 */
	public boolean campingAt(long now) {
		return this.windowEnd > 0L && now >= this.windowStart && now < this.windowEnd;
	}
}
