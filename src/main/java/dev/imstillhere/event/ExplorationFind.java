/*
 * ExplorationFind.java: o Achado de exploração (Fase 6, evento 6).
 *
 * A IDEIA (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, Fase 6, evento 6): longe, trabalhando
 * perto de uma estrutura que algum jogador já desbloqueou, o JNPC acha um baú esquecido e traz UMA PILHA
 * dele. A pilha sai da loot table REAL de um baú daquela estrutura (a mesma que o jogo usaria), sorteada
 * com a sorte do JNPC. Nenhum baú do mundo é tocado: o sorteio é feito "no ar" (o Lootr fica intacto).
 *
 * DE ONDE VEM A LOOT TABLE: da "foto" da estrutura (ExpeditionPlace.chests), tirada quando um jogador
 * real a desbloqueou (ExpeditionPlaces.snapshot). A foto guarda os baús fechados e a loot table de cada
 * um, inclusive os do Lootr. Por isso não há uma tag ligando estrutura e loot table: a foto já sabe.
 * Estrutura sem baú na foto (ex.: já saqueada) não gera achado.
 *
 * ONDE PROCURAR: no catálogo do mundo (ExpeditionCatalog, todos os lugares desbloqueados por qualquer
 * jogador) e na lista do próprio jogador (o catálogo tem limite por região, a lista do jogador não),
 * só estruturas, na mesma dimensão, a até events.exploration_find_radius blocos (128) do ponto de
 * trabalho longe. O ponto de trabalho é o lugar da expedição em curso ou, nas outras tarefas, onde o JNPC
 * saiu do mundo (farPos). Na expedição a uma estrutura, ela mesma fica de fora: os baús dela já são
 * sorteados pelo FarWork.
 *
 * A CHANCE: events.exploration_find_chance (6%) POR HORA de trabalho. Uma conta só por sessão longe:
 * chance = 1 - (1 - c)^H, com H as horas de trabalho da sessão (o tempo fazendo a linha do livro; sem a
 * viagem, o "sem comida" e a bolsa cheia, que o FarClock já tira). É a chance de "pelo menos um sucesso
 * em H sorteios de 1 hora", e funciona também com frações de hora.
 *
 * SEMENTE FIXA: todo sorteio usa a semente da sessão longe (a mesma conta do FarCombat) com o sal deste
 * evento: a mesma sessão longe dá sempre o mesmo resultado. O achado não muda o tempo longe, então não
 * entra na previsão do fim (FarClock.predictEnd).
 *
 * ARMADILHA (mapa do tesouro): a loot table de um baú pode dar um mapa do tesouro (naufrágio). Um mapa de
 * tesouro que o jogador já tem mapeado (TreasureMapMemory, evento 3) não pode ser escolhido; um mapa novo
 * entra na memória, como os mapas dos baús da expedição.
 *
 * NUNCA DUPLICAR NEM PERDER: a pilha entra pelo FarWork.putInBag (bolsa; o que não couber vai ao Baú de
 * Expedição pela ida e volta longe; sem baú, se perde, como os drops longe). O evento só conta (teto e
 * cooldown) se algum item entrou.
 *
 * CONEXÕES: chamado pelo FarClock.catchUp logo depois do FarWork.apply; regras comuns em EventRules;
 * memória dos mapas em TreasureMaps/TreasureMapMemory.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.ExpeditionCatalog;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.data.TreasureMapMemory;
import dev.imstillhere.data.WorkProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * O Achado de exploração. Só métodos estáticos.
 */
public final class ExplorationFind {

	/** O id do evento (registros, cooldown, config). */
	public static final String EVENT_ID = "exploration_find";

	/**
	 * "Sal" misturado à semente da sessão longe, para o sorteio do achado não sair igual ao de outros
	 * sorteios da mesma sessão (lutas, acampamento, mapa). Qualquer número fixo serve; mudar troca os sorteios.
	 */
	private static final long SEED_SALT = 0x0E8A_F1D0_6C3BL;

	/**
	 * Quantas vezes a loot table é sorteada até sair alguma pilha que serve. Uma tabela de baú quase
	 * nunca sai vazia, mas pode (ou sair só um mapa repetido); 3 tentativas bastam sem custar quase nada.
	 * Decidido pelo usuário em 2026-12-11.
	 */
	private static final int MAX_ROLLS = 3;

