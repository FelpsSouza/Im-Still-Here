/*
 * ContainerFood.java: a comida guardada DENTRO de itens com inventário (mochilas de outros mods, como a
 * Sophisticated Backpacks; e qualquer outro item que tenha inventário pela API do NeoForge). Opção B das
 * mochilas (decisão do usuário na Fase 5, confirmada na etapa 8 em 2026-12-07): o JNPC come primeiro a
 * comida solta do inventário; quando ela acaba, come a de dentro das mochilas.
 *
 * CAPABILITY DE ITEM: assim como um bloco pode oferecer "um inventário" (Capabilities.ItemHandler.BLOCK,
 * usado no Baú de Expedição), um ITEM também pode (Capabilities.ItemHandler.ITEM). Quem oferece é o mod do
 * item; o nosso código não sabe que é uma mochila, nem de qual mod: pergunta "você tem inventário?" e, se
 * sim, lê e tira itens por um IItemHandler (o "inventário padrão" do NeoForge na 1.21.1: espaços numerados,
 * com getStackInSlot, insertItem e extractItem). Por isso não há nenhum ID de mochila fixo no código.
 *
 * ONDE O ITEM ESTÁ (port para a 1.21.1): na 1.21.1, a capability é pedida à PRÓPRIA pilha que está no
 * inventário (não a uma cópia). O mod da mochila grava o conteúdo novo nessa pilha (ou no armazenamento
 * dele), e por isso a mudança fica no inventário do jogador. ARMADILHA: pedir a capability a uma cópia
 * (getItem(slot).copy()) faria a comida sair da cópia e nunca da mochila de verdade (duplicação).
 *
 * SIMULAR ANTES DE TIRAR (port para a 1.21.1): o IItemHandler não tem transações (a 26.1.2 tinha). Para
 * não perder nem duplicar, takeOne primeiro SIMULA a retirada (extractItem com simulate = true) e só
 * tira de verdade se a simulação devolveu exatamente o item esperado.
 *
 * MOCHILA VESTIDA (Curios, teste da Fase 5): o Curios guarda os acessórios vestidos (mochila nas costas,
 * anéis, cintos) fora do inventário comum e os mostra pela capability de entidade "curios:item_handler",
 * do tipo padrão de inventário do NeoForge. Uma capability é achada pelo nome e pelo tipo, então o mod a
 * pede sem depender do Curios (sem o Curios instalado, ela simplesmente não existe). Na 1.21.1 o
 * Curios a declara como EntityCapability<IItemHandler, Void> (conferido no código do Curios, branch 1.21.1). Os espaços do Curios
 * viram números a partir de CURIOS_SLOT_BASE, e o resto do código (JnpcHunger, FarClock) não precisa
 * saber de onde a mochila veio.
 *
 * CONEXÕES: usado pelo JnpcHunger (comer ao vivo) e pelo FarClock (comer na conta longe). A regra de
 * "o que é comida" é a mesma de JnpcHunger.isEdible.
 */
package dev.imstillhere.ai;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Comida dentro de mochilas (e outros itens com inventário) do inventário do jogador.
 */
public final class ContainerFood {

	/**
	 * Quantos espaços do inventário são olhados: os 36 comuns (barra de atalhos + mochila do jogador).
	 * Armadura e mão secundária ficam de fora. A mochila vestida nas costas pelo Curios entra pelos
	 * espaços a partir de CURIOS_SLOT_BASE.
	 */
	private static final int MAIN_SLOTS = Inventory.INVENTORY_SIZE;

	/**
	 * Primeiro número dos espaços do Curios: o espaço 1000 é o índice 0 do inventário do Curios, o 1001 o
	 * índice 1... Bem acima dos 36 do inventário comum, para nunca se confundir com eles. A conta longe
	 * (FarClock) monta chaves com este número; 1000 cabe nela com folga.
	 */
	public static final int CURIOS_SLOT_BASE = 1000;

	/**
	 * Os acessórios vestidos do Curios, pela capability de entidade "curios:item_handler" (nome e tipo
	 * iguais aos do Curios: o NeoForge devolve a mesma capability). Sem o Curios, a entidade não a tem e
	 * getCapability devolve null.
	 */
	private static final EntityCapability<IItemHandler, Void> CURIOS_ITEMS = EntityCapability.createVoid(
			ResourceLocation.fromNamespaceAndPath("curios", "item_handler"), IItemHandler.class);

