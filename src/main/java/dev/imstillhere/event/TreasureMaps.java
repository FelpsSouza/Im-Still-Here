/*
 * TreasureMaps.java: o Mapa do tesouro (Fase 6, evento 3).
 *
 * A IDEIA (decisões do usuário, 2026-12-10; PROXIMOS_PASSOS.md, Fase 6, evento 3, caminho B): na
 * expedição a naufrágios e ruínas do oceano, o JNPC traz um mapa do tesouro de verdade. O mapa é feito
 * pelo PRÓPRIO JOGO: a loot table im_still_here:events/treasure_map (datapack) tem um mapa vazio com a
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
 * PARTE 1, MAPAS DOS BAÚS DA EXPEDIÇÃO (keepChestMap): o FarWork sorteia os baús da estrutura com a
 * origem no lugar da expedição; cada mapa do tesouro que sai passa por aqui. Se o tesouro já foi mapeado
 * para o jogador, o mapa é descartado; se é novo, entra na memória (TreasureMapMemory) e a expedição
 * fica marcada como "mapa resolvido" (o complemento não é sorteado).
 *
 * PARTE 2, O COMPLEMENTO (rollComplement; este é o "evento" de fato): depois dos baús, se eles não
 * deram um mapa novo, uma chance (events.treasure_map_chance, 15%) de o JNPC achar um mesmo assim. Só na
 * expedição a uma estrutura da tag im_still_here:jnpc_treasure_map_places (naufrágios e ruínas do oceano;
 * vale também para o lugar sorteado nas terras desconhecidas). Uma vez por expedição; regras comuns dos
 * eventos (teto da sessão, 1 por sessão, cooldown de events.treasure_map_cooldown_hours). O sorteio usa a
 * semente fixa da sessão longe (como o FarCombat): a mesma sessão dá sempre o mesmo resultado. O evento
 * não muda o tempo longe, então não entra na previsão do fim (FarClock.predictEnd).
 *
 * SEM BUSCA REPETIDA: antes de buscar, o complemento olha o tesouro guardado do lugar (TreasureMapMemory).
 * Se o lugar já foi procurado e o tesouro já foi mapeado (ou não há nenhum no raio), desiste sem buscar.
 * Busca sem resultado ou tesouro repetido: sem mapa, e o evento não gasta o limite nem o cooldown.
 *
 * CONEXÕES: usado pelo comando /ish debug event 3 (ImStillHereCommand) e pelo FarWork (baús da expedição e
 * o complemento, em applyExpedition). Memória no attachment TREASURE_MAPS (ModAttachments); regras comuns
 * em EventRules.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.data.TreasureMapMemory;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;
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

	/** A loot table do mapa do evento (data/im_still_here/loot_table/events/treasure_map.json). */
	public static final ResourceKey<LootTable> TABLE = ResourceKey.create(Registries.LOOT_TABLE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "events/treasure_map"));

	/** As estruturas onde o complemento pode acontecer (data/im_still_here/tags/worldgen/structure). */
	public static final TagKey<Structure> PLACES = TagKey.create(Registries.STRUCTURE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_treasure_map_places"));

	/**
	 * "Sal" misturado à semente da sessão longe, para o sorteio do mapa não sair igual ao de outro sorteio
	 * da mesma sessão (lutas, terras desconhecidas). Qualquer número fixo serve; mudar troca os sorteios.
	 */
	private static final long SEED_SALT = 0x7EA5_0E3A_9D1BL;

	/** Como o mapa veio, no registro do Diário: de um baú da estrutura (parte 1). Trecho "event.treasure_map.chest". */
	public static final String OUTCOME_CHEST = "chest";

	/** Como o mapa veio: achado pelo complemento (parte 2, o evento). Trecho "event.treasure_map.found". */
	public static final String OUTCOME_FOUND = "found";

	/**
	 * JNPCs longe com o complemento forçado pelo comando de teste (forceNextFarRoll). Só na memória: um
	 * teste não precisa sobreviver a um reinício. Conjunto seguro para threads por precaução (o comando e
	 * a conta longe rodam no fio do servidor, mas não custa nada).
	 */
	private static final java.util.Set<UUID> FORCED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** Ticks de jogo por hora (20 por segundo x 3600). */
	private static final double TICKS_PER_HOUR = 20.0 * 3600.0;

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
		ImStillHere.LOGGER.info("Treasure map roll in {} from {}: {} item(s), treasure at {} ({} ms)", level.dimension().location(),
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

	/**
	 * O ponto do lugar da expedição em curso do jogador (o JNPC ou o jogador real no login: o mesmo .dat).
	 *
	 * @param player o jogador
	 * @return o lugar (posição e dimensão), ou vazio sem expedição ou sem lugar gravado (terras
	 *         desconhecidas sem catálogo)
	 */
	public static Optional<GlobalPos> expeditionPlace(ServerPlayer player) {
		ExpeditionState state = player.getData(ModAttachments.EXPEDITION_STATE);
		return state.active() ? state.place().map(ExpeditionPlace::pos) : Optional.empty();
	}

	/**
	 * Decide se um item sorteado num baú da expedição fica (parte 1 do evento). Item que não é mapa do
	 * tesouro: fica, sem mudança. Mapa de um tesouro já mapeado para este jogador: sai (descartado no
	 * sorteio). Mapa novo: fica, entra na memória (tesouro mapeado e tesouro do lugar) e a expedição fica
	 * marcada como "mapa resolvido".
	 *
	 * <p>Não conta para o teto de eventos nem tem cooldown: o mapa do baú é regra do próprio jogo
	 * (decisão do usuário, caminho B).
	 *
	 * @param player o jogador que recebe (dono da memória)
	 * @param record a ficha da sessão longe (para o registro do Diário)
	 * @param place  o lugar da expedição (a origem do sorteio)
	 * @param stack  o item sorteado
	 * @return {@code true} se o item fica; {@code false} se deve ser descartado
	 */
	public static boolean keepChestMap(ServerPlayer player, JnpcRecord record, GlobalPos place, ItemStack stack) {
		BlockPos treasure = treasureOf(stack);
		if (treasure == null) {
			return true;
		}
		GlobalPos target = GlobalPos.of(place.dimension(), treasure);
		TreasureMapMemory memory = player.getData(ModAttachments.TREASURE_MAPS);
		// O tesouro mais perto do lugar não muda: guardá-lo evita a busca do complemento depois.
		memory = memory.withPlace(place, Optional.of(target));
		if (memory.isMapped(target)) {
			player.setData(ModAttachments.TREASURE_MAPS, memory);
			ImStillHere.LOGGER.info("Treasure map from a chest for {} discarded: treasure at {} was already mapped",
					player.getScoreboardName(), treasure);
			return false;
		}
		player.setData(ModAttachments.TREASURE_MAPS, memory.withMapped(target));
		player.setData(ModAttachments.EXPEDITION_STATE, player.getData(ModAttachments.EXPEDITION_STATE).withMapRolled());
		ImStillHere.LOGGER.info("Treasure map from a chest for {}: new treasure at {}", player.getScoreboardName(), treasure);
		announce(player, record, OUTCOME_CHEST, treasure);
		return true;
	}

	/**
	 * O complemento (parte 2 do evento): o JNPC acha um mapa do tesouro mesmo sem baú que o dê. Chamado
	 * pelo FarWork.applyExpedition depois dos baús, a cada sessão longe aplicada; só age uma vez por
	 * expedição.
	 *
	 * <p>ORDEM: (1) expedição em curso, lugar da tag, mapa ainda não resolvido; (2) marca "resolvido",
	 * para não sortear de novo nesta expedição; (3) regras comuns (EventRules.canStart); (4) chance, com a
	 * semente da sessão; (5) tesouro guardado do lugar (evita a busca); (6) busca pela loot table; (7) só
	 * com tesouro novo: conta o evento (teto e cooldown), guarda o tesouro e põe o mapa na bolsa.
	 *
	 * <p>FORÇADO (/ish debug event 3 &lt;jogador&gt; com o JNPC longe): os passos 1 (só o "já resolvido"),
	 * 3, 4 e 5 são pulados, o mapa repetido também é entregue e o evento não conta para o teto nem para o
	 * cooldown (para não atrapalhar os testes seguintes).
	 *
	 * @param player quem recebe (o JNPC ou o jogador real no login: o mesmo .dat)
	 * @param record a ficha da sessão longe (dá a sessão, a semente e o depósito)
	 * @return quantos itens entraram na bolsa (0 se o evento não aconteceu)
	 */
	public static int rollComplement(ServerPlayer player, JnpcRecord record) {
		boolean forced = FORCED.remove(record.uuid());
		ExpeditionState state = player.getData(ModAttachments.EXPEDITION_STATE);
		Optional<ServerLevel> level = treasureLevel(player);
		if (level.isEmpty() || (state.mapRolled() && !forced)) {
			if (forced) {
				ImStillHere.LOGGER.info("Forced treasure map for {}: not on an expedition to a shipwreck or ocean ruin", player.getScoreboardName());
			}
			return 0;
		}
		ExpeditionPlace place = state.place().get();
		var server = player.level().getServer();
		player.setData(ModAttachments.EXPEDITION_STATE, state.withMapRolled());
		long now = server.overworld().getGameTime();
		// Semente fixa da sessão longe (a mesma conta do FarCombat), com o sal deste evento.
		long seed = record.farSince() ^ record.uuid().getMostSignificantBits() ^ SEED_SALT;
		RandomSource random = RandomSource.create(seed);
		if (!forced) {
			if (!EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_TREASURE_MAP_ENABLED.get(), 1, now)) {
				return 0;
			}
			if (random.nextDouble() >= ImStillHereConfig.EVENTS_TREASURE_MAP_CHANCE.get()) {
				ImStillHere.LOGGER.info("Treasure map event for {}: not this expedition (chance)", player.getScoreboardName());
				return 0;
			}
			TreasureMapMemory memory = player.getData(ModAttachments.TREASURE_MAPS);
			Optional<Optional<GlobalPos>> known = memory.treasureOf(place.pos());
			if (known.isPresent() && (known.get().isEmpty() || memory.isMapped(known.get().get()))) {
				ImStillHere.LOGGER.info("Treasure map event for {}: the treasure near {} is {} (no search)", player.getScoreboardName(),
						place.id(), known.get().isEmpty() ? "out of range" : "already mapped");
				return 0;
			}
		}
		Delivery delivery = deliver(player, record, level.get(), place, random.nextLong(), forced);
		if (delivery.items() > 0 && !forced) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_TREASURE_MAP_COOLDOWN_HOURS.get() * TICKS_PER_HOUR);
			EventRules.markStarted(server, record, EVENT_ID, now + cooldown);
		}
		return delivery.items();
	}

	/**
	 * O resultado de uma entrega do complemento (para o log e para o comando de teste).
	 *
	 * @param found    o sorteio (itens, tesouro, tempo)
	 * @param repeated {@code true} se o tesouro já tinha sido mapeado para o jogador
	 * @param items    quantos itens entraram na bolsa (0 se nenhum mapa foi entregue)
	 */
	public record Delivery(Found found, boolean repeated, int items) {
	}

	/**
	 * Faz o mapa a partir do lugar (busca pela loot table), guarda o tesouro do lugar e, se o tesouro é
	 * novo (ou se é um teste forçado), guarda-o como mapeado, põe o mapa na bolsa e avisa (announce).
	 * Busca sem tesouro: nada entra na bolsa (o "mapa vazio comum" da função do jogo fica de fora).
	 *
	 * @param player quem recebe
	 * @param record a ficha da sessão
	 * @param level  a dimensão do lugar
	 * @param place  o lugar da expedição
	 * @param seed   a semente do sorteio da loot table
	 * @param forced {@code true} num teste forçado: o mapa repetido também é entregue
	 * @return a entrega
	 */
	private static Delivery deliver(ServerPlayer player, JnpcRecord record, ServerLevel level, ExpeditionPlace place, long seed, boolean forced) {
		Found found = roll(level, Vec3.atCenterOf(place.pos().pos()), player.getLuck(), seed);
		Optional<GlobalPos> treasure = Optional.ofNullable(found.treasure()).map(pos -> GlobalPos.of(level.dimension(), pos));
		TreasureMapMemory memory = player.getData(ModAttachments.TREASURE_MAPS).withPlace(place.pos(), treasure);
		boolean repeated = treasure.isPresent() && memory.isMapped(treasure.get());
		if (treasure.isEmpty() || (repeated && !forced)) {
			player.setData(ModAttachments.TREASURE_MAPS, memory);
			ImStillHere.LOGGER.info("Treasure map event for {}: {} (no map, nothing counted)", player.getScoreboardName(),
					treasure.isEmpty() ? "no treasure in range" : "treasure already mapped");
			return new Delivery(found, repeated, 0); // os itens sorteados (um mapa vazio ou repetido) ficam de fora
		}
		player.setData(ModAttachments.TREASURE_MAPS, memory.withMapped(treasure.get()));
		int items = Math.max(dev.imstillhere.jnpc.FarWork.putInBag(player, record, new java.util.ArrayList<>(found.items())), 0);
		ImStillHere.LOGGER.info("Treasure map event for {}{}: found a map near {} to the treasure at {} ({} item(s) in the bag{})",
				player.getScoreboardName(), forced ? " (forced)" : "", place.id(), treasure.get().pos(), items, repeated ? ", repeated" : "");
		announce(player, record, OUTCOME_FOUND, treasure.get().pos());
		return new Delivery(found, repeated, items);
	}

	/**
	 * A dimensão do lugar da expedição em curso, se o lugar vale para o complemento (estrutura da tag
	 * {@link #PLACES}).
	 *
	 * @param player o jogador (o .dat com a expedição)
	 * @return a dimensão, ou vazio sem expedição, sem lugar ou num lugar que não vale
	 */
	private static Optional<ServerLevel> treasureLevel(ServerPlayer player) {
		ExpeditionState state = player.getData(ModAttachments.EXPEDITION_STATE);
		if (!state.active() || state.place().isEmpty() || !state.place().get().isStructure()) {
			return Optional.empty();
		}
		ExpeditionPlace place = state.place().get();
		ServerLevel level = player.level().getServer().getLevel(place.pos().dimension());
		return level != null && isTreasurePlace(level, place.id()) ? Optional.of(level) : Optional.empty();
	}

	/**
	 * /ish debug event 3 &lt;jogador&gt; com o JNPC NO MUNDO: faz o mapa agora, a partir do lugar da
	 * expedição, e o põe na bolsa, com o registro e o aviso. Pula chance, cooldown e teto; o mapa repetido
	 * também é entregue; não conta para o teto nem para o cooldown.
	 *
	 * @param jnpc   o JNPC (no mundo)
	 * @param record a ficha dele
	 * @return a entrega, ou vazio se ele não está numa expedição a naufrágio ou ruína
	 */
	public static Optional<Delivery> forceNow(ServerPlayer jnpc, JnpcRecord record) {
		Optional<ServerLevel> level = treasureLevel(jnpc);
		if (level.isEmpty()) {
			return Optional.empty();
		}
		ExpeditionState state = jnpc.getData(ModAttachments.EXPEDITION_STATE);
		jnpc.setData(ModAttachments.EXPEDITION_STATE, state.withMapRolled());
		return Optional.of(deliver(jnpc, record, level.get(), state.place().get(), System.nanoTime(), true));
	}

	/**
	 * /ish debug event 3 &lt;jogador&gt; com o JNPC LONGE (só dados): o .dat dele não está carregado, então o
	 * mapa sai na próxima conta longe (volta ao mundo ou login do jogador), forçado. Fica só na memória
	 * (um reinício do servidor desfaz).
	 *
	 * @param uuid o UUID do jogador do JNPC
	 */
	public static void forceNextFarRoll(UUID uuid) {
		FORCED.add(uuid);
	}

	/**
	 * Diz se uma estrutura está na tag {@link #PLACES}.
	 *
	 * @param level a dimensão (dá o registro das estruturas)
	 * @param id    o ID da estrutura
	 * @return {@code true} se o complemento pode acontecer nela
	 */
	public static boolean isTreasurePlace(ServerLevel level, ResourceLocation id) {
		return level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(id).map(holder -> holder.is(PLACES)).orElse(false);
	}

	/**
	 * Conta ao jogador que o JNPC trouxe um mapa novo: o registro para o Diário de Expedição (com o lugar
	 * e o X do tesouro no detalhe, lido pelo JournalBook), o aviso do chat no próximo login (OwnerNotices,
	 * que também o copia para a seção "Avisos" do Diário; texto treasure_map_notice do jnpc_messages) e
	 * uma linha no log do radar.
	 *
	 * @param player   o JNPC ou o jogador real no login (o mesmo .dat)
	 * @param record   a ficha da sessão longe (dá o número da sessão)
	 * @param outcome  {@link #OUTCOME_CHEST} ou {@link #OUTCOME_FOUND}
	 * @param treasure o X do tesouro
	 */
	private static void announce(ServerPlayer player, JnpcRecord record, String outcome, BlockPos treasure) {
		Optional<ExpeditionPlace> place = player.getData(ModAttachments.EXPEDITION_STATE).place();
		String kind = place.map(ExpeditionPlace::kind).orElse("");
		String id = place.map(known -> known.id().toString()).orElse("");
		String detail = "place_kind=" + kind + " place_id=" + id + " x=" + treasure.getX() + " z=" + treasure.getZ();
		EventRules.addRecord(player.level().getServer(), record.uuid(), record.createdAtMillis(), EVENT_ID, outcome, detail);
		String text = dev.imstillhere.jnpc.JnpcMessages.pick(dev.imstillhere.jnpc.JnpcMessages.TREASURE_MAP_NOTICE, player.getRandom(),
				player.getScoreboardName());
		if (text != null) {
			dev.imstillhere.bag.OwnerNotices.add(player, text.replace("{place}", placeText(id)).replace("{x}", Integer.toString(treasure.getX()))
					.replace("{z}", Integer.toString(treasure.getZ())));
		}
		dev.imstillhere.jnpc.ActivityLog.add(player.getUUID(), "treasure_map:" + treasure.asLong(),
				"achou um mapa do tesouro (X em " + treasure.getX() + ", " + treasure.getZ() + ")");
	}

	/**
	 * O nome de uma estrutura num texto simples (o aviso do chat é texto, não um componente traduzível): o
	 * id escrito por extenso, como no Diário (o jogo não tem nome traduzível para estruturas), ex.:
	 * "minecraft:ocean_ruin_cold" → "ocean ruin cold".
	 *
	 * @param id o id da estrutura (pode ser vazio)
	 * @return o nome
	 */
	private static String placeText(String id) {
		ResourceLocation parsed = id.isEmpty() ? null : ResourceLocation.tryParse(id);
		if (parsed == null) {
			return "um lugar sem nome";
		}
		String path = parsed.getPath();
		return path.substring(path.lastIndexOf('/') + 1).replace('_', ' ');
	}
}
