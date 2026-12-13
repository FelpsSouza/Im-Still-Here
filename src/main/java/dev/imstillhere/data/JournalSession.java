/*
 * JournalSession.java: o registro gravado de UMA sessão do JNPC (do logout ao login), a matéria-prima do
 * Diário de Expedição (Fase 6, evento 2).
 *
 * O QUE GUARDA (decisões do usuário em 2026-12-10, PROXIMOS_PASSOS.md, evento 2):
 *  - o cabeçalho: número da sessão (que também é a data real da saída), semente do sorteio dos textos,
 *    relógio do mundo no começo e no fim, e o dia do Minecraft na saída;
 *  - contadores: itens coletados por tipo, blocos quebrados, mobs derrotados por tipo, comida comida,
 *    XP ganho, lutas longe, depósitos no Baú de Expedição, viagens por tipo e tarefas feitas;
 *  - a morte do JNPC, se houve (quem matou, onde, quanto da bolsa sobrou);
 *  - os registros dos eventos (Pedido de Socorro e os próximos), copiados no fim da sessão;
 *  - os avisos que o JNPC deixou para o jogador (os mesmos do chat, OwnerNotices);
 *  - as árvores grandes que ficaram pela metade, com as coordenadas.
 *
 * SÓ NÚMEROS, NADA DE TEXTO PRONTO: o livro é montado a partir destes números a cada login (com os
 * trechos do datapack). Assim o .dat fica pequeno e um livro perdido não perde a história.
 *
 * ONDE FICA: no attachment JOURNAL_SESSION (ModAttachments), dentro do .dat do jogador, o mesmo arquivo
 * do inventário e da bolsa. Se o servidor cair, os contadores voltam junto com os itens: o Diário nunca
 * conta um item que a bolsa não tem (nem o contrário). Quando a sessão acaba, ela vai para o histórico
 * (JournalHistory) e sai deste attachment.
 *
 * MUTÁVEL (como o KindCounter): recebe uma soma a cada item, bloco ou mob. Ver JournalRecorder.
 *
 * CONEXÕES: criado, somado e encerrado pelo JournalRecorder; guardado no histórico (JournalHistory).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;

/**
 * O registro de uma sessão do JNPC.
 */
public final class JournalSession {

