/*
 * ExcavationEvent.java: a Escavação (Fase 6, evento 7).
 *
 * A IDEIA (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, Fase 6, evento 7): longe, trabalhando
 * perto de uma estrutura conhecida que tem areia ou cascalho suspeitos (ruínas de trilha, pirâmide do
 * deserto, ruínas do oceano...), o JNPC com um pincel escava alguns desses blocos. Cada bloco é um sorteio
 * da loot table de ARQUEOLOGIA real do jogo (a mesma que o bloco usaria), com a sorte do JNPC e o pincel
 * como ferramenta. Nenhum bloco do mundo é tocado: a areia suspeita continua lá para os jogadores.
 *
 * DE ONDE VEM A LOOT TABLE: da "foto" da estrutura (ExpeditionPlace.brushables), contada quando um jogador
 * real desbloqueou ou visitou de novo a estrutura (ExpeditionPlaces: blocos suspeitos naturais, ainda não
 * escavados, sem os colocados à mão). Estrutura sem blocos suspeitos na foto não gera escavação; foto
 * antiga, de antes do evento 7 ("não contados"), também não, até a próxima visita de um jogador.
 *
 * ONDE PROCURAR: catálogo do mundo e lista do jogador (como o Achado de exploração, evento 6), só
 * estruturas, na mesma dimensão, a até events.excavation_radius blocos (128) do ponto de trabalho longe.
 * DIFERENTE DO EVENTO 6: a estrutura da própria expedição TAMBÉM vale (o trabalho da expedição não escava
 * nada; resposta C do usuário).
 *
 * A CHANCE: events.excavation_chance (10%) POR HORA de trabalho, uma conta por sessão longe:
 * 1 - (1 - c)^H, com H as horas de trabalho (sem viagem, "sem comida" e bolsa cheia). Escavar alguns
 * blocos (uns 5 s cada no jogo) não muda o tempo longe: o evento fica fora da previsão do fim.
 *
 * QUANTOS BLOCOS: sorteado de 1 a events.excavation_max_blocks (3), nunca mais que os blocos da foto
 * nem do que o pincel aguenta (ExcavationBrush). Cada bloco sorteia uma loot table da foto com peso pela
 * quantidade, SEM reposição (uma foto com 1 bloco "rare" dá no máximo 1 sorteio "rare").
 *
 * SEMENTE FIXA: todos os sorteios usam a semente da sessão longe com o sal deste evento: a mesma sessão
 * longe dá sempre o mesmo resultado.
 *
 * NUNCA DUPLICAR NEM PERDER: cada item entra pelo FarWork.putInBag (bolsa; o que não couber vai ao Baú de
 * Expedição pela ida e volta longe; sem baú, se perde, como os drops longe). O pincel só se gasta pelos
 * blocos cujo item entrou, e o evento só conta (teto e cooldown) se algum item entrou.
 *
 * CONEXÕES: chamado pelo FarClock.catchUp logo depois do Achado de exploração; pincel em ExcavationBrush;
 * regras comuns em EventRules; estruturas perto em ExplorationFind.knownStructures.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.WorkProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A Escavação. Só métodos estáticos.
 */
public final class ExcavationEvent {

	/** O id do evento (registros, cooldown, config). */
	public static final String EVENT_ID = "excavation";

	/**
	 * "Sal" misturado à semente da sessão longe, para o sorteio da escavação não sair igual ao de outros
	 * sorteios da mesma sessão (lutas, acampamento, achado). Qualquer número fixo serve; mudar troca os sorteios.
	 */
	private static final long SEED_SALT = 0x7B05_EA2C_A11DL;

	/** JNPCs com a escavação forçada pelo comando de teste (/ish debug event 7). Só na memória. */
	private static final Set<UUID> FORCED = ConcurrentHashMap.newKeySet();

	/** O resultado da última escavação forçada de cada JNPC, para o comando mostrar (só na memória). */
	private static final Map<UUID, String> LAST_FORCED_RESULT = new ConcurrentHashMap<>();

	/** Só métodos estáticos: ninguém cria um ExcavationEvent. */
	private ExcavationEvent() {
	}

	/**
	 * O que a escavação trouxe (para o registro do Diário e o log).
	 *
	 * @param place  a estrutura escavada
	 * @param items  os itens que entraram (item → quantidade), na ordem em que saíram
	 * @param blocks quantos blocos renderam algum item (os que gastaram o pincel)
	 * @param wear   os pontos de desgaste pedidos ao pincel (antes do Inquebrável)
	 */
	public record Excavated(ExpeditionPlace place, Map<Item, Integer> items, int blocks, int wear) {
	}

