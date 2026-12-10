/*
 * TreasureMaps.java: o Mapa do tesouro (Fase 6, evento 3).
 *
 * A IDEIA (decisões do usuário, 2026-12-10; PROXIMOS_PASSOS.md, Fase 6, evento 3, caminho B): na
 * expedição a naufrágios e ruínas do oceano, o JNPC traz um mapa do tesouro de verdade. O mapa é feito
 * pelo PRÓPRIO JOGO: a loot table i_still_here:events/treasure_map (datapack) tem um mapa vazio com a
 * função minecraft:exploration_map, a mesma dos baús de naufrágio. Essa função procura a estrutura mais
 * perto da ORIGEM do sorteio (tag #minecraft:on_treasure_maps, o tesouro enterrado) e desenha o X.
 *
 * LOOT TABLE: um arquivo JSON de datapack que diz o que um baú, um mob ou um bloco "solta". Cada função
 * dentro dela (ex.: exploration_map, set_name) muda o item sorteado. Como o mapa vem de uma loot table,
 * o dono do servidor pode trocar o destino (ex.: uma estrutura de mod) sem mexer no código.
 *
 * ARMADILHA (velocidade): a busca do tesouro (ServerLevel.findNearestMapStructure) roda no fio principal
 * do servidor e olha chunk a chunk até search_radius chunks (50 no jogo). Ela não carrega chunks, mas
 * calcula onde as estruturas nasceriam; pode demorar. Por isso o sorteio mede o tempo (Found.nanos), e o
 * comando /ish debug event 3 mostra esse tempo no chat (etapa 2: medir antes de usar na conta longe).
 *
 * ONDE ESTÁ O TESOURO NO MAPA: a função grava no item o componente minecraft:map_decorations, com a
 * marca do alvo na chave "+" (MapItemSavedData.addTargetDecoration, fontes da 26.1.2). treasureOf lê
 * essa marca para o mod saber para onde o mapa aponta (lista de tesouros já mapeados, Diário, aviso).
 *
 * CONEXÕES: usado pelo comando /ish debug event 3 (IStillHereCommand); nas próximas etapas, pelo
 * FarWork (baús da expedição e o complemento).
 */
package dev.istillhere.event;

import dev.istillhere.IStillHere;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * O sorteio e a leitura dos mapas do tesouro. Só métodos estáticos.
 */
public final class TreasureMaps {

	/** O id do evento (registros, cooldown, config). */
	public static final String EVENT_ID = "treasure_map";

	/** A loot table do mapa do evento (data/i_still_here/loot_table/events/treasure_map.json). */
	public static final ResourceKey<LootTable> TABLE = ResourceKey.create(Registries.LOOT_TABLE,
			Identifier.fromNamespaceAndPath(IStillHere.MOD_ID, "events/treasure_map"));

	/**
	 * A chave da marca do alvo no componente map_decorations. É a que o jogo usa ao desenhar o X do
	 * tesouro (ExplorationMapFunction chama addTargetDecoration com "+"; fontes da 26.1.2).
	 */
	private static final String TARGET_DECORATION_KEY = "+";

	/** Só métodos estáticos: ninguém cria um TreasureMaps. */
	private TreasureMaps() {
	}

	/**
	 * O resultado de um sorteio.
	 *
	 * @param items    os itens sorteados (por padrão, um mapa; um mapa vazio comum se a busca não achou nada)
	 * @param treasure para onde o primeiro mapa do tesouro aponta, ou {@code null} se nenhum mapa tem alvo
	 * @param nanos    quanto tempo o sorteio levou (quase todo ele é a busca da estrutura), em nanossegundos
	 */
	public record Found(List<ItemStack> items, @Nullable BlockPos treasure, long nanos) {

		/** @return o tempo do sorteio em milissegundos, para mostrar no chat e no log */
		public double millis() {
			return this.nanos / 1_000_000.0;
		}
	}

	/**
	 * Sorteia a loot table do mapa do tesouro com a busca saindo de {@code origin}.
	 *
	 * <p>Os parâmetros são os de um baú do jogo ("chest"): só a origem é obrigatória. A sorte entra pelo
	 * withLuck (o mapa padrão não usa sorte, mas um datapack pode usar).
	 *
	 * @param level  o mundo (dimensão) onde procurar; o tesouro enterrado só nasce no mundo principal
	 * @param origin de onde a busca parte (o lugar da expedição; no teste, quem digitou)
	 * @param luck   a sorte de quem recebe
	 * @param seed   a semente do sorteio (fixa da sessão longe, para a conta dar sempre o mesmo resultado)
	 * @return os itens, o alvo e o tempo
	 */
	public static Found roll(ServerLevel level, Vec3 origin, float luck, long seed) {
		LootTable table = level.getServer().reloadableRegistries().getLootTable(TABLE);
		LootParams params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, origin)
				.withLuck(luck)
				.create(LootContextParamSets.CHEST);
		long start = System.nanoTime();
		List<ItemStack> items = List.copyOf(table.getRandomItems(params, seed));
		long nanos = System.nanoTime() - start;
		BlockPos treasure = null;
		for (ItemStack stack : items) {
			treasure = treasureOf(stack);
			if (treasure != null) {
				break;
			}
		}
		IStillHere.LOGGER.info("Treasure map roll in {} from {}: {} item(s), treasure at {} ({} ms)", level.dimension().identifier(),
				BlockPos.containing(origin), items.size(), treasure, String.format(java.util.Locale.ROOT, "%.1f", nanos / 1_000_000.0));
		return new Found(items, treasure, nanos);
	}

	/**
	 * Para onde um mapa aponta: a marca do alvo ("+") do componente map_decorations, que o jogo grava
	 * nos mapas de exploração (tesouro, mansão, monumento...). A altura (Y) não é gravada no mapa: fica 0.
	 *
	 * @param stack o item
	 * @return a posição X/Z do alvo (Y = 0), ou {@code null} se o item não é um mapa com alvo
	 */
	public static @Nullable BlockPos treasureOf(ItemStack stack) {
		MapDecorations decorations = stack.get(DataComponents.MAP_DECORATIONS);
		if (decorations == null) {
			return null;
		}
		MapDecorations.Entry target = decorations.decorations().get(TARGET_DECORATION_KEY);
		return target == null ? null : BlockPos.containing(target.x(), 0.0, target.z());
	}
}
