/*
 * JournalBook.java: monta e entrega o livro do Diário de Expedição (Fase 6, evento 2).
 *
 * O LIVRO (decisões do usuário em 2026-12-10):
 *  - um livro escrito do jogo (já abre só para leitura: só o JNPC "escreve"), título "Diário de Expedição",
 *    autor = nome do jogador, com uma marca escondida (CUSTOM_DATA) com o número da edição;
 *  - FORMA C: um livro só, que acumula as últimas sessões, a mais nova primeiro. A sessão mais nova sai
 *    completa; as anteriores, com uma página de resumo cada. Nunca passa de 100 páginas;
 *  - refeito a CADA login a partir do histórico (JournalHistory): nada do texto fica guardado;
 *  - EDIÇÕES: só o Diário de edição mais alta do inventário é trocado pelo novo, no mesmo espaço; os
 *    outros ficam como edições antigas (lembrança). Sem Diário no inventário, o jogador recebe um novo;
 *  - INVENTÁRIO CHEIO: o Diário fica pendente (attachment JOURNAL_PENDING) e é entregue assim que abrir um
 *    espaço (conferência a cada 5 s com o jogador online). Nunca vai para o chão nem para um baú.
 *
 * O TEXTO: trechos do datapack (JournalTexts), escolhidos pelos fatos da sessão, com o sorteio fixo da
 * semente da sessão. As partes são pedidas SEMPRE NA MESMA ORDEM (ver a armadilha em JournalTexts.pick).
 *
 * PÁGINAS: o livro do jogo mostra umas 14 linhas estreitas por página e corta o que passar (não quebra
 * sozinho). Por isso o texto é dividido aqui, por uma ESTIMATIVA da largura das letras (a fonte do jogo
 * tem letras de larguras diferentes). A estimativa é conservadora (PAGE_LINES < 14).
 *
 * CONEXÕES: chamado pelo JournalRecorder.finish (login) e pelo comando /ish debug journal; usa o
 * histórico (JournalHistory), o log da última expedição (ExpeditionLog) e os trechos (JournalTexts).
 */
package dev.imstillhere.journal;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.data.LegacyNameMigration;
import dev.imstillhere.data.EventRecord;
import dev.imstillhere.data.ExpeditionLog;
import dev.imstillhere.data.JournalHistory;
import dev.imstillhere.data.JournalSession;
import dev.imstillhere.data.KindCounter;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Montagem e entrega do Diário (só métodos estáticos).
 */
public final class JournalBook {

	/** Título do livro (o jogo aceita até 32 letras no título de um livro escrito). */
	public static final String TITLE = "Diário de Expedição";

	/** Chave da "pasta" do mod dentro do CUSTOM_DATA (o id do mod, como no livro To Do List). */
	private static final String DATA_KEY = ImStillHere.MOD_ID;

	/** Chave, dentro da pasta do mod, com o número da edição do Diário. */
	private static final String EDITION_KEY = "journal_edition";

	/**
	 * Teto de páginas. O livro escrito não tem limite no código do jogo, mas o livro de escrever tem 100
	 * (WritableBookContent.MAX_PAGES), e passar disso deixa o item pesado para enviar ao cliente.
	 */
	private static final int MAX_PAGES = 100;

	/** Linhas por página na estimativa (o livro mostra 14; 13 deixa folga para o erro da estimativa). */
	private static final int PAGE_LINES = 13;

	/** Largura útil de uma linha do livro, em pixels da fonte do jogo (BookViewScreen: 114). */
	private static final int LINE_WIDTH = 114;

	/** De quantos em quantos ticks o Diário pendente é tentado de novo (100 ticks = 5 s). */
	private static final int PENDING_CHECK_TICKS = 100;

	/** A partir de quantos monstros a sessão usa o trecho "muitos" (monsters.many) em vez de "poucos". */
	private static final int MANY_MONSTERS = 20;

	/** Quantos tipos de item aparecem na lista "os mais comuns" (o resto fica só no total). */
	private static final int LIST_ITEMS = 3;

	/** Ticks por minuto (20 por segundo). */
	private static final long TICKS_PER_MINUTE = 1200L;

	/** Formato da data real do cabeçalho (dia/mês/ano). */
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	/** Só métodos estáticos: ninguém cria um JournalBook. */
	private JournalBook() {
	}

	// ------------------------------------------------------------------------------------------
	// Entrega
	// ------------------------------------------------------------------------------------------

	/**
	 * Monta o Diário pelo histórico do jogador e o entrega (troca o de edição mais alta no inventário, ou
	 * dá um novo). Inventário cheio: fica pendente.
	 *
	 * @param player o jogador real
	 * @return {@code true} se o livro foi entregue agora
	 */
	public static boolean deliver(ServerPlayer player) {
		JournalHistory history = player.getData(ModAttachments.JOURNAL_HISTORY.get());
		if (history.sessions().isEmpty()) {
			player.removeData(ModAttachments.JOURNAL_PENDING.get());
			return false;
		}
		ItemStack book = build(player, history);
		Inventory inventory = player.getInventory();
		int slot = newestJournalSlot(inventory);
		if (slot >= 0) {
			inventory.setItem(slot, book);
		} else if (!inventory.add(book)) {
			// Inventário cheio: nada vai para o chão. O livro é montado de novo quando abrir um espaço.
			if (!player.getData(ModAttachments.JOURNAL_PENDING.get())) {
				player.sendSystemMessage(Component.literal("Seu " + TITLE + " está esperando um espaço livre no inventário.")
						.withStyle(ChatFormatting.YELLOW));
			}
			player.setData(ModAttachments.JOURNAL_PENDING.get(), true);
			return false;
		}
		player.removeData(ModAttachments.JOURNAL_PENDING.get());
		player.sendSystemMessage(Component.literal("Seu JNPC escreveu no " + TITLE + " (edição nº " + history.edition() + ").")
				.withStyle(ChatFormatting.GOLD));
		ImStillHere.LOGGER.info("Journal of {}: edition {} delivered{}", player.getScoreboardName(), history.edition(),
				slot >= 0 ? " in place of the newest journal (slot " + slot + ")" : "");
		return true;
	}

