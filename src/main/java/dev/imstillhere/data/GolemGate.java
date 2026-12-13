/*
 * GolemGate.java: a "permissão da Ajuda do golem" de uma sessão longe (Fase 6, evento 8).
 *
 * POR QUE EXISTE: a ajuda do golem muda a vida do JNPC numa luta longe e, por isso, a comida que ele come e
 * até quando a sessão dura. Ela entra na previsão do fim, feita quando o JNPC sai do mundo
 * (FarClock.predictEnd), e o cálculo de verdade, feito na volta (FarClock.catchUp), precisa dar o mesmo
 * resultado. Duas coisas podem mudar no meio e estragar essa igualdade:
 *  - as regras comuns dos eventos (teto, 1 por sessão, cooldown; EventRules.canStart): um Pedido de Socorro,
 *    por exemplo, pode nascer com o JNPC longe e encher o teto;
 *  - a vila perto do trabalho: um jogador pode desbloquear uma vila nova no catálogo, e a vila "de verdade"
 *    (camas e sino ocupados por aldeões) só pode ser olhada com a área carregada, ou seja, na saída.
 * Por isso as duas respostas ("pode haver ajuda nesta sessão longe?" e "qual vila?") são decididas UMA vez,
 * na saída para longe, e ficam gravadas aqui até a volta (o mesmo modelo do CampGate, evento 4).
 *
 * Gravado no events.dat (EventSavedData), por UUID do jogador do JNPC. Usado pela GolemHelpEvent.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Permissão e vila da Ajuda do golem numa sessão longe. Um record (não muda depois de criado).
 *
 * @param farSince    a sessão longe a que vale (JnpcRecord.farSince); {@link #PENDING} = ainda não há sessão
 *                    longe: só guarda o "forçado" do comando de teste para a próxima
 * @param allowed     {@code true} se as regras comuns deixaram a ajuda acontecer nesta sessão longe
 * @param forced      {@code true} se o comando de teste forçou a ajuda (pula a chance, o cooldown e o teto)
 * @param village     o ID da estrutura de vila conhecida perto do trabalho (tag jnpc_golem_villages), se houver
 * @param realVillage {@code true} se, sem estrutura conhecida, o ponto de trabalho na base é uma vila de
 *                    verdade para o jogo (ServerLevel.isVillage: camas, sino ou locais de trabalho de aldeões)
 * @param predicted   {@code true} se a previsão do fim (FarClock.predictEnd) calculou uma ajuda nesta sessão longe:
 *                    é a "reserva" de uma vaga do teto de eventos (EventRules.reservedSlots; ver EventSlots)
 */
public record GolemGate(long farSince, boolean allowed, boolean forced, Optional<ResourceLocation> village, boolean realVillage,
		boolean predicted) {

	/** Valor de farSince do "forçado" esperando a próxima sessão longe (o relógio do mundo nunca é negativo). */
	public static final long PENDING = -1L;

	/** Codec: como a permissão é gravada no events.dat. Campos opcionais: um arquivo antigo abre sem erro. */
	public static final Codec<GolemGate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("far_since").forGetter(GolemGate::farSince),
			Codec.BOOL.optionalFieldOf("allowed", false).forGetter(GolemGate::allowed),
			Codec.BOOL.optionalFieldOf("forced", false).forGetter(GolemGate::forced),
			ResourceLocation.CODEC.optionalFieldOf("village").forGetter(GolemGate::village),
			Codec.BOOL.optionalFieldOf("real_village", false).forGetter(GolemGate::realVillage),
			Codec.BOOL.optionalFieldOf("predicted", false).forGetter(GolemGate::predicted)
	).apply(instance, GolemGate::new));

	/** @return {@code true} se há uma vila perto do trabalho (conhecida ou de verdade) */
	public boolean hasVillage() {
		return this.village.isPresent() || this.realVillage;
	}

	/**
	 * Cópia com o "forçado" ligado (comando de teste).
	 *
	 * @return a cópia
	 */
	public GolemGate withForced() {
		return new GolemGate(this.farSince, this.allowed, true, this.village, this.realVillage, this.predicted);
	}

	/**
	 * Cópia com o resultado da previsão (a reserva da vaga do teto).
	 *
	 * @param predicted {@code true} se a previsão calculou uma ajuda (não forçada)
	 * @return a cópia
	 */
	public GolemGate withPredicted(boolean predicted) {
		return new GolemGate(this.farSince, this.allowed, this.forced, this.village, this.realVillage, predicted);
	}
}
