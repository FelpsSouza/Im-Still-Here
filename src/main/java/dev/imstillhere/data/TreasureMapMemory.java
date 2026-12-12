/*
 * TreasureMapMemory.java: o que o mod lembra dos mapas do tesouro de um jogador (Fase 6, evento 3).
 *
 * DUAS LISTAS (decisões do usuário, 2026-12-10; PROXIMOS_PASSOS.md, evento 3):
 *  - mapped: os tesouros para os quais o JNPC já trouxe um mapa. Um mapa novo que aponte para um deles é
 *    descartado (regra "sem repetição"). Até MAX_MAPPED; ao passar, o mais antigo sai.
 *  - places: o tesouro mais perto de cada lugar de expedição já procurado (ou "nenhum"). O tesouro mais
 *    perto de um lugar depende só da semente do mundo, então não muda: guardá-lo evita repetir a busca,
 *    que trava o servidor de 0,4 a 1,4 s (medido em 2026-12-10). Até MAX_PLACES; o mais antigo sai.
 *
 * Gravado no .dat do jogador (attachment TREASURE_MAPS, em ModAttachments): o JNPC e o jogador real são o
 * mesmo arquivo. Este arquivo só guarda os dados (record + codec); as regras ficam em event/TreasureMaps.
 *
 * GlobalPos: posição + dimensão, para um tesouro do mundo principal nunca ser confundido com um ponto de
 * mesmas coordenadas em outra dimensão.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.GlobalPos;

/**
 * A memória dos mapas do tesouro de um jogador. Imutável: cada mudança devolve uma cópia.
 *
 * @param mapped os tesouros já mapeados (do mais antigo ao mais novo)
 * @param places o tesouro mais perto de cada lugar já procurado (do mais antigo ao mais novo)
 */
public record TreasureMapMemory(List<GlobalPos> mapped, List<PlaceTreasure> places) {

	/**
	 * Quantos tesouros mapeados ficam guardados (decisão do usuário: 50). Fixo no código porque é só um
	 * teto de memória; para mudar, troque aqui.
	 */
	public static final int MAX_MAPPED = 50;

	/** Quantos lugares procurados ficam guardados (mesmo teto, pelo mesmo motivo). */
	public static final int MAX_PLACES = 50;

	/** Nenhum mapa ainda. */
	public static final TreasureMapMemory NONE = new TreasureMapMemory(List.of(), List.of());

	/**
	 * O tesouro mais perto de um lugar de expedição.
	 *
	 * @param place    o lugar (o ponto da expedição, ExpeditionPlace.pos)
	 * @param treasure o tesouro achado, ou vazio se a busca não achou nenhum no raio da loot table
	 */
	public record PlaceTreasure(GlobalPos place, Optional<GlobalPos> treasure) {

		/** Codec do par. */
		public static final Codec<PlaceTreasure> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				GlobalPos.CODEC.fieldOf("place").forGetter(PlaceTreasure::place),
				GlobalPos.CODEC.optionalFieldOf("treasure").forGetter(PlaceTreasure::treasure)
		).apply(instance, PlaceTreasure::new));
	}

	/** Codec: listas "lenient", um item ilegível não apaga o resto. */
	public static final Codec<TreasureMapMemory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			GlobalPos.CODEC.listOf().lenientOptionalFieldOf("mapped", List.of()).forGetter(TreasureMapMemory::mapped),
			PlaceTreasure.CODEC.listOf().lenientOptionalFieldOf("places", List.of()).forGetter(TreasureMapMemory::places)
	).apply(instance, TreasureMapMemory::new));

	/** @return {@code true} se não há nada guardado (não é gravado no .dat) */
	public boolean isEmpty() {
		return this.mapped.isEmpty() && this.places.isEmpty();
	}

	/**
	 * @param treasure um tesouro
	 * @return {@code true} se o JNPC já trouxe um mapa para ele
	 */
	public boolean isMapped(GlobalPos treasure) {
		return this.mapped.contains(treasure);
	}

	/**
	 * O tesouro guardado de um lugar.
	 *
	 * @param place o lugar
	 * @return vazio se o lugar nunca foi procurado; senão, o resultado da busca (que pode ser "nenhum")
	 */
	public Optional<Optional<GlobalPos>> treasureOf(GlobalPos place) {
		for (PlaceTreasure known : this.places) {
			if (known.place().equals(place)) {
				return Optional.of(known.treasure());
			}
		}
		return Optional.empty();
	}

	/**
	 * A memória com mais um tesouro mapeado (o mais antigo sai se passar de {@link #MAX_MAPPED}).
	 *
	 * @param treasure o tesouro
	 * @return a cópia
	 */
	public TreasureMapMemory withMapped(GlobalPos treasure) {
		if (isMapped(treasure)) {
			return this;
		}
		List<GlobalPos> next = new ArrayList<>(this.mapped);
		next.add(treasure);
		while (next.size() > MAX_MAPPED) {
			next.removeFirst();
		}
		return new TreasureMapMemory(List.copyOf(next), this.places);
	}

	/**
	 * A memória com o tesouro de um lugar guardado (substitui o anterior do mesmo lugar; o mais antigo
	 * sai se passar de {@link #MAX_PLACES}).
	 *
	 * @param place    o lugar
	 * @param treasure o tesouro achado, ou vazio
	 * @return a cópia
	 */
	public TreasureMapMemory withPlace(GlobalPos place, Optional<GlobalPos> treasure) {
		List<PlaceTreasure> next = new ArrayList<>();
		for (PlaceTreasure known : this.places) {
			if (!known.place().equals(place)) {
				next.add(known);
			}
		}
		next.add(new PlaceTreasure(place, treasure));
		while (next.size() > MAX_PLACES) {
			next.removeFirst();
		}
		return new TreasureMapMemory(this.mapped, List.copyOf(next));
	}
}