	/**
	 * Evento do NeoForge "fim do tick de um jogador": a cada 5 s, tenta entregar um Diário pendente.
	 *
	 * @param event o evento
	 */
	public static void onPlayerTick(PlayerTickEvent.Post event) {
		if (event.getEntity() instanceof ServerPlayer player && !(player instanceof JnpcPlayer)
				&& player.tickCount % PENDING_CHECK_TICKS == 0 && player.getData(ModAttachments.JOURNAL_PENDING.get())) {
			deliver(player);
		}
	}

	/**
	 * Diz se um item é um Diário de Expedição do mod (pela marca escondida).
	 *
	 * @param stack o item
	 * @return a edição, ou -1 se não é um Diário
	 */
	public static int edition(ItemStack stack) {
		if (!stack.is(Items.WRITTEN_BOOK)) {
			return -1;
		}
		// Diários do 0.6.0-alpha guardam a pasta com o nome antigo; readItemFolder lê as duas.
		CompoundTag folder = LegacyNameMigration.readItemFolder(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(), DATA_KEY);
		// 1.21.1: getInt devolve 0 quando o campo não existe; por isso a checagem antes (a 26.1.2 tinha getIntOr).
		return folder.contains(EDITION_KEY, net.minecraft.nbt.Tag.TAG_INT) ? folder.getInt(EDITION_KEY) : -1;
	}

