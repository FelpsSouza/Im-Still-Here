/*
 * EventRecord.java: o registro de um evento que aconteceu com o JNPC (Fase 6).
 *
 * POR QUE EXISTE: a regra comum dos eventos (PROXIMOS_PASSOS.md, Fase 6) diz que cada evento deixa um
 * registro do que aconteceu, para o Diário de Expedição (evento 2) contar depois. Os eventos feitos antes
 * do Diário já guardam esse registro, mesmo que ninguém o leia ainda.
 *
 * Guardado na lista de registros da ficha de eventos do JNPC (JnpcEventState), dentro do arquivo
 * world/data/im_still_here/events.dat (EventSavedData).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Um fato que o Diário vai contar.
 *
 * @param event   o id do evento (ex.: "sos"; ver a tabela da Fase 6 no PROXIMOS_PASSOS.md)
 * @param outcome como terminou, numa palavra em inglês que o Diário vai traduzir em texto (ex.:
 *                "success", "abandoned", "expired", "died", "cancelled")
 * @param tick    o relógio do mundo (getGameTime da Overworld) em que o fato aconteceu
 * @param detail  um detalhe livre (ex.: o nome do ajudante); texto vazio quando não há
 */
public record EventRecord(String event, String outcome, long tick, String detail) {

	/** Codec: como o registro é gravado no NBT. */
	public static final Codec<EventRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("event").forGetter(EventRecord::event),
			Codec.STRING.fieldOf("outcome").forGetter(EventRecord::outcome),
			Codec.LONG.fieldOf("tick").forGetter(EventRecord::tick),
			Codec.STRING.optionalFieldOf("detail", "").forGetter(EventRecord::detail)
	).apply(instance, EventRecord::new));
}
