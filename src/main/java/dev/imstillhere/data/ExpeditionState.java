/*
 * ExpeditionState.java: o andamento da expedição em curso do JNPC (qual linha, para onde, em que fase).
 *
 * POR QUE GRAVAR: a expedição atravessa várias saídas e voltas do mundo (viagem de ida, trabalho longe,
 * volta para casa). Cada volta cria o JNPC de novo a partir do .dat; sem este registro, ele não saberia
 * se já foi, se já trabalhou ou se está voltando, e começaria outra expedição na mesma linha.
 *
 * Gravado no .dat do jogador (attachment EXPEDITION_STATE). Lido e mudado pelo ExpeditionBehavior, pelo
 * JnpcBrain (chegada em casa), pelo JnpcManager (fim do trabalho longe) e pelo FarClock (linha atual).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;

/**
 * O andamento de uma expedição.
 *
 * @param line        a linha do livro da expedição (-1 = nenhuma expedição)
 * @param place       o lugar escolhido (vazio nas terras desconhecidas sem lugar conhecido no mundo)
 * @param destination para onde o JNPC viajou
 * @param phase       a fase (ver {@link Phase})
 * @param worked      ticks de trabalho no lugar já contados (somados a cada sessão longe aplicada)
 * @param unknown     {@code true} numa expedição às terras desconhecidas: o lugar veio do catálogo do
 *                    mundo (ExpeditionCatalog), não da lista do dono; mais risco e mais recompensa
 * @param mapRolled   {@code true} quando o Mapa do tesouro desta expedição já foi resolvido (Fase 6,
 *                    evento 3: um baú deu mapa novo ou o complemento já foi sorteado)
 * @param minedBlocks   quantos blocos de cada tipo já renderam nesta expedição (ver {@link #withHarvested})
 * @param huntedAnimals quantos animais de cada tipo já renderam nesta expedição
 */
public record ExpeditionState(int line, Optional<ExpeditionPlace> place, Optional<GlobalPos> destination, Phase phase, long worked,
		boolean unknown, boolean mapRolled, Map<ResourceLocation, Integer> minedBlocks, Map<ResourceLocation, Integer> huntedAnimals) {

	/** Nenhuma expedição em curso. */
	public static final ExpeditionState NONE = new ExpeditionState(-1, Optional.empty(), Optional.empty(), Phase.GOING, 0L, false, false,
			Map.of(), Map.of());

	/** As fases de uma expedição. */
	public enum Phase {
		/** Indo ou trabalhando no lugar (a conta longe decide quando o trabalho acaba). */
		GOING,
		/** O trabalho acabou (FarClock: End.EXPEDITION_DONE): o JNPC precisa voltar para a base. */
		DONE,
		/** Voltando para a base: ao chegar, guarda a bolsa no Baú de Expedição e segue o livro. */
		RETURNING
	}

	/** Codec de "quantos de cada tipo": um mapa de ID para número. */
	private static final Codec<Map<ResourceLocation, Integer>> COUNTS = Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT);

	/** Codec: como o andamento é gravado no .dat. A fase vai como texto ("GOING", "DONE", "RETURNING"). */
	public static final Codec<ExpeditionState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("line").forGetter(ExpeditionState::line),
			ExpeditionPlace.CODEC.optionalFieldOf("place").forGetter(ExpeditionState::place),
			GlobalPos.CODEC.optionalFieldOf("destination").forGetter(ExpeditionState::destination),
			Codec.STRING.xmap(Phase::valueOf, Phase::name).optionalFieldOf("phase", Phase.GOING).forGetter(ExpeditionState::phase),
			Codec.LONG.optionalFieldOf("worked", 0L).forGetter(ExpeditionState::worked),
			// Opcional: andamentos gravados antes deste campo existir abrem como "não desconhecida".
			Codec.BOOL.optionalFieldOf("unknown", false).forGetter(ExpeditionState::unknown),
			// Fase 6, evento 3: opcional, andamentos antigos abrem como "mapa ainda não sorteado".
			Codec.BOOL.optionalFieldOf("map_rolled", false).forGetter(ExpeditionState::mapRolled),
			// 2026-12-29: opcionais, andamentos antigos abrem como "nada rendeu ainda".
			COUNTS.lenientOptionalFieldOf("mined_blocks", Map.of()).forGetter(ExpeditionState::minedBlocks),
			COUNTS.lenientOptionalFieldOf("hunted_animals", Map.of()).forGetter(ExpeditionState::huntedAnimals)
	).apply(instance, ExpeditionState::new));

	/** @return {@code true} se há uma expedição em curso */
	public boolean active() {
		return this.line >= 0;
	}

	/**
	 * A mesma expedição em outra fase.
	 *
	 * @param next a fase nova
	 * @return a cópia
	 */
	public ExpeditionState withPhase(Phase next) {
		return new ExpeditionState(this.line, this.place, this.destination, next, this.worked, this.unknown, this.mapRolled,
				this.minedBlocks, this.huntedAnimals);
	}

	/**
	 * A mesma expedição com outro total de trabalho.
	 *
	 * @param ticks o total novo
	 * @return a cópia
	 */
	public ExpeditionState withWorked(long ticks) {
		return new ExpeditionState(this.line, this.place, this.destination, this.phase, ticks, this.unknown, this.mapRolled,
				this.minedBlocks, this.huntedAnimals);
	}

	/**
	 * A mesma expedição marcada como "mapa do tesouro já resolvido" (Fase 6, evento 3): os baús deram um
	 * mapa novo ou o complemento já foi sorteado. Assim o sorteio acontece uma vez por expedição, mesmo
	 * que ela tenha várias sessões longe.
	 *
	 * @return a cópia
	 */
	public ExpeditionState withMapRolled() {
		return new ExpeditionState(this.line, this.place, this.destination, this.phase, this.worked, this.unknown, true,
				this.minedBlocks, this.huntedAnimals);
	}

	/**
	 * A mesma expedição com mais blocos e animais já aproveitados.
	 *
	 * <p>POR QUE CONTAR (decisão do usuário, 2026-12-29): longe, nada é quebrado no mundo, então a foto do
	 * lugar nunca diminui. Quando um jogador visita o lugar, a conta longe acaba e outra começa depois; sem
	 * esta contagem, cada conta usava a foto inteira e os mesmos minérios rendiam várias vezes.
	 *
	 * @param blocks  os blocos que renderam na conta que acabou
	 * @param animals os animais que renderam na conta que acabou
	 * @return a cópia, com os números somados
	 */
	public ExpeditionState withHarvested(Map<ResourceLocation, Integer> blocks, Map<ResourceLocation, Integer> animals) {
		return new ExpeditionState(this.line, this.place, this.destination, this.phase, this.worked, this.unknown, this.mapRolled,
				sum(this.minedBlocks, blocks), sum(this.huntedAnimals, animals));
	}

	/**
	 * Soma duas contagens por tipo.
	 *
	 * @param before a contagem de antes
	 * @param more   o que somar
	 * @return um mapa novo, que não pode ser mudado
	 */
	private static Map<ResourceLocation, Integer> sum(Map<ResourceLocation, Integer> before, Map<ResourceLocation, Integer> more) {
		Map<ResourceLocation, Integer> total = new HashMap<>(before);
		more.forEach((id, count) -> total.merge(id, count, Integer::sum));
		return Map.copyOf(total);
	}
}