	/**
	 * Uma comida dentro de um item com inventário.
	 *
	 * @param inventorySlot espaço do inventário do jogador onde está a mochila (a partir de
	 *                      CURIOS_SLOT_BASE: espaço do Curios, mochila vestida)
	 * @param index         posição da comida dentro da mochila
	 * @param resource      uma cópia de UMA unidade do item (tipo e componentes), usada para conferir na hora
	 *                      de tirar que a posição ainda guarda o mesmo item
	 * @param amount        quantas unidades há nessa posição
	 * @param food          quanto enche (componente FOOD)
	 */
	public record Entry(int inventorySlot, int index, ItemStack resource, int amount, FoodProperties food) {
	}

	/** Construtor privado: a classe só tem métodos estáticos. */
	private ContainerFood() {
	}

	/**
	 * O inventário de dentro do item de um espaço, se ele tiver.
	 *
	 * @param player o jogador (o JNPC ou o jogador que entrou)
	 * @param slot   o espaço do inventário
	 * @return o inventário do item, ou {@code null} se o espaço está vazio ou o item não tem inventário
	 */
	private static @Nullable IItemHandler handler(ServerPlayer player, int slot) {
		ItemStack container;
		if (slot >= CURIOS_SLOT_BASE) {
			IItemHandler curios = player.getCapability(CURIOS_ITEMS);
			int index = slot - CURIOS_SLOT_BASE;
			if (curios == null || index >= curios.getSlots()) {
				return null;
			}
			// A pilha que o Curios guarda nesse espaço (a própria, não uma cópia: ver o cabeçalho).
			// TODO(port-1.21.1): confirmar no teste com o Curios e uma mochila vestida (etapa 10 do plano).
			container = curios.getStackInSlot(index);
		} else {
			container = player.getInventory().getItem(slot);
		}
		if (container.isEmpty()) {
			return null;
		}
		return container.getCapability(Capabilities.ItemHandler.ITEM);
	}

	/**
	 * O inventário do Curios do jogador (todos os espaços vestidos), ou {@code null} sem o Curios.
	 * Usado pelo ToolContainers para trocar um cinto vestido pela versão nova dele.
	 *
	 * @param player o JNPC (ou o jogador)
	 * @return o inventário do Curios, ou {@code null}
	 */
	static @Nullable IItemHandler curios(ServerPlayer player) {
		return player.getCapability(CURIOS_ITEMS);
	}

	/**
	 * O item que está num espaço (inventário principal ou, a partir de {@link #CURIOS_SLOT_BASE}, Curios).
	 * Usado pelo ToolContainers para saber se o item é um cinto de ferramentas (tag) antes de abrir o
	 * inventário dele.
	 *
	 * @param player o JNPC (ou o jogador)
	 * @param slot   o espaço, nos mesmos números de {@link #containerSlots}
	 * @return uma cópia do item (mudá-la não muda o inventário), ou {@link ItemStack#EMPTY}
	 */
	static ItemStack itemIn(ServerPlayer player, int slot) {
		if (slot >= CURIOS_SLOT_BASE) {
			IItemHandler curios = player.getCapability(CURIOS_ITEMS);
			int index = slot - CURIOS_SLOT_BASE;
			if (curios == null || index >= curios.getSlots()) {
				return ItemStack.EMPTY;
			}
			return curios.getStackInSlot(index).copy();
		}
		return player.getInventory().getItem(slot).copy();
	}

	/**
	 * Os espaços onde pode haver uma mochila: os 36 do inventário comum e, com o Curios, os dele (a partir
	 * de CURIOS_SLOT_BASE). Primeiro o inventário: a mochila na mão é usada antes da vestida.
	 *
	 * @param player o jogador
	 * @return os números dos espaços
	 */
	static List<Integer> containerSlots(ServerPlayer player) {
		List<Integer> slots = new ArrayList<>();
		for (int slot = 0; slot < MAIN_SLOTS; slot++) {
			slots.add(slot);
		}
		IItemHandler curios = player.getCapability(CURIOS_ITEMS);
		if (curios != null) {
			for (int index = 0; index < curios.getSlots(); index++) {
				slots.add(CURIOS_SLOT_BASE + index);
			}
		}
		return slots;
	}

