/*
 * ExpeditionPlace.java: um lugar que o jogador real já pisou e que pode ser destino de uma expedição.
 *
 * PEDIDO DO USUÁRIO (2026-12-07): a tarefa "expedição <bioma|estrutura|desconhecida>" só vale para
 * biomas e estruturas que o jogador real já desbloqueou, pisando neles. Quando ele pisa num bioma ou
 * numa estrutura nova, o ExpeditionPlaces grava aqui o lugar EXATO e uma "foto" dele, tirada naquele
 * momento (os chunks estão carregados porque o jogador está lá):
 *  - o perigo (DangerScanner, as mesmas regras de spawn do jogo);
 *  - os blocos de interesse (tag im_still_here:jnpc_expedition_blocks: troncos e minérios por padrão);
 *  - os animais caçáveis;
 *  - nas estruturas, os baús ainda fechados e as loot tables deles.
 *  - nas estruturas, os blocos suspeitos (areia e cascalho de arqueologia) ainda não escavados e as
 *    loot tables deles (Fase 6, evento 7). Esta parte é a única refeita depois: a cada visita de um
 *    jogador real, no máximo a cada expedition.photo_refresh_minutes.
 * A expedição usa essa foto para calcular o rendimento por valor esperado (FarWork), sem carregar o
 * lugar de novo.
 *
 * Gravado no .dat do jogador (attachment EXPEDITION_PLACES, em ModAttachments). Este arquivo só guarda
 * os números (record + codec).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Um lugar desbloqueado para expedições.
 *
 * @param kind        {@link #BIOME} ou {@link #STRUCTURE}
 * @param id          o ID do bioma ou da estrutura (ex.: minecraft:plains, minecraft:desert_pyramid)
 * @param pos         onde o jogador pisou (posição e dimensão): o destino da expedição
 * @param unlockedAt  relógio do mundo (ticks do Overworld) do desbloqueio
 * @param danger      o perigo calculado em volta do lugar no desbloqueio
 * @param blocks      os blocos de interesse achados em volta
 * @param animals     os animais caçáveis achados em volta
 * @param chests      os baús fechados da estrutura (vazio nos biomas)
 * @param lootReadyAt relógio do mundo a partir do qual os baús rendem de novo (expedition.loot_cooldown_hours)
 * @param brushables  os blocos suspeitos (areia e cascalho de arqueologia) ainda não escavados dentro da
 *                    estrutura, por loot table (Fase 6, evento 7: Escavação); vazio nos biomas
 * @param brushablesScannedAt relógio do mundo (ticks do Overworld) da última contagem dos blocos suspeitos;
 *                    0 = nunca contados (foto tirada antes do evento 7: completada na próxima visita de um
 *                    jogador real, ver ExpeditionPlaces.refreshBrushables)
 */
public record ExpeditionPlace(String kind, ResourceLocation id, GlobalPos pos, long unlockedAt, DangerProfile danger,
		List<WorkProfile.BlockCount> blocks, List<WorkProfile.AnimalCount> animals, List<WorkProfile.LootCount> chests, long lootReadyAt,
		List<WorkProfile.LootCount> brushables, long brushablesScannedAt) {

	/** Tipo "bioma". */
	public static final String BIOME = "biome";

	/** Tipo "estrutura" (dungeon, vila, templo, ninho de dragão...). */
	public static final String STRUCTURE = "structure";

	/** Codec: como o lugar é gravado no .dat. Listas "lenient": um item ilegível não apaga o lugar. */
	public static final Codec<ExpeditionPlace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("kind").forGetter(ExpeditionPlace::kind),
			ResourceLocation.CODEC.fieldOf("id").forGetter(ExpeditionPlace::id),
			GlobalPos.CODEC.fieldOf("pos").forGetter(ExpeditionPlace::pos),
			Codec.LONG.optionalFieldOf("unlocked_at", 0L).forGetter(ExpeditionPlace::unlockedAt),
			DangerProfile.CODEC.optionalFieldOf("danger", DangerProfile.UNKNOWN).forGetter(ExpeditionPlace::danger),
			WorkProfile.BlockCount.CODEC.listOf().lenientOptionalFieldOf("blocks", List.of()).forGetter(ExpeditionPlace::blocks),
			WorkProfile.AnimalCount.CODEC.listOf().lenientOptionalFieldOf("animals", List.of()).forGetter(ExpeditionPlace::animals),
			WorkProfile.LootCount.CODEC.listOf().lenientOptionalFieldOf("chests", List.of()).forGetter(ExpeditionPlace::chests),
			Codec.LONG.optionalFieldOf("loot_ready_at", 0L).forGetter(ExpeditionPlace::lootReadyAt),
			// Campos do evento 7 (2026-12-11). "optional" com padrão: fotos gravadas antes deles continuam
			// legíveis, com a lista vazia e a hora 0 ("nunca contados").
			WorkProfile.LootCount.CODEC.listOf().lenientOptionalFieldOf("brushables", List.of()).forGetter(ExpeditionPlace::brushables),
			Codec.LONG.optionalFieldOf("brushables_scanned_at", 0L).forGetter(ExpeditionPlace::brushablesScannedAt)
	).apply(instance, ExpeditionPlace::new));

	/**
	 * O mesmo lugar com outra hora de liberação dos baús (depois de uma expedição que os sorteou).
	 *
	 * @param readyAt relógio do mundo
	 * @return a cópia
	 */
	public ExpeditionPlace withLootReadyAt(long readyAt) {
		return new ExpeditionPlace(this.kind, this.id, this.pos, this.unlockedAt, this.danger, this.blocks, this.animals, this.chests, readyAt,
				this.brushables, this.brushablesScannedAt);
	}

	/**
	 * O mesmo lugar com uma contagem nova dos blocos suspeitos (Fase 6, evento 7). Usado quando um jogador
	 * real visita de novo a estrutura (ExpeditionPlaces.refreshBrushables).
	 *
	 * @param list      os blocos suspeitos ainda não escavados, por loot table
	 * @param scannedAt relógio do mundo da contagem (nunca 0, que quer dizer "nunca contados")
	 * @return a cópia
	 */
	public ExpeditionPlace withBrushables(List<WorkProfile.LootCount> list, long scannedAt) {
		return new ExpeditionPlace(this.kind, this.id, this.pos, this.unlockedAt, this.danger, this.blocks, this.animals, this.chests,
				this.lootReadyAt, List.copyOf(list), scannedAt);
	}

	/** @return {@code true} se o lugar é uma estrutura */
	public boolean isStructure() {
		return STRUCTURE.equals(this.kind);
	}
}
