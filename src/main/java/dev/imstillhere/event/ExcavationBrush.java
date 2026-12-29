/*
 * ExcavationBrush.java: o pincel da Escavação (Fase 6, evento 7): achar o pincel do JNPC e gastá-lo.
 *
 * A REGRA (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, Fase 6, evento 7):
 *  - O pincel precisa estar no inventário principal ou na mão secundária do JNPC (cintos de ferramentas
 *    e mochilas ficaram para "Atualizações futuras"). "Pincel" = item da tag im_still_here:jnpc_brushes
 *    (data/im_still_here/tags/item/jnpc_brushes.json: o pincel do jogo e a tag comum c:tools/brush, onde
 *    os mods põem os pincéis deles). O host muda a lista por datapack.
 *  - Com mais de um pincel, vale o que tem MAIS durabilidade livre (o que dá conta de mais blocos).
 *  - Desgaste como no jogo: 1 ponto por bloco escavado (BrushItem.onUseTick chama hurtAndBreak(1) quando
 *    o bloco termina; conferido nos fontes da 26.1.2), mais o extra do JNPC (balance.extra_wear, 15%,
 *    arredondado para baixo longe: ExtraWear.farAmount). O Inquebrável age ponto a ponto (hurtAndBreak).
 *  - NUNCA QUEBRA: o desgaste nunca deixa o pincel com menos que gather.min_tool_durability pontos (e
 *    nunca com 0, mesmo com essa chave em 0). Por isso o número de blocos é cortado ANTES do sorteio
 *    ({@link Brush#maxBlocks}): o pincel nunca é cobrado por um bloco que não pode pagar.
 *
 * TAG (conceito): uma tag é uma lista com nome, guardada em arquivo JSON de datapack, que agrupa itens
 * (ou blocos, mobs...). O código pergunta "este item está na lista?" em vez de citar IDs fixos, e qualquer
 * mod ou host pode acrescentar itens sem mexer no código.
 *
 * CONEXÕES: usado pelo ExcavationEvent (a escavação na conta longe); o desgaste passa pelo
 * ExtraWear.hurtFarRaw (que desliga o mixin do desgaste ao vivo, para o extra não ser cobrado duas vezes).
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.jnpc.ExtraWear;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * O pincel da Escavação. Só métodos estáticos.
 */
public final class ExcavationBrush {

	/** Os itens que contam como pincel (tag de item do datapack; ver o cabeçalho). */
	public static final TagKey<Item> BRUSHES = TagKey.create(Registries.ITEM,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_brushes"));

	/**
	 * Pontos de desgaste por bloco escavado, como no jogo (BrushItem: hurtAndBreak(1) a cada bloco
	 * terminado). Mudar aqui muda a conta da Escavação inteira.
	 */
	public static final int WEAR_PER_BLOCK = 1;

	/**
	 * Durabilidade mínima que sempre sobra no pincel, mesmo com gather.min_tool_durability em 0: com 0
	 * pontos sobrando, o item quebra (regra "nunca quebra um item").
	 */
	private static final int ABSOLUTE_MIN_LEFT = 1;

	/** Só métodos estáticos: ninguém cria um ExcavationBrush. */
	private ExcavationBrush() {
	}

	/**
	 * Um pincel achado no inventário.
	 *
	 * @param slot      o espaço do inventário (0 a 35 = principal; {@link Inventory#SLOT_OFFHAND} = mão secundária)
	 * @param stack     a pilha de verdade do inventário (não uma cópia: o desgaste é aplicado nela)
	 * @param freeWear  quantos pontos de desgaste ele ainda pode perder sem passar do piso
	 *                  ({@link Integer#MAX_VALUE} para um pincel que não se gasta)
	 */
	public record Brush(int slot, ItemStack stack, int freeWear) {

		/**
		 * Quantos blocos este pincel aguenta escavar, contando o extra do JNPC: o maior N com
		 * ExtraWear.farAmount(N x 1) &lt;= freeWear, sem passar de {@code wanted}.
		 *
		 * @param wanted os blocos que a escavação quer (já cortados pela foto e pela config)
		 * @return de 0 a {@code wanted}
		 */
		public int maxBlocks(int wanted) {
			int blocks = Math.max(0, wanted);
			// Poucos blocos (até events.excavation_max_blocks): basta ir descendo até caber.
			while (blocks > 0 && wearFor(blocks) > this.freeWear) {
				blocks--;
			}
			return blocks;
		}
	}

	/**
	 * O desgaste de N blocos, com o extra do JNPC arredondado para baixo (a conta longe).
	 *
	 * @param blocks os blocos escavados
	 * @return os pontos (antes do Inquebrável, que pode poupar alguns)
	 */
	public static int wearFor(int blocks) {
		return ExtraWear.farAmount(blocks * WEAR_PER_BLOCK);
	}

	/**
	 * Procura o pincel com mais durabilidade livre no inventário principal e na mão secundária.
	 *
	 * <p>A armadura não entra (pincel não se veste), nem os cintos e as mochilas (decisão do usuário).
	 *
	 * @param player o JNPC (ou o jogador real no login: o mesmo inventário)
	 * @return o pincel, ou {@code null} se não há nenhum que aguente pelo menos 1 bloco
	 */
	public static @Nullable Brush find(ServerPlayer player) {
		Inventory inventory = player.getInventory();
		Brush best = null;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			best = better(best, slot, inventory.getItem(slot));
		}
		best = better(best, Inventory.SLOT_OFFHAND, inventory.getItem(Inventory.SLOT_OFFHAND));
		return best != null && best.maxBlocks(1) >= 1 ? best : null;
	}