	/**
	 * Lista a comida que o JNPC aceita (JnpcHunger.isEdible) dentro dos itens com inventário.
	 *
	 * @param player o jogador
	 * @return as comidas, na ordem dos espaços (vazia se não há mochila ou comida)
	 */
	public static List<Entry> list(ServerPlayer player) {
		List<Entry> entries = new ArrayList<>();
		for (int slot : containerSlots(player)) {
			IItemHandler handler = handler(player, slot);
			if (handler == null) {
				continue;
			}
			for (int index = 0; index < handler.getSlots(); index++) {
				// getStackInSlot pode devolver a pilha de dentro da mochila: nunca mudá-la aqui (só ler).
				ItemStack inside = handler.getStackInSlot(index);
				int amount = inside.getCount();
				if (inside.isEmpty() || amount <= 0) {
					continue;
				}
				ItemStack sample = inside.copyWithCount(1);
				if (JnpcHunger.isEdible(sample)) {
					entries.add(new Entry(slot, index, sample, amount, sample.get(DataComponents.FOOD)));
				}
			}
		}
		return entries;
	}

	/**
	 * Diz se o item de um espaço é um "recipiente ainda não montado": tem inventário pela API do
	 * NeoForge (capability de itens), mas o inventário ainda não existe. É o caso das mochilas do
	 * Sophisticated Backpacks antes de serem abertas pela primeira vez: o armazenamento delas só é criado
	 * na primeira abertura, e até lá a API mostra um inventário sem espaços. Usado pelo aviso da mochila
	 * nunca aberta (BackpackNotice).
	 *
	 * @param player o jogador
	 * @param slot   espaço do inventário principal (0 a 35)
	 * @return {@code true} se o item tem inventário, mas com zero espaços
	 */
	public static boolean isUnopenedContainer(ServerPlayer player, int slot) {
		IItemHandler handler = handler(player, slot);
		return handler != null && handler.getSlots() == 0;
	}

	/**
	 * Os espaços do inventário principal com um recipiente ainda não montado (ver
	 * {@link #isUnopenedContainer}).
	 *
	 * @param player o jogador
	 * @return os números dos espaços, em ordem
	 */
	public static List<Integer> unopenedContainerSlots(ServerPlayer player) {
		List<Integer> slots = new ArrayList<>();
		for (int slot = 0; slot < MAIN_SLOTS; slot++) {
			if (isUnopenedContainer(player, slot)) {
				slots.add(slot);
			}
		}
		return slots;
	}

	/**
	 * A comida que enche MENOS dentro das mochilas (mesma ordem de consumo do inventário).
	 *
	 * @param player o jogador
	 * @return a comida, ou {@code null} se não há
	 */
	public static @Nullable Entry cheapest(ServerPlayer player) {
		Entry best = null;
		for (Entry entry : list(player)) {
			if (best == null || entry.food().nutrition() < best.food().nutrition()) {
				best = entry;
			}
		}
		return best;
	}

	/**
	 * Tira UMA unidade de uma comida de dentro da mochila.
	 *
	 * <p>ARMADILHA: confere de novo o que está na posição (a mochila pode ter mudado desde a lista) e
	 * só tira se for o mesmo item. Se a mochila sumiu ou mudou, devolve vazio e nada acontece.
	 *
	 * @param player        o jogador
	 * @param inventorySlot espaço da mochila
	 * @param index         posição da comida dentro dela
	 * @param resource      o item esperado (uma unidade; ver {@link Entry#resource})
	 * @return a unidade tirada (quantidade 1), ou {@link ItemStack#EMPTY} se não deu
	 */
	public static ItemStack takeOne(ServerPlayer player, int inventorySlot, int index, ItemStack resource) {
		IItemHandler handler = handler(player, inventorySlot);
		if (handler == null || index >= handler.getSlots()
				|| !ItemStack.isSameItemSameComponents(handler.getStackInSlot(index), resource)) {
			return ItemStack.EMPTY;
		}
		// 1º simula: se a mochila não deixaria tirar exatamente uma unidade do mesmo item, nada muda.
		ItemStack simulated = handler.extractItem(index, 1, true);
		if (simulated.getCount() != 1 || !ItemStack.isSameItemSameComponents(simulated, resource)) {
			return ItemStack.EMPTY;
		}
		// 2º tira de verdade. O que sair é o que o JNPC come (nunca uma cópia criada do nada).
		ItemStack taken = handler.extractItem(index, 1, false);
		return taken.getCount() == 1 ? taken : ItemStack.EMPTY;
	}
}