	/**
	 * Tenta a escavação de uma sessão longe. Chamado pelo FarClock.catchUp, depois do Achado de exploração,
	 * uma vez por sessão longe aplicada (a marca FAR_CLOCK_APPLIED impede a segunda vez).
	 *
	 * <p>ORDEM: (1) tempo de trabalho; (2) regras comuns (ligado, teto, 1 por sessão, cooldown); (3) chance
	 * pelas horas, com a semente; (4) pincel; (5) estruturas com blocos suspeitos no raio; (6) sorteio da
	 * estrutura e do número de blocos (cortado pela foto e pelo pincel); (7) um sorteio da loot table por
	 * bloco, cada item para a bolsa; (8) desgaste do pincel pelos blocos que renderam; (9) só com item
	 * entregue: conta o evento. A chance vem antes das buscas para que, na maioria das sessões, nada seja
	 * procurado.
	 *
	 * <p>FORÇADO (/ish debug event 7 &lt;jogador&gt;): os passos 1 a 3 são pulados e o evento não conta para o
	 * teto nem para o cooldown, mas deixa o registro do Diário e gasta o pincel de verdade (o teste precisa
	 * conferir o desgaste).
	 *
	 * @param player    quem recebe (o JNPC que voltou ou o jogador real no login: o mesmo .dat e inventário)
	 * @param record    a ficha da sessão longe (sessão, semente, farPos, depósito)
	 * @param taskTicks o tempo de trabalho da sessão longe (o mesmo que o FarWork recebeu)
	 * @return a escavação, ou {@code null} se não houve
	 */
	public static @Nullable Excavated tryExcavate(ServerPlayer player, JnpcRecord record, long taskTicks) {
		boolean forced = FORCED.remove(record.uuid());
		var server = player.level().getServer();
		long now = server.overworld().getGameTime();
		long seed = record.farSince() ^ record.uuid().getMostSignificantBits() ^ SEED_SALT;
		RandomSource random = RandomSource.create(seed);
		if (!forced) {
			if (taskTicks <= 0L) {
				return null;
			}
			if (!EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_EXCAVATION_ENABLED.get(), 1, now)) {
				return null;
			}
			double hours = taskTicks / (double) EventRules.TICKS_PER_HOUR;
			double chance = 1.0 - Math.pow(1.0 - ImStillHereConfig.EVENTS_EXCAVATION_CHANCE.get(), hours);
			if (random.nextDouble() >= chance) {
				ImStillHere.LOGGER.info("Excavation of {}: not this time ({} h of work, chance {})", player.getScoreboardName(),
						String.format(java.util.Locale.ROOT, "%.2f", hours), String.format(java.util.Locale.ROOT, "%.3f", chance));
				return null;
			}
		}
		ExcavationBrush.Brush brush = ExcavationBrush.find(player);
		if (brush == null) {
			return fail(player, record, forced, "no brush (tag " + ExcavationBrush.BRUSHES.location() + ") with durability for one block");
		}
		Optional<GlobalPos> work = ExplorationFind.workPoint(player, record);
		if (work.isEmpty()) {
			return fail(player, record, forced, "no work point");
		}
		List<ExpeditionPlace> candidates = nearbyStructures(player, work.get());
		if (candidates.isEmpty()) {
			return fail(player, record, forced, "no known structure with suspicious blocks within "
					+ ImStillHereConfig.EVENTS_EXCAVATION_RADIUS.get() + " blocks of " + work.get().pos().toShortString());
		}
		ExpeditionPlace place = candidates.get(random.nextInt(candidates.size()));
		ServerLevel level = server.getLevel(place.pos().dimension());
		if (level == null) {
			return fail(player, record, forced, "dimension of " + place.id() + " is gone");
		}
		int inPhoto = place.brushables().stream().mapToInt(entry -> Math.max(0, entry.count())).sum();
		int wanted = Math.min(1 + random.nextInt(ImStillHereConfig.EVENTS_EXCAVATION_MAX_BLOCKS.get()), inPhoto);
		int blocks = brush.maxBlocks(wanted);
		if (blocks <= 0) {
			return fail(player, record, forced, "the brush cannot take even one block");
		}
		// Os sorteios de cada bloco: tabela com peso SEM reposição (cópia das quantidades da foto).
		Map<ResourceLocation, Integer> left = new LinkedHashMap<>();
		place.brushables().forEach(entry -> left.merge(entry.table(), Math.max(0, entry.count()), Integer::sum));
		Map<Item, Integer> items = new LinkedHashMap<>();
		int rendered = 0;
		boolean lost = false;
		for (int block = 0; block < blocks; block++) {
			ResourceLocation tableId = pickTable(left, random);
			if (tableId == null) {
				break; // a foto acabou (não chega aqui: blocks <= inPhoto)
			}
			ItemStack stack = rollBlock(player, level, place, tableId, brush.stack(), random);
			if (stack.isEmpty()) {
				continue; // sorteio vazio (ou tabela sumiu): sem item, o pincel não gasta por este bloco
			}
			Item item = stack.getItem();
			int count = stack.getCount();
			List<ItemStack> one = new ArrayList<>();
			one.add(stack);
			int inserted = dev.imstillhere.jnpc.FarWork.putInBag(player, record, one);
			int entered = inserted < 0 ? -inserted - 1 : inserted;
			if (entered <= 0) {
				lost = true; // bolsa cheia e sem Baú de Expedição: o item se perde, como os drops longe
				ImStillHere.LOGGER.info("Excavation of {}: {}x {} lost (bag full and no Expedition Chest)", player.getScoreboardName(), count, item);
				continue;
			}
			items.merge(item, entered, Integer::sum);
			rendered++;
		}
		if (rendered <= 0) {
			return fail(player, record, forced, lost ? "bag full and no Expedition Chest" : "the suspicious blocks gave nothing");
		}
		int wear = ExcavationBrush.wear(player, level, brush, rendered);
		if (!forced) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_EXCAVATION_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, record, EVENT_ID, now + cooldown);
		}
		Excavated excavated = new Excavated(place, items, rendered, wear);
		announce(player, record, excavated);
		String list = describe(items);
		ImStillHere.LOGGER.info("Excavation of {}{}: {} block(s) of {} at {}: {}; brush wear {} point(s)", player.getScoreboardName(),
				forced ? " (forced)" : "", rendered, place.id(), place.pos().pos().toShortString(), list, wear);
		if (forced) {
			LAST_FORCED_RESULT.put(record.uuid(), rendered + " bloco(s) de " + place.id() + " (" + place.pos().pos().toShortString()
					+ "): " + list + "; pincel -" + wear);
		}
		return excavated;
	}

	/** Como a escavação terminou, no registro do Diário: trecho "event.excavation.found". */
	public static final String OUTCOME_FOUND = "found";

	/**
	 * Conta a escavação: o registro para o Diário de Expedição e uma linha no log do radar. Sem aviso no
	 * chat (decisão do usuário, 2026-12-11).
	 *
	 * <p>Detalhe do registro (lido pelo JournalBook): {@code items=<id>*<qtd>,<id>*<qtd> blocks=<N>
	 * wear=<pontos> place_kind=<tipo> place_id=<id>}.
	 *
	 * @param player    o JNPC ou o jogador real no login (o mesmo .dat)
	 * @param record    a ficha da sessão longe (dá o número da sessão)
	 * @param excavated a escavação
	 */
	private static void announce(ServerPlayer player, JnpcRecord record, Excavated excavated) {
		String items = excavated.items().entrySet().stream()
				.map(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()) + "*" + entry.getValue())
				.collect(Collectors.joining(","));
		String detail = "items=" + items + " blocks=" + excavated.blocks() + " wear=" + excavated.wear()
				+ " place_kind=" + excavated.place().kind() + " place_id=" + excavated.place().id();
		EventRules.addRecord(player.level().getServer(), record.uuid(), record.createdAtMillis(), EVENT_ID, OUTCOME_FOUND, detail);
		dev.imstillhere.jnpc.ActivityLog.add(player.getUUID(), "excavation:" + record.farSince(), "escavou "
				+ excavated.blocks() + " bloco(s) em " + excavated.place().id().getPath().replace('_', ' ') + ": "
				+ describe(excavated.items()));
	}

	/**
	 * Os itens numa linha legível ("1x Diamante, 2x Esmeralda"), para o log e o radar.
	 *
	 * @param items item → quantidade
	 * @return o texto
	 */
	private static String describe(Map<Item, Integer> items) {
		return items.entrySet().stream()
				.map(entry -> entry.getValue() + "x " + new ItemStack(entry.getKey()).getHoverName().getString())
				.collect(Collectors.joining(", "));
	}

	/**
	 * Registra no log por que não houve escavação (e, no forçado, guarda o motivo para o comando mostrar).
	 *
	 * @param player o jogador
	 * @param record a ficha
	 * @param forced se é uma escavação forçada
	 * @param reason o motivo, em inglês (log)
	 * @return sempre {@code null} (para usar no {@code return})
	 */
	private static @Nullable Excavated fail(ServerPlayer player, JnpcRecord record, boolean forced, String reason) {
		ImStillHere.LOGGER.info("Excavation of {}{}: none ({})", player.getScoreboardName(), forced ? " (forced)" : "", reason);
		if (forced) {
			LAST_FORCED_RESULT.put(record.uuid(), "sem escavação: " + reason);
		}
		return null;
	}

	/**
	 * As estruturas conhecidas com blocos suspeitos na foto, no raio do ponto de trabalho, INCLUINDO a da
	 * própria expedição (diferente do Achado de exploração).
	 *
	 * @param player o jogador
	 * @param work   o ponto de trabalho
	 * @return as estruturas (pode ser vazia), em ordem fixa (para a semente dar sempre o mesmo resultado)
	 */
	public static List<ExpeditionPlace> nearbyStructures(ServerPlayer player, GlobalPos work) {
		return ExplorationFind.knownStructures(player, work, ImStillHereConfig.EVENTS_EXCAVATION_RADIUS.get(), false,
				place -> place.brushablesScannedAt() > 0L && !place.brushables().isEmpty());
	}

	/**
	 * Sorteia uma loot table com peso pela quantidade que ainda sobra, e tira 1 dela (sem reposição).
	 *
	 * @param left   loot table → blocos que sobram (mudado aqui)
	 * @param random a fonte de sorteio
	 * @return a loot table, ou {@code null} se não sobra nenhum bloco
	 */
	private static @Nullable ResourceLocation pickTable(Map<ResourceLocation, Integer> left, RandomSource random) {
		int total = left.values().stream().mapToInt(Integer::intValue).sum();
		if (total <= 0) {
			return null;
		}
		int roll = random.nextInt(total);
		for (Map.Entry<ResourceLocation, Integer> entry : left.entrySet()) {
			roll -= entry.getValue();
			if (roll < 0) {
				entry.setValue(entry.getValue() - 1);
				return entry.getKey();
			}
		}
		return null; // não chega aqui
	}

	/**
	 * O sorteio de UM bloco suspeito: a loot table de arqueologia com os mesmos parâmetros que o jogo usa
	 * ao escavar (BrushableBlockEntity.unpackLootTable, fontes da 26.1.2): origem no bloco (aqui, o ponto
	 * da estrutura), quem escava, a sorte dele e o pincel como ferramenta. A tabela de arqueologia deve dar
	 * no máximo 1 item; o jogo fica com o primeiro, e aqui fica o primeiro não vazio.
	 *
	 * @param player  quem escava (a sorte dele vale)
	 * @param level   a dimensão da estrutura
	 * @param place   a estrutura
	 * @param tableId a loot table do bloco
	 * @param brush   o pincel (ferramenta do sorteio; uma cópia é passada, o sorteio não muda o item real)
	 * @param random  a fonte de sorteio (dá a semente do sorteio da tabela)
	 * @return o item, ou vazio se o sorteio não deu nada (ou a tabela sumiu, mod removido)
	 */
	private static ItemStack rollBlock(ServerPlayer player, ServerLevel level, ExpeditionPlace place, ResourceLocation tableId,
			ItemStack brush, RandomSource random) {
		long rollSeed = random.nextLong(); // sempre tirado, para os blocos seguintes não mudarem se esta tabela sumir
		LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, tableId));
		if (table == LootTable.EMPTY) {
			ImStillHere.LOGGER.info("Excavation of {}: loot table {} is gone (mod removed?)", player.getScoreboardName(), tableId);
			return ItemStack.EMPTY;
		}
		LootParams params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(place.pos().pos()))
				.withLuck(player.getLuck())
				.withParameter(LootContextParams.THIS_ENTITY, player)
				.withParameter(LootContextParams.TOOL, brush.copy())
				.create(LootContextParamSets.ARCHAEOLOGY);
		for (ItemStack drop : table.getRandomItems(params, rollSeed)) {
			if (!drop.isEmpty()) {
				return drop;
			}
		}
		return ItemStack.EMPTY;
	}

	/**
	 * /ish debug event 7 &lt;jogador&gt;: força a escavação na próxima conta longe do JNPC (volta ao mundo ou
	 * login do jogador). Fica só na memória.
	 *
	 * @param uuid o UUID do jogador do JNPC
	 */
	public static void forceNextFarRoll(UUID uuid) {
		FORCED.add(uuid);
		LAST_FORCED_RESULT.remove(uuid);
	}

	/**
	 * O resultado da última escavação forçada de um JNPC (para o comando de teste), ou vazio se ainda não
	 * houve conta longe desde que foi forçada.
	 *
	 * @param uuid o UUID do jogador do JNPC
	 * @return o texto do resultado
	 */
	public static Optional<String> lastForcedResult(UUID uuid) {
		return Optional.ofNullable(LAST_FORCED_RESULT.get(uuid));
	}
}