	/**
	 * Compara um espaço do inventário com o melhor pincel achado até agora.
	 *
	 * @param best  o melhor até agora (ou null)
	 * @param slot  o espaço
	 * @param stack o item do espaço
	 * @return o melhor dos dois
	 */
	private static @Nullable Brush better(@Nullable Brush best, int slot, ItemStack stack) {
		if (stack.isEmpty() || !stack.is(BRUSHES)) {
			return best;
		}
		int free = freeWear(stack);
		return best == null || free > best.freeWear() ? new Brush(slot, stack, free) : best;
	}

	/**
	 * Quantos pontos de desgaste um pincel ainda pode perder sem ficar abaixo do piso
	 * (gather.min_tool_durability, e nunca menos de {@link #ABSOLUTE_MIN_LEFT}).
	 *
	 * @param stack o pincel
	 * @return os pontos livres (0 ou mais; {@link Integer#MAX_VALUE} se o item não se gasta)
	 */
	private static int freeWear(ItemStack stack) {
		if (!stack.isDamageableItem()) {
			return Integer.MAX_VALUE; // pincel de mod que não se gasta
		}
		int left = stack.getMaxDamage() - stack.getDamageValue();
		int floor = Math.max(ABSOLUTE_MIN_LEFT, ImStillHereConfig.GATHER_MIN_TOOL_DURABILITY.get());
		return Math.max(0, left - floor);
	}

	/**
	 * Gasta o pincel pelos blocos escavados. O número de blocos já foi cortado por
	 * {@link Brush#maxBlocks}, então o desgaste cabe; mesmo assim ele é cortado de novo pelos pontos livres
	 * de agora (a pilha pode ter mudado entre a busca e o desgaste), para nunca quebrar o pincel.
	 *
	 * <p>Só ponha aqui os blocos cujo item entrou de fato na bolsa (ou no Baú de Expedição): bloco perdido
	 * por bolsa cheia não gasta o pincel (decisão do usuário).
	 *
	 * @param player o JNPC ou o jogador real (dono do inventário)
	 * @param level  o mundo (o hurtAndBreak precisa dele)
	 * @param brush  o pincel achado por {@link #find}
	 * @param blocks os blocos escavados
	 * @return os pontos pedidos (antes do Inquebrável, que pode poupar alguns), para o registro do Diário
	 */
	public static int wear(ServerPlayer player, ServerLevel level, Brush brush, int blocks) {
		ItemStack stack = brush.stack();
		if (blocks <= 0 || stack.isEmpty() || !stack.isDamageableItem()) {
			return 0;
		}
		int points = Math.min(wearFor(blocks), freeWear(stack));
		ExtraWear.hurtFarRaw(stack, points, level, player);
		return points;
	}
}