	/**
	 * O espaço do inventário com o Diário de edição mais alta (o "atual").
	 *
	 * @param inventory o inventário
	 * @return o espaço, ou -1 se não há Diário
	 */
	private static int newestJournalSlot(Inventory inventory) {
		int best = -1;
		int bestEdition = -1;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			int edition = edition(inventory.getItem(slot));
			if (edition > bestEdition) {
				bestEdition = edition;
				best = slot;
			}
		}
		return best;
	}

	// ------------------------------------------------------------------------------------------
	// Montagem
	// ------------------------------------------------------------------------------------------

	/**
	 * Monta o livro inteiro.
	 *
	 * @param player  o jogador (nome e log da expedição)
	 * @param history o histórico
	 * @return o livro pronto
	 */
	public static ItemStack build(ServerPlayer player, JournalHistory history) {
		String nick = player.getScoreboardName();
		Pages pages = new Pages();

		// Capa: título, autor, edição e uma frase (sorteada pela semente da sessão mais nova).
		JournalSession newest = history.sessions().getFirst();
		RandomSource coverRandom = RandomSource.create(newest.seed() ^ 0x5DEECE66DL);
		pages.add(Component.literal(TITLE).withStyle(ChatFormatting.BOLD));
		pages.add(Component.literal("de " + nick + "\nEdição nº " + history.edition()));
		pages.addPiece("cover", coverRandom, Map.of("nick", Component.literal(nick)));
		pages.newPage();

		// A sessão mais nova, completa.
		ExpeditionLog log = player.getData(ModAttachments.JOURNAL_EXPEDITION.get());
		writeFull(pages, newest, nick, log.exists() && log.sessionId() == newest.sessionId() ? log : null);

		// As anteriores, uma página de resumo cada.
		List<JournalSession> older = history.sessions().subList(1, history.sessions().size());
		// O título "Sessões anteriores" fica no alto da página do primeiro resumo (sozinho, gastava uma
		// página inteira).
		boolean first = true;
		for (JournalSession session : older) {
			pages.newPage();
			if (first) {
				pages.addPiece("older.title", RandomSource.create(newest.seed()), Map.of());
				first = false;
			}
			writeSummary(pages, session, nick);
		}

		ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
		stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(TITLE), nick, 0,
				pages.finish(), true));
		CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
			var data = LegacyNameMigration.takeItemFolder(root, DATA_KEY);
			data.putInt(EDITION_KEY, history.edition());
			root.put(DATA_KEY, data);
		});
		stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(
				List.of(Component.literal("Edição nº " + history.edition()).withStyle(ChatFormatting.GRAY))));
		return stack;
	}

	/**
	 * A sessão completa: cabeçalho, abertura, tarefas, trabalho, lutas, comida, depósitos, tempo longe,
	 * aventura da expedição, eventos, árvore pela metade, morte, despedida e avisos. ORDEM FIXA (sorteio).
	 *
	 * @param pages   as páginas
	 * @param session a sessão
	 * @param nick    o nome do jogador
	 * @param log     o log da expedição desta sessão, ou {@code null}
	 */
	private static void writeFull(Pages pages, JournalSession session, String nick, ExpeditionLog log) {
		RandomSource random = RandomSource.create(session.seed());
		Map<String, Component> base = new HashMap<>();
		base.put("nick", Component.literal(nick));
		base.put("duration", Component.literal(duration(session.durationTicks())));
		base.put("date", Component.literal(DATE_FORMAT.format(Instant.ofEpochMilli(session.sessionId()).atZone(ZoneId.systemDefault()))));
		base.put("day", Component.literal(Long.toString(session.startDay())));

		String header = JournalTexts.pick("header", random);
		if (header != null) {
			pages.add(JournalTexts.fill(header, base).withStyle(ChatFormatting.BOLD));
		}
		long minutes = session.durationTicks() / TICKS_PER_MINUTE;
		pages.addPiece(minutes < 30 ? "opening.short" : minutes < 180 ? "opening.medium" : "opening.long", random, base);

		// Tarefas: as frases de todas numa linha só.
		MutableComponent tasks = Component.empty();
		for (String key : session.tasks().counts().keySet()) {
			String[] parts = key.split(":", 3);
			Map<String, Component> values = new HashMap<>(base);
			String piece = switch (parts[0]) {
				case "patrol" -> "task.patrol";
				case "follow" -> { values.put("target", Component.literal(parts.length > 1 ? parts[1] : "")); yield "task.follow"; }
				case "gather" -> {
					values.put("verb", Component.literal(parts.length > 1 ? parts[1] : "coletar"));
					values.put("target", Component.literal(parts.length > 2 ? parts[2] : ""));
					yield "task.gather";
				}
				case "hunt" -> { values.put("target", Component.literal(parts.length > 1 ? parts[1] : "")); yield "task.hunt"; }
				case "expedition" -> { values.put("target", Component.literal(parts.length > 1 ? parts[1] : "")); yield "task.expedition"; }
				default -> null;
			};
			String text = piece == null ? null : JournalTexts.pick(piece, random);
			if (text != null) {
				if (!tasks.getSiblings().isEmpty()) {
					tasks.append(" ");
				}
				tasks.append(JournalTexts.fill(text, values));
			}
		}
		if (tasks.getSiblings().isEmpty()) {
			pages.addPiece("task.none", random, base);
		} else {
			pages.add(tasks);
		}

		// Itens e blocos.
		if (session.items().isEmpty()) {
			pages.addPiece("items.none", random, base);
		} else {
			pages.addCounted("items.some", session.items().total(), random, with(base, "count", number(session.items().total()), "list", itemList(session.items())));
		}
		if (session.totals().blocks > 0) {
			pages.addCounted("blocks.some", session.totals().blocks, random, with(base, "count", number(session.totals().blocks)));
		}

		// Lutas: monstros e animais separados (categoria do tipo do mob).
		KindCounter monsters = new KindCounter();
		KindCounter animals = new KindCounter();
		splitKills(session.kills(), monsters, animals);
		if (monsters.isEmpty()) {
			pages.addPiece("monsters.none", random, base);
		} else {
			pages.addCounted(monsters.total() >= MANY_MONSTERS ? "monsters.many" : "monsters.few", monsters.total(), random,
					with(base, "count", number(monsters.total()), "mob", topMob(monsters)));
		}
		if (!animals.isEmpty()) {
			pages.addCounted("animals.some", animals.total(), random, with(base, "count", number(animals.total()), "mob", topMob(animals)));
		}

		// Comida, depósitos, tempo longe e viagens.
		pages.addCounted(session.totals().food > 0 ? "food.some" : "food.none", session.totals().food, random,
				with(base, "count", number(session.totals().food)));
		if (session.totals().deposits > 0) {
			pages.addCounted("deposits.some", session.totals().deposits, random, with(base, "count", number(session.totals().deposits),
					"items", number(session.totals().depositedItems)));
		}
		// Os baús temporários (fechamento da Fase 6): o Baú de Expedição encheu ou recusou e os itens ficaram ao
		// lado dele. Contados à parte, para o livro não dizer que tudo foi para o Baú de Expedição.
		if (session.totals().temporaryItems > 0) {
			pages.addPiece("deposits.temporary", random, with(base, "items", number(session.totals().temporaryItems)));
		}
		if (session.farTicks() >= TICKS_PER_MINUTE) {
			pages.addPiece("far.some", random, with(base, "duration", Component.literal(duration(session.farTicks()))));
		}
		int homeTrips = session.trips().counts().getOrDefault("home", 0);
		if (homeTrips > 0) {
			pages.addCounted("trips.home", homeTrips, random, with(base, "count", number(homeTrips)));
		}

		// A aventura da expedição (só a da sessão mais nova, pelo log gravado).
		if (log != null) {
			writeExpedition(pages, log, random, base);
		}

		// Eventos (Pedido de Socorro e os próximos).
		for (EventRecord record : session.events()) {
			writeEvent(pages, record, random, base);
		}

		// Árvores pela metade.
		for (JournalSession.HalfTree tree : session.halfTrees()) {
			pages.addPiece("half_tree", random, with(with(base, "tree", blockName(tree.block())), "x", number(tree.pos().getX()),
					"y", number(tree.pos().getY()), "z", number(tree.pos().getZ())));
		}

		// Morte.
		session.death().ifPresent(death -> {
			Map<String, Component> values = with(with(base, "killer", Component.literal(death.killer()), "x", number(death.pos().getX())),
					"y", number(death.pos().getY()), "z", number(death.pos().getZ()));
			values.put("before", number(death.itemsBefore()));
			values.put("after", number(death.itemsAfter()));
			pages.addPiece(death.grave() ? "death.grave" : death.kept() ? "death.kept" : "death.lost", random, values);
		});

		pages.addPiece(session.death().isPresent() ? "closing.death" : "closing", random, base);

		// Avisos (os mesmos do chat).
		if (!session.notices().isEmpty()) {
			pages.newPage();
			pages.addPiece("notices.title", random, base);
			for (String notice : session.notices()) {
				pages.add(Component.literal("- " + notice));
			}
		}
	}

	/**
	 * A aventura da expedição: partida, trabalho, achados, baús, lutas e volta.
	 *
	 * @param pages  as páginas
	 * @param log    o log da expedição
	 * @param random o sorteio da sessão
	 * @param base   as lacunas comuns
	 */
	private static void writeExpedition(Pages pages, ExpeditionLog log, RandomSource random, Map<String, Component> base) {
		Map<String, Component> place = with(base, "place", placeName(log.placeKind(), log.placeId()), "distance", number(log.distance()));
		pages.addPiece(log.unknown() ? "expedition.departure_unknown" : "expedition.departure", random, place);
		if (log.workedTicks() > 0) {
			pages.addPiece("expedition.work", random, with(base, "duration", Component.literal(duration(log.workedTicks()))));
		}
		if (log.items().isEmpty()) {
			pages.addPiece("expedition.loot_none", random, base);
		} else {
			pages.addCounted("expedition.loot_some", log.items().total(), random, with(base, "count", number(log.items().total()), "list", itemList(log.items())));
		}
		if (log.chests() > 0) {
			pages.addCounted("expedition.chests", log.chests(), random, with(base, "count", number(log.chests())));
		}
		if (log.kills().isEmpty()) {
			pages.addPiece("expedition.fights_none", random, base);
		} else {
			pages.addCounted("expedition.fights_some", log.kills().total(), random, with(base, "count", number(log.kills().total()), "mob", topMob(log.kills())));
		}
		String end = switch (log.outcome()) {
			case ExpeditionLog.HOME -> "expedition.return_home";
			case ExpeditionLog.DIED -> "expedition.return_died";
			case ExpeditionLog.INTERRUPTED -> "expedition.return_interrupted";
			default -> null; // em andamento (não deveria acontecer num livro do login)
		};
		if (end != null) {
			pages.addPiece(end, random, base);
		}
	}

	/**
	 * Um evento: a chave é "event.&lt;id&gt;.&lt;como terminou&gt;" (ex.: event.sos.success); sem trecho para
	 * ela, vale "event.generic". No Pedido de Socorro vencido com ajudantes, "event.sos.success_helpers".
	 * Do detalhe do registro saem as lacunas {place}, {x} e {z}, quando o evento as grava, e os números
	 * {minutes} e {hearts} do Acampamento (evento 4). No Acampamento sem vida recuperada (hearts=0), vale a
	 * versão "_full" do trecho (ex.: event.camp.rested_full), se o datapack a tiver.
	 *
	 * <p>Contratempos (evento 5): a tempestade com neve usa a versão "_snow" (event.mishap_storm.sheltered_snow);
	 * o "se perder" usa "_home" na volta para casa comum (sem lugar) e "_unknown" nas terras desconhecidas. Sem a
	 * versão no datapack, vale a chave comum.
	 *
	 * <p>Achado de exploração (evento 6): {item} e {count} vêm do detalhe; com 1 item, vale a versão ".one".
	 *
	 * <p>Escavação (evento 7): {items} (a lista dos itens, ver {@link #itemList}) e {blocks} vêm do detalhe;
	 * com 1 bloco escavado, vale a versão ".one".
	 *
	 * <p>Ajuda do golem (evento 8): {mob} (o nome traduzível do monstro) e {hearts} (dano evitado) vêm do
	 * detalhe; com 0 corações evitados, vale a versão "_full" (o trecho não fala em corações), como no
	 * Acampamento. O desfecho "helped" tem a vila conhecida em {place}; "base" é a vila de verdade da base.
	 *
	 * @param pages  as páginas
	 * @param record o registro do evento
	 * @param random o sorteio da sessão
	 * @param base   as lacunas comuns
	 */
	private static void writeEvent(Pages pages, EventRecord record, RandomSource random, Map<String, Component> base) {
		String key = "event." + record.event() + "." + record.outcome();
		Map<String, Component> values = with(base, "event", Component.literal(record.event()));
		// Lacunas do lugar e das coordenadas, para eventos que as gravam no detalhe (Mapa do tesouro, evento 3:
		// "place_kind=structure place_id=minecraft:shipwreck x=-7 z=-919").
		Optional<String> placeId = detail(record.detail(), "place_id");
		if (placeId.isPresent()) {
			values.put("place", placeName(detail(record.detail(), "place_kind").orElse(""), placeId.get()));
		}
		detail(record.detail(), "x").ifPresent(x -> values.put("x", Component.literal(x)));
		detail(record.detail(), "z").ifPresent(z -> values.put("z", Component.literal(z)));
		// Saudação (evento 10): trecho próprio, um por jogador encontrado (ver writeGreeting).
		if (dev.imstillhere.event.Greeting.EVENT_ID.equals(record.event())) {
			writeGreeting(pages, record, random, values);
			return;
		}
		// Retorno triunfal (evento 9): trecho próprio, em partes (ver writeTriumphantReturn).
		if (dev.imstillhere.event.TriumphantReturn.EVENT_ID.equals(record.event())) {
			writeTriumphantReturn(pages, record, random, values);
			return;
		}
		// Acampamento (evento 4): "minutes=8 hearts=4 food=2 fights=0 place_kind=... place_id=...".
		detail(record.detail(), "minutes").ifPresent(minutes -> values.put("minutes", Component.literal(minutes)));
		// Ajuda do golem (evento 8): "mob=minecraft:zombie hearts=3 ...": o nome traduzível do monstro.
		detail(record.detail(), "mob").ifPresent(mob -> values.put("mob",
				entityType(mob).<Component>map(EntityType::getDescription).orElse(Component.literal(mob))));
		Optional<String> hearts = detail(record.detail(), "hearts");
		hearts.ifPresent(count -> values.put("hearts", Component.literal(count)));
		if (hearts.isPresent() && "0".equals(hearts.get()) && pages.addPiece(key + "_full", random, values)) {
			return; // acampou com a vida cheia: o trecho não fala em vida recuperada
		}
		// Contratempos (evento 5): "snow=true" (nevasca), "trip=home" (volta para casa) e "unknown=true" (terras
		// desconhecidas) escolhem uma versão própria do trecho, se o datapack a tiver.
		String variant = "true".equals(detail(record.detail(), "snow").orElse("")) ? "_snow"
				: "home".equals(detail(record.detail(), "trip").orElse("")) ? "_home"
				: "true".equals(detail(record.detail(), "unknown").orElse("")) ? "_unknown" : null;
		if (variant != null && pages.addPiece(key + variant, random, values)) {
			return;
		}
		Optional<String> helpers = detail(record.detail(), "helper_names");
		if (helpers.isPresent() && "success".equals(record.outcome())) {
			key = "event." + record.event() + ".success_helpers";
			values.put("helpers", Component.literal(String.join(" e ", helpers.get().split(","))));
		}
		// Achado de exploração (evento 6): "item=minecraft:iron_ingot count=4 place_kind=... place_id=...". O
		// {item} é o nome traduzível do item (o cliente mostra no idioma do jogador) e o {count} escolhe a
		// versão no singular (".one"), ex.: "achei um Diamante" em vez de "achei 1 Diamante".
		Optional<String> itemId = detail(record.detail(), "item");
		if (itemId.isPresent()) {
			ResourceLocation parsed = ResourceLocation.tryParse(itemId.get());
			Optional<Item> item = parsed == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(parsed);
			values.put("item", item.map(found -> new ItemStack(found).getHoverName()).orElse(Component.literal(itemId.get())));
			long count = detail(record.detail(), "count").map(JournalBook::parseLongOrOne).orElse(1L);
			values.put("count", number(count));
			if (pages.addCounted(key, count, random, values)) {
				return;
			}
		}
		// Escavação (evento 7): "items=minecraft:diamond*1,minecraft:emerald*2 blocks=3 wear=3 place_kind=... place_id=...".
		// {blocks} escolhe a versão no singular (".one": um bloco só).
		Optional<String> itemsList = detail(record.detail(), "items");
		if (itemsList.isPresent()) {
			values.put("items", itemList(itemsList.get()));
			long blocks = detail(record.detail(), "blocks").map(JournalBook::parseLongOrOne).orElse(1L);
			values.put("blocks", number(blocks));
			if (pages.addCounted(key, blocks, random, values)) {
				return;
			}
		}
		if (!pages.addPiece(key, random, values)) {
			pages.addPiece("event.generic", random, values);
		}
	}

	/**
	 * O trecho do Retorno triunfal (evento 9), montado em até três partes do jnpc_journal:
	 * <ol>
	 *   <li>a chegada: {@code event.triumphant_return.expedition} ({place}, {count} itens trazidos) ou
	 *       {@code .stacks} ({item}, {count}); com 0 itens (comando de teste), a versão {@code _nothing};</li>
	 *   <li>o sinal: {@code event.triumphant_return.signal.horn_rockets}, {@code .horn}, {@code .rockets} ou
	 *       {@code .none} ({rockets}; a versão {@code .one} vale com 1 foguete);</li>
	 *   <li>os aldeões, se algum comemorou: {@code event.triumphant_return.villagers} ({villagers}).</li>
	 * </ol>
	 * {witnesses} (quem viu, "Alice e Bob") vale em todas. Uma parte sem trecho no datapack é pulada.
	 *
	 * @param pages  as páginas
	 * @param record o registro (detalhe: "count=... signal=... rockets=... villagers=... witnesses=...")
	 * @param random o sorteio da sessão
	 * @param values as lacunas já montadas ({place} da expedição, se houver)
	 */
	private static void writeTriumphantReturn(Pages pages, EventRecord record, RandomSource random, Map<String, Component> values) {
		String key = "event." + record.event() + "." + record.outcome();
		long count = detail(record.detail(), "count").map(JournalBook::parseLongOrOne).orElse(0L);
		values.put("count", number(count));
		detail(record.detail(), "item").ifPresent(itemId -> {
			ResourceLocation parsed = ResourceLocation.tryParse(itemId);
			Optional<Item> item = parsed == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(parsed);
			values.put("item", item.map(found -> new ItemStack(found).getHoverName()).orElse(Component.literal(itemId)));
		});
		String witnesses = detail(record.detail(), "witnesses").map(names -> String.join(" e ", names.split(","))).orElse("ninguém");
		values.put("witnesses", Component.literal(witnesses));
		long rockets = detail(record.detail(), "rockets").map(JournalBook::parseLongOrOne).orElse(0L);
		values.put("rockets", number(rockets));
		long villagers = detail(record.detail(), "villagers").map(JournalBook::parseLongOrOne).orElse(0L);
		values.put("villagers", number(villagers));
		if (!(count <= 0 && pages.addPiece(key + "_nothing", random, values)) && !pages.addPiece(key, random, values)) {
			pages.addPiece("event.generic", random, values);
		}
		pages.addCounted("event." + record.event() + ".signal." + detail(record.detail(), "signal").orElse("none"), rockets, random, values);
		if (villagers > 0) {
			pages.addCounted("event." + record.event() + ".villagers", villagers, random, values);
		}
	}

	/**
	 * O trecho da Saudação (evento 10), em forma de relato (pedido do usuário: "não um relatório"). Há UM
	 * registro por jogador encontrado na sessão (Greeting.addRecord), e o trecho sai em até duas partes:
	 * <ol>
	 *   <li>o primeiro encontro: {@code event.greeting.greeting} (o JNPC cumprimentou primeiro) ou
	 *       {@code event.greeting.reply} (o jogador cumprimentou primeiro, agachando, e o JNPC respondeu);</li>
	 *   <li>se eles se encontraram de novo depois (outra saudação, após o cooldown, ou outra resposta):
	 *       {@code event.greeting.again}, com {count} = quantas vezes mais (a versão {@code .one} vale para 1).</li>
	 * </ol>
	 * {player} é o nome do jogador encontrado. Uma parte sem trecho no datapack é pulada.
	 *
	 * @param pages  as páginas
	 * @param record o registro (detalhe: "player=&lt;uuid&gt; name=&lt;nome&gt; greets=N replies=N")
	 * @param random o sorteio da sessão
	 * @param values as lacunas comuns
	 */
	private static void writeGreeting(Pages pages, EventRecord record, RandomSource random, Map<String, Component> values) {
		values.put("player", Component.literal(detail(record.detail(), "name").orElse("alguém")));
		if (!pages.addPiece("event." + record.event() + "." + record.outcome(), random, values)) {
			pages.addPiece("event.generic", random, values);
		}
		int total = dev.imstillhere.event.Greeting.detailInt(record.detail(), "greets")
				+ dev.imstillhere.event.Greeting.detailInt(record.detail(), "replies");
		if (total > 1) {
			values.put("count", number(total - 1));
			pages.addCounted("event." + record.event() + ".again", total - 1, random, values);
		}
	}

	/**
	 * A lista de itens de um registro ("minecraft:diamond*1,minecraft:emerald*2") como texto do livro:
	 * "Diamante e 2 Esmeralda". Item com quantidade 1 sai só com o nome (evita "1 Diamante"); o último
	 * vem depois de " e ", os outros separados por vírgula. Os nomes são traduzíveis (o cliente mostra no
	 * idioma do jogador); um item que não existe mais (mod removido) sai com o ID.
	 *
	 * @param list a lista do detalhe
	 * @return o texto
	 */
	private static Component itemList(String list) {
		List<Component> parts = new ArrayList<>();
		for (String entry : list.split(",")) {
			int star = entry.lastIndexOf('*');
			String id = star < 0 ? entry : entry.substring(0, star);
			long count = star < 0 ? 1L : parseLongOrOne(entry.substring(star + 1));
			ResourceLocation parsed = ResourceLocation.tryParse(id);
			Optional<Item> item = parsed == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(parsed);
			Component name = item.map(found -> new ItemStack(found).getHoverName()).orElse(Component.literal(id));
			parts.add(count == 1L ? name : Component.empty().append(number(count)).append(" ").append(name));
		}
		MutableComponent text = Component.empty();
		for (int i = 0; i < parts.size(); i++) {
			if (i > 0) {
				text.append(i == parts.size() - 1 ? " e " : ", ");
			}
			text.append(parts.get(i));
		}
		return text;
	}

	/**
	 * A página de resumo de uma sessão antiga (quem chama abre a página antes).
	 *
	 * @param pages   as páginas
	 * @param session a sessão
	 * @param nick    o nome do jogador
	 */
	private static void writeSummary(Pages pages, JournalSession session, String nick) {
		RandomSource random = RandomSource.create(session.seed());
		Map<String, Component> base = new HashMap<>();
		base.put("nick", Component.literal(nick));
		base.put("duration", Component.literal(duration(session.durationTicks())));
		base.put("date", Component.literal(DATE_FORMAT.format(Instant.ofEpochMilli(session.sessionId()).atZone(ZoneId.systemDefault()))));
		base.put("day", Component.literal(Long.toString(session.startDay())));
		String header = JournalTexts.pick("header", random);
		if (header != null) {
			pages.add(JournalTexts.fill(header, base).withStyle(ChatFormatting.BOLD));
		}
		pages.addPiece("older.line", random, with(base, "items", number(session.items().total()), "kills", number(session.kills().total())));
		for (String key : session.tasks().counts().keySet()) {
			if (key.startsWith("expedition:")) {
				pages.addPiece("older.expedition", random, with(base, "place", Component.literal(key.substring("expedition:".length()))));
			}
		}
		// A Saudação (evento 10) não conta como "evento" no resumo: ela tem a linha própria (quantos jogadores
		// o JNPC encontrou), senão uma sessão tranquila na base viraria "8 eventos".
		long greetings = session.events().stream().filter(r -> dev.imstillhere.event.Greeting.EVENT_ID.equals(r.event())).count();
		long events = session.events().size() - greetings;
		if (events > 0) {
			pages.addCounted("older.event", events, random, with(base, "count", number(events)));
		}
		if (greetings > 0) {
			pages.addCounted("older.greeting", greetings, random, with(base, "count", number(greetings)));
		}
		session.death().ifPresent(death -> pages.addPiece("older.death", random, with(base, "killer", Component.literal(death.killer()))));
		if (!session.halfTrees().isEmpty()) {
			JournalSession.HalfTree tree = session.halfTrees().getFirst();
			pages.addPiece("older.half_tree", random, with(with(base, "x", number(tree.pos().getX())), "y", number(tree.pos().getY()),
					"z", number(tree.pos().getZ())));
		}
	}

	// ------------------------------------------------------------------------------------------
	// Ajudantes de texto
	// ------------------------------------------------------------------------------------------

	/**
	 * Cópia das lacunas com mais valores.
	 *
	 * @param base   as lacunas
	 * @param pairs  pares nome, valor (String, Component, ...)
	 * @return a cópia
	 */
	private static Map<String, Component> with(Map<String, Component> base, Object... pairs) {
		Map<String, Component> copy = new HashMap<>(base);
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			copy.put((String) pairs[i], (Component) pairs[i + 1]);
		}
		return copy;
	}

	/**
	 * Lê um número do detalhe de um registro (ex.: o "count" do Achado de exploração).
	 *
	 * @param text o texto
	 * @return o número, ou 1 se o texto não é um número
	 */
	private static long parseLongOrOne(String text) {
		try {
			return Long.parseLong(text);
		} catch (NumberFormatException e) {
			return 1L; // detalhe estragado (editado à mão): conta como 1, sem quebrar o livro
		}
	}

	/**
	 * @param value um número
	 * @return o número como texto
	 */
	private static Component number(long value) {
		return Component.literal(Long.toString(value));
	}

	/**
	 * Tempo em texto: "3 h 12 min", "45 min" ou "menos de 1 min".
	 *
	 * @param ticks o tempo, em ticks
	 * @return o texto
	 */
	static String duration(long ticks) {
		long minutes = ticks / TICKS_PER_MINUTE;
		if (minutes < 1) {
			return "menos de 1 min";
		}
		long hours = minutes / 60;
		return hours > 0 ? hours + " h " + (minutes % 60) + " min" : minutes + " min";
	}

	/**
	 * Os itens mais comuns: "64 Pedregulho, 12 Carvão e 3 Ferro Bruto". Nomes traduzíveis (o cliente
	 * mostra no idioma do jogador).
	 *
	 * @param items o contador de itens
	 * @return o texto
	 */
	private static Component itemList(KindCounter items) {
		List<Map.Entry<String, Integer>> top = new ArrayList<>(items.counts().entrySet());
		top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		MutableComponent list = Component.empty();
		int shown = Math.min(LIST_ITEMS, top.size());
		for (int i = 0; i < shown; i++) {
			if (i > 0) {
				list.append(i == shown - 1 ? " e " : ", ");
			}
			Map.Entry<String, Integer> entry = top.get(i);
			ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
			Optional<Item> item = id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
			list.append(entry.getValue() + " ").append(item.map(found -> new ItemStack(found).getHoverName())
					.orElse(Component.literal(entry.getKey())));
		}
		return list;
	}

	/**
	 * Separa os mobs derrotados em monstros (categoria MONSTER do jogo) e os outros (animais, peixes...).
	 *
	 * @param kills    todos
	 * @param monsters recebe os monstros
	 * @param animals  recebe os outros
	 */
	private static void splitKills(KindCounter kills, KindCounter monsters, KindCounter animals) {
		for (Map.Entry<String, Integer> entry : kills.counts().entrySet()) {
			Optional<EntityType<?>> type = entityType(entry.getKey());
			boolean monster = type.map(found -> found.getCategory() == MobCategory.MONSTER).orElse(true);
			(monster ? monsters : animals).add(entry.getKey(), entry.getValue());
		}
		if (kills.other() > 0) {
			monsters.add("other", kills.other()); // os de fora da lista contam como monstros (a maioria é)
		}
	}

	/**
	 * O nome do mob mais derrotado (traduzível).
	 *
	 * @param kills o contador
	 * @return o nome
	 */
	private static Component topMob(KindCounter kills) {
		String best = null;
		int bestCount = -1;
		for (Map.Entry<String, Integer> entry : kills.counts().entrySet()) {
			if (!"other".equals(entry.getKey()) && entry.getValue() > bestCount) {
				best = entry.getKey();
				bestCount = entry.getValue();
			}
		}
		if (best == null) {
			return Component.literal("monstro");
		}
		String id = best;
		return entityType(id).<Component>map(EntityType::getDescription).orElse(Component.literal(id));
	}

	/**
	 * @param id o id de um tipo de entidade
	 * @return o tipo, se existe
	 */
	private static Optional<EntityType<?>> entityType(String id) {
		ResourceLocation parsed = ResourceLocation.tryParse(id);
		return parsed == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(parsed);
	}

	/**
	 * O nome de um bloco (traduzível), ou "árvore" se o id está vazio ou não existe mais.
	 *
	 * @param id o id do bloco
	 * @return o nome
	 */
	private static Component blockName(String id) {
		ResourceLocation parsed = id.isEmpty() ? null : ResourceLocation.tryParse(id);
		Optional<Block> block = parsed == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(parsed);
		return block.<Component>map(Block::getName).orElse(Component.literal("árvore"));
	}

	/**
	 * O nome de um lugar de expedição: bioma pelo nome traduzível do jogo ("biome.minecraft.desert"); estrutura
	 * pelo id escrito por extenso (o jogo não tem nome traduzível para estruturas), ex.: "desert pyramid".
	 *
	 * @param kind "biome", "structure" ou vazio
	 * @param id   o id
	 * @return o nome
	 */
	public static Component placeName(String kind, String id) {
		ResourceLocation parsed = id.isEmpty() ? null : ResourceLocation.tryParse(id);
		if (parsed == null) {
			return Component.literal("um lugar sem nome");
		}
		if ("biome".equals(kind)) {
			return Component.translatableWithFallback("biome." + parsed.getNamespace() + "." + parsed.getPath(), parsed.getPath().replace('_', ' '));
		}
		String path = parsed.getPath();
		return Component.literal(path.substring(path.lastIndexOf('/') + 1).replace('_', ' '));
	}

	/**
	 * Lê um "chave=valor" do detalhe de um registro de evento (ex.: "bonus=0.150 helper_names=Alice,Bob").
	 *
	 * @param detail o detalhe
	 * @param key    a chave
	 * @return o valor, se existe
	 */
	private static Optional<String> detail(String detail, String key) {
		for (String part : detail.split(" ")) {
			if (part.startsWith(key + "=") && part.length() > key.length() + 1) {
				return Optional.of(part.substring(key.length() + 1));
			}
		}
		return Optional.empty();
	}

	// ------------------------------------------------------------------------------------------
	// Páginas
	// ------------------------------------------------------------------------------------------

	/**
	 * Junta os parágrafos em páginas, pela estimativa de linhas (ver o cabeçalho do arquivo).
	 */
	private static final class Pages {

		/** As páginas prontas. */
		private final List<Filterable<Component>> done = new ArrayList<>();

		/** A página em montagem. */
		private MutableComponent current = Component.empty();

		/** Linhas já usadas na página em montagem. */
		private int lines;

		/**
		 * Sorteia um trecho e o acrescenta como parágrafo.
		 *
		 * @param key    a chave do trecho
		 * @param random o sorteio da sessão
		 * @param values as lacunas
		 * @return {@code true} se a chave tinha trechos
		 */
		boolean addPiece(String key, RandomSource random, Map<String, Component> values) {
			String template = JournalTexts.pick(key, random);
			if (template == null) {
				return false;
			}
			add(JournalTexts.fill(template, values));
			return true;
		}

		/**
		 * Como addPiece, mas com o número 1 tenta antes a versão no singular (chave + ".one", ex.:
		 * "monsters.few.one": "Derrotei um monstro"), para não escrever "1 monstros". Sem ela no
		 * datapack, vale a chave comum.
		 *
		 * @param key    a chave do trecho
		 * @param count  o número que o trecho conta
		 * @param random o sorteio da sessão
		 * @param values as lacunas
		 * @return {@code true} se algum trecho foi escrito
		 */
		boolean addCounted(String key, long count, RandomSource random, Map<String, Component> values) {
			if (count == 1 && addPiece(key + JournalTexts.ONE_SUFFIX, random, values)) {
				return true;
			}
			return addPiece(key, random, values);
		}

		/**
		 * Acrescenta um parágrafo, abrindo uma página nova se ele não couber. Um parágrafo maior que uma
		 * página inteira vira texto simples e é quebrado por palavras.
		 *
		 * @param paragraph o parágrafo
		 */
		void add(Component paragraph) {
			int needed = estimateLines(paragraph.getString());
			if (needed > PAGE_LINES) {
				splitLong(paragraph);
				return;
			}
			int withGap = needed + (this.lines > 0 ? 1 : 0); // uma linha em branco entre parágrafos
			if (this.lines + withGap > PAGE_LINES) {
				newPage();
				withGap = needed;
			}
			if (this.lines > 0) {
				this.current.append("\n\n");
			}
			this.current.append(paragraph);
			this.lines += withGap;
		}

		/**
		 * Quebra um parágrafo grande demais em pedaços que cabem numa página.
		 *
		 * @param paragraph o parágrafo
		 */
		private void splitLong(Component paragraph) {
			StringBuilder chunk = new StringBuilder();
			for (String word : paragraph.getString().split(" ")) {
				String next = chunk.isEmpty() ? word : chunk + " " + word;
				if (estimateLines(next) > PAGE_LINES - 1 && !chunk.isEmpty()) {
					add(Component.literal(chunk.toString()).withStyle(paragraph.getStyle()));
					chunk.setLength(0);
					chunk.append(word);
				} else {
					chunk.setLength(0);
					chunk.append(next);
				}
			}
			if (!chunk.isEmpty()) {
				add(Component.literal(chunk.toString()).withStyle(paragraph.getStyle()));
			}
		}

		/** Fecha a página em montagem (se tiver algo) e começa outra. */
		void newPage() {
			if (this.lines > 0) {
				this.done.add(Filterable.passThrough(this.current));
			}
			this.current = Component.empty();
			this.lines = 0;
		}

		/**
		 * Fecha a última página e devolve todas (no máximo MAX_PAGES).
		 *
		 * @return as páginas
		 */
		List<Filterable<Component>> finish() {
			newPage();
			return List.copyOf(this.done.size() > MAX_PAGES ? this.done.subList(0, MAX_PAGES) : this.done);
		}

		/**
		 * Estima quantas linhas um texto ocupa no livro, quebrando por palavras como o jogo, com a largura
		 * aproximada de cada letra na fonte padrão (a maioria tem 6 pixels com o espaço entre letras).
		 *
		 * @param text o texto (quebras de linha contam)
		 * @return as linhas
		 */
		static int estimateLines(String text) {
			int total = 0;
			for (String line : text.split("\n", -1)) {
				int width = 0;
				int count = 1;
				for (String word : line.split(" ")) {
					int wordWidth = 0;
					for (int i = 0; i < word.length(); i++) {
						wordWidth += charWidth(word.charAt(i));
					}
					int withSpace = width == 0 ? wordWidth : width + charWidth(' ') + wordWidth;
					if (withSpace > LINE_WIDTH && width > 0) {
						count++;
						width = wordWidth;
					} else {
						width = withSpace;
					}
					while (width > LINE_WIDTH) { // palavra maior que a linha: o jogo a quebra no meio
						count++;
						width -= LINE_WIDTH;
					}
				}
				total += count;
			}
			return total;
		}

		/**
		 * Largura aproximada de uma letra na fonte padrão do jogo, com 1 pixel de espaço entre letras.
		 *
		 * @param c a letra
		 * @return a largura em pixels
		 */
		private static int charWidth(char c) {
			return switch (c) {
				case 'i', '.', ',', ':', ';', '!', '|', '\'' -> 2;
				case 'l', '`' -> 3;
				case 't', 'I', '[', ']', ' ', '(', ')', '{', '}', '"' -> 4;
				case 'f', 'k', '<', '>' -> 5;
				case '@', '~' -> 7;
				default -> 6;
			};
		}
	}
}