	/**
	 * JNPCs longe com o achado forçado pelo comando de teste (/ish debug event 6). Só na memória: um teste
	 * não precisa sobreviver a um reinício. Conjunto seguro para threads por precaução.
	 */
	private static final Set<UUID> FORCED = ConcurrentHashMap.newKeySet();

	/** O resultado do último achado forçado de cada JNPC, para o comando mostrar (só na memória). */
	private static final java.util.Map<UUID, String> LAST_FORCED_RESULT = new ConcurrentHashMap<>();

	/** Só métodos estáticos: ninguém cria um ExplorationFind. */
	private ExplorationFind() {
	}

	/**
	 * O que o achado trouxe (para o registro do Diário e o log).
	 *
	 * @param place a estrutura de onde veio
	 * @param stack uma cópia da pilha achada (antes de entrar na bolsa)
	 * @param items quantos itens entraram na bolsa (ou no Baú de Expedição)
	 */
	public record Found(ExpeditionPlace place, ItemStack stack, int items) {
	}

	/**
	 * Tenta o achado de uma sessão longe. Chamado pelo FarClock.catchUp, depois do rendimento (FarWork),
	 * uma vez por sessão longe aplicada (a marca FAR_CLOCK_APPLIED impede a segunda vez).
	 *
	 * <p>ORDEM: (1) tempo de trabalho; (2) regras comuns (ligado, teto, 1 por sessão, cooldown); (3) chance
	 * pelas horas, com a semente; (4) estruturas com baú no raio; (5) sorteio da estrutura e do baú;
	 * (6) até 3 sorteios da loot table, uma pilha ao acaso; (7) bolsa; (8) só com item entregue: conta o
	 * evento. A chance vem ANTES da busca das estruturas para que, na maioria das sessões (sem achado), nada
	 * seja procurado.
	 *
	 * <p>FORÇADO (/ish debug event 6 &lt;jogador&gt;): os passos 1 a 3 são pulados e o evento não conta para o
	 * teto nem para o cooldown, mas deixa o registro do Diário (como os outros eventos forçados).
	 *
	 * @param player    quem recebe (o JNPC que voltou ou o jogador real no login: o mesmo .dat)
	 * @param record    a ficha da sessão longe (sessão, semente, farPos, depósito)
	 * @param taskTicks o tempo de trabalho da sessão longe (o mesmo que o FarWork recebeu)
	 * @return o achado, ou {@code null} se não houve
	 */
	public static @Nullable Found tryFind(ServerPlayer player, JnpcRecord record, long taskTicks) {
		boolean forced = FORCED.remove(record.uuid());
		var server = player.level().getServer();
		long now = server.overworld().getGameTime();
		long seed = record.farSince() ^ record.uuid().getMostSignificantBits() ^ SEED_SALT;
		RandomSource random = RandomSource.create(seed);
		if (!forced) {
			if (taskTicks <= 0L) {
				return null;
			}
			if (!EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_EXPLORATION_FIND_ENABLED.get(), 1, now)) {
				return null;
			}
			double hours = taskTicks / (double) EventRules.TICKS_PER_HOUR;
			double chance = 1.0 - Math.pow(1.0 - ImStillHereConfig.EVENTS_EXPLORATION_FIND_CHANCE.get(), hours);
			if (random.nextDouble() >= chance) {
				ImStillHere.LOGGER.info("Exploration find of {}: not this time ({} h of work, chance {})", player.getScoreboardName(),
						String.format(java.util.Locale.ROOT, "%.2f", hours), String.format(java.util.Locale.ROOT, "%.3f", chance));
				return null;
			}
		}
		Optional<GlobalPos> work = workPoint(player, record);
		if (work.isEmpty()) {
			return fail(player, record, forced, "no work point");
		}
		List<ExpeditionPlace> candidates = nearbyStructures(player, work.get());
		if (candidates.isEmpty()) {
			return fail(player, record, forced, "no known structure with chests within "
					+ ImStillHereConfig.EVENTS_EXPLORATION_FIND_RADIUS.get() + " blocks of " + work.get().pos().toShortString());
		}
		ExpeditionPlace place = candidates.get(random.nextInt(candidates.size()));
		ServerLevel level = server.getLevel(place.pos().dimension());
		if (level == null) {
			return fail(player, record, forced, "dimension of " + place.id() + " is gone");
		}
		WorkProfile.LootCount chest = pickChest(place.chests(), random);
		LootTable table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, chest.table()));
		if (table == LootTable.EMPTY) {
			return fail(player, record, forced, "loot table " + chest.table() + " is gone (mod removed?)");
		}
		ItemStack stack = rollStack(player, level, place, table, random);
		if (stack.isEmpty()) {
			return fail(player, record, forced, "the chest " + chest.table() + " gave nothing usable in " + MAX_ROLLS + " roll(s)");
		}
		ItemStack copy = stack.copy();
		rememberMap(player, place, stack);
		List<ItemStack> list = new ArrayList<>();
		list.add(stack);
		int inserted = dev.imstillhere.jnpc.FarWork.putInBag(player, record, list);
		int items = inserted < 0 ? -inserted - 1 : inserted;
		if (items <= 0) {
			return fail(player, record, forced, "bag full and no Expedition Chest: " + copy.getCount() + "x " + copy.getItem() + " lost");
		}
		if (!forced) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_EXPLORATION_FIND_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, record, EVENT_ID, now + cooldown);
		}
		Found found = new Found(place, copy, items);
		announce(player, record, found);
		ImStillHere.LOGGER.info("Exploration find of {}{}: {}x {} from {} ({}) at {}, {} item(s) in the bag", player.getScoreboardName(),
				forced ? " (forced)" : "", copy.getCount(), copy.getItem(), place.id(), chest.table(), place.pos().pos().toShortString(), items);
		if (forced) {
			LAST_FORCED_RESULT.put(record.uuid(), copy.getCount() + "x " + copy.getHoverName().getString() + " de " + place.id()
					+ " (" + place.pos().pos().toShortString() + ")");
		}
		return found;
	}

	/** Como o achado terminou, no registro do Diário: trecho "event.exploration_find.found". */
	public static final String OUTCOME_FOUND = "found";

	/**
	 * Conta o achado: o registro para o Diário de Expedição (o item, a quantidade e a estrutura no detalhe,
	 * lidos pelo JournalBook: trecho event.exploration_find.found, ou ".one" com 1 item) e uma linha no
	 * log do radar. Sem aviso no chat (decisão do usuário, 2026-12-11).
	 *
	 * @param player o JNPC ou o jogador real no login (o mesmo .dat)
	 * @param record a ficha da sessão longe (dá o número da sessão)
	 * @param found  o achado
	 */
	private static void announce(ServerPlayer player, JnpcRecord record, Found found) {
		String item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(found.stack().getItem()).toString();
		String detail = "item=" + item + " count=" + found.items() + " place_kind=" + found.place().kind()
				+ " place_id=" + found.place().id();
		EventRules.addRecord(player.level().getServer(), record.uuid(), record.createdAtMillis(), EVENT_ID, OUTCOME_FOUND, detail);
		dev.imstillhere.jnpc.ActivityLog.add(player.getUUID(), "exploration_find:" + record.farSince(), "achou um baú perto de "
				+ found.place().id().getPath().replace('_', ' ') + ": " + found.items() + "x " + found.stack().getHoverName().getString());
	}

	/**
	 * Registra no log por que não houve achado (e, no forçado, guarda o motivo para o comando mostrar).
	 *
	 * @param player o jogador
	 * @param record a ficha
	 * @param forced se é um achado forçado
	 * @param reason o motivo, em inglês (log)
	 * @return sempre {@code null} (para usar no {@code return})
	 */
	private static @Nullable Found fail(ServerPlayer player, JnpcRecord record, boolean forced, String reason) {
		ImStillHere.LOGGER.info("Exploration find of {}{}: none ({})", player.getScoreboardName(), forced ? " (forced)" : "", reason);
		if (forced) {
			LAST_FORCED_RESULT.put(record.uuid(), "sem achado: " + reason);
		}
		return null;
	}

	/**
	 * O ponto onde o JNPC trabalha longe: o lugar da expedição em curso ou, nas outras tarefas, onde ele
	 * saiu do mundo (farPos). Também usado pela Escavação (evento 7).
	 *
	 * @param player o jogador (o .dat com a expedição)
	 * @param record a ficha (farPos)
	 * @return o ponto, ou vazio sem nenhum dos dois
	 */
	public static Optional<GlobalPos> workPoint(ServerPlayer player, JnpcRecord record) {
		Optional<GlobalPos> expedition = TreasureMaps.expeditionPlace(player);
		return expedition.isPresent() ? expedition : record.farPos();
	}

	/**
	 * As estruturas conhecidas com baú na foto, na mesma dimensão e no raio do ponto de trabalho: do
	 * catálogo do mundo e da lista do jogador, sem repetir, e sem a estrutura da própria expedição.
	 *
	 * <p>A ordem é fixa (catálogo, depois a lista do jogador), para o sorteio com a semente dar sempre o
	 * mesmo resultado enquanto as listas não mudam.
	 *
	 * @param player o jogador
	 * @param work   o ponto de trabalho
	 * @return as estruturas (pode ser vazia)
	 */
	public static List<ExpeditionPlace> nearbyStructures(ServerPlayer player, GlobalPos work) {
		return knownStructures(player, work, ImStillHereConfig.EVENTS_EXPLORATION_FIND_RADIUS.get(), true,
				place -> !place.chests().isEmpty());
	}

	/**
	 * As estruturas conhecidas (catálogo do mundo e lista do jogador, sem repetir) na mesma dimensão e no
	 * raio de um ponto, que passam num filtro. Base comum do Achado de exploração (baús na foto, sem a
	 * estrutura da própria expedição) e da Escavação (evento 7: blocos suspeitos na foto, COM a da expedição).
	 *
	 * <p>A ordem é fixa (catálogo, depois a lista do jogador), para o sorteio com a semente dar sempre o
	 * mesmo resultado enquanto as listas não mudam. Quando o mesmo lugar está nas duas listas, vale a versão
	 * do catálogo (a contagem dos blocos suspeitos é atualizada nas duas ao mesmo tempo).
	 *
	 * @param player     o jogador
	 * @param work       o ponto de trabalho
	 * @param radius     a distância máxima, em blocos
	 * @param excludeOwn {@code true} para deixar de fora a estrutura da expedição em curso
	 * @param filter     o que a foto precisa ter
	 * @return as estruturas (pode ser vazia)
	 */
	public static List<ExpeditionPlace> knownStructures(ServerPlayer player, GlobalPos work, double radius, boolean excludeOwn,
			java.util.function.Predicate<ExpeditionPlace> filter) {
		ExpeditionState state = player.getData(ModAttachments.EXPEDITION_STATE);
		Optional<ExpeditionPlace> own = state.active() ? state.place() : Optional.empty();
		List<ExpeditionPlace> all = new ArrayList<>(ExpeditionCatalog.get(player.level().getServer()).places());
		all.addAll(player.getData(ModAttachments.EXPEDITION_PLACES));
		List<ExpeditionPlace> result = new ArrayList<>();
		for (ExpeditionPlace place : all) {
			if (!place.isStructure() || !filter.test(place) || !place.pos().dimension().equals(work.dimension())
					|| !place.pos().pos().closerThan(work.pos(), radius)) {
				continue;
			}
			if (excludeOwn && own.isPresent() && same(own.get(), place)) {
				continue; // a estrutura da própria expedição: os baús dela já são sorteados pelo FarWork
			}
			if (result.stream().noneMatch(known -> same(known, place))) {
				result.add(place);
			}
		}
		return result;
	}

	/**
	 * Mesmo lugar: mesmo tipo, mesmo id e mesma posição.
	 *
	 * @param a um lugar
	 * @param b outro
	 * @return {@code true} se são o mesmo
	 */
	private static boolean same(ExpeditionPlace a, ExpeditionPlace b) {
		return a.kind().equals(b.kind()) && a.id().equals(b.id()) && a.pos().equals(b.pos());
	}

	/**
	 * Sorteia um baú da foto, com peso pela quantidade (uma estrutura com 3 baús de suprimentos e 1 de
	 * tesouro dá suprimentos 3 vezes em 4).
	 *
	 * @param chests os baús da foto (não vazia)
	 * @param random a fonte de sorteio
	 * @return o baú escolhido
	 */
	private static WorkProfile.LootCount pickChest(List<WorkProfile.LootCount> chests, RandomSource random) {
		int total = chests.stream().mapToInt(chest -> Math.max(1, chest.count())).sum();
		int roll = random.nextInt(total);
		for (WorkProfile.LootCount chest : chests) {
			roll -= Math.max(1, chest.count());
			if (roll < 0) {
				return chest;
			}
		}
		return chests.getLast(); // não chega aqui
	}

	/**
	 * Sorteia a loot table do baú (até {@link #MAX_ROLLS} vezes) e escolhe uma pilha ao acaso entre as que
	 * servem (não vazias e sem mapa de um tesouro já mapeado). Os parâmetros são os de um baú do jogo
	 * aberto pelo JNPC: a origem na estrutura (funções como a do mapa procuram a partir dela), quem abriu
	 * e a sorte dele.
	 *
	 * @param player quem abre (a sorte dele vale)
	 * @param level  a dimensão da estrutura
	 * @param place  a estrutura
	 * @param table  a loot table do baú
	 * @param random a fonte de sorteio (dá a semente de cada sorteio da tabela)
	 * @return a pilha, ou vazia se nada serviu
	 */
	private static ItemStack rollStack(ServerPlayer player, ServerLevel level, ExpeditionPlace place, LootTable table, RandomSource random) {
		Vec3 origin = Vec3.atCenterOf(place.pos().pos());
		TreasureMapMemory memory = player.getData(ModAttachments.TREASURE_MAPS);
		for (int attempt = 0; attempt < MAX_ROLLS; attempt++) {
			LootParams params = new LootParams.Builder(level)
					.withParameter(LootContextParams.ORIGIN, origin)
					.withParameter(LootContextParams.THIS_ENTITY, player)
					.withLuck(player.getLuck())
					.create(LootContextParamSets.CHEST);
			List<ItemStack> usable = new ArrayList<>();
			for (ItemStack drop : table.getRandomItems(params, random.nextLong())) {
				BlockPos treasure = TreasureMaps.treasureOf(drop);
				if (drop.isEmpty() || (treasure != null && memory.isMapped(GlobalPos.of(level.dimension(), treasure)))) {
					continue; // vazio, ou mapa de um tesouro que o jogador já tem
				}
				usable.add(drop);
			}
			if (!usable.isEmpty()) {
				return usable.get(random.nextInt(usable.size()));
			}
		}
		return ItemStack.EMPTY;
	}

	/**
	 * Se a pilha achada é um mapa do tesouro, guarda o tesouro como mapeado (regra do evento 3: o mesmo
	 * tesouro não vem duas vezes).
	 *
	 * @param player o jogador (dono da memória)
	 * @param place  a estrutura (dá a dimensão)
	 * @param stack  a pilha achada
	 */
	private static void rememberMap(ServerPlayer player, ExpeditionPlace place, ItemStack stack) {
		BlockPos treasure = TreasureMaps.treasureOf(stack);
		if (treasure != null) {
			GlobalPos target = GlobalPos.of(place.pos().dimension(), treasure);
			player.setData(ModAttachments.TREASURE_MAPS, player.getData(ModAttachments.TREASURE_MAPS).withMapped(target));
		}
	}

	/**
	 * /ish debug event 6 &lt;jogador&gt;: força o achado na próxima conta longe do JNPC (volta ao mundo ou
	 * login do jogador). Fica só na memória.
	 *
	 * @param uuid o UUID do jogador do JNPC
	 */
	public static void forceNextFarRoll(UUID uuid) {
		FORCED.add(uuid);
		LAST_FORCED_RESULT.remove(uuid);
	}

	/**
	 * O resultado do último achado forçado de um JNPC (para o comando de teste), ou vazio se ainda não
	 * houve conta longe desde que foi forçado.
	 *
	 * @param uuid o UUID do jogador do JNPC
	 * @return o texto do resultado
	 */
	public static Optional<String> lastForcedResult(UUID uuid) {
		return Optional.ofNullable(LAST_FORCED_RESULT.get(uuid));
	}
}
