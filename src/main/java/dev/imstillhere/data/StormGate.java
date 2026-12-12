/*
 * StormGate.java: a tempestade dos Contratempos (Fase 6, evento 5) de um JNPC numa sessão longe, gravada no
 * events.dat (EventSavedData, campo "storms").
 *
 * POR QUE GRAVAR: a tempestade segue a trovoada REAL do mundo (decisão do usuário, 2026-12-10). Na saída para
 * longe ninguém sabe quando vem a próxima trovoada (o jogo sorteia a espera na hora), então ela não pode ser
 * sorteada dentro do FarClock como o Acampamento. Em vez disso:
 *  1. na saída para longe (FarClock.predictEnd), o mod anota aqui se o lugar da expedição pode ter tempestade
 *     (dimensão com clima, bioma com chuva ou neve) e quando o JNPC chega lá (fim da viagem);
 *  2. a cada segundo, MishapEvents.tick olha o clima: quando há trovoada, sorteia a chance UMA vez por
 *     trovoada e, se der, grava a JANELA (começo e fim no relógio do mundo);
 *  3. a conta longe (FarClock.simulate) lê a janela gravada. Uma vez gravada, ela é definitiva: dormir (que
 *     limpa o clima) ou /weather clear não a encurtam ("Time Skip do jogador", pedido do usuário). O relógio do
 *     mundo (getGameTime) só anda com o servidor ligado e não é pulado quando os jogadores dormem.
 *
 * CONEXÕES: criado e mudado pela MishapEvents; lido pelo FarClock (conta longe) e pelo radar.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A tempestade de um JNPC numa sessão longe (ver o cabeçalho do arquivo). Um record (não muda depois de criado).
 *
 * @param session      a sessão do JNPC (createdAtMillis da ficha); outra sessão = gravação velha, apagada
 * @param farSince     a sessão longe a que vale (JnpcRecord.farSince)
 * @param arrivalTick  relógio do mundo em que o JNPC chega ao lugar (fim da viagem de ida); antes disso a
 *                     tempestade não vale (a trovoada que começa na viagem vale só depois da chegada)
 * @param snow         {@code true} se no lugar cai neve (o Diário fala em "nevasca")
 * @param rolledUntil  fim previsto da última trovoada já sorteada (0 = nenhuma): a mesma trovoada não é
 *                     sorteada de novo a cada segundo
 * @param windowStart  começo da tempestade do JNPC no relógio do mundo (0 = nenhuma)
 * @param windowEnd    fim da tempestade do JNPC no relógio do mundo (0 = nenhuma)
 * @param forced       {@code true} se o comando de teste forçou (não conta para o teto nem para o cooldown)
 * @param recorded     {@code true} se o registro do Diário já foi feito (a tempestade pode cair em duas sessões
 *                     longe, se um jogador passar perto no meio dela)
 */
public record StormGate(long session, long farSince, long arrivalTick, boolean snow, long rolledUntil,
		long windowStart, long windowEnd, boolean forced, boolean recorded) {

	/** Codec: como a tempestade é gravada no events.dat. */
	public static final Codec<StormGate> CODEC =
			RecordCodecBuilder.create(instance -> instance.group(
					Codec.LONG.fieldOf("session").forGetter(StormGate::session),
					Codec.LONG.fieldOf("far_since").forGetter(StormGate::farSince),
					Codec.LONG.optionalFieldOf("arrival_tick", 0L).forGetter(StormGate::arrivalTick),
					Codec.BOOL.optionalFieldOf("snow", false).forGetter(StormGate::snow),
					Codec.LONG.optionalFieldOf("rolled_until", 0L).forGetter(StormGate::rolledUntil),
					Codec.LONG.optionalFieldOf("window_start", 0L).forGetter(StormGate::windowStart),
					Codec.LONG.optionalFieldOf("window_end", 0L).forGetter(StormGate::windowEnd),
					Codec.BOOL.optionalFieldOf("forced", false).forGetter(StormGate::forced),
					Codec.BOOL.optionalFieldOf("recorded", false).forGetter(StormGate::recorded)
			).apply(instance, StormGate::new));

	/**
	 * Diz se há uma tempestade gravada.
	 *
	 * @return {@code true} se a janela existe
	 */
	public boolean hasWindow() {
		return this.windowEnd > this.windowStart && this.windowEnd > 0L;
	}

	/**
	 * Diz se a tempestade está acontecendo agora (para o radar).
	 *
	 * @param now o relógio do mundo agora
	 * @return {@code true} se {@code now} cai dentro da janela
	 */
	public boolean stormAt(long now) {
		return this.hasWindow() && now >= this.windowStart && now < this.windowEnd;
	}

	/**
	 * Cópia com a trovoada marcada como já sorteada.
	 *
	 * @param until fim previsto da trovoada sorteada
	 * @return a cópia
	 */
	public StormGate withRolled(long until) {
		return new StormGate(this.session, this.farSince, this.arrivalTick, this.snow, until, this.windowStart, this.windowEnd,
				this.forced, this.recorded);
	}

	/**
	 * Cópia com a janela da tempestade.
	 *
	 * @param start  começo no relógio do mundo
	 * @param end    fim no relógio do mundo
	 * @param forced {@code true} se veio do comando de teste
	 * @return a cópia
	 */
	public StormGate withWindow(long start, long end, boolean forced) {
		return new StormGate(this.session, this.farSince, this.arrivalTick, this.snow, this.rolledUntil, start, end, forced, false);
	}

	/**
	 * Cópia marcada como "já registrada no Diário".
	 *
	 * @return a cópia
	 */
	public StormGate asRecorded() {
		return new StormGate(this.session, this.farSince, this.arrivalTick, this.snow, this.rolledUntil, this.windowStart,
				this.windowEnd, this.forced, true);
	}
}