	/**
	 * Codec: como a sessão é gravada no NBT. Campos opcionais com valor padrão, para um .dat de uma
	 * versão anterior do mod (sem algum campo) abrir sem erro.
	 */
	public static final Codec<JournalSession> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.optionalFieldOf("session", 0L).forGetter(JournalSession::sessionId),
			Codec.LONG.optionalFieldOf("seed", 0L).forGetter(JournalSession::seed),
			Codec.LONG.optionalFieldOf("start_tick", 0L).forGetter(JournalSession::startTick),
			Codec.LONG.optionalFieldOf("start_day", 1L).forGetter(JournalSession::startDay),
			Codec.LONG.optionalFieldOf("end_tick", 0L).forGetter(JournalSession::endTick),
			Codec.LONG.optionalFieldOf("far_ticks", 0L).forGetter(JournalSession::farTicks),
			Totals.CODEC.optionalFieldOf("totals").forGetter(session -> Optional.of(session.totals)),
			KindCounter.CODEC.optionalFieldOf("tasks").forGetter(session -> Optional.of(session.tasks)),
			KindCounter.CODEC.optionalFieldOf("items").forGetter(session -> Optional.of(session.items)),
			KindCounter.CODEC.optionalFieldOf("kills").forGetter(session -> Optional.of(session.kills)),
			KindCounter.CODEC.optionalFieldOf("trips").forGetter(session -> Optional.of(session.trips)),
			Death.CODEC.optionalFieldOf("death").forGetter(JournalSession::death),
			EventRecord.CODEC.listOf().optionalFieldOf("events", List.of()).forGetter(JournalSession::events),
			Codec.STRING.listOf().optionalFieldOf("notices", List.of()).forGetter(JournalSession::notices),
			HalfTree.CODEC.listOf().optionalFieldOf("half_trees", List.of()).forGetter(JournalSession::halfTrees)
	).apply(instance, (sessionId, seed, startTick, startDay, endTick, farTicks, totals, tasks, items, kills, trips, death, events, notices,
			halfTrees) -> new JournalSession(sessionId, seed, startTick, startDay, endTick, farTicks, totals.orElseGet(Totals::new),
					tasks.orElseGet(KindCounter::new), items.orElseGet(KindCounter::new), kills.orElseGet(KindCounter::new),
					trips.orElseGet(KindCounter::new), death, events, notices, halfTrees)));

	/**
	 * Quantas árvores pela metade ficam anotadas numa sessão. Normalmente é 0 ou 1 (só uma árvore grande
	 * sai por vez); o teto só protege o .dat de crescer sem fim. Para mudar, troque aqui.
	 */
	public static final int MAX_HALF_TREES = 4;

	/** Número da sessão: o createdAtMillis da ficha do JNPC (relógio do computador na saída); 0 = nenhuma. */
	private final long sessionId;
	/** Semente do sorteio dos trechos do Diário: a mesma sessão é sempre contada com as mesmas palavras. */
	private final long seed;
	/** Relógio do mundo (getGameTime da Overworld) quando o JNPC nasceu. Só anda com o servidor ligado. */
	private final long startTick;
	/** Dia do Minecraft (do mundo principal) quando o JNPC nasceu, contando a partir do Dia 1. */
	private final long startDay;
	/** Relógio do mundo no login do jogador (0 enquanto a sessão está em andamento). */
	private long endTick;
	/** Quanto tempo o JNPC passou "só dados" (simulação longe), em ticks. */
	private long farTicks;
	/** Os totais simples (blocos, comida, XP, lutas longe, depósitos). */
	private final Totals totals;
	/** As tarefas feitas na sessão ("patrol", "gather:ferro"...); a quantidade não importa. */
	private final KindCounter tasks;
	/** Itens que entraram na bolsa, por id do item. */
	private final KindCounter items;
	/** Mobs derrotados (ao vivo e pela conta longe), por id do tipo de entidade. */
	private final KindCounter kills;
	/** Viagens pela conta: "home" (volta para casa), "deposit" (ida ao baú) e "expedition" (ida da expedição). */
	private final KindCounter trips;
	/** A morte do JNPC, se houve. */
	private Optional<Death> death;
	/** Os registros dos eventos da sessão (copiados no fim, ver JournalRecorder.finish). */
	private List<EventRecord> events;
	/** Os avisos que o JNPC deixou para o jogador nesta sessão (cópia dos do chat, OwnerNotices). */
	private final List<String> notices;
	/** Árvores grandes que ficaram pela metade (ainda anotadas no fim da sessão = não terminadas). */
	private final List<HalfTree> halfTrees;

	/**
	 * Sessão com todos os valores (usado pelo codec e por {@link #start}).
	 *
	 * @param sessionId número da sessão (0 = nenhuma)
	 * @param seed      semente do sorteio dos textos
	 * @param startTick relógio do mundo no começo
	 * @param startDay  dia do Minecraft no começo
	 * @param endTick   relógio do mundo no fim (0 = em andamento)
	 * @param farTicks  tempo como "só dados"
	 * @param totals    totais simples
	 * @param tasks     tarefas feitas
	 * @param items     itens por tipo
	 * @param kills     mobs por tipo
	 * @param trips     viagens por tipo
	 * @param death     a morte, se houve
	 * @param events    os registros dos eventos
	 * @param notices   os avisos deixados para o jogador
	 * @param halfTrees as árvores pela metade
	 */
	public JournalSession(long sessionId, long seed, long startTick, long startDay, long endTick, long farTicks, Totals totals,
			KindCounter tasks, KindCounter items, KindCounter kills, KindCounter trips, Optional<Death> death, List<EventRecord> events,
			List<String> notices, List<HalfTree> halfTrees) {
		this.sessionId = sessionId;
		this.seed = seed;
		this.startTick = startTick;
		this.startDay = startDay;
		this.endTick = endTick;
		this.farTicks = farTicks;
		this.totals = totals;
		this.tasks = tasks;
		this.items = items;
		this.kills = kills;
		this.trips = trips;
		this.death = death;
		this.events = new ArrayList<>(events);
		this.notices = new ArrayList<>(notices);
		this.halfTrees = new ArrayList<>(halfTrees);
	}

	/**
	 * "Nenhuma sessão" (o valor padrão do attachment). ARMADILHA: o objeto muda no lugar, então cada
	 * jogador precisa de um vazio próprio; por isso é um método que cria um novo, não uma constante.
	 *
	 * @return uma sessão vazia e inativa
	 */
	public static JournalSession none() {
		return start(0L, 0L, 0L, 1L);
	}

	/**
	 * Uma sessão nova, ainda sem nada contado.
	 *
	 * @param sessionId número da sessão
	 * @param seed      semente do sorteio dos textos
	 * @param startTick relógio do mundo agora
	 * @param startDay  dia do Minecraft agora
	 * @return a sessão
	 */
	public static JournalSession start(long sessionId, long seed, long startTick, long startDay) {
		return new JournalSession(sessionId, seed, startTick, startDay, 0L, 0L, new Totals(), new KindCounter(), new KindCounter(),
				new KindCounter(), new KindCounter(), Optional.empty(), List.of(), List.of(), List.of());
	}

	/** @return {@code true} se há uma sessão de verdade (não o vazio padrão) */
	public boolean active() {
		return this.sessionId != 0L;
	}

	/**
	 * Fecha a sessão: grava o fim e os registros dos eventos.
	 *
	 * @param tick   relógio do mundo agora
	 * @param events os registros dos eventos da sessão
	 */
	public void finish(long tick, List<EventRecord> events) {
		this.endTick = Math.max(this.startTick, tick);
		this.events = new ArrayList<>(events);
	}

	/**
	 * Soma tempo passado como "só dados".
	 *
	 * @param ticks o tempo, em ticks
	 */
	public void addFarTicks(long ticks) {
		this.farTicks += Math.max(0L, ticks);
	}

	/**
	 * Grava a morte do JNPC (a última, se por algum motivo houver duas).
	 *
	 * @param death os dados da morte
	 */
	public void setDeath(Death death) {
		this.death = Optional.of(death);
	}

	/** @return o número da sessão (relógio do computador na saída, em milissegundos) */
	public long sessionId() {
		return this.sessionId;
	}

	/** @return a semente do sorteio dos textos */
	public long seed() {
		return this.seed;
	}

	/** @return o relógio do mundo no começo */
	public long startTick() {
		return this.startTick;
	}

	/** @return o dia do Minecraft no começo (a partir do Dia 1) */
	public long startDay() {
		return this.startDay;
	}

	/** @return o relógio do mundo no fim (0 = em andamento) */
	public long endTick() {
		return this.endTick;
	}

	/** @return quanto tempo a sessão durou, em ticks de servidor ligado (0 se ainda não acabou) */
	public long durationTicks() {
		return this.endTick == 0L ? 0L : this.endTick - this.startTick;
	}

	/** @return o tempo como "só dados", em ticks */
	public long farTicks() {
		return this.farTicks;
	}

	/** @return os totais simples (muda no lugar) */
	public Totals totals() {
		return this.totals;
	}

	/** @return as tarefas feitas (muda no lugar) */
	public KindCounter tasks() {
		return this.tasks;
	}

	/** @return os itens por tipo (muda no lugar) */
	public KindCounter items() {
		return this.items;
	}

	/** @return os mobs derrotados por tipo (muda no lugar) */
	public KindCounter kills() {
		return this.kills;
	}

	/** @return as viagens por tipo (muda no lugar) */
	public KindCounter trips() {
		return this.trips;
	}

	/** @return a morte, se houve */
	public Optional<Death> death() {
		return this.death;
	}

	/** @return os registros dos eventos, só para leitura */
	public List<EventRecord> events() {
		return Collections.unmodifiableList(this.events);
	}

	/**
	 * Guarda uma cópia de um aviso deixado para o jogador. Igual ao último não repete (como no chat);
	 * acima do teto, o mais antigo sai.
	 *
	 * @param text o texto do aviso
	 * @param max  o teto (gather.max_notices, o mesmo dos avisos do chat)
	 */
	public void addNotice(String text, int max) {
		if (!this.notices.isEmpty() && this.notices.getLast().equals(text)) {
			return;
		}
		this.notices.add(text);
		while (this.notices.size() > Math.max(1, max)) {
			this.notices.removeFirst();
		}
	}

	/** @return os avisos, só para leitura */
	public List<String> notices() {
		return Collections.unmodifiableList(this.notices);
	}

	/**
	 * Anota uma árvore grande que começou a sair (ou a troca, se já está anotada na mesma posição).
	 *
	 * @param tree a árvore
	 */
	public void addHalfTree(HalfTree tree) {
		this.halfTrees.removeIf(other -> other.samePlace(tree));
		this.halfTrees.add(tree);
		while (this.halfTrees.size() > MAX_HALF_TREES) {
			this.halfTrees.removeFirst();
		}
	}

	/**
	 * Tira a anotação de uma árvore que acabou de sair por inteiro.
	 *
	 * @param dimension a dimensão
	 * @param pos       a base da árvore (a mesma da anotação)
	 */
	public void removeHalfTree(String dimension, BlockPos pos) {
		this.halfTrees.removeIf(tree -> tree.dimension().equals(dimension) && tree.pos().equals(pos));
	}

	/** @return as árvores pela metade, só para leitura */
	public List<HalfTree> halfTrees() {
		return Collections.unmodifiableList(this.halfTrees);
	}

	/**
	 * Os totais simples da sessão. Separados numa classe própria porque o codec do jogo aceita no máximo
	 * 16 campos por grupo, e a sessão ainda vai ganhar campos nas próximas etapas (expedição, árvore,
	 * avisos).
	 */
	public static final class Totals {

		/** Codec dos totais. */
		public static final Codec<Totals> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.optionalFieldOf("blocks", 0).forGetter(totals -> totals.blocks),
				Codec.INT.optionalFieldOf("food", 0).forGetter(totals -> totals.food),
				Codec.INT.optionalFieldOf("xp", 0).forGetter(totals -> totals.xp),
				Codec.INT.optionalFieldOf("far_fights", 0).forGetter(totals -> totals.farFights),
				Codec.INT.optionalFieldOf("deposits", 0).forGetter(totals -> totals.deposits),
				Codec.INT.optionalFieldOf("deposited_items", 0).forGetter(totals -> totals.depositedItems),
				Codec.INT.optionalFieldOf("temporary_items", 0).forGetter(totals -> totals.temporaryItems)
		).apply(instance, Totals::new));

		/** Blocos quebrados (ao vivo e pela conta longe). */
		public int blocks;
		/** Comidas comidas (cada unidade). */
		public int food;
		/** Pontos de XP que entraram na bolsa. */
		public int xp;
		/** Lutas pela conta longe (as ao vivo aparecem nos mobs derrotados). */
		public int farFights;
		/** Depósitos no Baú de Expedição que guardaram algum item (os baús temporários ficam de fora). */
		public int deposits;
		/** Itens guardados nesses depósitos. */
		public int depositedItems;
		/** Itens guardados nos baús temporários (ao lado do Baú de Expedição cheio ou recusado). */
		public int temporaryItems;

		/** Totais zerados. */
		public Totals() {
			this(0, 0, 0, 0, 0, 0, 0);
		}

		/**
		 * Totais com valores (usado pelo codec).
		 *
		 * @param blocks         blocos quebrados
		 * @param food           comidas comidas
		 * @param xp             XP que entrou na bolsa
		 * @param farFights      lutas longe
		 * @param deposits       depósitos com algum item
		 * @param depositedItems itens depositados
		 * @param temporaryItems itens guardados nos baús temporários
		 */
		public Totals(int blocks, int food, int xp, int farFights, int deposits, int depositedItems, int temporaryItems) {
			this.blocks = blocks;
			this.food = food;
			this.xp = xp;
			this.farFights = farFights;
			this.deposits = deposits;
			this.depositedItems = depositedItems;
			this.temporaryItems = temporaryItems;
		}
	}

	/**
	 * Uma árvore grande que ficou (ou pode ficar) pela metade.
	 *
	 * @param dimension a dimensão (id)
	 * @param pos       a base da árvore (o tronco mais baixo)
	 * @param block     o id do bloco do tronco (ex.: "minecraft:dark_oak_log"), ou vazio se não deu para ler
	 * @param logs      quantos troncos ainda estavam de pé quando foi anotada
	 */
	public record HalfTree(String dimension, BlockPos pos, String block, int logs) {

		/** Codec da árvore pela metade. */
		public static final Codec<HalfTree> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(HalfTree::dimension),
				BlockPos.CODEC.optionalFieldOf("pos", BlockPos.ZERO).forGetter(HalfTree::pos),
				Codec.STRING.optionalFieldOf("block", "").forGetter(HalfTree::block),
				Codec.INT.optionalFieldOf("logs", 0).forGetter(HalfTree::logs)
		).apply(instance, HalfTree::new));

		/**
		 * @param other outra árvore
		 * @return {@code true} se as duas estão no mesmo lugar
		 */
		public boolean samePlace(HalfTree other) {
			return this.dimension.equals(other.dimension) && this.pos.equals(other.pos);
		}
	}

	/**
	 * A morte do JNPC na sessão.
	 *
	 * @param killer      quem matou, em texto (como no aviso do chat)
	 * @param dimension   a dimensão (id, ex.: "minecraft:overworld")
	 * @param pos         onde
	 * @param kept        {@code true} com keepInventory ou lápide (a bolsa não perdeu itens)
	 * @param grave       {@code true} se uma lápide foi criada (mod de lápide)
	 * @param itemsBefore itens na bolsa antes da punição
	 * @param itemsAfter  itens na bolsa depois
	 * @param xpBefore    XP da bolsa antes
	 * @param xpAfter     XP da bolsa depois
	 */
	public record Death(String killer, String dimension, BlockPos pos, boolean kept, boolean grave, int itemsBefore, int itemsAfter,
			int xpBefore, int xpAfter) {

		/** Codec da morte. */
		public static final Codec<Death> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.optionalFieldOf("killer", "").forGetter(Death::killer),
				Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(Death::dimension),
				BlockPos.CODEC.optionalFieldOf("pos", BlockPos.ZERO).forGetter(Death::pos),
				Codec.BOOL.optionalFieldOf("kept", false).forGetter(Death::kept),
				Codec.BOOL.optionalFieldOf("grave", false).forGetter(Death::grave),
				Codec.INT.optionalFieldOf("items_before", 0).forGetter(Death::itemsBefore),
				Codec.INT.optionalFieldOf("items_after", 0).forGetter(Death::itemsAfter),
				Codec.INT.optionalFieldOf("xp_before", 0).forGetter(Death::xpBefore),
				Codec.INT.optionalFieldOf("xp_after", 0).forGetter(Death::xpAfter)
		).apply(instance, Death::new));
	}
}
